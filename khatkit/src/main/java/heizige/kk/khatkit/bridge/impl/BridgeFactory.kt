package heizige.kk.khatkit.bridge.impl

import android.content.Context
import heizige.kk.khatkit.bridge.BridgeRegistry
import heizige.kk.khatkit.bridge.BridgeContext
import heizige.kk.khatkit.bridge.CardApiObservation
import heizige.kk.khatkit.bridge.CardCallHost
import heizige.kk.khatkit.bridge.BrowserBridge
import heizige.kk.khatkit.bridge.AiBridge
import heizige.kk.khatkit.bridge.ApprovalGate
import heizige.kk.khatkit.bridge.MediaPickerBridge
import heizige.kk.khatkit.bridge.ScheduleBridge
import heizige.kk.khatkit.bridge.UiBridge
import heizige.kk.khatkit.exec.CardExecutor
import heizige.kk.khatkit.exec.CommandRunner
import heizige.kk.khatkit.engine.LuaRuntimeManager
import heizige.kk.khatkit.hub.LibResolver
import heizige.kk.khatkit.localization.RuntimeText
import heizige.kk.khatkit.dependency.DependencyHttpException
import heizige.kk.khatkit.dependency.DependencyManager
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readBytes
import io.ktor.http.isSuccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** 下载策略层（用户在设置里配，脚本不能覆盖）。 */
data class DownloadPolicy(
    val maxConcurrent: Int = 3,
)

/**
 * 按设备当前能力组装六个 bridge（设计文档 7.1）。
 *
 * 缺失的 bridge 传 null，依赖它的卡片对 AI 不可见：
 * - shizuku：Shizuku 服务在线且已授权
 * - root：显式开启且 su 探测成功（默认禁用）
 * - accessibility：无障碍服务已开启并已连接
 *
 * engine:command 卡片通过 shizuku/root 执行，二者都缺时 command 卡片不可用。
 */
object BridgeFactory {

    suspend fun create(
        context: Context,
        scope: CoroutineScope,
        ui: UiBridge?,
        enableRoot: Boolean = false,
        policy: DownloadPolicy = DownloadPolicy(),
        libResolver: LibResolver? = null,
        hubBaseUrl: () -> String = { "" },
        onDependencyStatus: ((String) -> Unit)? = null,
        approvalGate: ApprovalGate? = null,
        mediaPicker: MediaPickerBridge? = null,
        ai: AiBridge? = null,
        embeddingEngine: EmbeddingEngine? = null,
        schedule: ScheduleBridge? = null,
        browserProvider: ((BridgeContext) -> BrowserBridge)? = null,
        lanShare: heizige.kk.khatkit.bridge.LanShareBridge? = null,
        mediaDownloadHandler: MediaDownloadHandler? = null,
        onCardApiObservation: ((CardApiObservation) -> Unit)? = null,
        cardCallHost: CardCallHost? = null,
        onToast: ((String) -> Unit)? = null,
        messageResolver: (RuntimeText) -> String = RuntimeText::diagnosticMessage,
        rootEnabled: () -> Boolean = { enableRoot },
    ): CardExecutor = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val http = HttpClient(CIO.create())
        val root = File(appContext.filesDir, "khatkit")

        val shizukuBridge = ShizukuBridgeImpl()
        val rootBridge = RootBridgeImpl(rootEnabled)
        fun shizuku() = shizukuBridge.takeIf { ShizukuBridgeImpl.isAvailable() }
        fun verifiedRoot() = rootBridge.takeIf { rootEnabled() && RootBridgeImpl.current().status == RootStatus.READY }

        // 原生依赖包：随云端卡片下载，校验 sha256 + ECDSA 签名后 DexClassLoader 加载为动态 bridge。
        // 固定公钥在 PinnedDependencyKey（构建时写入），另在线核对服务端 pubkey 指纹（best-effort）。
        val dependencyManager = DependencyManager(
            context = appContext,
            hubBaseUrl = hubBaseUrl,
            fetchBytes = { url ->
                val response = http.get(url)
                if (!response.status.isSuccess()) {
                    val body = runCatching { response.bodyAsText() }.getOrNull()
                    throw DependencyHttpException(response.status.value, body)
                }
                response.readBytes()
            },
            onStatus = { onDependencyStatus?.invoke(it) },
            fetchPubkeyFingerprint = {
                val hub = hubBaseUrl().trim().trimEnd('/')
                if (hub.isBlank()) {
                    null
                } else {
                    val response = http.get("$hub/api/dependencies/pubkey")
                    if (!response.status.isSuccess()) {
                        null
                    } else {
                        // 优先读响应头；旧服务端没有该头时回退解析 JSON 的 fingerprintSha256
                        response.headers["X-KhatKit-Pubkey-Sha256"]?.trim()?.takeIf { it.isNotEmpty() }
                            ?: runCatching { response.bodyAsText() }.getOrNull()?.let { body ->
                                PUBKEY_FINGERPRINT_REGEX.find(body)?.groupValues?.get(1)
                            }
                    }
                }
            },
        )

        lateinit var registry: BridgeRegistry
        val host = HostBridgeImpl(appContext, { registry }, rootEnabled = rootEnabled)
        registry = BridgeRegistry(
            tool = AndroidToolBridge(appContext),
            net = AndroidNetBridge(http, onObservation = onCardApiObservation),
            fs = ScopedFsBridgeImpl(appContext, "", emptySet()),
            json = JsonBridgeImpl(),
            crypto = CryptoBridgeImpl(),
            time = TimeBridgeImpl(),
            system = if (onToast == null) SystemBridgeImpl(appContext) else SystemBridgeImpl(appContext, onToast),
            ai = ai ?: UnavailableAiBridge(),
            mediaPicker = mediaPicker ?: UnavailableMediaPickerBridge(),
            host = host,
            ui = ui,
            web = WebBridgeImpl(appContext, ui),
            download = DownloadManagerImpl(
                context = appContext,
                scope = scope,
                rootDir = File(root, "downloads"),
                http = http,
                maxConcurrent = policy.maxConcurrent,
                mediaDownloadHandler = mediaDownloadHandler,
                dependencies = dependencyManager,
            ),
            storeProvider = { request ->
                FileStoreBridge(
                    context = appContext,
                    cardName = request.cardName,
                    quotaMb = request.quotaMb,
                    embeddingEngine = embeddingEngine,
                    request = request,
                )
            },
            currentShizuku = ::shizuku,
            currentRoot = ::verifiedRoot,
            currentAccessibility = AccessibilityBridgeHolder::current,
            schedule = schedule ?: UnavailableScheduleBridge(),
            browserProvider = browserProvider,
            lanShare = lanShare,
            cardCallHost = cardCallHost,
            localeTags = {
                val locales = appContext.resources.configuration.locales
                (0 until locales.size()).map { locales[it].toLanguageTag() }
            },
        )

        val commandRunner = CommandRunner { command ->
            shizuku()?.runCommand(command) ?: verifiedRoot()?.shell(command) ?: error("COMMAND_UNAVAILABLE")
        }

        val luaRuntime = LuaRuntimeManager(appContext, hubBaseUrl) { onDependencyStatus?.invoke(it) }
        CardExecutor(
            registry, commandRunner, libResolver, dependencyManager, onDependencyStatus, approvalGate, messageResolver,
            ensureLuaRuntime = luaRuntime::ensure,
        )
    }

    private val PUBKEY_FINGERPRINT_REGEX = Regex("\"fingerprintSha256\"\\s*:\\s*\"([0-9a-fA-F]{64})\"")
}
