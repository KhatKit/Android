package heizige.kk.khatkit.engine

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * JS uses the built-in core; Lua uses the separately installed runtime.
 *
 * 注意：native 句柄只在创建它的线程上使用，每个卡片执行应新建实例。
 */
class RustScriptEngine private constructor(private val kind: Int) : ScriptEngine {

    private val bridges = LinkedHashMap<String, Any>()
    private val dispatcher = RustBridgeDispatcher(bridges)
    private val handle: Long = if (kind == KIND_LUA) LuaNative.nativeCreate(dispatcher)
        else nativeCreate(kind, dispatcher)

    override fun define(name: String, value: Any) {
        bridges[name] = value
        if (handle != 0L) {
            val methods = ReflectiveInvoker.methodNames(value).joinToString(",")
            if (kind == KIND_LUA) LuaNative.nativeDefine(handle, name, methods)
            else nativeDefine(handle, name, methods)
            if (kind == KIND_LUA && name == "ui") {
                val result = evalNative(uiPrelude, "{}")
                val error = result?.let { JsonValues.json.parseToJsonElement(it) as? JsonObject }?.get("__error")
                check(error == null) { "UI DSL initialization failed: $error" }
            }
        }
    }

    override fun defineModule(name: String, source: String) {
        if (handle != 0L) {
            if (kind == KIND_LUA) LuaNative.nativeDefineModule(handle, name, source)
            else nativeDefineModule(handle, name, source)
        }
    }

    override fun eval(script: String, args: Map<String, Any?>): EngineResult {
        if (handle == 0L) return EngineResult.Err("RUST_ENGINE", "native 引擎创建失败")
        val resultJson = evalNative(script, JsonValues.encode(args))
            ?: return EngineResult.Err("RUST_ENGINE", "native 返回空")
        return try {
            val element = JsonValues.json.parseToJsonElement(resultJson)
            val obj = element as? JsonObject
                ?: return EngineResult.Ok(mapOf("result" to JsonValues.fromElement(element)))
            val error = (obj["__error"] as? JsonPrimitive)?.contentOrNull
            if (error != null) {
                when (dispatcher.interruptReason()) {
                    1 -> EngineResult.Err("CARD_CANCELLED", "已取消")
                    2 -> EngineResult.Err("CARD_TIMEOUT", "卡片运行超时")
                    else -> EngineResult.Err("RUST_RUNTIME", error)
                }
            } else {
                EngineResult.Ok(obj.mapValues { JsonValues.fromElement(it.value) })
            }
        } catch (e: Throwable) {
            EngineResult.Err("RUST_RUNTIME", e.message ?: "解析 native 返回值失败")
        }
    }

    override fun close() {
        if (handle != 0L) {
            if (kind == KIND_LUA) LuaNative.nativeClose(handle) else nativeClose(handle)
        }
    }

    private fun evalNative(script: String, args: String): String? =
        if (kind == KIND_LUA) LuaNative.nativeEval(handle, script, args)
        else nativeEval(handle, script, args)

    companion object {
        const val KIND_LUA = 0
        const val KIND_JS = 1

        internal val uiPrelude: String by lazy {
            checkNotNull(RustScriptEngine::class.java.getResourceAsStream("/ui_kit.lua")) {
                "Missing ui_kit.lua"
            }.bufferedReader().use { it.readText() }
        }

        /** native 库是否可用；不可用时引擎创建即失败。 */
        val isAvailable: Boolean by lazy {
            runCatching { System.loadLibrary("khatkit_core") }.isSuccess
        }

        fun create(kind: Int): RustScriptEngine {
            require(kind == KIND_LUA || kind == KIND_JS) { "ENGINE_UNKNOWN: $kind" }
            if (kind == KIND_LUA && !LuaRuntime.isAvailable) {
                throw CardExecutionException("LUA_RUNTIME_REQUIRED", "LUA_RUNTIME_REQUIRED")
            }
            if (kind == KIND_JS && !isAvailable) {
                throw CardExecutionException("RUST_ENGINE", "khatkit_core native library unavailable")
            }
            return RustScriptEngine(kind)
        }
    }
}
