package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.feature.genui.helper.buildGenerativeUiTool
import heizige.kk.khatkit.app.feature.lanshare.helper.LanShareCardBridge
import heizige.kk.khatkit.app.feature.lanshare.helper.LanShareCardEntryPoint

import heizige.kk.khatkit.app.core.util.showTransientNotice
import android.app.KeyguardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.PowerManager
import android.util.Log
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import androidx.compose.runtime.mutableStateOf
import heizige.kk.khatkit.bridge.AccessibilityBridge
import heizige.kk.khatkit.bridge.DownloadTaskInfo
import heizige.kk.khatkit.bridge.impl.AccessibilityBridgeHolder
import heizige.kk.khatkit.bridge.impl.AppOperationBlocklistRepository
import heizige.kk.khatkit.bridge.impl.AndroidToolBridge
import heizige.kk.khatkit.bridge.impl.BridgeFactory
import heizige.kk.khatkit.bridge.CardCallHost
import heizige.kk.khatkit.bridge.impl.DownloadPolicy
import heizige.kk.khatkit.bridge.impl.CardAiBridge
import heizige.kk.khatkit.bridge.impl.FileStoreBridge
import heizige.kk.khatkit.app.core.data.automation.ApprovalCategory
import heizige.kk.khatkit.app.core.data.automation.UiAutomationSnapshotHelper
import heizige.kk.khatkit.app.feature.automation.helper.BackgroundAppSessionManager
import heizige.kk.khatkit.app.core.data.automation.UiActionDto
import heizige.kk.khatkit.app.core.data.automation.BBoxDto
import heizige.kk.khatkit.app.core.data.automation.AutomationTraceManager
import heizige.kk.khatkit.app.feature.automation.helper.AutomationManager
import heizige.kk.khatkit.app.feature.automation.helper.BusApprovalHelper
import heizige.kk.khatkit.app.core.data.ai.hub.HubAccountRepository
import heizige.kk.khatkit.app.core.data.ai.CardAiEngine
import heizige.kk.khatkit.app.core.data.ai.ModelTaskType
import heizige.kk.khatkit.app.core.data.ai.TaskRoutes
import heizige.kk.khatkit.app.core.data.ai.CardEmbeddingEngine
import heizige.kk.khatkit.app.core.data.ai.transformers.imageAttachmentPathHint
import heizige.kk.khatkit.app.core.data.files.FileFolders
import heizige.kk.khatkit.app.core.data.ai.AiCallReport
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.data.db.dao.CardRunDAO
import heizige.kk.khatkit.app.core.data.db.dao.CardArtifactDAO
import heizige.kk.khatkit.app.core.data.db.entity.CardRunEntity
import heizige.kk.khatkit.app.core.data.db.entity.CardArtifactEntity
import heizige.kk.khatkit.app.core.ui.components.khatkit.KhatKitSchemaFormSpec
import heizige.kk.khatkit.app.core.ui.components.khatkit.fillSchemaArgs
import heizige.kk.khatkit.app.core.data.files.CardMediaImporter
import heizige.kk.khatkit.app.core.data.automation.CardScheduleRepository
import heizige.kk.khatkit.app.feature.automation.helper.ScheduleBridgeHelper
import heizige.kk.khatkit.app.core.data.terminal.TerminalPluginLoader
import heizige.kk.khatkit.app.core.data.terminal.TerminalPluginRepository
import heizige.kk.khatkit.record.UiBBox
import heizige.kk.khatkit.record.VisualGrounding
import heizige.kk.khatkit.card.CardManifest
import heizige.kk.khatkit.bridge.impl.RootBridgeImpl
import heizige.kk.khatkit.bridge.impl.RootStatus
import heizige.kk.khatkit.bridge.impl.ShizukuBridgeImpl
import heizige.kk.khatkit.card.CardStrings
import heizige.kk.khatkit.ai.provider.ProviderManager
import heizige.kk.khatkit.card.CardParser
import heizige.kk.khatkit.dependency.DependencyCache
import heizige.kk.khatkit.dependency.DependencyCacheEntry
import heizige.kk.khatkit.engine.EngineResult
import heizige.kk.khatkit.engine.localizedMessage
import heizige.kk.khatkit.exec.CardExecutor
import heizige.kk.khatkit.localization.localizedMessage
import heizige.kk.khatkit.exec.CardApprovalMode
import heizige.kk.khatkit.exec.CardExecutionOptions
import heizige.kk.khatkit.ui.LateUiAnswer
import heizige.kk.khatkit.ui.UiMode
import heizige.kk.khatkit.ui.UiRequest
import heizige.kk.khatkit.exec.CardRunManager
import heizige.kk.khatkit.exec.CardRunContext
import heizige.kk.khatkit.hub.BuiltinCards
import heizige.kk.khatkit.hub.BundledLibProvider
import heizige.kk.khatkit.hub.CardCache
import heizige.kk.khatkit.hub.CardIndexEntry
import heizige.kk.khatkit.hub.CardPublicationHelper
import heizige.kk.khatkit.hub.HubAccountStatus
import heizige.kk.khatkit.hub.HubActivateRequest
import heizige.kk.khatkit.hub.HubActionResult
import heizige.kk.khatkit.hub.HubAuthorizeOutcome
import heizige.kk.khatkit.hub.HubCardForkRequest
import heizige.kk.khatkit.hub.HubCardMarketInfo
import heizige.kk.khatkit.hub.HubCardPublishRequest
import heizige.kk.khatkit.hub.HubClient
import heizige.kk.khatkit.hub.HubFilters
import heizige.kk.khatkit.hub.HubLibProvider
import heizige.kk.khatkit.hub.HubResourceEntry
import heizige.kk.khatkit.hub.HubResourcePackage
import heizige.kk.khatkit.hub.HubToolReportRequest
import heizige.kk.khatkit.hub.LibResolver
import heizige.kk.khatkit.hub.LoadedCard
import heizige.kk.khatkit.ui.MediaPickerHost
import heizige.kk.khatkit.ui.UiBridgeHost
import heizige.kk.khatkit.ui.CardWidgetBridge
import heizige.kk.khatkit.ui.CardWidgetContent
import heizige.kk.khatkit.uikit.CardRunResult
import heizige.kk.khatkit.uikit.FormPickerHost
import heizige.kk.khatkit.uikit.KhatKitController
import heizige.kk.khatkit.uikit.KhatKitUiStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.asContextElement
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.work.WorkManager
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.ai.core.MessageRole
import heizige.kk.khatkit.ai.provider.Modality
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.app.core.network.McpToolDescriptor
import heizige.kk.khatkit.app.core.network.McpToolResult
import heizige.kk.khatkit.app.core.util.collectLocalImagePaths
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * 卡片工具提供者：组装六个 bridge、加载本机已安装卡片、暴露成 tool。
 *
 * - bridge 能力协商在 [BridgeFactory] 完成（缺 shizuku/root 时对应卡片不可见）
 * - ui bridge 的请求通过 [uiRequest] 交给 Compose 层渲染
 */
class KhatKitToolProvider(
    context: Context,
    private val scope: CoroutineScope,
    private val json: Json,
    private val providerManager: ProviderManager,
    private val usageRecorder: heizige.kk.khatkit.app.core.data.ai.UsageRecorder,
    private val settingsRepository: SettingsRepository,
    private val cardRunDao: CardRunDAO,
    private val cardArtifactDao: CardArtifactDAO,
) : KhatKitController {
    private val appContext = context.applicationContext
    private val appBlocklist = AppOperationBlocklistRepository(appContext)
    override val uiContext: Context? get() = appContext
    internal val apiHealth = heizige.kk.khatkit.app.feature.tools.data.ToolApiHealthRepository(appContext)
    private val rootDir = File(appContext.filesDir, "khatkit").apply { mkdirs() }
    private val cache = CardCache(rootDir)
    private val packages = CardPackageRepository(cache, ::hub)
    /** 卡片 lanshare bridge：和「设置 → 局域网共享」页共用同一个单例。 */
    private val lanShareBridge: heizige.kk.khatkit.bridge.LanShareBridge by lazy {
        val entry = dagger.hilt.android.EntryPointAccessors.fromApplication(
            appContext,
            LanShareCardEntryPoint::class.java,
        )
        LanShareCardBridge(entry.lanShareManager())
    }
    private val uiHost = UiBridgeHost(
        onAutomationStatus = { label, detail -> AutomationManager.updateIfRunning(label, detail) },
        onCancelled = { AutomationManager.isCancelRequested() },
    )

    /**
     * 交互 id → 原会话。等待超时后只补发状态，不重放可能已产生副作用的脚本。
     */
    private val pendingInteractions = ConcurrentHashMap<String, PendingInteraction>()

    init {
        uiHost.onLateAnswer = ::onLateUiAnswer
        scope.launch {
            var previous: String? = null
            uiHost.request.collect { request ->
                val current = request?.let(uiHost::interactionOf)
                if (previous != current) {
                    previous?.let {
                        cardRunDao.updateActiveStatus(it, CardRunEntity.RUNNING, System.currentTimeMillis())
                    }
                    current?.let {
                        cardRunDao.updateActiveStatus(it, CardRunEntity.WAITING_USER, System.currentTimeMillis())
                    }
                    previous = current
                }
            }
        }
    }

    fun onUiHostAttached() = uiHost.onHostAttached()

    fun onUiHostDetached() = uiHost.onHostDetached()

    /**
     * `mediaPicker.pickMedia` 的宿主侧：脚本线程在这里等，Compose 层弹媒体选择器，
     * 用户选好后把 URI 复制进缓存再回传真实路径。
     */
    private val mediaImporter = CardMediaImporter(appContext)
    private val mediaPickerHost = MediaPickerHost(
        importToCache = { cardName, uris -> mediaImporter.import(cardName, uris) },
        onAwaiting = { name -> AutomationManager.updateIfRunning("等待选择媒体", name) },
    )

    /**
     * 卡片 `ai` bridge 的宿主实现：用用户已配置的供应商跑非流式调用，
     * 每次调用 best-effort 以 `trigger = ai.chat` 上报 Hub 统计（价格仍按卡片计费）。
     */
    private val aiBridge = CardAiBridge(
        engine = CardAiEngine(
            usageRecorder = usageRecorder,
            providerManager = providerManager,
            settings = { settingsRepository.settingsFlow.value },
            onCall = ::reportAiCall,
        ),
    )

    /** 脚本自建定时任务的宿主侧实现；卡片名由 BridgeRegistry 按 manifest 绑定。 */
    private val scheduleImpl by lazy { ScheduleBridgeHelper(appContext, "") }

    /** 表单 `file_picker` / `dir_picker` 的宿主侧选择器请求；表单渲染时传入 KhatKitForm。 */
    val formPickerHost = FormPickerHost()
    private val initMutex = Mutex()
    private val settings = appContext.getSharedPreferences("khatkit_settings", Context.MODE_PRIVATE)

    /** 套餐账户存储：激活令牌走 Keystore 加密通道，额度缓存用于离线展示。 */
    private val accountStore by lazy { HubAccountRepository(appContext) }

    /** OCR 走 tool bridge；只有 device_screen 需要时才懒加载，避免多养一个 HttpClient。 */
    private val ocrBridge by lazy { AndroidToolBridge(appContext) }

    /** A4 轨迹落盘：每次 device_act 记录截图帧 + 动作 + 目标 + 结果，可回放审计。 */
    private val automationTracer by lazy {
        AutomationTraceManager(File(rootDir, "traces").apply { mkdirs() })
    }

    @Volatile
    private var executor: CardExecutor? = null

    @Volatile
    private var builtinsInstalled = false

    @Volatile
    private var hubClient: HubClient? = null

    @Volatile
    private var indexCache: List<CardIndexEntry> = emptyList()

    @Volatile
    private var indexFetchedAt: Long = 0L
    private var aiIndexRefresh: Job? = null
    private val indexMutex = Mutex()
    private val activeUserCards = ConcurrentHashMap.newKeySet<String>()
    private val aiCatalogue = AiCardCatalogueRepository(
        installed = ::loadInstalledCards,
        cachedCloud = { indexCache },
        scheduleRefresh = {
            synchronized(indexMutex) {
                if (aiIndexRefresh?.isActive != true) {
                    aiIndexRefresh = scope.launch(Dispatchers.IO) { remoteCards() }
                }
            }
        },
    )

    override val uiRequest = uiHost.request

    /**
     * 正在用整页承载 UI 的卡片（欢迎页小组件点开的那页）。这些卡片发出的 [UiRequest.pageHostable]
     * 请求由页面自己渲染，全局 KhatKitUiHost 不再弹层。
     */
    private val _pageCards = MutableStateFlow<Set<String>>(emptySet())
    val pageCards: StateFlow<Set<String>> = _pageCards.asStateFlow()

    fun attachCardPage(name: String) = _pageCards.update { it + name }

    fun detachCardPage(name: String) = _pageCards.update { it - name }

    /** Host schema forms have no script interaction ID, but still need a page owner. */
    internal fun uiRequestPage(request: UiRequest): String =
        uiHost.interactionOf(request)?.let { pendingInteractions[it]?.cardName ?: it }
            ?: "__card_interaction"

    /** 这条请求该不该交给 [cards] 里某张卡片的整页。 */
    fun isPageHosted(request: UiRequest, cards: Set<String>): Boolean =
        request.pageHostable && uiRequestPage(request) in cards
    override val uiProgress = uiHost.progress

    override val mediaPickRequest = mediaPickerHost.request

    override val formPickRequest = formPickerHost.request

    override fun submitMediaPick(uris: List<String>) = mediaPickerHost.submit(uris)

    override fun submitFormPick(id: String, value: String) = formPickerHost.submit(id, value)

    /** 表单选择器取消 / 无法呈现 / 导入完成前收起请求（不影响用户已填的值）。 */
    fun clearFormPick() = formPickerHost.clearRequest()

    /** 媒体选择器被用户取消 / 宿主收不起时结束等待。 */
    fun cancelMediaPick() = mediaPickerHost.dismiss()

    /**
     * 表单 `file_picker` 选中的文件导入缓存后回填（表单拿不到卡片名，走共享目录）。
     * 复制在 IO 线程做，回调回主线程。
     */
    fun importPickedMedia(uris: List<String>, onDone: (List<String>) -> Unit) {
        scope.launch {
            val paths = withContext(Dispatchers.IO) { mediaImporter.import("", uris) }
            onDone(paths)
        }
    }

    override fun selectSheetAction(event: String, values: Map<String, Any?>) {
        uiHost.selectSheetAction(event, values)
    }

    /** 卡片 Hub 地址（设置页可改）。 */
    override var hubBaseUrl: String
        get() = settings.getString(KEY_HUB_URL, DEFAULT_HUB_BASE_URL)
            ?.takeIf { it.isNotBlank() } ?: DEFAULT_HUB_BASE_URL
        set(value) {
            settings.edit().putString(KEY_HUB_URL, value.trim().ifBlank { DEFAULT_HUB_BASE_URL }).apply()
        }

    /** 是否注入 root bridge（默认关，L2 高风险）。 */
    override var enableRoot: Boolean
        get() = settings.getBoolean(KEY_ENABLE_ROOT, false)
        set(value) {
            if (value != enableRoot) RootBridgeImpl.invalidate()
            settings.edit().putBoolean(KEY_ENABLE_ROOT, value).apply()
        }

    /** 下载并发上限（策略层，脚本不能覆盖）。 */
    override var downloadConcurrency: Int
        get() = settings.getInt(KEY_DOWNLOAD_CONCURRENCY, 3).coerceIn(1, 5)
        set(value) = settings.edit().putInt(KEY_DOWNLOAD_CONCURRENCY, value.coerceIn(1, 5)).apply()

    /**
     * Miuix 全局毛玻璃开关，默认开（KernelSU 默认关，这里跟随 KhatKit 的观感取向）。
     *
     * 必须用 [mutableStateOf] 承载：根部 `RouteActivity` 在 composable 里读它来决定是否
     * 下发模糊开关，写在 SharedPreferences 上不会触发重组，表现为「开关关不掉」。
     */
    private val enableBlurState = mutableStateOf(settings.getBoolean(KEY_ENABLE_BLUR, true))

    override var enableBlur: Boolean
        get() = enableBlurState.value
        set(value) {
            enableBlurState.value = value
            settings.edit().putBoolean(KEY_ENABLE_BLUR, value).apply()
        }

    /** 放手模式：高权限/高风险卡片不再逐条审批，全部交给 AI。 */
    var handsOffMode: Boolean
        get() = settings.getBoolean(KEY_HANDS_OFF, false)
        set(value) = settings.edit().putBoolean(KEY_HANDS_OFF, value).apply()

    /** 是否接收 beta 更新通道（默认关）。 */
    override var receiveBeta: Boolean
        get() = settings.getBoolean(KEY_RECEIVE_BETA, false)
        set(value) = settings.edit().putBoolean(KEY_RECEIVE_BETA, value).apply()

    /** 下载中心任务（含脚本创建的下载）。 */
    val downloadTasks = MutableStateFlow<List<DownloadTaskInfo>>(emptyList())
    private var downloadBindJob: Job? = null

    /** 设置变更后重建 bridge/客户端（下次 tasks() 生效）。 */
    override fun applySettings() {
        executor = null
        hubClient = null
        indexCache = emptyList()
        indexFetchedAt = 0L
        downloadBindJob?.cancel()
        downloadTasks.value = emptyList()
    }

    private fun bindDownloadCenter(cardExecutor: CardExecutor) {
        val bridge = cardExecutor.bridges.downloadBridge() ?: return
        downloadBindJob?.cancel()
        downloadBindJob = scope.launch {
            bridge.observeTasks().collect { downloadTasks.value = it }
        }
    }

    /** 进入下载中心时确保下载管理器已创建并绑定任务流。 */
    suspend fun ensureDownloadsBound() {
        executor()
    }

    suspend fun pauseDownload(id: String) {
        executor().bridges.downloadBridge()?.pause(id)
    }

    suspend fun resumeDownload(id: String) {
        executor().bridges.downloadBridge()?.resume(id)
    }

    suspend fun cancelDownload(id: String) {
        executor().bridges.downloadBridge()?.cancel(id)
    }

    suspend fun removeDownload(id: String) {
        executor().bridges.downloadBridge()?.remove(id)
    }

    /** 供更新包等宿主功能下单，任务会出现在下载中心。 */
    fun enqueueDownloadAsync(url: String, name: String) {
        scope.launch {
            runCatching {
                executor().bridges.downloadBridge()?.start(
                    mapOf("url" to url, "name" to name)
                )
            }
        }
    }

    /** 宿主侧文件下载也必须走同一个下载中心；调用方负责处理已完成的临时文件。 */
    suspend fun downloadFile(
        url: String,
        name: String,
        headers: Map<String, String> = emptyMap(),
    ): File? = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val bridge = executor().bridges.downloadBridge() ?: return@withContext null
        val handle = bridge.enqueue(mapOf("url" to url, "name" to name, "headers" to headers))
        if (handle.await(3600) == "done") handle.file()?.let(::File) else null
    }

    private suspend fun executor(): CardExecutor {
        executor?.let { return it }
        return initMutex.withLock {
            executor ?: BridgeFactory.create(
                context = appContext,
                scope = scope,
                ui = uiHost,
                rootEnabled = { enableRoot },
                policy = DownloadPolicy(maxConcurrent = downloadConcurrency),
                libResolver = LibResolver(
                    listOf(
                        BundledLibProvider(appContext),
                        HubLibProvider(hub(), cache),
                    )
                ),
                // 原生依赖包从用户配置的 Hub 下载；下载/校验进度发布到自动化看板
                hubBaseUrl = { hubBaseUrl },
                onDependencyStatus = { AutomationManager.updateIfRunning(it) },
                approvalGate = BusApprovalHelper(),
                mediaPicker = mediaPickerHost,
                ai = aiBridge,
                // store.embed* 用用户已配置的 embedding 模型；没有模型时方法返回中文错误
                embeddingEngine = CardEmbeddingEngine(providerManager, { settingsRepository.settingsFlow.value }),
                schedule = scheduleImpl,
                browserProvider = { heizige.kk.khatkit.app.core.data.browser.CardBrowserBridge.create(appContext, it) },
                lanShare = lanShareBridge,
                onCardApiObservation = apiHealth::record,
                onToast = { appContext.showTransientNotice(it) },
                messageResolver = { it.localizedMessage(appContext) },
                cardCallHost = CardCallHost(
                    findInstalled = { name -> cache.findInstalled(name) },
                    run = { child, input, parent, chain, deadline ->
                        runCardWithStatus(
                            child, input, trigger = "卡片调用", parentRunId = parent,
                            uiMode = UiMode.HEADLESS,
                            conversationId = chain.scope?.conversationId,
                            options = CardExecutionOptions(deadlineAt = deadline, cardCallChain = chain,
                                methodAllowed = chain.scope?.methodAllowed),
                        )
                    },
                ),
            ).also {
                executor = it
                bindDownloadCenter(it)
            }
        }
    }

    /** 卡片运行状态机：并发上限、状态、取消统一由它管。 */
    val runManager: CardRunManager by lazy {
        CardRunManager(scope = scope) { card, args -> executor().execute(card, args) }
    }

    private val _cardCatalogueRevision = MutableStateFlow(0L)
    val cardCatalogueRevision = _cardCatalogueRevision.asStateFlow()

    /** Installed state only; management pages never update packages implicitly. */
    suspend fun chatCards(): List<LoadedCard> = withContext(Dispatchers.IO) { loadInstalledCards() }

    fun widgetEnabled(card: LoadedCard): Boolean =
        widgetEnabled(card.manifest.name, card.manifest.widget?.autostart == true)

    /** Shared preference boundary for built-in and plugin-provided welcome widgets. */
    fun widgetEnabled(name: String, default: Boolean = false): Boolean =
        settings.getBoolean("chat_widget.$name", default)

    fun setWidgetEnabled(name: String, enabled: Boolean) {
        settings.edit().putBoolean("chat_widget.$name", enabled).apply()
        _cardCatalogueRevision.update { it + 1 }
    }

    /** Whether the optional Termux terminal implementation can be used by the welcome page. */
    suspend fun terminalPluginAvailable(): Boolean = withContext(Dispatchers.IO) {
        val record = TerminalPluginRepository(appContext).read()
        TerminalPluginLoader.isLoadable(appContext, record)
    }

    /** 用户拖出来的格数，存成 `"列x行"`；没拖过返回 null（由 manifest 默认值决定）。 */
    fun widgetSize(cardName: String): Pair<Int, Int>? =
        settings.getString("chat_widget_size.$cardName", null)?.split('x')
            ?.mapNotNull(String::toIntOrNull)?.takeIf { it.size == 2 }?.let { it[0] to it[1] }

    /** 只落盘，不碰 [cardCatalogueRevision]：改尺寸不需要重新加载卡片目录或重跑脚本。 */
    fun setWidgetSize(cardName: String, width: Int, height: Int) {
        settings.edit().putString("chat_widget_size.$cardName", "${width}x$height").apply()
    }

    /** 用户拖出来的小组件顺序（卡片名）；没排过为空，按安装顺序。卸载的卡片名读的时候自然对不上，不用清。 */
    fun widgetOrder(): List<String> =
        settings.getString("chat_widget_order", null)?.split('\n')?.filter(String::isNotEmpty).orEmpty()

    fun setWidgetOrder(names: List<String>) {
        settings.edit().putString("chat_widget_order", names.joinToString("\n")).apply()
    }

    /** Same approval, metering and concurrency boundary as a normal card, with run-local UI. */
    suspend fun runChatWidget(
        card: LoadedCard,
        locales: List<String>,
        action: String = "",
        values: Map<String, Any?> = emptyMap(),
    ): CardWidgetContent {
        val widget = withContext(Dispatchers.IO) { cache.loadWidget(card) }
        val context = currentCoroutineContext()
        val ui = CardWidgetBridge { !context.isActive }
        val args = mapOf("widget" to mapOf(
            "action" to action,
            "values" to values,
            "locale" to locales.firstOrNull().orEmpty(),
        ))
        val result = runCardWithStatus(
            widget, args, trigger = "聊天小组件",
            uiMode = UiMode.INTERACTIVE,
            options = CardExecutionOptions(
                ui = ui,
                uiMode = UiMode.INTERACTIVE,
                locales = locales,
                deadlineAt = System.currentTimeMillis() + 30_000L,
            ),
        )
        return when (result) {
            is EngineResult.Err -> error("${result.code}: ${result.message}")
            is EngineResult.Ok -> {
                result.value["error"]?.toString()?.takeIf { it.isNotBlank() }?.let { error(it) }
                CardWidgetContent(
                    requireNotNull(ui.content) { "WIDGET_EMPTY: call ui.show(node)" },
                    ui.refreshAction,
                    ui.frame,
                    ui.layouts,
                )
            }
        }
    }

    /**
     * 带悬浮看板的卡片执行：运行期间发布「正在运行卡片：<name>」，结束（含失败）后进入完成态。
     * AI tool / 用户手动 / 事件触发三个入口都汇聚到这里；用户已请求停止时不再开新运行。
     * 执行前通过 [AutomationManager.requestApproval] 在看板上请求用户授权（放手模式或已授权则跳过）。
     * [AutomationManager.begin] 持有会话：卡片执行期间即使长时间没有进度更新，看板也不会误判会话结束；
     * 授权被拒 / 取消 / 异常都会在 finally 释放持有，看板必定进入完成态并退场。
     *
     * 套餐计量：本机存有激活令牌时，执行前调用 POST /api/tools/authorize；
     * 仅当服务端「明确拒绝」时阻止运行（中文提示），网络/服务端不可用一律失败开放，
     * 免费本地卡片不受影响；运行结束后 best-effort 上报 POST /api/tools/report。
     */
    suspend fun runCardWithStatus(
        card: LoadedCard,
        args: Map<String, Any?>,
        trigger: String = "AI",
        uiSchema: JsonObject? = null,
        parentRunId: String? = null,
        options: CardExecutionOptions = CardExecutionOptions(),
        uiMode: UiMode? = null,
        conversationId: kotlin.uuid.Uuid? = null,
    ): EngineResult {
        if (card.manifest.usesCardWorkspace() && options.projectFs == null) {
            return EngineResult.Err("WORKSPACE_REQUIRED", "WORKSPACE_REQUIRED")
        }
        val userRun = trigger == "用户"
        if (userRun && !activeUserCards.add(card.manifest.name)) {
            return EngineResult.Err("CARD_ALREADY_RUNNING", "卡片正在运行：${card.manifest.name}")
        }
        // 运行级 UI 策略：显式传入 > options 里显式声明的非默认值 > 按触发来源推导。
        // 无人值守（定时任务 / 事件触发 / flow）默认 HEADLESS：脚本里的 ui.* 立即返回，
        // 不会把后台线程挂在 300s 的弹层等待上，也不会在屏幕上留弹层。
        val mode = uiMode
            ?: options.uiMode.takeIf { it != UiMode.INTERACTIVE }
            ?: defaultUiMode(trigger)
        try {
            return runCardTracked(card, args, trigger, uiSchema, parentRunId, options.copy(uiMode = mode), mode, conversationId)
        } finally {
            if (userRun) activeUserCards.remove(card.manifest.name)
        }
    }

    /** 触发来源 → 默认 UI 策略（见 `docs/lua-card-development.md` §3.5）。 */
    internal fun defaultUiMode(trigger: String): UiMode = defaultUiModeForTrigger(trigger)

    /** No script/arguments are retained for replay after a timed-out interaction. */
    private data class PendingInteraction(
        val cardName: String,
        val conversationId: kotlin.uuid.Uuid?,
        val createdAt: Long,
    )

    /**
     * An expired wait cannot safely resume the script. Explicitly prevent an automatic retry.
     */
    private fun annotateUiPending(result: EngineResult): EngineResult = when (result) {
        is EngineResult.Ok -> EngineResult.Ok(
            result.value + mapOf(
                "ui_pending" to appContext.getString(R.string.card_run_interaction_expired),
            ),
        )
        is EngineResult.Err -> result
    }

    /**
     * Late answers report back to the source conversation without executing a second run.
     */
    private fun onLateUiAnswer(interactionId: String, answer: LateUiAnswer) {
        val pending = pendingInteractions.remove(interactionId) ?: return
        val cardName = pending.cardName
        if (System.currentTimeMillis() - pending.createdAt > PENDING_INTERACTION_TTL_MS) return
        scope.launch {
            val now = System.currentTimeMillis()
            cardRunDao.finish(
                interactionId,
                if (answer.cancelled) CardRunEntity.CANCELLED else CardRunEntity.INTERRUPTED,
                now, now, "", "UI_CONTEXT_EXPIRED",
                appContext.getString(R.string.card_run_interaction_expired),
            )
            deliverToConversation(
                pending.conversationId,
                appContext.getString(
                    if (answer.cancelled) R.string.card_run_late_cancelled else R.string.card_run_late_answer,
                    cardName,
                ),
                answer = false,
            )
        }
    }

    /**
     * 把迟到交互的结果发回原会话，让 AI 接着往下走。
     *
     * `answer = true` 会像用户发消息一样触发新一轮生成；Core 层不直接持有 [ChatManager]
     * （`ChatManager → ChatToolFactory → 本 Provider` 会成环），所以运行时经 Hilt
     * [EntryPoint] 取单例，失败只记日志，不能影响卡片本身。
     */
    private fun deliverToConversation(conversationId: kotlin.uuid.Uuid?, text: String, answer: Boolean) {
        val id = conversationId ?: return
        runCatching {
            EntryPointAccessors.fromApplication(appContext, CardInteractionEntryPoint::class.java)
                .chatGateway()
                .deliverCardMessage(id, listOf(UIMessagePart.Text(text)), answer = answer)
        }.onFailure { Log.w(TAG, "卡片续跑结果补发失败：$id", it) }
    }

    private suspend fun runCardTracked(
        card: LoadedCard,
        args: Map<String, Any?>,
        trigger: String,
        uiSchema: JsonObject?,
        parentRunId: String?,
        options: CardExecutionOptions,
        uiMode: UiMode,
        conversationId: kotlin.uuid.Uuid?,
    ): EngineResult {
        val runId = UUID.randomUUID().toString()
        val caller = options.cardCallChain?.scope ?:
            kotlinx.coroutines.currentCoroutineContext()[heizige.kk.khatkit.bridge.CardCallScope]
        if (caller != null && (caller.conversationId != conversationId || !caller.allowsCard(card.manifest.name))) {
            return EngineResult.Err("CARD_CALL_DISABLED", "Card is not enabled for this caller")
        }
        val queuedAt = System.currentTimeMillis()
        val argsSummary = args.keys.sorted().joinToString(", ")
        // 操作屏提交后会被「保持显示」到本次运行结束；超时那种要留着等迟到提交，不能收。
        runCatching {
            cardRunDao.insert(
                CardRunEntity(
                    id = runId,
                    cardName = card.manifest.name,
                    cardVersion = card.manifest.version,
                    parentRunId = parentRunId,
                    trigger = trigger,
                    status = CardRunEntity.QUEUED,
                    startedAt = queuedAt,
                    updatedAt = queuedAt,
                    argsSummary = argsSummary,
                    argsTemplate = "{}",
                    conversationId = conversationId?.toString(),
                ),
            )
        }.onFailure { if (caller != null) throw it }
        // §8 P0-6：缺必填 UI 参数时先用宿主 schema 表单补齐，再走下面同一条执行/审批/计量链路。
        // HEADLESS 运行连这个表单也不弹：AI 明确「只要结果」时不该被弹层拦住，脚本按缺参降级即可。
        val arguments = try {
            caller?.recordRun(runId)
            if (uiMode == UiMode.INTERACTIVE) fillCardArgs(card, args, trigger, uiSchema, runId) else args
        } catch (e: Exception) {
            recordCardRunException(runId, e)
            throw e
        }
        if (trigger == CardRunEntity.USER_TRIGGER) {
            runCatching { cardRunDao.updateArgsTemplate(runId, encode(reusableCardArgs(arguments))) }
                .onFailure { Log.w(TAG, "任务参数模板写入失败：$runId", it) }
        }
        runCatching { cardRunDao.updateStatus(runId, CardRunEntity.PREPARING, System.currentTimeMillis()) }
        // 交互式运行登记续跑上下文：用户迟到的提交靠它找回来（无人值守不需要）
        if (uiMode == UiMode.INTERACTIVE && (trigger == "AI" || trigger == "用户")) {
            pendingInteractions[runId] = PendingInteraction(card.manifest.name, conversationId, System.currentTimeMillis())
        }
        val automation = showsAutomationStatus(card.manifest, trigger)
        if (automation && AutomationManager.isCancelRequested()) {
            pendingInteractions.remove(runId)
            runCatching {
                cardRunDao.finish(
                    runId,
                    CardRunEntity.CANCELLED,
                    System.currentTimeMillis(),
                    System.currentTimeMillis(),
                    "",
                    "CARD_CANCELLED",
                    "用户已停止自动化",
                )
            }
            AutomationManager.finish()
            return EngineResult.Err("CARD_CANCELLED", "用户已停止自动化")
        }
        // 兜底闸门：vFlow 未配置时即使 AI 拿到了卡片名也不运行，避免脚本 pop ui.form 配置表单
        if (trigger == "AI" && isVflowCard(card.manifest.name) && !vflowConfigured()) {
            pendingInteractions.remove(runId)
            runCatching {
                cardRunDao.finish(
                    runId,
                    CardRunEntity.FAILED,
                    System.currentTimeMillis(),
                    System.currentTimeMillis(),
                    "",
                    "VFLOW_NOT_CONFIGURED",
                    VFLOW_NOT_CONFIGURED_HINT,
                )
            }
            return EngineResult.Err("VFLOW_NOT_CONFIGURED", VFLOW_NOT_CONFIGURED_HINT)
        }
        if (automation) AutomationManager.begin()
        try {
            val manifest = card.manifest
            val price = manifest.pricing?.price ?: 0.0
            // Hub 的价格单位是「分」，manifest 的 pricing.price 是元
            val priceCents = (price * 100).roundToLong()
            val hubToken = accountStore.token()
            if (!hubToken.isNullOrBlank()) {
                // 授权请求限时，避免 Hub 不可达时拖慢卡片启动；失败开放
                val decision = withTimeoutOrNull(METERING_TIMEOUT_MS) {
                    runCatching { hub().authorizeTool(hubToken, manifest.name, priceCents) }.getOrNull()
                }
                when (decision) {
                    is HubAuthorizeOutcome.Denied -> {
                        Log.w(TAG, "Hub 拒绝工具调用：${manifest.name}（${decision.message}）")
                        val denied = EngineResult.Err(
                            "CARD_QUOTA",
                            "套餐工具次数不足/令牌无效：${decision.message}（卡片：${manifest.name}）",
                        )
                        recordCardRunFinished(runId, denied)
                        return denied
                    }

                    is HubAuthorizeOutcome.Unavailable ->
                        Log.w(TAG, "Hub 授权不可用，降级为本地运行：${manifest.name}（${decision.reason}）")

                    else -> Unit
                }
            }

            if (automation) AutomationManager.update("正在运行卡片：${card.manifest.name}")
            runCatching { cardRunDao.updateStatus(runId, CardRunEntity.RUNNING, System.currentTimeMillis()) }
            // 卡片运行审批只属于 AI 工具调用。用户页面、聊天小组件、flow、
            // 定时任务和事件触发都已经是明确的本地触发，不再重复弹审批。
            if (trigger == "AI") {
                val category = cardApprovalCategory(card)
                if (!requestTopLevelApproval(
                        "khatkit__${manifest.name}", "运行卡片：${card.manifest.name}", "触发来源：$trigger", category,
                        grantSession = automation,
                    )) {
                    val denied = EngineResult.Err("CARD_DENIED", "用户拒绝授权，已取消运行卡片：${card.manifest.name}")
                    recordCardRunFinished(runId, denied)
                    return denied
                }
            }
            val startedAt = System.currentTimeMillis()
            // 脚本可见的运行期上下文：触发来源（AI / 用户 / 定时任务 / 事件触发 / flow / 聊天小组件）。
            // `__khatkit_ui` 是宿主开关，不进脚本参数。
            val scriptArgs = arguments.filterKeys { !it.startsWith("__khatkit_ui") } + mapOf("__khatkit_trigger" to trigger)
            val scopedGate = caller?.guard(manifest.name, BusApprovalHelper(oneShot = true))
            val checkMethod: ((String) -> Boolean)? = if (caller == null) options.methodAllowed else { method ->
                caller.allowsCard(manifest.name) && options.methodAllowed?.invoke(method) != false
            }
            val executionOptions = options.copy(
                interactionId = runId,
                scopedApproval = scopedGate,
                methodAllowed = checkMethod,
                scopedSystem = if (scopedGate != null && checkMethod != null && "system" in manifest.requiredBridges)
                    CardAppActions(heizige.kk.khatkit.bridge.impl.SystemBridgeImpl(appContext), scopedGate,
                        checkMethod, appContext::launchIdentity, appContext.getString(R.string.agent_card_app_action, manifest.name))
                else null,
                cardCallChain = options.cardCallChain ?: caller?.let {
                    heizige.kk.khatkit.bridge.CardCallChain.root(card.manifest.name, it.restrict(options.methodAllowed))
                },
                approvalMode = if (trigger == "AI" || options.cardCallChain != null || options.methodAllowed != null) {
                    CardApprovalMode.DEFAULT
                } else {
                    CardApprovalMode.BYPASS
                },
            )
            val result = runManager.run(card, scriptArgs) { loaded, input ->
                if (caller?.allowsCard(loaded.manifest.name) == false) {
                    return@run EngineResult.Err("CARD_CALL_DISABLED", "Card authorization changed while queued")
                }
                val value = executor().execute(loaded, input, executionOptions)
                if (caller?.stopped == true) EngineResult.Err("CARD_DENIED", "Card approval refused or expired")
                else value
            }
            val uiTimedOut = uiHost.hasPendingInteraction(runId)
            if (!uiTimedOut) pendingInteractions.remove(runId)
            if (uiTimedOut) {
                val now = System.currentTimeMillis()
                cardRunDao.finish(
                    runId, CardRunEntity.INTERRUPTED, now, now, "", "UI_CONTEXT_EXPIRED",
                    appContext.getString(R.string.card_run_interaction_expired),
                )
                persistCardArtifacts(runId, result, now)
            } else recordCardRunFinished(runId, result)
            if (!hubToken.isNullOrBlank()) {
                reportToolCallAsync(hubToken, manifest, price, trigger, startedAt, result)
            }
            return if (uiTimedOut) annotateUiPending(result) else result
        } catch (e: Exception) {
            pendingInteractions.remove(runId)
            recordCardRunException(runId, e)
            throw e
        } finally {
            // UiBridgeHost closes the owning run's requests; another card may now own the sheet.
            if (!uiHost.hasPendingInteraction(runId)) pendingInteractions.remove(runId)
            if (automation) AutomationManager.finish()
        }
    }

    private suspend fun recordCardRunException(runId: String, error: Exception) {
        val cancelled = error is CancellationException
        val now = System.currentTimeMillis()
        withContext(NonCancellable) {
            runCatching {
                cardRunDao.finish(
                    runId,
                    if (cancelled) CardRunEntity.CANCELLED else CardRunEntity.FAILED,
                    now,
                    now,
                    "",
                    if (cancelled) "CARD_CANCELLED" else "CARD_EXCEPTION",
                    if (cancelled) "任务已取消" else error.message?.take(300) ?: "卡片执行异常",
                )
            }.onFailure { Log.w(TAG, "任务状态落库失败：$runId", it) }
        }
    }

    private suspend fun recordCardRunFinished(runId: String, result: EngineResult) {
        val now = System.currentTimeMillis()
        when (result) {
            is EngineResult.Ok -> cardRunDao.finish(
                runId,
                CardRunEntity.SUCCEEDED,
                now,
                now,
                result.value.keys.joinToString(", "),
                null,
                null,
            )

            is EngineResult.Err -> cardRunDao.finish(
                runId,
                if (result.code == "CARD_CANCELLED" || result.code == "CARD_DENIED") {
                    CardRunEntity.CANCELLED
                } else {
                    CardRunEntity.FAILED
                },
                now,
                now,
                "",
                result.code,
                result.message,
            )
        }
        persistCardArtifacts(runId, result, now)
    }

    /** Index user-addressable outputs without persisting the full tool response. */
    private suspend fun persistCardArtifacts(runId: String, result: EngineResult, createdAt: Long) {
        val values = (result as? EngineResult.Ok)?.value ?: return
        val artifacts = collectCardTextArtifacts(values).map { (name, text) ->
            CardArtifactEntity(
                id = UUID.randomUUID().toString(),
                runId = runId,
                kind = CardArtifactEntity.TEXT,
                uri = "",
                mimeType = "text/plain",
                displayName = name,
                sizeBytes = text.toByteArray(Charsets.UTF_8).size.toLong(),
                available = true,
                createdAt = createdAt,
                textContent = text,
            )
        } + collectArtifactStrings(values)
            .distinct()
            .mapNotNull { raw ->
                when {
                    raw.startsWith("http://") || raw.startsWith("https://") -> CardArtifactEntity(
                        id = UUID.randomUUID().toString(),
                        runId = runId,
                        kind = CardArtifactEntity.LINK,
                        uri = raw,
                        mimeType = "text/uri-list",
                        displayName = raw.take(160),
                        sizeBytes = null,
                        available = true,
                        createdAt = createdAt,
                    )

                    else -> {
                        val file = File(raw)
                        if (!file.isFile) return@mapNotNull null
                        CardArtifactEntity(
                            id = UUID.randomUUID().toString(),
                            runId = runId,
                            kind = CardArtifactEntity.FILE,
                            uri = Uri.fromFile(file).toString(),
                            mimeType = java.net.URLConnection.guessContentTypeFromName(file.name),
                            displayName = file.name,
                            sizeBytes = file.length(),
                            available = file.canRead(),
                            createdAt = createdAt,
                        )
                    }
                }
            }
        if (artifacts.isNotEmpty()) {
            runCatching { cardArtifactDao.insertAll(artifacts) }
                .onFailure { Log.w(TAG, "卡片产物索引写入失败：$runId", it) }
        }
    }

    private fun collectArtifactStrings(value: Any?): List<String> = buildList {
        when (value) {
            is String -> if (value.startsWith("http://") || value.startsWith("https://") || File(value).isFile) {
                add(value)
            }
            is Map<*, *> -> value.values.forEach { addAll(collectArtifactStrings(it)) }
            is Iterable<*> -> value.forEach { addAll(collectArtifactStrings(it)) }
            is Array<*> -> value.forEach { addAll(collectArtifactStrings(it)) }
            is JsonPrimitive -> value.contentOrNull?.let { addAll(collectArtifactStrings(it)) }
        }
    }

    /**
     * §8 P0-6：缺参时弹宿主 schema 表单，把用户补的参数并回本参数表。
     *
     * - 只对「有人看着」的触发（AI 调用 / 用户手动运行）生效；定时任务、事件触发与流
     *   无人值守，弹表单会卡住自动化，一律直接用原参数执行；
     * - AI 已提供全部必填 / `source="ui"` 字段时 `shouldAsk=false`，一次 UI 请求都不发；
     * - 表单渲染失败、用户取消、宿主没接线都退回原参数（[fillSchemaArgs] 内 runCatching），
     *   卡片照常带着原参数执行，只是缺参字段由脚本自己兜底。
     */
    private suspend fun fillCardArgs(
        card: LoadedCard,
        args: Map<String, Any?>,
        trigger: String,
        uiSchema: JsonObject?,
        runId: String,
    ): Map<String, Any?> {
        if (trigger != "AI" && trigger != "用户") return args
        val manifest = card.manifest
        val locales = appContext.resources.configuration.locales
        val strings = CardStrings(manifest, (0 until locales.size()).map { locales[it].toLanguageTag() })
        val plan = runCatching {
            KhatKitSchemaFormSpec.plan(
                name = strings.name,
                parameters = strings.resolveJson(manifest.parameters) as JsonObject,
                uiSchema = uiSchema?.let { strings.resolveJson(it) as JsonObject },
                ui = manifest.ui.mapValues { strings.resolveJson(it.value) as JsonObject },
                provided = args,
            )
        }.getOrNull() ?: return args
        return fillSchemaArgs(plan, args) { items, _ ->
            cardRunDao.updateActiveStatus(runId, CardRunEntity.WAITING_USER, System.currentTimeMillis())
            // uiHost 阻塞等宿主 Compose 层回传，必须在 IO 线程上等（与脚本 ui.form 同一机制）
            val run = CardRunContext(currentCoroutineContext()[Job]!!)
            withContext(Dispatchers.IO + CardRunContext.current.asContextElement(run)) {
                uiHost.form(plan.name, items, null)
            }
        }
    }

    /**
     * 卡片内 `ai.chat` 调用的 Hub 上报：price=0（模型调用不额外计费，卡片价格仍在
     * [reportToolCallAsync] 里结算），只把调用次数、耗时与成败带进统计。
     */
    private fun reportAiCall(report: AiCallReport) {
        val token = accountStore.token()
        if (token.isNullOrBlank()) return
        scope.launch {
            runCatching {
                hub().reportTool(
                    token,
                    HubToolReportRequest(
                        cardName = report.cardName,
                        price = 0.0,
                        ok = report.ok,
                        trigger = "ai.chat",
                        durationMs = report.durationMs,
                        message = "${report.model}：${report.message}",
                    ),
                )
            }.onFailure { Log.w(TAG, "模型调用上报失败：${report.cardName}（${it.message}）") }
        }
    }

    /** 运行结果 best-effort 上报，不阻塞调用方；失败只记日志。 */
    private fun reportToolCallAsync(
        token: String,
        manifest: CardManifest,
        price: Double,
        trigger: String,
        startedAt: Long,
        result: EngineResult,
    ) {
        scope.launch {
            runCatching {
                hub().reportTool(
                    token,
                    HubToolReportRequest(
                        cardName = manifest.name,
                        price = price,
                        currency = manifest.pricing?.currency?.takeIf { it.isNotBlank() } ?: "CNY",
                        ok = result is EngineResult.Ok,
                        trigger = trigger,
                        durationMs = System.currentTimeMillis() - startedAt,
                        message = (result as? EngineResult.Err)?.message.orEmpty(),
                    ),
                )
            }.onFailure { Log.w(TAG, "工具调用上报失败：${manifest.name}（${it.message}）") }
        }
    }

    /**
     * 卡片运行的审批类别：声明 elevated、依赖 shizuku/root bridge 或 command 引擎的卡片
     * 会走 shell 执行，归为 [ApprovalCategory.SHELL_ROOT]；其余为普通卡片运行。
     * 脚本内部更细粒度的文件 / 应用操作不在卡片运行层区分（由触发子系统后续补充）。
     */
    private fun cardApprovalCategory(card: LoadedCard): ApprovalCategory {
        val manifest = card.manifest
        val shell = manifest.isCommand ||
            manifest.privilege == "elevated" ||
            manifest.requiredBridges.any { it == "root" || it == "shizuku" }
        return if (shell) ApprovalCategory.SHELL_ROOT else ApprovalCategory.CARD_RUN
    }

    /**
     * 组装全部工具。[model] 为当前生成所用模型：支持图片输入时 device_screen 会把截图作为图片
     * 一并返回，让多模态模型直接「看」屏幕；为 null（如 MCP 出口）时只返回文本。
     */
    suspend fun tools(
        model: Model? = null,
        conversationId: kotlin.uuid.Uuid? = null,
        cloudDiscovery: Boolean = true,
        enabledCards: Set<String>? = null,
        workspace: CardWorkspace? = null,
        deviceGrants: (() -> Set<DeviceGrant>)? = null,
    ): List<Tool> = withContext(Dispatchers.IO) {
        val device = deviceGrants?.let { grants ->
            DeviceCardScope(grants, ready = { name ->
                when (name) {
                    "root" -> enableRoot && RootBridgeImpl.current().status == RootStatus.READY
                    "shizuku" -> ShizukuBridgeImpl.isAvailable()
                    "accessibility" -> AccessibilityBridgeHolder.current() != null
                    else -> false
                }
            })
        }
        // 内置卡片先落地（已存在的跳过），保证随版本新增的示例卡片可见
        if (!builtinsInstalled) {
            runCatching { BuiltinCards.install(appContext, cache) }
            builtinsInstalled = true
        }
        val specs = aiCatalogue.snapshot(cloudDiscovery, enabledCards)
        // Register every installed implementation. Only GenerationLoop chooses the wire budget.
        val vflowReady = vflowConfigured()
        val installed = specs
            .filter {
                it.supportsAi() && !(isVflowCard(it.name) && !vflowReady) &&
                    it.card != null && (workspace != null || !it.card.manifest.usesCardWorkspace()) &&
                    device?.accepts(it.card.manifest) != false
            }
        val cardTools = installed
            .map { spec -> spec.toTool(conversationId, workspace, device) } +
            (if (cloudDiscovery && conversationId != null) listOf(installTool(enabledCards)) else emptyList()) +
            (if (cloudDiscovery || specs.isNotEmpty()) {
                listOf(cloudScriptsTool(conversationId, enabledCards, cloudDiscovery, workspace, device))
            } else emptyList()) +
            runFlowTool(installed.associateBy { it.name }, conversationId, device) +
            buildGenerativeUiTool(appContext)
        val actions = device?.hostActions(AutomationManager.status.value != null)
            ?: if (AccessibilityBridgeHolder.current() != null) HOST_DEVICE_ACTIONS else emptySet()
        if (actions.isEmpty()) cardTools else cardTools + deviceActTool(device, actions)
    }

    /** vFlow 联动是可选能力：名字以 vflow_ 开头的卡片默认对 AI 隐藏。 */
    private fun isVflowCard(name: String): Boolean = name.startsWith(VFLOW_CARD_PREFIX)

    /**
     * 用户是否已手动配置过 vFlow（卡片市场里显式运行 vflow_list_workflows 并填入地址/Token）。
     * 未配置时 AI 工具列表里不含 vflow_* 卡片，运行入口也会被拒绝，
     * 避免模型调用卡片脚本弹出「连接 vFlow」配置表单。
     */
    private fun vflowConfigured(): Boolean = runCatching {
        val store = FileStoreBridge(appContext, VFLOW_LIST_CARD)
        !store.kvGet("base_url", null).isNullOrBlank() && !store.secretGet("token").isNullOrBlank()
    }.getOrDefault(false)

    /** 索引缓存：TTL 内不重复请求；请求失败时保留旧缓存。 */
    private suspend fun remoteCards(force: Boolean = false): List<CardIndexEntry> {
        if (!force && System.currentTimeMillis() - indexFetchedAt < INDEX_TTL_MS && indexCache.isNotEmpty()) {
            return indexCache
        }
        return indexMutex.withLock {
            val now = System.currentTimeMillis()
            if (!force && now - indexFetchedAt < INDEX_TTL_MS && indexCache.isNotEmpty()) {
                return@withLock indexCache
            }
            // Hub 不可达时最多等 3 秒，失败沿用旧缓存，避免阻塞首条消息
            val fetched = runCatching {
                withTimeoutOrNull(INDEX_FETCH_TIMEOUT_MS) {
                    hub().search("", capabilities(), limit = INDEX_FETCH_LIMIT).cards
                }
            }.getOrNull().orEmpty()
            if (fetched.isNotEmpty() || indexCache.isEmpty()) {
                indexCache = fetched
                indexFetchedAt = System.currentTimeMillis()
            }
            indexCache
        }
    }

    private fun installTool(enabled: Set<String>?) = Tool(
        name = "khatkit__install_card",
        description = "Request approval to install an exact search result. Installation never runs the card.",
        needsApproval = { true },
        parameters = {
            val fields = listOf("name", "version", "hash")
            InputSchema.Obj(buildJsonObject {
                fields.forEach { key -> put(key, buildJsonObject { put("type", "string") }) }
            }, fields)
        },
        execute = { input ->
            withContext(Dispatchers.IO) {
                val args = jsonToMap(input)
                val name = requireNotNull(args.str("name"))
                require(name.isNotBlank() && (enabled == null || name in enabled))
                require(cache.findInstalled(name) == null)
                val entry = hub().search(name, capabilities(), INDEX_FETCH_LIMIT).cards.single {
                    it.name == name && it.version == args.str("version") && it.hash.isNotBlank() &&
                        it.hash == args.str("hash") && "ai" in it.triggers
                }
                require(HubFilters.byCapability(listOf(entry), capabilities()).isNotEmpty())
                packages.resolve(entry)
                listOf(UIMessagePart.Text("""{"installed":true,"executed":false,"use":"khatkit__search_cloud_cards"}"""))
            }
        },
    )

    private fun CardToolSpec.toTool(conversationId: kotlin.uuid.Uuid?, workspace: CardWorkspace?, device: DeviceCardScope? = null): Tool {
        return Tool(
            name = "khatkit__$name",
            needsApproval = { device != null && card?.manifest?.needsDeviceReview() == true },
            approvalTarget = if (device != null && card != null) ({ device.cardTarget(card) }) else null,
            description = descriptionText(),
            parameters = { inputSchema() },
            systemPrompt = { _, messages ->
                attachedImageToolPrompt(messages)
            },
            execute = execute@{ args ->
                // 脚本据此区分 AI 已明确给出完整参数的调用与用户手动打开的配置页。
                val raw = jsonToMap(args).toMutableMap().apply {
                    put("__khatkit_trigger", "AI")
                }
                // AI 显式只要结果时传 `__khatkit_ui = "headless"`：本次运行不弹任何层，
                // `ui.*` 立即返回 nil（见 docs/lua-card-development.md §3.5）。
                val requestedUi = UiMode.fromId(raw.remove("__khatkit_ui")?.toString())
                val arguments = raw
                // 任何异常都收敛成 error 文本，不能让卡片问题打断整轮生成。
                val result = try {
                    val card = card
                    if (card != null) device?.issue(card.manifest)?.let { return@execute flowErrorParts(it, it) }
                    val projectFs = if (card != null && card.manifest.usesCardWorkspace()) {
                        if (workspace == null) return@execute flowErrorParts("WORKSPACE_REQUIRED", "WORKSPACE_REQUIRED")
                        val prepared = workspace.prepare(card.manifest, args as JsonObject, requestedUi != UiMode.HEADLESS)
                        prepared.review?.let { return@execute listOf(it) }
                        prepared.fs
                    } else null
                    when {
                        card == null ->
                            EngineResult.Err("CARD_UNAVAILABLE", "卡片未下载且 Hub 不可达：$name")
                        !card.manifest.supportsAi() ->
                            EngineResult.Err("TRIGGER_DENIED", "卡片未启用 ai 触发：$name")
                        else -> runCardWithStatus(
                            card,
                            arguments,
                            trigger = "AI",
                            // P0-6：Hub 索引里的 ui_schema 只作展示控件提示，缺参判断仍以 input_schema 为准
                            uiSchema = entry?.uiSchema,
                            uiMode = requestedUi,
                            options = CardExecutionOptions(
                                methodAllowed = device?.let { it::methodAllowed },
                                scopedCommand = device?.command(card.manifest),
                                projectFs = projectFs,
                                ui = projectFs?.confirmationUi(
                                    uiHost,
                                    appContext.getString(if (name == "vibe_file_replace") {
                                        R.string.workspace_detail_tool_edit_file
                                    } else R.string.workspace_detail_tool_write_file),
                                    args as JsonObject,
                                ),
                            ),
                            conversationId = conversationId,
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    EngineResult.Err("CARD_TOOL", e.message ?: e.toString())
                }
                engineResultParts(result)
            },
        )
    }

    /**
     * 卡片/工具结果 → 聊天消息部件：文本结果照旧保留，结果里嵌套图片路径（`outputs` 数组、
     * map/list 或字符串）指向真实存在的本机图片时额外附带 [UIMessagePart.Image]，
     * 与 device_screen 的多模态截图同一机制，聊天里直接渲染缩略图；文件缺失时只保留路径文本。
     */
    private fun engineResultParts(result: EngineResult): List<UIMessagePart> = when (result) {
        is EngineResult.Ok -> buildList {
            add(UIMessagePart.Text(encode(result.value)))
            collectLocalImagePaths(result.value).forEach { path ->
                add(UIMessagePart.Image(url = Uri.fromFile(File(path)).toString()))
            }
        }

        is EngineResult.Err -> flowErrorParts(result.message, result.code)
    }

    /**
     * 保留原工具名，已安装卡片优先，只有未命中才检索 Hub。
     *
     * 让模型先「找脚本」再运行：返回卡片名、说明、价格、依赖与安装状态；
     * 可用 run 参数指定已安装卡片名。云卡只提供检索信息，安装需要独立确认。
     */
    private fun cloudScriptsTool(
        conversationId: kotlin.uuid.Uuid?,
        enabledCards: Set<String>?,
        cloudDiscovery: Boolean,
        workspace: CardWorkspace?,
        device: DeviceCardScope?,
    ): Tool = Tool(
        name = "khatkit__search_cloud_cards",
        description = "用 query 按名称、描述或标签搜索本地已安装的卡片。" +
            (if (cloudDiscovery) "同时查 Hub；未安装时先用 khatkit__install_card 请求用户批准。" else "云端发现已关闭。") +
            "优先直接调用 khatkit__<卡片名>，未列出的卡片可用 run 传完整名称，args 传 JSON 字符串。" +
            "用户附图会以「[用户附带图片: <本机绝对路径>，类型/大小]」的文本形式出现在消息里；" +
            "处理图片时直接把该路径作为卡片参数（如 image_resize_crop / image_enhance / zenneko_*）传给工具，" +
            "不要反问用户要图片路径。vFlow 工作是可选联动：需用户在卡片市场手动运行 vflow_list_workflows " +
            "完成地址/Token 配置后 AI 才能调用，未配置前不会弹出配置表单。",
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("query", buildJsonObject {
                        put("type", "string")
                        put("description", "搜索关键词，留空优先列出已安装卡片。")
                    })
                    put("run", buildJsonObject {
                        put("type", "string")
                        put("description", "要运行的卡片 name，填写后忽略 query。")
                    })
                    put("args", buildJsonObject {
                        put("type", "string")
                        put("description", "（可选）运行卡片时的参数 JSON 字符串，如 {\"url\":\"https://…\"}；仅 run 时使用。")
                    })
                },
            )
        },
        execute = { args ->
            val params = jsonToMap(args)
            val runName = params.str("run")?.trim().orEmpty()
            val vflowReady = vflowConfigured()
            var searchedHub = false
            suspend fun search(query: String, exact: Boolean) = withContext(Dispatchers.IO) {
                aiCatalogue.search(
                    query, exact, CLOUD_SEARCH_LIMIT, cloudDiscovery, enabledCards,
                    allowed = { !isVflowCard(it) || vflowReady },
                ) { key ->
                    searchedHub = true
                    if (key.isEmpty()) remoteCards() else try {
                        withTimeoutOrNull(INDEX_FETCH_TIMEOUT_MS) {
                            hub().search(key, capabilities(), INDEX_FETCH_LIMIT).cards
                        }.orEmpty()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            }
            if (runName.isNotBlank()) {
                if (enabledCards != null && runName !in enabledCards) {
                    listOf(UIMessagePart.Text("""{"error":"EXTENSION_NOT_ENABLED"}"""))
                } else if (isVflowCard(runName) && !vflowReady) {
                    listOf(UIMessagePart.Text("""{"error":"${VFLOW_NOT_CONFIGURED_HINT}"}"""))
                } else {
                    val runArgs = runCatching {
                        json.parseToJsonElement(params.str("args") ?: "{}") as? JsonObject
                    }.getOrNull()
                    if (runArgs == null) flowErrorParts("INVALID_CARD_ARGUMENTS") else {
                        val selected = search(runName, true).firstOrNull { it.card != null }
                        when {
                            selected == null -> flowErrorParts("CARD_NOT_FOUND: $runName")
                            device != null && selected.card?.manifest?.needsDeviceReview() == true ->
                                flowErrorParts("USE_DIRECT_TOOL_FOR_APPROVAL", "USE_DIRECT_TOOL_FOR_APPROVAL")
                            else -> selected.toTool(conversationId, workspace, device).execute(runArgs)
                        }
                    }
                }
            } else {
                val query = params.str("query").orEmpty()
                val entries = search(query, false)
                val prices = if (searchedHub && entries.isNotEmpty()) {
                    withTimeoutOrNull(INDEX_FETCH_TIMEOUT_MS) {
                        hubMarketCards().associate { it.name to it.priceCents }
                    }.orEmpty()
                } else emptyMap()
                val payload = buildJsonObject {
                    put("count", entries.size)
                    put(
                        "cards",
                        JsonArray(
                            entries.map { spec ->
                                val local = spec.card?.manifest
                                val entry = spec.entry
                                buildJsonObject {
                                    put("name", spec.name)
                                    put("version", local?.version ?: entry?.version)
                                    put("hash", entry?.hash)
                                    put("workspace_required", local?.usesCardWorkspace() ?: (spec.name.startsWith("vibe_") || spec.name in projectMethods))
                                    put("description", local?.let { CardStrings(it).description }
                                        ?: entry?.summary?.ifBlank { entry.description })
                                    put("price", local?.pricing?.let { "${it.price} ${it.currency}" }
                                        ?: prices[spec.name]?.let { if (it <= 0) "免费" else "¥%.2f/次".format(it / 100.0) })
                                    val unavailable = when {
                                        local == null -> "CARD_NOT_INSTALLED"
                                        local.usesCardWorkspace() && workspace == null -> "WORKSPACE_REQUIRED"
                                        else -> device?.issue(local)
                                    }
                                    if (unavailable == null || device == null) {
                                        put("parameters", local?.parameters ?: entry?.parameters ?: JsonNull)
                                    }
                                    if (device != null && unavailable != null) put("unavailable", deviceError(unavailable))
                                    val bridges = local?.requiredBridges ?: entry?.bridges.orEmpty()
                                    put("bridges", JsonArray(bridges.map { JsonPrimitive(it) }))
                                    val dependencies = local?.requires?.dependencies ?: entry?.dependencies.orEmpty()
                                    put(
                                        "dependencies",
                                        JsonArray(dependencies.map { JsonPrimitive("${it.name} ${it.version}") }),
                                    )
                                    put("installed", local != null)
                                }
                            }
                        )
                    )
                }
                val summary = if (entries.isEmpty()) {
                    "未找到匹配的卡片" + (if (query.isBlank()) "" else "：$query")
                } else {
                    "已找到 ${entries.size} 个卡片。直接调用 khatkit__<name>，或用 run=\"name\"、args=\"{...}\" 运行。"
                }
                listOf(UIMessagePart.Text("$summary\n$payload"))
            }
        },
    )

    /**
     * 内置工具：流（Flow）——把多个卡片/内置工具操作按顺序合成一个流。
     *
     * steps 是 JSON 数组字符串，每步 `{"card":"<名称>","args":{...},"continue_on_error":false}`；
     * 聊天仅支持已安装且已授权的普通卡片，敏感工具须直接调用。
     * args 支持 `${steps[i].xxx}` 占位符引用前面步骤的输出（见 [resolveFlowArgs]）。
     * 整段流只请求一次授权（`运行流：N 步`，类别 card_run）；每一步仍走
     * [runCardWithStatus] 中央路径，自动化看板 / 套餐计量 / 取消 / 放手模式全部生效；
     * 单聊流的授权绑定本次完整步骤，不写入会话授权；卡片内部审批仍需单独确认。
     * 返回中文摘要 + 每步结果 JSON，结果里的本机图片路径会随聊天消息渲染缩略图。
     */
    private fun runFlowTool(
        cards: Map<String, CardToolSpec>,
        conversationId: kotlin.uuid.Uuid?,
        device: DeviceCardScope?,
    ): Tool = Tool(
        name = "khatkit__run_flow",
        needsApproval = { device != null },
        approvalTarget = device?.let { scope ->
            { args -> scope.flowTarget(args, cards, json) }
        },
        description = "把多个卡片/工具操作按顺序合成一个流（Flow），卡片内部敏感操作仍需单独确认。" +
            "steps 是 JSON 数组字符串，每步形如 {\"card\":\"卡片名\",\"args\":{...},\"continue_on_error\":false}；" +
            "args 里可用占位符引用前面步骤的输出：\${steps[0].outputs[0].path}（第 0 步 outputs 第 0 项的 path）、" +
            "\${steps[0].result.path}（result 可省略，等价于 \${steps[0].path}）、\${steps[0].字段名}；" +
            "单值占位符保留原始类型，字符串内嵌时 map/list 会序列化成 JSON。" +
            "使用已启用的已安装卡片。聊天中的设备动作和敏感卡片须直接调用，单独确认。" +
            "stop_on_error 默认 true（任一步失败即停止）；某步设 continue_on_error=true 可失败后继续。" +
            "每一步都会显示在自动化看板上，最终返回中文摘要与每步结果 JSON。",
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("steps", buildJsonObject {
                        put("type", "string")
                        put(
                            "description",
                            "步骤 JSON 数组字符串，按顺序执行；示例：" +
                                "[{\"card\":\"device_screen\",\"args\":{}}," +
                                "{\"card\":\"image_ocr\",\"args\":{\"image\":\"\${steps[0].outputs[0].path}\"}}]",
                        )
                    })
                    put("stop_on_error", buildJsonObject {
                        put("type", "boolean")
                        put("description", "任一步失败时是否立即停止整个流，默认 true；步骤内 continue_on_error 优先。")
                    })
                },
                required = listOf("steps"),
            )
        },
        execute = { args -> runFlow(jsonToMap(args), cards, conversationId, device) },
    )

    private suspend fun runFlow(
        params: Map<String, Any?>,
        cards: Map<String, CardToolSpec>,
        conversationId: kotlin.uuid.Uuid?,
        device: DeviceCardScope?,
    ): List<UIMessagePart> {
        val stepsRaw = params.str("steps")
            ?: return flowErrorParts("缺少参数：steps（JSON 数组字符串）")
        val spec = parseFlowSpec(stepsRaw, params.bool("stop_on_error", true), json)
            ?: return flowErrorParts("steps 解析失败：需要 JSON 数组，元素形如 {\"card\":\"卡片名\",\"args\":{...}}")
        if (spec.steps.isEmpty()) return flowErrorParts("steps 为空：流至少需要一步")
        if (spec.steps.size > FLOW_MAX_STEPS) {
            return flowErrorParts("步骤过多：${spec.steps.size} 步（上限 $FLOW_MAX_STEPS）")
        }
        val names = spec.steps.joinToString(" → ") { it.card }
        if (!requestTopLevelApproval(
                "khatkit__run_flow", "运行流：${spec.steps.size} 步",
                "步骤：$names",
                ApprovalCategory.CARD_RUN,
            )
        ) {
            return flowErrorParts("用户拒绝授权，已取消流", "CARD_DENIED")
        }

        val stepOutputs = mutableListOf<Map<String, Any?>>()
        val stepEntries = mutableListOf<Map<String, Any?>>()
        var cancelled = false
        var stoppedAt: Int? = null
        var failureCode: String? = null
        var failed = 0
        for ((index, step) in spec.steps.withIndex()) {
            if (AutomationManager.isCancelRequested()) {
                cancelled = true
                break
            }
            AutomationManager.update("流步骤 ${index + 1}/${spec.steps.size}：${step.card}")
            val resolvedArgs = resolveFlowArgs(step.args, stepOutputs)
            val result = try {
                runFlowStep(step.card, resolvedArgs, cards, conversationId, device)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                EngineResult.Err("FLOW_STEP", e.message ?: e.toString())
            }
            val failure = result.flowFailure()
            val ok = failure == null
            val value = (result as? EngineResult.Ok)?.value
                ?: mapOf(
                    "error" to (result as EngineResult.Err).message,
                    "code" to result.code,
                )
            stepOutputs += value
            stepEntries += mapOf("card" to step.card, "ok" to ok, "outputs" to value)
            if (failure != null) {
                failed++
                failureCode = failure.code
                if (mustStopFlow(failure.code) || spec.stopOnError && !step.continueOnError) {
                    stoppedAt = index
                    break
                }
            }
        }

        val done = stepEntries.size
        val summary = when {
            cancelled -> "流已停止：用户取消了自动化（已完成 $done/${spec.steps.size} 步）"
            stoppedAt != null -> {
                val card = stepEntries.lastOrNull()?.get("card")
                "流执行失败：第 ${stoppedAt + 1} 步「$card」出错，已停止" +
                    "（成功 ${done - failed} 步 / 失败 $failed 步 / 共 ${spec.steps.size} 步）"
            }
            failed > 0 -> "流执行完成，但有 $failed 步失败（成功 ${done - failed} 步 / 共 ${spec.steps.size} 步）"
            else -> "流执行完成：$done 步全部成功"
        }
        val output = mutableMapOf<String, Any?>(
            "ok" to (failed == 0 && !cancelled && stoppedAt == null),
            "summary" to summary,
            "steps" to stepEntries,
        )
        if (cancelled) output["code"] = "CARD_CANCELLED"
        else if (failureCode != null) output["code"] = failureCode
        return engineResultParts(EngineResult.Ok(output))
    }

    /** 执行流中的一步：内置工具直接调用，卡片统一收敛到 [runCardWithStatus] 中央路径。 */
    private suspend fun runFlowStep(
        name: String,
        args: Map<String, Any?>,
        cards: Map<String, CardToolSpec>,
        conversationId: kotlin.uuid.Uuid?,
        device: DeviceCardScope?,
    ): EngineResult {
        val normalized = name.removePrefix("khatkit__").trim()
        if (device != null && (normalized in setOf("device_screen", "device_act") ||
                cards[normalized]?.card?.manifest?.needsDeviceReview() == true)) {
            return EngineResult.Err("USE_DIRECT_TOOL_FOR_APPROVAL", normalized)
        }
        when (normalized) {
            "device_screen" -> {
                val capture = withContext(Dispatchers.IO) {
                    captureDeviceScreen(
                        includeOcr = args.bool("include_ocr", true),
                        includeNodes = args.bool("include_nodes", true),
                        includeImage = false,
                    )
                }
                return builtinStepResult(capture.text)
            }

            "device_act" -> return builtinStepResult(deviceAct(args))
        }
        val selected = cards[normalized]
            ?: return EngineResult.Err("EXTENSION_NOT_ENABLED", "Extension is not enabled: $normalized")
        val card = selected.card
            ?: return EngineResult.Err("CARD_UNAVAILABLE", "卡片未安装且 Hub 不可达：$normalized")
        if (!card.manifest.supportsAi()) {
            return EngineResult.Err("TRIGGER_DENIED", "卡片未启用 ai 触发：$normalized")
        }
        // vFlow 未配置时禁止流内运行，与 AI 直接调用保持同一闸门（trigger=flow 不走 runCardWithStatus 的 AI 闸门）
        if (isVflowCard(card.manifest.name) && !vflowConfigured()) {
            return EngineResult.Err("VFLOW_NOT_CONFIGURED", VFLOW_NOT_CONFIGURED_HINT)
        }
        return runCardWithStatus(card, args, trigger = "flow", conversationId = conversationId,
            options = CardExecutionOptions(methodAllowed = device?.let { it::methodAllowed }))
    }

    /** 内置工具输出：JSON 对象直接采用（含 error 视为失败），纯文本包成 `{"result": ...}`。 */
    private fun builtinStepResult(text: String): EngineResult {
        val value = runCatching { json.parseToJsonElement(text) as? JsonObject }
            .getOrNull()
            ?.let { jsonToMap(it) }
        if (value != null && value["error"] != null) {
            return EngineResult.Err("BUILTIN_TOOL", value["error"]?.toString().orEmpty())
        }
        return EngineResult.Ok(value ?: mapOf("result" to text))
    }

    private fun flowErrorParts(message: String, code: String = "INVALID_INPUT"): List<UIMessagePart> =
        listOf(UIMessagePart.Text(encode(mapOf("ok" to false, "error" to message, "code" to code))))

    /**
     * 内置工具：截屏 + OCR + 无障碍节点清单。
     *
     * [supportsVision] 为 true（当前模型 inputModalities 含 IMAGE）时，工具结果在文本之外
     * 额外附带压缩后的截图图片（[UIMessagePart.Image]），多模态模型可直接查看；否则只返回文本。
     */
    /**
     * 宿主专用内置工具：仅暴露卡片拿不到的自动化会话动作（看板显隐 / 屏幕状态 / root 解锁）。
     * 看屏幕与基本动作（click/tap/swipe/setText/global/open_app/wait/wake/ui_snapshot）
     * 已外置为 a11y_screen / a11y_act / a11y_visual_act 卡片，由卡片经 accessibility 桥调用。
     */
    private fun deviceActTool(device: DeviceCardScope?, actions: Set<String>): Tool = Tool(
        name = "khatkit__device_act",
        needsApproval = { args -> device != null && (args as? JsonObject)?.string("action") != "screen_state" },
        approvalTarget = device?.let { scope ->
            { args ->
                when (jsonToMap(args).str("action")?.lowercase()) {
                    "unlock", "background_start", "background_status", "background_stop" -> scope.backend ?: "unavailable"
                    else -> "host"
                }
            }
        },
        description = "仅允许 ${actions.joinToString()}。设备动作需确认。动作说明：\n" +
            "overlay_hide（临时隐藏自动化悬浮看板，duration_ms 默认 5000、范围 1000..30000，到时自动恢复；" +
            "用户授权请求会强制重新显示看板）、overlay_show（立即恢复看板显示）、" +
            "screen_state（返回物理屏幕状态）、background_start（实验功能，package_name 必填；仅支持明确提供创建/销毁虚拟屏命令的系统，原生 Android 暂不支持）、background_stop / background_status（关闭或查询会话）、" +
            "unlock（root/Shizuku 下执行 KEYCODE_WAKEUP + 上滑解锁；安全锁屏无法绕过，会返回中文说明）。\n" +
            "点击/输入/滑动/打开应用/等待/截图/节点快照等基本操作请改用 a11y_act / a11y_screen / a11y_visual_act 卡片。",
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("action", buildJsonObject {
                        put("type", "string")
                        put(
                            "enum",
                            JsonArray(
                                actions.map { JsonPrimitive(it) }
                            )
                        )
                        put("description", "要执行的宿主动作。")
                    })
                    put("package_name", buildJsonObject {
                        put("type", "string")
                        put("description", "background_start 的目标应用包名，例如 com.android.settings。")
                    })
                    put("duration_ms", buildJsonObject {
                        put("type", "integer")
                        put("description", "overlay_hide 的隐藏时长毫秒，默认 5000，范围 1000..30000。")
                    })
                },
                required = listOf("action"),
            )
        },
        execute = { args ->
            val params = jsonToMap(args)
            val action = params.str("action")?.lowercase().orEmpty()
            if (action !in HOST_DEVICE_ACTIONS) {
                listOf(UIMessagePart.Text(
                    "动作「$action」已移出内置工具。点击/输入/滑动/打开应用/等待/截图/节点快照请改用 " +
                        "a11y_act（基本动作）、a11y_screen（截图+节点）、a11y_visual_act（视觉定位+动作）卡片；" +
                        "本工具还支持 background_start / background_stop / background_status。"
                ))
            } else if (action !in actions || (device != null && action !in device.hostActions(AutomationManager.status.value != null))) {
                flowErrorParts("CAPABILITY_DISABLED", "CAPABILITY_DISABLED")
            } else {
                listOf(UIMessagePart.Text(withContext(Dispatchers.IO) { deviceAct(params, device) }))
            }
        },
    )

    private fun captureDeviceScreen(
        includeOcr: Boolean,
        includeNodes: Boolean,
        includeImage: Boolean,
    ): ScreenCapture {
        if (AutomationManager.isCancelRequested()) return ScreenCapture("已停止：用户取消了自动化")
        val bridge = AccessibilityBridgeHolder.current()
            ?: return ScreenCapture("""{"error":"无障碍服务未开启，请在系统设置中开启 KhatKit 的无障碍服务后再试"}""")
        // 会话中步骤：只更新看板，不结束会话（直接 AI 工具序列由看板空闲判定结束）
        AutomationManager.update("正在读取屏幕")
        return runCatching {
            val shot = bridge.captureScreen()
            val captured = shot.startsWith("/")
            // 多模态模型：截图成功且被请求时，额外压缩出一份可随工具结果回传的 JPEG
            val visionPath = if (includeImage && captured) compressScreenshotForVision(shot) else null
            val ocr = if (includeOcr && captured) {
                runCatching { ocrBridge.ocrText(shot) }
                    .getOrElse { """{"error":"OCR 失败：${it.message ?: it.javaClass.simpleName}"}""" }
            } else {
                null
            }
            val nodes = if (includeNodes) {
                runCatching { bridge.dumpWindow() }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val text = buildJsonObject {
                if (captured) put("screenshot", shot) else put("screenshot_error", shot)
                bridge.currentPackage()?.let { put("package", it) }
                // A4：坐标空间尺寸（bbox 用原始屏幕坐标）
                if (captured) {
                    runCatching {
                        android.graphics.BitmapFactory.decodeFile(shot)?.let { bmp ->
                            put("image_width", bmp.width)
                            put("image_height", bmp.height)
                            bmp.recycle()
                        }
                    }
                }
                ocr?.let { text ->
                    if (text.contains("\"error\"")) {
                        put("ocr_error", text)
                    } else {
                        val lines = text.lineSequence()
                            .map { it.trim().take(SCREEN_LINE_MAX) }
                            .filter { it.isNotEmpty() }
                            .take(SCREEN_LINE_LIMIT)
                            .toList()
                        put("ocr", lines.joinToString("\n"))
                    }
                }
                if (includeNodes) {
                    val lines = nodes.asSequence()
                        .mapNotNull { formatScreenNode(it) }
                        .distinct()
                        .take(SCREEN_LINE_LIMIT)
                        .map { JsonPrimitive(it) }
                        .toList()
                    put("nodes", JsonArray(lines))
                }
            }.toString()
            ScreenCapture(text, visionPath)
        }.getOrElse { ScreenCapture("""{"error":"读取屏幕失败：${it.message ?: it.javaClass.simpleName}"}""") }
    }

    /**
     * 把 PNG 截图压成适合图片输入的 JPEG：短边不超过 1080、长边不超过 1920，质量 [VISION_JPEG_QUALITY]。
     * 图片存到应用私有目录 khatkit/vision 下（不额外占用共享存储），并顺带清理过期文件；失败返回 null。
     */
    private fun compressScreenshotForVision(pngPath: String): String? = runCatching {
        val bitmap = BitmapFactory.decodeFile(pngPath) ?: return null
        val scale = minOf(
            1f,
            VISION_MAX_SHORT_EDGE.toFloat() / minOf(bitmap.width, bitmap.height).coerceAtLeast(1),
            VISION_MAX_LONG_EDGE.toFloat() / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1),
        )
        val scaled = if (scale >= 1f) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                (bitmap.height * scale).roundToInt().coerceAtLeast(1),
                true,
            )
        }
        try {
            val dir = File(rootDir, VISION_DIR_NAME).apply { mkdirs() }
            pruneVisionCache(dir)
            val output = File(dir, "screen_${System.currentTimeMillis()}.jpg")
            FileOutputStream(output).use { stream ->
                scaled.compress(Bitmap.CompressFormat.JPEG, VISION_JPEG_QUALITY, stream)
            }
            output.takeIf { it.length() > 0 }?.absolutePath
        } finally {
            if (scaled !== bitmap) scaled.recycle()
            bitmap.recycle()
        }
    }.getOrNull()

    /** 清理过期/超量的 vision 截图，避免应用私有目录无限增长。 */
    private fun pruneVisionCache(dir: File) {
        val files = dir.listFiles()?.filter { it.isFile } ?: return
        val cutoff = System.currentTimeMillis() - VISION_CACHE_TTL_MS
        files.filter { it.lastModified() < cutoff }.forEach { it.delete() }
        files.sortedByDescending { it.lastModified() }
            .drop(VISION_CACHE_MAX_FILES)
            .forEach { it.delete() }
    }

    /** device_screen 结果：给模型的文本 + 可选的多模态图片路径。 */
    private data class ScreenCapture(val text: String, val imagePath: String? = null)

    private suspend fun deviceAct(params: Map<String, Any?>, device: DeviceCardScope? = null): String {
        val action = params.str("action")?.lowercase()
            ?: return "缺少参数：action"
        // Cancellation must not prevent read-only status or resource cleanup.
        when (action) {
            "background_status" -> return BackgroundAppSessionManager.status()
            "background_stop" -> return stopBackgroundAppSession()
        }
        runCatching { TaskRoutes.resolve(settingsRepository.settingsFlow.value, ModelTaskType.UI_CONTROL) }
        if (AutomationManager.isCancelRequested()) return "已停止：用户取消了自动化"
        // 看板显隐不操作屏幕：不需要无障碍服务，也不走授权请求；screen_state 只读同理
        when (action) {
            "overlay_hide" -> {
                val duration = (params.long("duration_ms") ?: AutomationManager.DEFAULT_OVERLAY_HIDE_MS)
                    .coerceIn(1_000L, 30_000L)
                AutomationManager.hideOverlayTemporarily(duration)
                return "看板已临时隐藏，${duration}ms 后自动恢复；用户授权请求会强制显示看板"
            }

            "overlay_show" -> {
                AutomationManager.showOverlay()
                return "看板已恢复显示"
            }

            "screen_state" -> return screenStateJson()
            "ui_snapshot" -> {
                val snapshot = UiAutomationSnapshotHelper.capture()
                    ?: return """{"error":"无障碍服务未开启，请在系统设置中开启 KhatKit 的无障碍服务后再试"}"""
                return json.encodeToString(snapshot)
            }
        }
        // wake / unlock 走 tool / root / shizuku bridge，不依赖无障碍服务，但仍是设备动作走 ui_action 授权
        if (action == "wake" || action == "unlock") {
            AutomationManager.update(deviceActLabel(action, params))
            if (!requestTopLevelApproval("khatkit__device_act", "操作手机屏幕", deviceActApprovalDetail(action, params), ApprovalCategory.UI_ACTION)) {
                return "用户拒绝授权，已取消操作：$action"
            }
            return if (action == "wake") wakeScreenAction() else unlockScreenAction(device)
        }
        val bridge = AccessibilityBridgeHolder.current()
            ?: return "无障碍服务未开启，请在系统设置中开启 KhatKit 的无障碍服务后再试"
        val launchPackage = when (action) {
            "background_start" -> params.str("package_name")?.trim()
            "open_app" -> (params.str("text") ?: params.str("id"))?.trim()
            else -> null
        }
        if (launchPackage != null && appBlocklist.isBlocked(launchPackage)) {
            return appContext.getString(R.string.automation_app_blocked, launchPackage)
        }
        if (action != "background_start" && action != "open_app" && bridge.isScreenBlocked()) {
            return appContext.getString(heizige.kk.khatkit.R.string.khatkit_accessibility_blocked)
        }
        if (action == "background_start") {
            val packageName = launchPackage
                ?.takeIf { it.isNotEmpty() }
                ?: return appContext.getString(R.string.automation_background_package_required)
            AutomationManager.update(deviceActLabel(action, params))
            if (!requestTopLevelApproval(
                    "khatkit__device_act",
                    appContext.getString(R.string.automation_background_approval_title),
                    appContext.getString(R.string.automation_background_approval_detail, packageName),
                    ApprovalCategory.UI_ACTION,
                )) {
                return appContext.getString(R.string.automation_background_approval_denied)
            }
            return startBackgroundAppSession(packageName, device)
        }
        AutomationManager.update(deviceActLabel(action, params))
        val category = if (action == "open_app") {
            ApprovalCategory.APP_MANAGE
        } else {
            ApprovalCategory.UI_ACTION
        }
        if (!requestTopLevelApproval("khatkit__device_act", "操作手机屏幕", deviceActApprovalDetail(action, params), category)) {
            // 会话中步骤：拒绝只取消本步，不结束整个自动化会话
            return "用户拒绝授权，已取消操作：$action"
        }
        // 触屏 / 手势动作前确保屏幕点亮：熄灭时先唤醒一次，仍失败返回中文错误
        if (action in TOUCH_ACTIONS) {
            ensureScreenInteractive()?.let { return it }
        }
        // A4 视觉双通道：bbox 目标先解析到无障碍节点（命中节点中心误差 0，否则 bbox 中心 ≤8dp）
        val bbox = params.bbox()
        val grounding = if (bbox != null && action in TOUCH_ACTIONS) {
            resolveVisualTarget(bridge, bbox)
        } else {
            null
        }
        val traceScreenshot = runCatching { bridge.captureScreen() }.getOrNull()?.takeIf { it.startsWith("/") }
        val result = runCatching {
            when (action) {
                "click_text" -> {
                    val text = params.str("text") ?: return@runCatching "缺少参数：text"
                    val found = retryFind { if (bridge.click(mapOf("text" to text))) true else null }
                    if (found.value == true) {
                        "已点击：$text（第 ${found.attempts} 次尝试成功）"
                    } else {
                        "未找到：$text（已尝试 ${found.attempts} 次）" + findAlternativesSuffix(bridge, text)
                    }
                }

                "click_id" -> {
                    val id = params.str("id") ?: return@runCatching "缺少参数：id"
                    val found = retryFind { if (bridge.click(mapOf("viewId" to id))) true else null }
                    if (found.value == true) {
                        "已点击：$id（第 ${found.attempts} 次尝试成功）"
                    } else {
                        "未找到：$id（已尝试 ${found.attempts} 次）" + findAlternativesSuffix(bridge, id)
                    }
                }

                "tap" -> {
                    // A4：bbox 目标经双通道解析后优先用节点中心
                    val resolvedX = grounding?.x ?: params.float("x")?.toInt()
                    val resolvedY = grounding?.y ?: params.float("y")?.toInt()
                    val x = resolvedX?.toFloat() ?: return@runCatching "缺少参数：x（或 bbox）"
                    val y = resolvedY?.toFloat() ?: return@runCatching "缺少参数：y（或 bbox）"
                    val methodNote = grounding?.let { "，双通道=${it.method}，误差≤${it.errorDp}dp" } ?: ""
                    if (bridge.tap(x, y)) "已点击：($x, $y)$methodNote" else "点击失败：($x, $y)"
                }

                "swipe" -> {
                    val x1 = params.float("x") ?: return@runCatching "缺少参数：x"
                    val y1 = params.float("y") ?: return@runCatching "缺少参数：y"
                    val x2 = params.float("x2") ?: return@runCatching "缺少参数：x2"
                    val y2 = params.float("y2") ?: return@runCatching "缺少参数：y2"
                    val duration = params.long("duration_ms") ?: 300L
                    if (bridge.swipe(x1, y1, x2, y2, duration)) "已滑动：($x1,$y1) → ($x2,$y2)" else "滑动失败"
                }

                "press" -> {
                    val x = params.float("x") ?: return@runCatching "缺少参数：x"
                    val y = params.float("y") ?: return@runCatching "缺少参数：y"
                    val duration = params.long("duration_ms") ?: 600L
                    if (bridge.press(x, y, duration)) "已长按：($x, $y)" else "长按失败：($x, $y)"
                }

                "set_text" -> {
                    val text = params.str("text") ?: return@runCatching "缺少参数：text"
                    val id = params.str("id")
                    val query = id
                        ?.let { mapOf<String, Any?>("viewId" to it) }
                        ?: mapOf<String, Any?>("editable" to true)
                    val target = id ?: "首个可编辑输入框"
                    val found = retryFind { if (bridge.setText(query, text)) true else null }
                    if (found.value == true) {
                        "已输入：$text（目标：$target，第 ${found.attempts} 次尝试成功）"
                    } else {
                        "未找到输入框：$target（已尝试 ${found.attempts} 次）" +
                            findAlternativesSuffix(bridge, id ?: text)
                    }
                }

                "back", "home", "recents", "notifications" ->
                    if (bridge.globalAction(action)) "已执行：$action" else "执行失败：$action"

                "open_app" -> {
                    val pkg = launchPackage
                        ?: return@runCatching "缺少参数：text（目标应用包名）"
                    if (bridge.openApp(pkg)) "已打开：$pkg" else "打开失败：$pkg"
                }

                "wait_text" -> {
                    val text = params.str("text") ?: return@runCatching "缺少参数：text"
                    val timeout = (params.long("timeout_ms") ?: 5_000L).coerceIn(0L, 120_000L)
                    // 保持自身超时语义：总等待预算按尝试次数均分，重试间隔（400ms）另计
                    val slice = timeout / FIND_ATTEMPTS
                    val found = retryFind { bridge.waitForNode(mapOf("text" to text), slice) }
                    val node = found.value
                    if (node == null) {
                        "未找到：$text（等待 ${timeout}ms 超时，已尝试 ${found.attempts} 次）" +
                            findAlternativesSuffix(bridge, text)
                    } else {
                        buildJsonObject {
                            put("found", true)
                            put("text", node["text"]?.toString() ?: text)
                            node["bounds"]?.let { put("bounds", it.toString()) }
                            (node["centerX"] as? Number)?.let { put("centerX", it.toInt()) }
                            (node["centerY"] as? Number)?.let { put("centerY", it.toInt()) }
                        }.toString()
                    }
                }

                else -> "不支持的动作：$action"
            }
        }.getOrElse { "操作失败：${it.message ?: it.javaClass.simpleName}" }
        // A4 轨迹落盘：截图帧 + 动作 + 目标 + 结果（回放审计用）
        recordTraceStep(action, params, grounding, traceScreenshot, result, bridge.currentPackage())
        // 会话中步骤：本步结束只保留看板状态，整段 AI 工具序列由看板空闲判定结束
        return result
    }

    /** A4：把视觉 bbox 解析到无障碍节点（双通道）。 */
    private fun resolveVisualTarget(
        bridge: heizige.kk.khatkit.bridge.impl.AccessibilityBridgeImpl,
        bbox: UiBBox,
    ): VisualGrounding.Resolution {
        val candidates = runCatching { bridge.dumpWindow() }.getOrDefault(emptyList())
            .mapNotNull { raw ->
                val b = raw["bounds"] as? Map<*, *> ?: return@mapNotNull null
                fun n(key: String): Int = (b[key] as? Number)?.toInt() ?: 0
                val bounds = UiBBox(n("left"), n("top"), n("right"), n("bottom"))
                if (bounds.area <= 0) return@mapNotNull null
                VisualGrounding.NodeCandidate(
                    index = raw["index"] as? Int ?: 0,
                    viewId = raw["viewId"]?.toString().orEmpty(),
                    text = raw["text"]?.toString().orEmpty(),
                    desc = raw["desc"]?.toString().orEmpty(),
                    className = raw["className"]?.toString().orEmpty(),
                    bounds = bounds,
                    clickable = raw["clickable"] as? Boolean ?: false,
                )
            }
        return VisualGrounding.resolve(bbox, candidates)
    }

    /** A4：动作入轨迹（失败静默，不影响主流程）。 */
    private fun recordTraceStep(
        action: String,
        params: Map<String, Any?>,
        grounding: VisualGrounding.Resolution?,
        screenshot: String?,
        result: String,
        packageName: String?,
    ) {
        runCatching {
            val bboxDto = params.bbox()?.let { BBoxDto(it.left, it.top, it.right, it.bottom) }
            automationTracer.record(
                action = UiActionDto(
                    type = action.uppercase(),
                    packageName = packageName.orEmpty(),
                    viewId = grounding?.viewId.orEmpty(),
                    text = params.str("text").orEmpty(),
                    desc = grounding?.desc.orEmpty(),
                    x = grounding?.x ?: (params.float("x")?.toInt() ?: 0),
                    y = grounding?.y ?: (params.float("y")?.toInt() ?: 0),
                    x2 = params.float("x2")?.toInt() ?: 0,
                    y2 = params.float("y2")?.toInt() ?: 0,
                    direction = params.str("direction").orEmpty(),
                    inputText = params.str("text").orEmpty(),
                    durationMs = params.long("duration_ms") ?: 0L,
                    bbox = bboxDto,
                    origin = if (grounding != null) "vision" else "agent",
                ),
                screenshotBefore = screenshot,
                result = result,
                success = !result.startsWith("操作失败") && !result.startsWith("用户拒绝") && !result.contains("失败"),
                packageName = packageName,
                resolutionMethod = grounding?.method,
            )
        }
    }

    /** 熄屏保护：屏幕熄灭时调用工具 bridge 唤醒并等待一次；仍熄灭返回中文错误。 */
    private suspend fun ensureScreenInteractive(): String? {
        if (isScreenInteractive()) return null
        runCatching { ocrBridge.wakeScreen() }
        delay(WAKE_RETRY_DELAY_MS)
        return if (isScreenInteractive()) {
            null
        } else {
            "屏幕处于熄灭状态，尝试唤醒后仍未点亮，已取消操作。" +
                "请检查 KhatKit 的 WAKE_LOCK 权限，或先用 unlock 动作解锁设备。"
        }
    }

    /** 将当前用户消息中的图片附件作为工具参数上下文直接提供给模型。 */
    private fun attachedImageToolPrompt(messages: List<UIMessage>): String {
        val user = messages.lastOrNull { it.role == MessageRole.USER } ?: return ""
        return imageAttachmentPathHint(
            urls = user.parts.filterIsInstance<UIMessagePart.Image>().map { it.url },
            uploadDirectory = File(appContext.filesDir, FileFolders.UPLOAD),
        ).orEmpty()
    }

    private suspend fun startBackgroundAppSession(packageName: String, device: DeviceCardScope?): String {
        val runShell = backgroundDisplayShellRunner(device, "background_start")
            ?: return buildJsonObject {
                put("ok", false)
                put("error", appContext.getString(R.string.automation_background_shell_required))
            }.toString()
        return withContext(Dispatchers.IO) {
            BackgroundAppSessionManager.start(appContext, packageName, runShell)
        }
    }

    private suspend fun stopBackgroundAppSession(): String {
        return withContext(Dispatchers.IO) {
            BackgroundAppSessionManager.stop()
        }
    }

    private suspend fun backgroundDisplayShellRunner(device: DeviceCardScope?, action: String): ((String) -> String)? {
        val bridges = executor().bridges
        if (device != null) return { command ->
            check(action in device.hostActions(AutomationManager.status.value != null)) { "CAPABILITY_DISABLED" }
            when (device.backend) {
                "root" -> checkNotNull(bridges.rootBridge()).shell(command)
                "shizuku" -> checkNotNull(bridges.shizukuBridge()).shell(command)
                else -> error("CAPABILITY_DISABLED")
            }
        }
        bridges.rootBridge()?.let { root -> return { command -> root.shell(command) } }
        bridges.shizukuBridge()?.let { shizuku -> return { command -> shizuku.shell(command) } }
        return null
    }

    /** wake 动作：调用工具 bridge 点亮屏幕，返回唤醒结果与最新屏幕状态。 */
    private suspend fun wakeScreenAction(): String {
        val result = runCatching { ocrBridge.wakeScreen() }
            .getOrElse { "点亮屏幕失败：${it.message ?: it.javaClass.simpleName}" }
        delay(WAKE_RETRY_DELAY_MS)
        return "$result；${screenStateJson()}"
    }

    /**
     * unlock 动作：设备锁定时优先 root shell、其次 Shizuku shell，执行
     * KEYCODE_WAKEUP + 上滑（`input swipe 540 1800 540 600`）解除普通锁屏；
     * 安全锁屏（PIN / 密码 / 图案）无法用 input 绕过，返回中文说明。
     */
    private suspend fun unlockScreenAction(device: DeviceCardScope?): String {
        if (!keyguardLocked()) return "设备当前未锁定，无需解锁；${screenStateJson()}"
        val shell = backgroundDisplayShellRunner(device, "unlock")
            ?: return "设备已锁定，但未开启 root / Shizuku，无法通过 shell 唤醒并上滑解锁。" +
            "请在 KhatKit 设置中开启 Shizuku 或 root 后重试，或手动解锁屏幕。"
        val name = device?.backend ?: "root / Shizuku"
        runCatching { shell("input keyevent KEYCODE_WAKEUP") }.getOrElse { return "DEVICE_ACTION_FAILED" }
        delay(UNLOCK_STEP_DELAY_MS)
        val swipe = runCatching { shell("input swipe 540 1800 540 600") }
        delay(UNLOCK_STEP_DELAY_MS)
        return when {
            !keyguardLocked() ->
                "已通过 $name 执行 KEYCODE_WAKEUP + 上滑解锁，当前设备已解锁；${screenStateJson()}"

            keyguardSecure() ->
                "设备仍处于安全锁屏（已设置 PIN / 密码 / 图案），$name 的 input 命令无法绕过安全锁。" +
                    "请手动输入密码解锁；如需自动解锁，需先在系统设置中关闭锁屏密码。"

            else -> "已通过 $name 执行 KEYCODE_WAKEUP + 上滑（$swipe），但设备仍显示锁屏，" +
                "可能被系统安全策略拦截，请手动解锁。"
        }
    }

    /** 屏幕 / 锁屏状态（JSON，含中文描述）。 */
    private fun screenStateJson(): String {
        val interactive = isScreenInteractive()
        val locked = keyguardLocked()
        val secure = keyguardSecure()
        val text = when {
            !interactive -> "屏幕已熄灭"
            locked && secure -> "屏幕已点亮，处于安全锁屏（需要 PIN / 密码 / 图案）"
            locked -> "屏幕已点亮，处于锁屏但未设置安全密码"
            else -> "屏幕已点亮，未锁定"
        }
        return buildJsonObject {
            put("interactive", interactive)
            put("locked", locked)
            put("secure", secure)
            put("text", text)
        }.toString()
    }

    private fun powerManager(): PowerManager? =
        runCatching { appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager }.getOrNull()

    private fun keyguardManager(): KeyguardManager? =
        runCatching { appContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager }.getOrNull()

    private fun isScreenInteractive(): Boolean =
        runCatching { powerManager()?.isInteractive ?: true }.getOrDefault(true)

    private fun keyguardLocked(): Boolean =
        runCatching { keyguardManager()?.isKeyguardLocked == true }.getOrDefault(false)

    private fun keyguardSecure(): Boolean =
        runCatching { keyguardManager()?.isDeviceSecure == true }.getOrDefault(false)

    /** 授权请求里展示的动作摘要：动作 + 文本 / id / 坐标。 */
    private fun deviceActApprovalDetail(action: String, params: Map<String, Any?>): String {
        val target = when (action) {
            "background_start" -> params.str("package_name")
            "click_text", "set_text", "wait_text", "open_app" ->
                params.str("text") ?: params.str("id")
            "click_id" -> params.str("id")
            "tap", "press" -> {
                val x = params.float("x")
                val y = params.float("y")
                if (x != null && y != null) "($x, $y)" else null
            }
            "swipe" -> {
                val x1 = params.float("x")
                val y1 = params.float("y")
                val x2 = params.float("x2")
                val y2 = params.float("y2")
                if (x1 != null && y1 != null && x2 != null && y2 != null) "($x1,$y1) → ($x2,$y2)" else null
            }
            else -> null
        }
        return if (target.isNullOrBlank()) "动作：$action" else "动作：$action $target"
    }

    /** 设备动作的看板文案（中文）。 */
    private fun deviceActLabel(action: String, params: Map<String, Any?>): String = when (action) {
        "click_text" -> "正在点击「${params.str("text").orEmpty()}」"
        "click_id" -> "正在点击控件「${params.str("id").orEmpty()}」"
        "tap" -> "正在点击坐标…"
        "swipe" -> "正在滑动…"
        "press" -> "正在长按…"
        "set_text" -> "正在输入「${params.str("text").orEmpty()}」"
        "back" -> "正在返回"
        "home" -> "正在回到桌面"
        "recents" -> "正在打开最近任务"
        "notifications" -> "正在打开通知栏"
        "open_app" -> "正在打开应用「${params.str("text") ?: params.str("id").orEmpty()}」"
        "wait_text" -> "正在等待「${params.str("text").orEmpty()}」出现"
        "wake" -> "正在点亮屏幕"
        "screen_state" -> "正在读取屏幕状态"
        "background_start" -> appContext.getString(R.string.automation_background_starting, params.str("package_name").orEmpty())
        "background_stop" -> appContext.getString(R.string.automation_background_stopping)
        "background_status" -> appContext.getString(R.string.automation_background_status_label)
        "unlock" -> "正在尝试解锁屏幕"
        else -> "正在执行：$action"
    }

    override fun submitForm(values: Map<String, Any?>?) = uiHost.submitForm(values)
    override fun submitScreen(event: String, values: Map<String, Any?>) = uiHost.submitScreen(event, values)

    override fun answerConfirm(confirmed: Boolean) = uiHost.answerConfirm(confirmed)

    override fun dismissUi() = uiHost.dismiss()

    /** 本机当前具备的 bridge 能力，用于 Hub 硬过滤。 */
    suspend fun capabilities(): Set<String> = executor().bridges.availableBridges()

    /** 语义召回候选卡片（服务端 embedding）；失败时返回空表。 */
    override suspend fun searchCards(query: String, limit: Int): List<CardIndexEntry> =
        withContext(Dispatchers.IO) {
            runCatching {
                hub().search(query, capabilities(), limit).cards
            }.getOrDefault(emptyList())
        }

    /** 按需下载并安装卡片；force=true 用于更新覆盖。安装后下一次 [tools] 即可被 AI 调用。 */
    override suspend fun installCard(entry: CardIndexEntry, force: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                packages.install(entry, force)
                _cardCatalogueRevision.update { it + 1 }
                true
            }.getOrDefault(false)
        }

    /** 卸载卡片（删掉其所有版本目录）。 */
    override suspend fun uninstallCard(name: String): Boolean = withContext(Dispatchers.IO) {
        val ok = packages.uninstall(name)
        if (ok) {
            cancelScheduledCardJobs(name)
            settings.edit().remove("chat_widget.$name").remove("chat_widget_size.$name").apply()
            _cardCatalogueRevision.update { it + 1 }
        }
        ok
    }

    /** 卸载卡片：连带取消它用 `schedule` 自建的任务（含 WorkManager 队列）。 */
    fun cancelScheduledCardJobs(cardName: String) {
        val removed = CardScheduleRepository(appContext).removeAll(cardName)
        removed.forEach { job ->
            runCatching {
                WorkManager.getInstance(appContext).cancelUniqueWork(CardScheduleRepository.workName(job.jobId))
            }
        }
        runCatching { appContext.deleteDatabase("cards/$cardName.db") }
    }

    /**
     * 以 [argsJson]（JSON 对象文本）运行本卡片；供 [CardScheduleWorker] 走定时任务链路。
     * 复用 [runCardWithStatus]，因此审批、看板、计费、并发上限与事件触发一致。
     */
    suspend fun runScheduledCard(cardName: String, argsJson: String): String {
        val card = loadInstalledCards().firstOrNull { it.manifest.name == cardName }
            ?: return "卡片未安装：$cardName"
        val args = runCatching { argsJson.toPlainMap() }.getOrDefault(emptyMap())
        return when (val result = runCardWithStatus(card, args, trigger = "定时任务")) {
            is EngineResult.Ok -> (result.value["error"]?.toString() ?: "ok")
            is EngineResult.Err -> result.message
        }
    }

    /** 已安装卡片 name -> version，市场页据此显示"更新"。 */
    override suspend fun installedCardVersions(): Map<String, String> = withContext(Dispatchers.IO) {
        packages.installedVersions()
    }

    suspend fun dependencyCacheEntries(): List<DependencyCacheEntry> = withContext(Dispatchers.IO) {
        DependencyCache.list(appContext)
    }

    /**
     * 已安装卡片声明的原生依赖包：`name -> 清单里声明的版本`（按卡片顺序去重）。
     *
     * 依赖包只在**运行卡片时**才下载（`CardExecutor.ensureDependencies`），所以刚装完卡片时
     * 本机缓存是空的。[DependencyCache.list] 只报「已下载了什么」，这一条报「卡片要求了什么」，
     * 「本地」页据此把还没下载的依赖也列出来，否则用户在本机页看不到任何依赖痕迹。
     */
    suspend fun installedCardDependencies(): Map<String, List<String>> = withContext(Dispatchers.IO) {
        loadInstalledCards()
            .flatMap { it.manifest.requiredDependencies }
            .groupBy({ it.name }, { it.version })
            .mapValues { (_, versions) -> versions.distinct() }
    }

    suspend fun deleteDependency(name: String, version: String): Boolean = withContext(Dispatchers.IO) {
        DependencyCache.delete(appContext, name, version)
    }

    suspend fun clearDependencyCache(): Int = withContext(Dispatchers.IO) {
        DependencyCache.clear(appContext)
    }

    /** 已安装卡片的触发方式（name -> triggers），市场页据此显示徽标与运行入口。 */
    override suspend fun installedCardTriggers(): Map<String, List<String>> = withContext(Dispatchers.IO) {
        loadInstalledCards().associate { it.manifest.name to it.manifest.triggers }
    }

    /** 用户手动运行已安装卡片：不带参数，需要输入时由脚本自己弹 ui.form。 */
    override suspend fun runCard(name: String): CardRunResult =
        runCard(name, emptyMap(), parentRunId = null)

    override suspend fun runCard(name: String, args: Map<String, Any?>): CardRunResult =
        runCard(name, args, parentRunId = null)

    override fun startCard(name: String, onResult: (CardRunResult) -> Unit) {
        scope.launch {
            onResult(runCard(name))
        }
    }

    suspend fun runCard(
        name: String,
        args: Map<String, Any?>,
        parentRunId: String?,
        expectedVersion: String? = null,
    ): CardRunResult = withContext(Dispatchers.IO) {
        val card = loadInstalledCards().firstOrNull { it.manifest.name == name }
            ?: return@withContext CardRunResult(false, "卡片未安装：$name")
        if (expectedVersion != null && card.manifest.version != expectedVersion) {
            return@withContext CardRunResult(false, "卡片版本已变更，请重新填写参数：$name")
        }
        if (!card.manifest.supportsUser()) {
            return@withContext CardRunResult(false, "卡片未启用用户触发：$name")
        }
        when (val result = runCardWithStatus(card, args, trigger = CardRunEntity.USER_TRIGGER, parentRunId = parentRunId)) {
            is EngineResult.Ok -> {
                // 脚本约定 return { error = "..." } 表示失败，宿主侧转成错误提示
                val error = result.value["error"]?.toString()
                if (error.isNullOrBlank()) CardRunResult(true) else CardRunResult(false, error)
            }
            is EngineResult.Err -> CardRunResult(false, result.message)
        }
    }

    /** 把「会话存成卡片」生成的卡片写成本地已安装卡片。 */
    suspend fun saveGeneratedCard(card: GeneratedCard): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val dir = cache.cardDir(card.name, card.version)
            dir.mkdirs()
            File(dir, "card.json").writeText(card.manifestJson)
            File(dir, "main.js").writeText(card.scriptText)
            // 这条路不经过 CardCache.ensure()，要自己补记添加顺序，否则欢迎页里排到最后。
            cache.recordInstall(card.name)
            _cardCatalogueRevision.update { it + 1 }
            true
        }.getOrDefault(false)
    }

    // ===== KhatKitHub 套餐 / 市场（失败一律优雅降级，不抛异常）=====

    /** 本机保存的激活令牌；未激活返回 null。 */
    override fun hubToken(): String? = accountStore.token()

    /**
     * 当前套餐账户状态。[refresh] 为 true 时请求 GET /api/me；
     * 网络失败时退回缓存额度并带中文错误信息。
     */
    override suspend fun hubAccountStatus(refresh: Boolean): HubAccountStatus = withContext(Dispatchers.IO) {
        val base = HubAccountStatus(
            activated = false,
            hubBaseUrl = hubBaseUrl,
            deviceId = accountStore.deviceId(),
            deviceName = accountStore.deviceName(),
        )
        val token = accountStore.token()
        if (token.isNullOrBlank()) {
            return@withContext base.copy(message = "未激活套餐，可继续使用免费卡片与本地功能")
        }
        if (!refresh) {
            val cached = accountStore.cachedAccount()
            return@withContext base.copy(
                activated = true,
                plan = cached.plan,
                aiTokensRemaining = cached.aiTokensRemaining,
                toolCallsRemaining = cached.toolCallsRemaining,
                expiresAt = cached.expiresAt,
            )
        }
        val result = runCatching { hub().me(token) }.getOrNull()
        if (result?.ok == true) {
            accountStore.cacheAccount(result.info)
            return@withContext base.copy(
                activated = true,
                plan = result.info.plan,
                aiTokensRemaining = result.info.aiTokensRemaining,
                toolCallsRemaining = result.info.toolCallsRemaining,
                expiresAt = result.info.expiresAt,
            )
        }
        val cached = accountStore.cachedAccount()
        base.copy(
            activated = true,
            plan = cached.plan,
            aiTokensRemaining = cached.aiTokensRemaining,
            toolCallsRemaining = cached.toolCallsRemaining,
            expiresAt = cached.expiresAt,
            message = result?.message ?: "无法连接 Hub，展示缓存额度",
        )
    }

    /** 激活套餐：保存 Hub 地址与令牌，随后尝试拉取额度（失败只影响额度展示）。 */
    override suspend fun activateHub(token: String, hubBaseUrl: String): HubAccountStatus =
        withContext(Dispatchers.IO) {
            val trimmed = token.trim()
            if (trimmed.isBlank()) {
                return@withContext HubAccountStatus(
                    hubBaseUrl = this@KhatKitToolProvider.hubBaseUrl,
                    deviceId = accountStore.deviceId(),
                    deviceName = accountStore.deviceName(),
                    message = "请输入激活令牌",
                )
            }
            val base = hubBaseUrl.trim().ifBlank { DEFAULT_HUB_BASE_URL }
            this@KhatKitToolProvider.hubBaseUrl = base
            applySettings()
            val activation = runCatching {
                hub().activate(
                    base,
                    HubActivateRequest(
                        token = trimmed,
                        deviceId = accountStore.deviceId(),
                        deviceName = accountStore.deviceName(),
                    ),
                )
            }.getOrElse {
                return@withContext HubAccountStatus(
                    hubBaseUrl = base,
                    deviceId = accountStore.deviceId(),
                    deviceName = accountStore.deviceName(),
                    message = "无法连接 Hub：${it.message ?: it.javaClass.simpleName}",
                )
            }
            if (!activation.ok) {
                return@withContext HubAccountStatus(
                    hubBaseUrl = base,
                    deviceId = accountStore.deviceId(),
                    deviceName = accountStore.deviceName(),
                    message = activation.message.ifBlank { "激活失败，请检查令牌是否有效" },
                )
            }
            accountStore.saveActivation(activation.token, activation.sessionKey)
            accountStore.cacheAccount(activation.account)
            val refreshed = runCatching { hub().me(activation.token) }.getOrNull()
            if (refreshed?.ok == true) accountStore.cacheAccount(refreshed.info)
            val cached = accountStore.cachedAccount()
            HubAccountStatus(
                activated = true,
                hubBaseUrl = base,
                deviceId = accountStore.deviceId(),
                deviceName = accountStore.deviceName(),
                plan = cached.plan,
                aiTokensRemaining = cached.aiTokensRemaining,
                toolCallsRemaining = cached.toolCallsRemaining,
                expiresAt = cached.expiresAt,
                message = activation.message,
            )
        }

    /** 清除本机激活信息。 */
    override suspend fun clearHubActivation(): HubAccountStatus = withContext(Dispatchers.IO) {
        accountStore.clear()
        HubAccountStatus(
            activated = false,
            hubBaseUrl = hubBaseUrl,
            deviceId = accountStore.deviceId(),
            deviceName = accountStore.deviceName(),
            message = "已清除本机激活信息",
        )
    }

    /** 市场卡片详情（价格 / 协议 / 优选 / 票数）；Hub 不可达返回空表。 */
    override suspend fun hubMarketCards(): List<HubCardMarketInfo> = withContext(Dispatchers.IO) {
        runCatching { hub().listCards(accountStore.token()) }.getOrNull()
            ?.takeIf { it.ok }?.cards.orEmpty()
    }

    /** 资源市场目录（技能合集 / MCP 服务 / 合集包）；老 Hub 没有该接口时返回空表。 */
    override suspend fun hubResources(kind: String?): List<HubResourceEntry> = withContext(Dispatchers.IO) {
        runCatching { hub().fetchResourceIndex(kind) }.getOrNull()?.resources.orEmpty()
    }

    /** 下载资源内容包；失败（含 404）返回 null，由调用方给用户提示。 */
    override suspend fun downloadHubResource(slug: String): HubResourcePackage? = withContext(Dispatchers.IO) {
        runCatching { hub().downloadResource(slug) }.getOrNull()
    }

    /** 发布已安装卡片到 Hub（价格入参为元，上传时转成分）。 */
    override suspend fun publishCard(
        name: String,
        license: String,
        price: Double,
        changelog: String,
    ): HubActionResult = withContext(Dispatchers.IO) {
        val token = accountStore.token()
            ?: return@withContext HubActionResult(false, "请先在「设置 → 套餐激活」中激活套餐")
        val card = loadInstalledCards().firstOrNull { it.manifest.name == name }
            ?: return@withContext HubActionResult(false, "本机未安装卡片：$name")
        val manifest = card.manifest
        runCatching {
            val publishLicense = license.ifBlank { manifest.license }.ifBlank { "MIT" }
            val artifact = CardPublicationHelper.prepare(card, manifest.version, publishLicense)
            hub().publishCard(
                token,
                HubCardPublishRequest(
                    name = manifest.name,
                    version = manifest.version,
                    description = manifest.description,
                    script = card.scriptText,
                    manifestJson = artifact.first,
                    pricePerCall = (price.coerceAtLeast(0.0) * 100).roundToLong(),
                    license = publishLicense,
                    changelog = changelog,
                    artifactBase64 = artifact.second,
                ),
            )
        }.getOrElse { HubActionResult(false, "发布失败：${it.message ?: it.javaClass.simpleName}") }
            .let { it.copy(message = it.message.ifBlank { if (it.ok) "已发布到 Hub：$name" else "发布失败" }) }
    }

    /** 提交改进：把本机卡片作为 fork 上传，带父版本、新版本号与更新说明。 */
    override suspend fun forkCard(
        name: String,
        parentVersion: String,
        changelog: String,
        newVersion: String,
    ): HubActionResult = withContext(Dispatchers.IO) {
        val token = accountStore.token()
            ?: return@withContext HubActionResult(false, "请先在「设置 → 套餐激活」中激活套餐")
        val card = loadInstalledCards().firstOrNull { it.manifest.name == name }
            ?: return@withContext HubActionResult(false, "本机未安装卡片：$name")
        val manifest = card.manifest
        runCatching {
            val nextVersion = newVersion.trim().ifBlank { bumpPatchVersion(manifest.version) }
            val publishLicense = manifest.license.ifBlank { "MIT" }
            val artifact = CardPublicationHelper.prepare(card, nextVersion, publishLicense)
            hub().forkCard(
                token,
                name,
                HubCardForkRequest(
                    parentVersion = parentVersion.ifBlank { manifest.version },
                    version = nextVersion,
                    description = manifest.description,
                    script = card.scriptText,
                    manifestJson = artifact.first,
                    pricePerCall = ((manifest.pricing?.price ?: 0.0).coerceAtLeast(0.0) * 100).roundToLong(),
                    license = publishLicense,
                    changelog = changelog,
                    artifactBase64 = artifact.second,
                ),
            )
        }.getOrElse { HubActionResult(false, "提交改进失败：${it.message ?: it.javaClass.simpleName}") }
            .let { it.copy(message = it.message.ifBlank { if (it.ok) "已提交改进：$name" else "提交改进失败" }) }
    }

    /** 新版本号默认按补丁位 +1（1.2.3 -> 1.2.4），解析失败则在末尾追加 .1。 */
    private fun bumpPatchVersion(version: String): String {
        val parts = version.trim().split('.')
        if (parts.size >= 3) {
            val patch = parts[2].toIntOrNull()
            if (patch != null) return "${parts[0]}.${parts[1]}.${patch + 1}"
        }
        return if (version.isBlank()) "1.0.0" else "$version.1"
    }

    /** 给市场卡片投票。 */
    override suspend fun voteCard(name: String): HubActionResult = withContext(Dispatchers.IO) {
        val token = accountStore.token()
            ?: return@withContext HubActionResult(false, "请先在「设置 → 套餐激活」中激活套餐")
        runCatching { hub().voteCard(token, name) }
            .getOrElse { HubActionResult(false, "投票失败：${it.message ?: it.javaClass.simpleName}") }
            .let { it.copy(message = it.message.ifBlank { if (it.ok) "已投票：$name" else "投票失败" }) }
    }

    /** 该卡片存了哪些密钥（设计文档 7.4：可展示、可撤销）。 */
    override fun listCardSecrets(cardName: String): List<String> =
        FileStoreBridge(appContext, cardName).secretList()

    override fun removeCardSecret(cardName: String, key: String) {
        FileStoreBridge(appContext, cardName).secretRemove(key)
    }

    /** CLI gets selected implementations only. Never expose tools(), run_flow or a generic run-by-name bridge. */
    internal suspend fun cliCards() = withContext(Dispatchers.IO) {
        aiCatalogue.snapshot(false, null).mapNotNull { spec ->
            val card = spec.card ?: return@mapNotNull null
            if (spec.name in setOf("install_card", "search_cards", "read_card_result") || isVflowCard(spec.name) && !vflowConfigured())
                return@mapNotNull null
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            digest.update(Json.encodeToString(card.manifest).toByteArray())
            digest.update(card.scriptText.toByteArray())
            digest.update(card.wasmManifestJson.orEmpty().toByteArray())
            card.wasmBytes?.let { digest.update(it) }
            val pin = digest.digest().joinToString("") { "%02x".format(it) }
            CliCardChoice(pin, spec, McpToolDescriptor("khatkit__${spec.name}",
                spec.descriptionText(), inputSchemaJson(spec.inputSchema())))
        }
    }

    internal suspend fun cliSearch(query: String, allowed: Set<String>, cloud: Boolean) = withContext(Dispatchers.IO) {
        val installed = loadInstalledCards().mapTo(hashSetOf()) { it.manifest.name }
        val specs = aiCatalogue.search(query, false, CLOUD_SEARCH_LIMIT, cloud, null,
            allowed = { it !in installed || it in allowed }) { key ->
            withTimeoutOrNull(INDEX_FETCH_TIMEOUT_MS) {
                hub().search(key, capabilities(), INDEX_FETCH_LIMIT).cards
            }.orEmpty()
        }
        val prices = if (cloud && specs.any { it.entry != null }) withTimeoutOrNull(INDEX_FETCH_TIMEOUT_MS) {
            hubMarketCards().associate { it.name to it.priceCents }
        }.orEmpty() else emptyMap()
        buildJsonObject {
            put("cards", JsonArray(specs.map { spec ->
                val local = spec.card?.manifest
                val remote = spec.entry
                buildJsonObject {
                    put("name", spec.name)
                    put("installed", local != null)
                    put("version", local?.version ?: remote?.version)
                    put("hash", remote?.hash)
                    put("description", spec.descriptionText())
                    put("parameters", inputSchemaJson(spec.inputSchema()))
                    put("dependencies", Json.parseToJsonElement(Json.encodeToString(
                        local?.requires?.dependencies ?: remote?.dependencies.orEmpty())))
                    put("bridges", JsonArray((local?.requiredBridges ?: remote?.bridges.orEmpty()).map(::JsonPrimitive)))
                    put("permissions", local?.let { Json.parseToJsonElement(Json.encodeToString(it.permissions)) } ?: JsonNull)
                    put("privilege", local?.privilege ?: remote?.privilege)
                    put("price", local?.pricing?.let { "${it.price} ${it.currency}" })
                    put("priceCents", prices[spec.name])
                }
            }))
        }
    }

    internal suspend fun cliInstall(arguments: JsonObject): McpToolResult {
        installTool(null).execute(arguments)
        return McpToolResult("""{"installed":true,"executed":false,"requiresNewGrant":true}""")
    }

    internal suspend fun cliRun(name: String, pin: String, args: JsonObject, workspace: CardWorkspace): McpToolResult {
        val choice = cliCards().singleOrNull { it.spec.name == name && it.pin == pin }
            ?: return McpToolResult("""{"error":"CARD_GRANT_STALE"}""", true)
        val parts = choice.spec.toTool(null, workspace).execute(args)
        val output = parts.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
        val json = runCatching { Json.parseToJsonElement(output) as? JsonObject }.getOrNull()
        return McpToolResult(output, json?.get("error")?.let { it != JsonNull } == true)
    }

    internal data class CliCardChoice(val pin: String, val spec: AiCardSpec, val descriptor: McpToolDescriptor)

    /** MCP 出口：已安装卡片 → MCP tool 描述。 */
    suspend fun mcpToolDescriptors(): List<McpToolDescriptor> = withContext(Dispatchers.IO) {
        tools().map { tool ->
            McpToolDescriptor(
                name = tool.name,
                description = tool.description,
                inputSchema = inputSchemaJson(tool.parameters()),
            )
        }
    }

    /** MCP 出口：执行卡片并把文本结果收敛成 MCP content。 */
    suspend fun callMcpTool(name: String, arguments: JsonObject): McpToolResult =
        withContext(Dispatchers.IO) {
            val tool = tools().firstOrNull { it.name == name }
                ?: return@withContext McpToolResult("unknown tool: $name", isError = true)
            runCatching {
                val parts = tool.execute(arguments)
                McpToolResult(parts.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text })
            }.getOrElse { McpToolResult(it.message ?: "tool call failed", isError = true) }
        }

    private fun inputSchemaJson(schema: InputSchema?): JsonObject = when (schema) {
        is InputSchema.Obj -> buildJsonObject {
            put("type", "object")
            put("properties", schema.properties)
            schema.required?.let { required ->
                put("required", JsonArray(required.map { JsonPrimitive(it) }))
            }
        }

        null -> buildJsonObject { put("type", "object") }
    }

    private fun hub(): HubClient =
        hubClient ?: synchronized(this) {
            hubClient ?: HubClient(
                baseUrl = hubBaseUrl,
                downloadBridgeProvider = { executor?.bridges?.downloadBridge() },
                messageResolver = { it.localizedMessage(appContext) },
            ).also { hubClient = it }
        }

    /**
     * 已安装卡片，**按添加顺序**排列（顺序口径在 [CardCache.installedCards] 里）。
     *
     * 欢迎页小组件、AI 的工具候选、市场页「已安装」都吃这一份，所以顺序只能有一处定义：
     * `installedVersions()` 是目录列举出来的 map，ext4 上是哈希序，卡片更新一次换个 inode
     * 就会整体跳位。
     */
    private fun loadInstalledCards(): List<LoadedCard> = packages.installedCards()

    companion object {
        /** 卡片 Hub 默认指向 KodeHeadServer；可在卡片市场设置里改。 */
        const val DEFAULT_HUB_BASE_URL = "https://heizige.top"
        private const val KEY_HUB_URL = "hub_base_url"
        private const val KEY_ENABLE_ROOT = "enable_root"
        private const val KEY_DOWNLOAD_CONCURRENCY = "download_concurrency"
        private const val KEY_RECEIVE_BETA = "receive_beta"
        private const val KEY_ENABLE_BLUR = "enable_blur"
        private const val KEY_HANDS_OFF = "hands_off_mode"

        /** 日志 TAG（套餐计量 / 上报降级）。 */
        const val TAG = "KhatKitTools"

        /** 索引缓存有效期：5 分钟内不重复拉取 */
        private const val INDEX_TTL_MS = 5 * 60 * 1000L

        /** Hub 索引拉取上限 */
        private const val INDEX_FETCH_LIMIT = 100

        /** search_cloud_cards 返回上限 */
        private const val CLOUD_SEARCH_LIMIT = 40

        /** Hub 索引拉取超时：超时沿用旧缓存，不阻塞生成 */
        private const val INDEX_FETCH_TIMEOUT_MS = 3_000L

        /** 工具授权请求限时：超时按失败开放处理，不拖慢卡片启动 */
        private const val METERING_TIMEOUT_MS = 4_000L

        /** vFlow 联动卡片：用户手动运行 vflow_list_workflows 完成配置前，不对 AI 暴露、也不允许 AI 运行。 */
        private const val VFLOW_CARD_PREFIX = "vflow_"
        private const val VFLOW_LIST_CARD = "vflow_list_workflows"
        private const val VFLOW_NOT_CONFIGURED_HINT =
            "vFlow 未配置：请用户在卡片市场手动运行 vflow_list_workflows 填写地址与 Token 后，AI 才能调用 vFlow。"
    }
}

/** 屏幕工具输出上限：OCR 行数 / 节点行数 / 单行字符数 */
private const val SCREEN_LINE_LIMIT = 120
private const val SCREEN_LINE_MAX = 300

/** device_screen 多模态截图：短边/长边上限、JPEG 质量与私有目录缓存策略 */
private const val VISION_MAX_SHORT_EDGE = 1080
private const val VISION_MAX_LONG_EDGE = 1920
private const val VISION_JPEG_QUALITY = 80
private const val VISION_DIR_NAME = "vision"
private const val VISION_CACHE_TTL_MS = 7 * 24 * 60 * 60 * 1000L
private const val VISION_CACHE_MAX_FILES = 40

/** 流（Flow）步骤数上限：避免模型拼出超长流程拖垮会话。 */
private const val FLOW_MAX_STEPS = 20

internal fun DeviceCardScope.flowTarget(args: JsonElement, cards: Map<String, CardToolSpec>, json: Json): String {
    val steps = jsonToMap(args).str("steps")?.let { parseFlowSpec(it, json = json) }?.steps
        ?.takeIf { it.size in 1..FLOW_MAX_STEPS } ?: return "invalid"
    val names = steps.map { it.card.removePrefix("khatkit__").trim() }.distinct()
    return names.joinToString(":") { name -> cards[name]?.card?.let(::cardTarget) ?: "missing" }
}

/**
 * 递归扫描/编码的最大深度：卡片结果理论上来自 JSON 是树状的，但桥对象或异常数据
 * 一旦自引用（cycle），[fromElement] / [resolveFlowValue] / [toElement] 会无限递归。
 * 超过上限即停止并降级为占位文本，保证任何输入都能终止。
 */
private const val MAX_RECURSION_DEPTH = 32

/** 迟到 UI 提交的续跑有效期：超过就不再重跑（避免几分钟前关掉的弹层突然再触发一次生成）。 */
private const val PENDING_INTERACTION_TTL_MS = 15 * 60 * 1000L

/**
 * 触发来源 → 默认运行期 UI 策略（`docs/lua-card-development.md` §3.5）。
 *
 * 有人看着的入口（AI 工具调用、用户手动运行、聊天小组件）允许弹层；
 * 无人值守的入口（定时任务、事件触发、flow 子步骤）一律 HEADLESS，
 * 否则脚本里一句 `ui.form` 会把后台线程挂到超时。
 */
internal fun defaultUiModeForTrigger(trigger: String): UiMode = when (trigger) {
    "AI", "用户", "聊天小组件" -> UiMode.INTERACTIVE
    else -> UiMode.HEADLESS
}
private const val RECURSION_PLACEHOLDER = "[嵌套过深]"

/** device_act 触屏 / 手势动作（执行前需确认屏幕点亮） */
private val TOUCH_ACTIONS = setOf("click_text", "click_id", "tap", "swipe", "press", "set_text")

/** 宿主专用内置动作：看板显隐 / 屏幕状态 / root 解锁。其余动作已外置为 a11y_* 卡片。 */
private val HOST_DEVICE_ACTIONS = setOf("overlay_hide", "overlay_show", "screen_state", "unlock", "background_start", "background_stop", "background_status")

/** 查找失败重试：等待 400ms，最多 2 次（共 3 次尝试） */
private const val FIND_MAX_RETRIES = 2
private const val FIND_RETRY_DELAY_MS = 400L
private const val FIND_ATTEMPTS = FIND_MAX_RETRIES + 1

/** 唤醒屏幕后的等待 / unlock 两步 shell 之间的等待 */
private const val WAKE_RETRY_DELAY_MS = 400L
private const val UNLOCK_STEP_DELAY_MS = 350L

/** 相似候选节点输出上限（条数与总字符数） */
private const val ALTERNATIVE_LIMIT = 5
private const val ALTERNATIVE_MAX_CHARS = 1200

/** 查找结果：value 为 null 表示最终未找到，attempts 为总尝试次数。 */
private data class FindAttempt<T>(val value: T?, val attempts: Int)

/**
 * 首次失败后等待约 400ms 重试，最多 [FIND_MAX_RETRIES] 次。
 * click_text / click_id / set_text / wait_text 的「找不到就重试」共用。
 */
private suspend fun <T : Any> retryFind(
    maxRetries: Int = FIND_MAX_RETRIES,
    delayMs: Long = FIND_RETRY_DELAY_MS,
    find: suspend () -> T?,
): FindAttempt<T> {
    var value = find()
    var attempts = 1
    while (value == null && attempts <= maxRetries) {
        delay(delayMs)
        value = find()
        attempts++
    }
    return FindAttempt(value, attempts)
}

/** 找不到目标时从当前窗口挑相似节点给模型纠偏；无候选返回中文说明。 */
private fun findAlternativesSuffix(bridge: AccessibilityBridge, query: String): String {
    val nodes = runCatching { bridge.dumpWindow() }.getOrDefault(emptyList())
    val hint = buildFindAlternatives(nodes, query)
        ?: return "\n（当前窗口没有可参考的相近节点，可先用 device_screen 查看屏幕）"
    return "\n相近候选（可改用 click_id 或 tap 坐标）：\n$hint"
}

/** 候选节点排序依据：命中查询优先，其次文本更短、相似度更高。 */
private data class ScoredNode(
    val node: Map<String, Any?>,
    val contains: Boolean,
    val similarity: Double,
    val length: Int,
)

/** 从当前窗口节点里取与 query 最相近的 top 5，格式化为中文多行提示；无候选返回 null。 */
private fun buildFindAlternatives(nodes: List<Map<String, Any?>>, query: String): String? {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return null
    val scored = nodes.mapNotNull { node ->
        val text = node["text"]?.toString()?.trim().orEmpty()
        val desc = node["desc"]?.toString()?.trim().orEmpty()
        val viewId = node["viewId"]?.toString()?.substringAfterLast('/').orEmpty()
        if (text.isBlank() && desc.isBlank() && viewId.isBlank()) return@mapNotNull null
        val hay = listOf(text, desc, viewId).joinToString(" ").lowercase()
        ScoredNode(
            node = node,
            contains = hay.contains(q),
            similarity = maxOf(
                textSimilarity(text.lowercase(), q),
                textSimilarity(desc.lowercase(), q),
                textSimilarity(viewId.lowercase(), q),
            ),
            length = text.ifBlank { desc.ifBlank { viewId } }.length,
        )
    }.sortedWith(
        compareByDescending<ScoredNode> { it.contains }
            .thenBy { it.length }
            .thenByDescending { it.similarity }
    )
    if (scored.isEmpty()) return null
    val lines = scored.take(ALTERNATIVE_LIMIT).mapIndexedNotNull { index, item ->
        formatAlternativeNode(index + 1, item.node)
    }
    if (lines.isEmpty()) return null
    return lines.joinToString("\n").take(ALTERNATIVE_MAX_CHARS)
}

/** 候选行：`序号. 文本/描述 [类名] (bounds) @中心X,中心Y click,edit`。 */
private fun formatAlternativeNode(index: Int, node: Map<String, Any?>): String? {
    val text = node["text"]?.toString()?.trim().orEmpty()
    val desc = node["desc"]?.toString()?.trim().orEmpty()
    val viewId = node["viewId"]?.toString()?.substringAfterLast('/').orEmpty()
    val label = when {
        text.isNotBlank() && desc.isNotBlank() && desc != text -> "$text | $desc"
        text.isNotBlank() -> text
        desc.isNotBlank() -> desc
        viewId.isNotBlank() -> viewId
        else -> return null
    }
    val className = node["className"]?.toString()?.substringAfterLast('.')
        ?.takeIf { it.isNotBlank() } ?: "?"
    val bounds = node["bounds"]?.toString().orEmpty()
    val centerX = (node["centerX"] as? Number)?.toInt()
    val centerY = (node["centerY"] as? Number)?.toInt()
    val flags = buildList {
        if (node["clickable"] == true) add("click")
        if (node["editable"] == true) add("edit")
    }
    return buildString {
        append(index).append(". ").append(label)
        append(" [").append(className).append(']')
        if (bounds.isNotBlank()) append(" (").append(bounds).append(')')
        if (centerX != null && centerY != null) append(" @").append(centerX).append(',').append(centerY)
        if (flags.isNotEmpty()) append(' ').append(flags.joinToString(","))
    }.take(SCREEN_LINE_MAX)
}

/** 简单文本相似度：相等 1.0，否则按二元组 Jaccard 计算（单字符退化为字符集合）。 */
private fun textSimilarity(a: String, b: String): Double {
    if (a.isEmpty() || b.isEmpty()) return 0.0
    if (a == b) return 1.0
    if (a.length < 2 || b.length < 2) {
        val ac = a.toSet()
        val bc = b.toSet()
        val union = ac.union(bc).size
        return if (union == 0) 0.0 else ac.intersect(bc).size.toDouble() / union
    }
    val ab = a.windowed(2).toSet()
    val bb = b.windowed(2).toSet()
    val inter = ab.count { it in bb }
    val union = ab.size + bb.size - inter
    return if (union == 0) 0.0 else inter.toDouble() / union
}

private fun formatScreenNode(node: Map<String, Any?>): String? {
    val text = node["text"]?.toString()?.takeIf { it.isNotBlank() }
    val desc = node["desc"]?.toString()?.takeIf { it.isNotBlank() && it != text }
    val viewId = node["viewId"]?.toString()?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    val clickable = node["clickable"] == true
    val editable = node["editable"] == true
    if (text == null && desc == null && viewId == null && !clickable && !editable) return null
    val className = node["className"]?.toString()?.substringAfterLast('.')?.takeIf { it.isNotBlank() }
    val bounds = node["bounds"]?.toString().orEmpty()
    val centerX = (node["centerX"] as? Number)?.toInt()
    val centerY = (node["centerY"] as? Number)?.toInt()
    return buildString {
        text?.let { append(it) }
        desc?.let { if (isNotEmpty()) append(" | "); append(it) }
        viewId?.let { if (isNotEmpty()) append(" | "); append('#').append(it) }
        append(" [").append(className ?: "?").append(']')
        append(" (").append(bounds).append(')')
        if (centerX != null && centerY != null) append(" @").append(centerX).append(',').append(centerY)
        val flags = buildList {
            if (clickable) add("click")
            if (editable) add("edit")
            if (node["scrollable"] == true) add("scroll")
            if (node["longClickable"] == true) add("long")
        }
        if (flags.isNotEmpty()) append(' ').append(flags.joinToString(","))
    }.take(SCREEN_LINE_MAX)
}

private fun Map<String, Any?>.str(key: String): String? =
    (this[key] as? String)?.trim()?.takeIf { it.isNotEmpty() }

private fun Map<String, Any?>.bool(key: String, default: Boolean): Boolean =
    this[key] as? Boolean ?: default

private fun Map<String, Any?>.float(key: String): Float? = when (val value = this[key]) {
    is Number -> value.toFloat()
    is String -> value.toFloatOrNull()
    else -> null
}

private fun Map<String, Any?>.long(key: String): Long? = when (val value = this[key]) {
    is Number -> value.toLong()
    is String -> value.toLongOrNull()
    else -> null
}

/** A4：解析 `bbox` 参数 {"left","top","right","bottom"} 为 [UiBBox]。 */
private fun Map<String, Any?>.bbox(): UiBBox? {
    val raw = this["bbox"] as? Map<*, *> ?: return null
    fun n(key: String): Int = when (val v = raw[key]) {
        is Number -> v.toInt()
        is String -> v.toIntOrNull() ?: 0
        else -> 0
    }
    val b = UiBBox(n("left"), n("top"), n("right"), n("bottom"))
    return b.takeIf { it.area > 0 }
}

internal fun jsonToMap(element: JsonElement): Map<String, Any?> =
    (element as? JsonObject)?.mapValues { fromElement(it.value) } ?: emptyMap()

private fun fromElement(element: JsonElement, depth: Int = 0): Any? = when (element) {
    JsonNull -> null
    is JsonPrimitive -> when {
        element.isString -> element.content
        element.content == "true" || element.content == "false" -> element.content.toBoolean()
        element.content.contains('.') -> element.content.toDoubleOrNull()
        else -> element.content.toLongOrNull() ?: element.content
    }
    is JsonArray -> if (depth >= MAX_RECURSION_DEPTH) {
        RECURSION_PLACEHOLDER
    } else {
        element.map { fromElement(it, depth + 1) }
    }
    is JsonObject -> if (depth >= MAX_RECURSION_DEPTH) {
        RECURSION_PLACEHOLDER
    } else {
        element.mapValues { fromElement(it.value, depth + 1) }
    }
}

/** 流（Flow）单步定义：卡片名 + 参数 + 失败是否继续。 */
internal data class FlowStepSpec(
    val card: String,
    val args: Map<String, Any?> = emptyMap(),
    val continueOnError: Boolean = false,
)

/** 流定义：有序步骤 + 任一步失败是否停止。 */
internal data class FlowSpec(
    val steps: List<FlowStepSpec>,
    val stopOnError: Boolean = true,
)

/**
 * 解析 `khatkit__run_flow` 的 steps JSON 数组字符串；非法 JSON 返回 null，
 * 缺少 card 的元素按无效跳过（解析结果可能为空列表，由调用方拒绝）。
 */
internal fun parseFlowSpec(stepsJson: String, stopOnError: Boolean = true, json: Json = Json): FlowSpec? {
    val array = runCatching { json.parseToJsonElement(stepsJson) }.getOrNull() as? JsonArray ?: return null
    val steps = array.mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        val card = (obj["card"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        if (card.isEmpty()) return@mapNotNull null
        val args = (obj["args"] as? JsonObject)?.let { jsonToMap(it) } ?: emptyMap()
        val continueOnError = (obj["continue_on_error"] as? JsonPrimitive)?.booleanOrNull ?: false
        FlowStepSpec(card = card, args = args, continueOnError = continueOnError)
    }
    return FlowSpec(steps, stopOnError)
}

/**
 * 占位符：`${steps[i].path}`，i 为从 0 开始的步序号，path 用 `.` 分隔、支持 `outputs[0]` 下标。
 * 结果里 `result` 前缀可省略/可跳过，例如 `${steps[0].result.path}` 与 `${steps[0].path}` 等价。
 *
 * 注意：结尾的 `}` 必须转义成 `\}`。Android 用的 ICU 正则把未转义的 `}` 当语法错误，
 * 一旦在静态初始化里抛 [java.util.regex.PatternSyntaxException]，整个 KhatKitToolsKt
 * 文件门面会退化为 NoClassDefFoundError，所有消息生成都会失败；JVM 则比较宽松，
 * 所以单测必须显式断言这个约束（见 FlowSpecTest）。
 */
internal val FLOW_PLACEHOLDER = Regex("""\$\{steps\[(\d+)\]\.([^}]+)\}""")

/** 递归替换参数里的占位符：字符串整值保留原类型，内嵌字符串用 [renderFlowValue] 渲染，map/list 递归。 */
internal fun resolveFlowArgs(args: Map<String, Any?>, steps: List<Map<String, Any?>>): Map<String, Any?> =
    args.mapValues { (_, value) -> resolveFlowValue(value, steps) }

/** 递归替换单个参数值的占位符；超过 [MAX_RECURSION_DEPTH] 的嵌套（含自引用）降级为占位文本。 */
internal fun resolveFlowValue(
    value: Any?,
    steps: List<Map<String, Any?>>,
    depth: Int = 0,
): Any? = when {
    value is String -> resolveFlowString(value, steps)
    value is Map<*, *> -> if (depth >= MAX_RECURSION_DEPTH) {
        RECURSION_PLACEHOLDER
    } else {
        value.entries.associate { (key, item) -> key.toString() to resolveFlowValue(item, steps, depth + 1) }
    }
    value is List<*> -> if (depth >= MAX_RECURSION_DEPTH) {
        RECURSION_PLACEHOLDER
    } else {
        value.map { resolveFlowValue(it, steps, depth + 1) }
    }
    else -> value
}

/**
 * 字符串占位符替换：整个字符串只含一个占位符时返回解析结果的原始类型（map 不序列化）；
 * 内嵌在更长文本里时用 [renderFlowValue] 渲染，未解析到的占位符整值为 null、内嵌为空串。
 *
 * 只做单趟替换：替换结果里的 `${...}` 文本不会再被解析（[Regex.replace] 只扫描原串），
 * 因此 `${steps[0].x}` 的值即使本身长得像占位符也不会自引用死循环。
 */
internal fun resolveFlowString(text: String, steps: List<Map<String, Any?>>): Any? {
    FLOW_PLACEHOLDER.matchEntire(text)?.let { match ->
        return lookupFlowPath(steps, match.groupValues[1].toIntOrNull() ?: -1, match.groupValues[2])
    }
    if (!text.contains("\${steps[")) return text
    return FLOW_PLACEHOLDER.replace(text) { match ->
        val resolved = lookupFlowPath(steps, match.groupValues[1].toIntOrNull() ?: -1, match.groupValues[2])
        if (resolved == null) "" else renderFlowValue(resolved)
    }
}

/** 按路径从某一步的结果 map 里取值：map 用键、list 用数字下标，任一段缺失返回 null。 */
internal fun lookupFlowPath(steps: List<Map<String, Any?>>, stepIndex: Int, path: String): Any? {
    val root = steps.getOrNull(stepIndex) ?: return null
    val parts = path.replace('[', '.').replace(']', '.').split('.').filter { it.isNotBlank() }
    if (parts.isEmpty()) return null
    val tokens = if (parts.first() == "result") parts.drop(1) else parts
    var current: Any? = root
    for (token in tokens) {
        current = when (val node = current) {
            is Map<*, *> -> node[token]
            is List<*> -> token.toIntOrNull()?.let { node.getOrNull(it) }
            else -> null
        }
        if (current == null) return null
    }
    return current
}

/** 内嵌占位符渲染：字符串原样，map/list 及其他类型序列化为 JSON 文本。 */
internal fun renderFlowValue(value: Any?): String = when (value) {
    null -> ""
    is String -> value
    else -> encode(value)
}

/** Only the exact top-level tool may reuse the chat review consumed by GenerationLoop. */
private suspend fun requestTopLevelApproval(
    tool: String, title: String, detail: String, category: ApprovalCategory, grantSession: Boolean = true,
): Boolean {
    val scope = kotlinx.coroutines.currentCoroutineContext()[heizige.kk.khatkit.bridge.CardCallScope]
    if (scope != null) {
        if (scope.stopped || denied(category)) return false
        if (scope.approvedTool == tool) return true
    }
    return AutomationManager.requestApproval(title, detail, category, grantSession, oneShot = scope != null)
}

private fun encode(value: Any?): String =
    Json.encodeToString(JsonElement.serializer(), toElement(value))

/** Only explicit top-level display fields are retained; logs and structured payloads are excluded. */
internal fun collectCardTextArtifacts(values: Map<String, Any?>): List<Pair<String, String>> =
    values.entries.asSequence()
        .filter { (key, _) -> key.lowercase() in CARD_TEXT_FIELDS }
        .mapNotNull { (key, value) ->
            val text = (value as? String)?.trim() ?: return@mapNotNull null
            if (text.isEmpty() || text.length > 8192 ||
                text.startsWith("http://") || text.startsWith("https://") ||
                text.startsWith("file://") || text.startsWith("/") ||
                text.contains('\u0000')
            ) null else key to text
        }
        .take(3)
        .toList()

private val CARD_TEXT_FIELDS = setOf("text", "output", "result", "summary", "content")

/**
 * Retain bounded scalar settings, not arbitrary user content or temporary grants.
 * This is intentionally conservative: unrecognized strings must be re-entered.
 */
internal fun reusableCardArgs(args: Map<String, Any?>): Map<String, Any?> {
    val safe = args.entries.take(32).mapNotNull { (key, value) ->
        if (key.length > 80 || key.startsWith("__") || isSensitiveArgKey(key)) return@mapNotNull null
        reusableCardArgValue(value, key)?.let { key to it }
    }.toMap()
    return safe.takeIf { encode(it).length <= 4096 } ?: emptyMap()
}

private fun reusableCardArgValue(value: Any?, key: String, depth: Int = 0): Any? {
    if (depth > 3) return null
    return when (value) {
        is String -> value.takeIf {
            key.lowercase() in REUSABLE_STRING_KEYS && it.length <= 100 &&
                !it.contains("://") && !it.contains('/') && !it.contains('\\') &&
                !it.contains('?') && !it.contains('=')
        }
        is Number, is Boolean -> value
        is Map<*, *> -> value.entries.take(32).mapNotNull { (nestedKey, item) ->
            val name = nestedKey as? String ?: return@mapNotNull null
            if (name.length > 80 || name.startsWith("__") || isSensitiveArgKey(name)) return@mapNotNull null
            reusableCardArgValue(item, name, depth + 1)?.let { name to it }
        }.toMap().takeIf { it.isNotEmpty() }
        is Iterable<*> -> value.take(32).mapNotNull { reusableCardArgValue(it, key, depth + 1) }
            .takeIf { it.isNotEmpty() }
        else -> null
    }
}

private fun isSensitiveArgKey(key: String): Boolean = SENSITIVE_ARG_KEY.containsMatchIn(
    key.lowercase().replace(Regex("[^a-z0-9]"), ""),
)

private val SENSITIVE_ARG_KEY = Regex(
    """apikey|token|secret|password|passwd|auth|cookie|credential|privatekey|otp|session|signature|signed|uri|path|file|phone|email""",
)
private val REUSABLE_STRING_KEYS = setOf(
    "format", "mode", "language", "operation", "direction", "orientation", "unit", "output_type",
)

internal fun toElement(value: Any?, depth: Int = 0): JsonElement = when (value) {
    null -> JsonNull
    is JsonElement -> value
    is String -> JsonPrimitive(value)
    is Boolean -> JsonPrimitive(value)
    is Int -> JsonPrimitive(value)
    is Long -> JsonPrimitive(value)
    is Double -> JsonPrimitive(value)
    is Float -> JsonPrimitive(value)
    is Map<*, *> -> if (depth >= MAX_RECURSION_DEPTH) {
        JsonPrimitive(RECURSION_PLACEHOLDER)
    } else {
        JsonObject(value.entries.associate { (k, v) -> k.toString() to toElement(v, depth + 1) })
    }
    is Iterable<*> -> if (depth >= MAX_RECURSION_DEPTH) {
        JsonPrimitive(RECURSION_PLACEHOLDER)
    } else {
        JsonArray(value.map { toElement(it, depth + 1) })
    }
    else -> JsonPrimitive(value.toString())
}

private fun String.escape(): String = replace("\\", "\\\\").replace("\"", "\\\"")

/** JSON 对象文本 → 卡片 args（数字 / 布尔 / 字符串 / null / 嵌套 table）。 */
private fun String.toPlainMap(): Map<String, Any?> {
    val element = Json.parseToJsonElement(this)
    val obj = element as? JsonObject ?: throw IllegalArgumentException("参数必须是 JSON 对象")
    return obj.mapValues { (_, value) -> value.toPlainValue() }
}

private fun JsonElement.toPlainValue(): Any? = when (this) {
    is JsonNull -> null
    is JsonObject -> mapValues { (_, value) -> value.toPlainValue() }
    is JsonArray -> map { it.toPlainValue() }
    is JsonPrimitive -> when {
        isString -> content
        content == "true" -> true
        content == "false" -> false
        else -> content.toLongOrNull() ?: content.toDoubleOrNull() ?: content
    }
}

/**
 * Core 层经它取 [ChatManager]，用于把迟到交互的续跑结果补发回会话。
 *
 * 为什么不构造注入：`ChatManager -> ChatToolFactory -> KhatKitToolProvider` 已是闭环，
 * 再注入 ChatManager 会成环；运行时用 Hilt EntryPoint 取已建好的单例最省事。
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface CardInteractionEntryPoint {
    fun chatGateway(): CardChatGateway
}
