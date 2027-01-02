package heizige.kk.khatkit.app.core.data.ai.tools

import kotlinx.serialization.json.*

/** Host-supplied input only. Generated modules still have zero ABI imports. */
internal class WasmDeviceInputs(
    private val revision: () -> String,
    private val allowed: () -> Boolean,
    val navigation: ScriptNavigation? = null,
    private val read: (String) -> Any,
) {
    val canRead = allowed()
    fun run(fields: Set<String>, input: JsonObject, execute: (JsonObject) -> JsonObject): JsonObject {
        require(fields.isNotEmpty() && infoFields.containsAll(fields) && "device" !in input)
        val access = DeviceReadScope(revision, allowed)
        val data = mutableMapOf<String, JsonElement>()
        for (field in fields) {
            val value = access.read { read(field) }
            if (value is JsonObject && value["ok"] == JsonPrimitive(false)) return value
            data[field] = toElement(value)
        }
        val payload = JsonObject(input + ("device" to JsonObject(data)))
        if (!access.valid()) return deviceError("PERMISSION_REVOKED")
        val result = execute(payload)
        return if (access.valid()) result else deviceError("PERMISSION_REVOKED")
    }
}

private fun deviceFields(fields: JsonElement?): Set<String> {
    if (fields == null) return emptySet()
    require(fields is JsonArray && fields.size in 1..infoFields.size)
    return fields.map {
        require(it is JsonPrimitive && it.isString && it.content in infoFields)
        it.content
    }.toSet().also { require(it.size == fields.size) }
}

internal data class WasmDeclaration(val fields: Set<String>, val action: String?)

internal fun wasmDeclaration(manifest: String): WasmDeclaration {
    if (manifest == MoonBitTemplate.manifest) return WasmDeclaration(emptySet(), null)
    val parsed = Json.parseToJsonElement(manifest).jsonObject
    val fields = deviceFields(parsed["device_inputs"])
    val action = parsed.scriptAction()
    require(fields.isNotEmpty() || action != null)
    // Compare canonical bytes too: reject duplicate keys, alternate limits and unknown metadata.
    val canonical = buildString {
        append(MoonBitTemplate.manifest.dropLast(1))
        if (fields.isNotEmpty()) append(""","device_inputs":${parsed["device_inputs"]}""")
        if (action != null) append(",\"device_action\":\"$action\"")
        append('}')
    }
    require(manifest == canonical)
    return WasmDeclaration(fields, action)
}

internal fun wasmDeclaredInputs(manifest: String) = wasmDeclaration(manifest).fields

internal fun withWasmInputs(
    manifest: String, args: JsonObject, device: WasmDeviceInputs?, execute: (JsonObject) -> JsonObject,
): JsonObject {
    val input = args.getValue("input").jsonObject
    val (fields, action) = wasmDeclaration(manifest)
    if (args.scriptAction() != action) return deviceError("DEVICE_ACTION_MISMATCH")
    if (action != null) {
        if (device?.navigation == null) return deviceError("CAPABILITY_DISABLED")
        if (args["expected"] != buildJsonObject { put("device_action", action) }) return deviceError("DEVICE_ACTION_MISMATCH")
    }
    if (deviceFields(args["device_inputs"]) != fields) return deviceError("DEVICE_INPUT_MISMATCH")
    if (fields.isEmpty()) return execute(input)
    if (device == null || !device.canRead) return deviceError("CAPABILITY_DISABLED")
    return device.run(fields, input, execute)
}
