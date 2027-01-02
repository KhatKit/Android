package heizige.kk.khatkit.app.core.data.ai.tools

import androidx.annotation.Keep
import heizige.kk.khatkit.engine.EngineResult
import heizige.kk.khatkit.engine.RustScriptEngine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.*

internal data class ScriptRequest(
    val language: String,
    val code: String,
    val input: JsonObject,
    val fields: Set<String>,
    val timeout: Long,
) {
    fun allowed(js: Boolean, grants: Set<DeviceGrant>): Boolean =
        (if (language == "lua") DeviceGrant.LUA in grants else js) &&
            (fields.isEmpty() || DeviceGrant.SCRIPT_DEVICE in grants && DeviceGrant.INFO in grants)
}

internal fun scriptRequest(args: JsonObject): ScriptRequest {
    val language = args.string("language")
    require(language == "javascript" || language == "lua")
    val code = args.string("code").orEmpty()
    require(code.isNotBlank() && code.encodeToByteArray().size <= 64 * 1024)
    val input = args["input"]?.jsonObject ?: buildJsonObject {}
    require(input.toString().encodeToByteArray().size <= 256 * 1024)
    val fields = args["capabilities"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content }.toSet()
    require(infoFields.containsAll(fields))
    return ScriptRequest(language, code, input, fields, args.optionalLong("timeout_ms", 10_000, 1, 120_000))
}

/** The only optional object visible to temporary scripts. No card bridge or generic dispatcher. */
@Keep
internal class ScriptDeviceInfo(private val fields: Set<String>, private val read: (String) -> Any) {
    fun info(field: String): Any {
        if (field !in fields) return mapOf("error" to "NOT_DECLARED")
        return read(field)
    }
}

internal fun scriptLanguages(javascript: Boolean, grants: Set<DeviceGrant>) = buildList {
    if (javascript) add("javascript")
    if (DeviceGrant.LUA in grants) add("lua")
}

internal fun scriptProperties(languages: List<String>, device: Boolean, navigation: Boolean = false) = buildJsonObject {
    putJsonObject("language") {
        put("type", "string")
        put("enum", JsonArray(languages.map(::JsonPrimitive)))
    }
    put("code", workspaceStringProperty("Script body up to 64 KiB, e.g. return args.x + 1"))
    putJsonObject("input") { put("type", "object") }
    if (device) putJsonObject("capabilities") {
        put("type", "array")
        putJsonObject("items") {
            put("type", "string")
            put("enum", JsonArray(infoFields.map(::JsonPrimitive)))
        }
    }
    if (navigation) putScriptAction()
    put("timeout_ms", workspaceIntegerProperty("Computation timeout in milliseconds; default 10000", 1, 120000))
}

private fun scriptDescription(languages: List<String>, device: Boolean, navigation: Boolean) = buildString {
    append("即时脚本 ${languages.joinToString()}, no workspace. Use global args for input and return a JSON result. ")
    if (device) append("Declare fields in capabilities for device.info(field). ")
    if (navigation) append("Optional device_action requires separate per-call consent. ")
    if (!device && !navigation) append("Pure computation only. ")
    if ("lua" in languages) append("First Lua use may download the runtime after approval. ")
    append("No shell, file or network access. Use read_tool_result for paged output.")
}

internal fun scriptTool(
    env: AgentEnvironment,
    grants: Set<DeviceGrant>,
    info: (String) -> Any,
    languages: List<String> = scriptLanguages(env.javascript, grants),
    device: Boolean = DeviceGrant.SCRIPT_DEVICE in grants && DeviceGrant.INFO in grants,
    navigation: ScriptNavigation? = null,
) = agentTool(
    "run_script",
    scriptDescription(languages, device, navigation != null),
    scriptProperties(languages, device, navigation != null),
    listOf("language", "code"),
    confirm = true,
) { args ->
    val request = scriptRequest(args)
    val action = args.scriptAction()
    if (action != null && navigation == null) return@agentTool deviceError("CAPABILITY_DISABLED")
    if (!request.allowed(env.javascript, grants)) return@agentTool deviceError("CAPABILITY_DISABLED")
    val access = DeviceReadScope(env.policy::revision) { env.active() && request.allowed(env.javascript, env.grants()) }
    if (!access.valid()) return@agentTool deviceError("PERMISSION_REVOKED")
    val kind = if (request.language == "lua") {
        env.lua.ensure()?.let { return@agentTool deviceError(it.code) }
        RustScriptEngine.KIND_LUA
    } else RustScriptEngine.KIND_JS
    val result = withTimeoutOrNull(request.timeout) {
        env.provider.runManager.runTransient {
            if (!access.valid()) return@runTransient EngineResult.Err("PERMISSION_REVOKED", "PERMISSION_REVOKED")
            val engine = RustScriptEngine.create(kind)
            try {
                if (request.fields.isNotEmpty()) engine.define("device", ScriptDeviceInfo(request.fields) { field ->
                    access.read { info(field) }
                })
                engine.eval(request.code, jsonToMap(request.input))
            } finally {
                engine.close()
            }
        }
    } ?: return@agentTool deviceError("EXECUTION_TIMEOUT")
    if (!access.valid()) return@agentTool deviceError("PERMISSION_REVOKED")
    when (result) {
        is EngineResult.Err -> deviceError(result.code, result.message)
        // GenerationLoop pages the original result before recording script receipts.
        is EngineResult.Ok -> if (action == null) toElement(result.value) else
            requireNotNull(navigation).dispatch("run_script", args, toElement(result.value).jsonObject)
    }
}
