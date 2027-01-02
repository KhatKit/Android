package heizige.kk.khatkit.bridge

/**
 * 给既有 bridge 加上本次卡片运行的上下文。
 *
 * 当前 P0 只负责准入状态和透明委托。具体方法策略在新增/收紧 bridge
 * 实现中消费 [context]，这样旧 bridge 的行为保持向后兼容。
 */
interface ContextAwareBridge {
    val context: BridgeContext
}

/** 透明 Tool 包装器；接口委托会生成与 delegate 相同的方法。 */
class ScopedToolBridge(
    override val context: BridgeContext,
    delegate: ToolBridge,
) : ToolBridge by delegate, ContextAwareBridge

class ScopedNetBridge(
    override val context: BridgeContext,
    delegate: NetBridge,
) : NetBridge by delegate, ContextAwareBridge {
    private val scoped = if (delegate is heizige.kk.khatkit.bridge.impl.AndroidNetBridge) {
        delegate.forCard(context.cardName, context.networkAllow)
    } else {
        delegate
    }

    override fun get(url: String, headers: Map<String, Any?>): String = scoped.get(url, headers)
    override fun request(url: String, method: String, body: String, headers: Map<String, Any?>): Map<String, Any?> =
        scoped.request(url, method, body, headers)
    override fun post(url: String, body: String, headers: Map<String, Any?>): String =
        scoped.post(url, body, headers)
    override fun put(url: String, body: String, headers: Map<String, Any?>): String =
        scoped.put(url, body, headers)
    override fun delete(url: String, headers: Map<String, Any?>): String = scoped.delete(url, headers)
    override fun multipart(
        url: String,
        fields: Map<String, Any?>,
        fileField: String?,
        filePath: String?,
        headers: Map<String, Any?>,
        saveBinary: Boolean,
    ): String = scoped.multipart(url, fields, fileField, filePath, headers, saveBinary)
    override fun streamText(
        url: String,
        method: String,
        body: String,
        headers: Map<String, Any?>,
        timeoutSeconds: Int,
    ): String = scoped.streamText(url, method, body, headers, timeoutSeconds)
    override fun toFile(url: String, outputPath: String, headers: Map<String, Any?>): String =
        scoped.toFile(url, outputPath, headers)
    override fun head(url: String, headers: Map<String, Any?>): Map<String, Any?> = scoped.head(url, headers)
}

class ScopedFsBridge(
    override val context: BridgeContext,
    delegate: FsBridge,
) : FsBridge by delegate, ContextAwareBridge

class ScopedJsonBridge(
    override val context: BridgeContext,
    delegate: JsonBridge,
) : JsonBridge by delegate, ContextAwareBridge

class ScopedCryptoBridge(
    override val context: BridgeContext,
    delegate: CryptoBridge,
) : CryptoBridge by delegate, ContextAwareBridge

class ScopedTimeBridge(
    override val context: BridgeContext,
    delegate: TimeBridge,
) : TimeBridge by delegate, ContextAwareBridge

class ScopedHostBridge(
    override val context: BridgeContext,
    private val delegate: HostBridge,
) : HostBridge by delegate, ContextAwareBridge {
    // App observations are not grants. Retain legacy availability booleans, but report
    // only backends this caller could actually use at the instant of the query.
    private fun available(name: String): Boolean = when (name) {
        "root", "shizuku" -> context.policy("$name.shell") != "deny"
        "accessibility" -> context.methodAllowed?.invoke(name) != false
        else -> true
    }

    override fun health(): Map<String, Any?> {
        if (context.policy("host.health") == "deny") return emptyMap()
        val health = delegate.health()
        return buildMap {
            putAll(health)
            for (name in listOf("root", "shizuku", "accessibility")) {
                if (name in health && !available(name)) put(name, false)
            }
        }
    }

    override fun capabilities(): List<String> =
        if (context.policy("host.capabilities") == "deny") emptyList()
        else delegate.capabilities().filter(::available)

    /** `setTimeout` 必须落到本轮运行的 deadline 上，delegate 的字段是进程级的、跨运行共享。 */
    override fun setTimeout(ms: Int) {
        context.deadline.set(ms)
        delegate.setTimeout(ms)
    }
}

class ScopedSystemBridge(
    override val context: BridgeContext,
    delegate: SystemBridge,
) : SystemBridge by delegate, ContextAwareBridge

class ScopedAiBridge(
    override val context: BridgeContext,
    delegate: AiBridge,
) : AiBridge by delegate, ContextAwareBridge

class ScopedMediaPickerBridge(
    override val context: BridgeContext,
    delegate: MediaPickerBridge,
) : MediaPickerBridge by delegate, ContextAwareBridge

/**
 * UI 包装器；超时后 `isCancelled()` 直接返回 true，脚本能在长循环里尽快退出。
 *
 * 阻塞型调用（form / screen / sheet / webSheet / confirm）额外做两件事：
 * 1. 把运行期限折算成等待预算（`withinBudget`），脚本线程不会等过卡片自己的期限；
 * 2. 把卡片名写进 `UiBridgeHost` 的线程上下文，超时后用户的「迟到提交」才能定位到
 *    是哪张卡片要续跑（见 `UiBridgeHost.onLateAnswer`）。
 */
class ScopedUiBridge(
    override val context: BridgeContext,
    private val delegate: UiBridge,
) : UiBridge by delegate, ContextAwareBridge {
    private fun <T> await(block: () -> T): T = heizige.kk.khatkit.ui.UiBridgeHost.withinCard(context.interactionId) {
        heizige.kk.khatkit.ui.UiBridgeHost.withinBudget(context.deadline.remainingMs(), block)
    }

    override fun isCancelled(): Boolean = delegate.isCancelled() || context.deadline.expired()
    override fun form(title: String, items: Any, options: Map<String, Any?>?): Map<String, Any?>? =
        await { delegate.form(title, items, options) }
    override fun screen(title: String, root: Map<String, Any?>, options: Map<String, Any?>?): Map<String, Any?>? =
        await { delegate.screen(title, root, options) }
    override fun sheet(
        title: String,
        actions: List<Map<String, Any?>>,
        options: Map<String, Any?>?,
    ): Map<String, Any?>? = await { delegate.sheet(title, actions, options) }
    override fun webSheet(
        title: String,
        url: String,
        actions: List<Map<String, Any?>>,
        options: Map<String, Any?>?,
    ): Map<String, Any?>? = await { delegate.webSheet(title, url, actions, options) }
    override fun confirm(title: String, message: String, danger: Boolean): Boolean =
        await { delegate.confirm(title, message, danger) }
    override fun show(card: Map<String, Any?>, options: Map<String, Any?>?) =
        heizige.kk.khatkit.ui.UiBridgeHost.withinCard(context.interactionId) { delegate.show(card, options) }
}

/** 透明 Web 包装器。 */
class ScopedWebBridge(
    override val context: BridgeContext,
    delegate: WebBridge,
) : WebBridge by delegate, ContextAwareBridge

class ScopedBrowserBridge(
    override val context: BridgeContext,
    delegate: BrowserBridge,
) : BrowserBridge by delegate, ContextAwareBridge

/** 透明下载包装器。 */
class ScopedDownloadBridge(
    override val context: BridgeContext,
    delegate: DownloadBridge,
) : DownloadBridge by delegate, ContextAwareBridge

/** 透明存储包装器。 */
class ScopedStoreBridge(
    override val context: BridgeContext,
    delegate: StoreBridge,
) : StoreBridge by delegate, ContextAwareBridge

/** 透明 Shizuku 包装器。 */
class ScopedShizukuBridge(
    override val context: BridgeContext,
    delegate: ShizukuBridge,
) : ShizukuBridge by delegate, ContextAwareBridge

/** 透明 Root 包装器。 */
class ScopedRootBridge(
    override val context: BridgeContext,
    delegate: RootBridge,
) : RootBridge by delegate, ContextAwareBridge

class ScopedScheduleBridge(
    override val context: BridgeContext,
    delegate: ScheduleBridge,
) : ScheduleBridge by delegate, ContextAwareBridge

/** 透明无障碍包装器。 */
class ScopedAccessibilityBridge(
    override val context: BridgeContext,
    delegate: AccessibilityBridge,
) : AccessibilityBridge by delegate, ContextAwareBridge

class ScopedI18nBridge(
    override val context: BridgeContext,
    delegate: I18nBridge,
) : I18nBridge by delegate, ContextAwareBridge

/** 动态依赖桥暂不知晓接口，保持原对象注入。 */
fun scopedBridge(context: BridgeContext, name: String, delegate: Any): Any = when (name) {
    "i18n" -> ScopedI18nBridge(context, delegate as I18nBridge)
    "tool" -> ScopedToolBridge(context, delegate as ToolBridge)
    "net" -> ScopedNetBridge(context, delegate as NetBridge)
    "fs" -> ScopedFsBridge(context, delegate as FsBridge)
    "json" -> ScopedJsonBridge(context, delegate as JsonBridge)
    "crypto" -> ScopedCryptoBridge(context, delegate as CryptoBridge)
    "time" -> ScopedTimeBridge(context, delegate as TimeBridge)
    "host" -> ScopedHostBridge(context, delegate as HostBridge)
    "system" -> ScopedSystemBridge(context, delegate as SystemBridge)
    "ai" -> ScopedAiBridge(context, delegate as AiBridge)
    "mediaPicker" -> ScopedMediaPickerBridge(context, delegate as MediaPickerBridge)
    "ui" -> ScopedUiBridge(context, delegate as UiBridge)
    "web" -> ScopedWebBridge(context, delegate as WebBridge)
    "browser" -> ScopedBrowserBridge(context, delegate as BrowserBridge)
    "download" -> ScopedDownloadBridge(context, delegate as DownloadBridge)
    "store" -> ScopedStoreBridge(context, delegate as StoreBridge)
    "shizuku" -> ScopedShizukuBridge(context, delegate as ShizukuBridge)
    "root" -> ScopedRootBridge(context, delegate as RootBridge)
    "accessibility" -> ScopedAccessibilityBridge(context, delegate as AccessibilityBridge)
    "schedule" -> ScopedScheduleBridge(context, delegate as ScheduleBridge)
    else -> delegate
}
