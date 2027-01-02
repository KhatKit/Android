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

internal fun scriptTool(env: AgentEnvironment, info: (String) -> Any) = agentTool(
    "run_script",
    "即时脚本 JS / Lua, no workspace. Use global args for input and return a JSON result. " +
        "Pure computation unless capabilities lists fields for device.info(field). No shell, file or network access. " +
        "First Lua use may download the runtime after approval.",
    buildJsonObject {
        put("language", workspaceStringProperty("javascript or lua"))
        put("code", workspaceStringProperty("Script body up to 64 KiB, e.g. return args.x + 1"))
        putJsonObject("input") { put("type", "object") }
        putJsonObject("capabilities") {
            put("type", "array")
            put("items", workspaceStringProperty(infoFields.joinToString()))
        }
        put("timeout_ms", workspaceIntegerProperty("Computation timeout in milliseconds; default 10000", 1, 120000))
    },
    listOf("language", "code"),
    confirm = true,
) { args ->
    val request = scriptRequest(args)
    fun allowed() = env.active() && request.allowed(env.javascript, env.grants())
    if (!allowed()) return@agentTool deviceError("CAPABILITY_DISABLED")
    val kind = if (request.language == "lua") {
        env.lua.ensure()?.let { return@agentTool deviceError(it.code) }
        RustScriptEngine.KIND_LUA
    } else RustScriptEngine.KIND_JS
    val result = withTimeoutOrNull(request.timeout) {
        env.provider.runManager.runTransient {
            if (!allowed()) return@runTransient EngineResult.Err("CAPABILITY_DISABLED", "CAPABILITY_DISABLED")
            val engine = RustScriptEngine.create(kind)
            try {
                if (request.fields.isNotEmpty()) engine.define("device", ScriptDeviceInfo(request.fields) {
                    if (allowed()) info(it) else mapOf("error" to "CAPABILITY_DISABLED")
                })
                engine.eval(request.code, jsonToMap(request.input))
            } finally {
                engine.close()
            }
        }
    } ?: return@agentTool deviceError("EXECUTION_TIMEOUT")
    when (result) {
        is EngineResult.Err -> buildJsonObject { put("error", result.code); put("message", result.message.take(2048)) }
        is EngineResult.Ok -> {
            val value = toElement(result.value)
            if (value.toString().encodeToByteArray().size > 256 * 1024) deviceError("OUTPUT_LIMIT") else value
        }
    }
}
