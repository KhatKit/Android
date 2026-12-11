package heizige.kk.khatkit.engine

/**
 * 脚本引擎抽象（设计文档第 6 节）。
 *
 * 设计约束：
 * 1. 新卡片默认采用 MoonBit 编译的 WASM；Lua / JS 为可选脚本入口
 * 2. 宿主对象由外部注入，引擎只负责绑定
 * 3. 执行结果统一收敛为 [EngineResult]，异常不外泄到脚本
 */
interface ScriptEngine {
    /** 注入宿主能力，key 即脚本里的全局名 */
    fun define(name: String, value: Any)

    /**
     * 注册脚本库模块（设计文档 8.1/8.2）。
     * 注册后脚本里 `require(name)` 即拿到模块导出值。
     */
    fun defineModule(name: String, source: String)

    /** 执行脚本文本，args 为 AI/UI 填好的参数 */
    fun eval(script: String, args: Map<String, Any?>): EngineResult

    fun close()
}

sealed interface EngineResult {
    data class Ok(val value: Map<String, Any?>) : EngineResult
    data class Err(val code: String, val message: String) : EngineResult

    fun valueOrNull(): Map<String, Any?>? = (this as? Ok)?.value

    fun getOrThrow(): Map<String, Any?> = when (this) {
        is Ok -> value
        is Err -> throw CardExecutionException(code, message)
    }
}

class CardExecutionException(val code: String, message: String) : RuntimeException(message)

enum class EngineKind { LUA, JS, WASM, COMMAND }

object EngineFactory {
    /**
     * 创建引擎。WASM 卡片需要卡片目录（读 card.wasm + manifest.json），
     * Lua requires the downloaded runtime; JS uses khatkit_core.
     */
    fun create(kind: EngineKind, cardDir: java.io.File? = null): ScriptEngine {
        if (kind != EngineKind.LUA && !RustScriptEngine.isAvailable) {
            throw CardExecutionException("RUST_ENGINE", "khatkit_core native 库不可用")
        }
        return when (kind) {
            EngineKind.LUA -> RustScriptEngine.create(RustScriptEngine.KIND_LUA)
            EngineKind.JS -> RustScriptEngine.create(RustScriptEngine.KIND_JS)
            EngineKind.WASM -> WasmScriptEngine.create(
                requireNotNull(cardDir) { "WASM 卡片需要卡片目录（card.wasm + manifest.json）" },
            )
            EngineKind.COMMAND -> throw IllegalArgumentException("command 卡片不经脚本引擎")
        }
    }

    /** Default to WASM; retain auto selection only for declared legacy script entries. */
    fun resolve(engine: String, hasLua: Boolean, hasJs: Boolean): EngineKind = when (engine) {
        "lua" -> EngineKind.LUA
        "js" -> EngineKind.JS
        "wasm" -> EngineKind.WASM
        "command" -> EngineKind.COMMAND
        "auto" -> when {
            hasJs -> EngineKind.JS
            hasLua -> EngineKind.LUA
            else -> EngineKind.WASM
        }
        else -> throw CardExecutionException("ENGINE_UNKNOWN", "ENGINE_UNKNOWN: $engine")
    }

    /** manifest.runtime = wasm 的卡片一律走 WASM 引擎（ABI v1）。 */
    fun resolve(engine: String, hasLua: Boolean, hasJs: Boolean, runtime: String?): EngineKind =
        if (runtime == "wasm") EngineKind.WASM else resolve(engine, hasLua, hasJs)
}
