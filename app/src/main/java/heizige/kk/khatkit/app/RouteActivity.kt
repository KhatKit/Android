package heizige.kk.khatkit.app

import heizige.kk.khatkit.app.R
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import ui.feice.mochi.utils.mochiEnableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import heizige.kk.khatkit.uikit.mochi.KkProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import heizige.kk.khatkit.uikit.mochi.KkToastHost
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.mochiBackdropSource
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import ui.feice.mochi.theme.MochiGraphics
import ui.feice.mochi.theme.MochiGraphicsLevel
import ui.feice.mochi.theme.MochiTheme
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import heizige.kk.khatkit.app.navigation.KkDeepLinkRoutes
import heizige.kk.khatkit.app.navigation.KkNavController
import heizige.kk.khatkit.app.navigation.mochiWindowGlassEnabled
import heizige.kk.khatkit.app.navigation.ReplaceableNavigationRoot
import heizige.kk.khatkit.app.navigation.ScreenRoutes
import heizige.kk.khatkit.app.navigation.StartupAction
import heizige.kk.khatkit.app.navigation.startupAction
import kotlin.coroutines.cancellation.CancellationException
import ui.feice.mochi.navigation.MochiNavHost
import ui.feice.mochi.navigation.MochiNavigator
import ui.feice.mochi.navigation.LocalMochiPredictiveBack
import kotlinx.coroutines.flow.collect
import kotlinx.serialization.Serializable
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.data.datastore.getSelectedASRProvider
import heizige.kk.khatkit.app.core.data.db.DatabaseMigrationTracker
import heizige.kk.khatkit.app.core.data.db.MigrationState
import heizige.kk.khatkit.app.core.data.event.AppEvent
import heizige.kk.khatkit.app.core.ui.activity.SafeModeActivity
import heizige.kk.khatkit.app.core.ui.components.khatkit.KhatKitUiHost
import heizige.kk.khatkit.app.core.ui.components.ui.TTSController
import heizige.kk.khatkit.app.feature.explore.ExploreCardDetailPage
import heizige.kk.khatkit.app.feature.explore.ExploreCardsPage
import heizige.kk.khatkit.app.feature.explore.ExploreLocalPage
import heizige.kk.khatkit.app.feature.explore.ExploreMarketPage
import heizige.kk.khatkit.app.core.ui.context.LocalASRState
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.context.LocalSettings
import heizige.kk.khatkit.app.core.ui.context.LocalSharedTransitionScope
import heizige.kk.khatkit.app.core.ui.context.LocalTTSState
import heizige.kk.khatkit.app.core.ui.context.Navigator
import heizige.kk.khatkit.app.core.ui.hooks.readBooleanPreference
import heizige.kk.khatkit.app.core.ui.hooks.readStringPreference
import heizige.kk.khatkit.app.core.ui.hooks.rememberSharedPreferenceBoolean
import heizige.kk.khatkit.app.core.ui.hooks.writeBooleanPreference
import heizige.kk.khatkit.app.core.ui.hooks.CustomAsrState
import heizige.kk.khatkit.app.core.ui.hooks.CustomTtsState
import heizige.kk.khatkit.app.core.ui.hooks.rememberCustomAsrState
import heizige.kk.khatkit.app.core.ui.hooks.rememberCustomTtsState
import heizige.kk.khatkit.app.feature.assistant.AssistantPage
import heizige.kk.khatkit.app.feature.announcements.AnnouncementHost
import heizige.kk.khatkit.app.feature.download.DownloadCenterPage
import heizige.kk.khatkit.app.feature.tasks.CardRunsPage
import heizige.kk.khatkit.app.feature.assistant.detail.AssistantBasicPage
import heizige.kk.khatkit.app.feature.assistant.detail.AssistantDetailPage
import heizige.kk.khatkit.app.feature.assistant.detail.AssistantExtensionsPage
import heizige.kk.khatkit.app.feature.assistant.detail.AssistantLocalToolPage
import heizige.kk.khatkit.app.feature.assistant.detail.AssistantMcpPage
import heizige.kk.khatkit.app.feature.assistant.detail.AssistantMemoryPage
import heizige.kk.khatkit.app.feature.assistant.detail.AssistantPromptPage
import heizige.kk.khatkit.app.feature.assistant.detail.AssistantRequestPage
import heizige.kk.khatkit.app.feature.backup.BackupPage
import heizige.kk.khatkit.app.feature.chat.ChatPage
import heizige.kk.khatkit.app.feature.chat.ChatRolePanelPage
import heizige.kk.khatkit.app.feature.chat.CardWidgetPage
import heizige.kk.khatkit.app.feature.tools.helper.ToolShortcutHelper
import heizige.kk.khatkit.app.feature.chat.CardInteractionPage
import heizige.kk.khatkit.app.feature.debug.DebugPage
import heizige.kk.khatkit.app.feature.agents.MultiAgentPage
import heizige.kk.khatkit.app.feature.orca.CliHistoryPage
import heizige.kk.khatkit.app.feature.orca.CliWorkspacePage
import heizige.kk.khatkit.app.feature.extensions.ExtensionsPage
import heizige.kk.khatkit.app.feature.extensions.PromptPage
import heizige.kk.khatkit.app.feature.extensions.QuickMessagesPage
import heizige.kk.khatkit.app.feature.extensions.PluginHostPage
import heizige.kk.khatkit.app.feature.extensions.skills.SkillDetailPage
import heizige.kk.khatkit.app.feature.extensions.skills.SkillsPage
import heizige.kk.khatkit.app.feature.history.HistoryPage
import heizige.kk.khatkit.app.feature.workspace.WorkspacePage
import heizige.kk.khatkit.app.feature.workspace.WorkspaceDetailPage
import heizige.kk.khatkit.app.feature.workspace.WorkspaceFileEditorPage
import heizige.kk.khatkit.app.feature.workspace.WorkspaceTerminalPage
import heizige.kk.khatkit.workspace.WorkspaceStorageArea
import heizige.kk.khatkit.app.feature.onboarding.GreetingPage
import heizige.kk.khatkit.app.feature.imggen.ImageGenPage
import heizige.kk.khatkit.app.feature.log.LogPage
import heizige.kk.khatkit.app.feature.stats.StatsPage
import heizige.kk.khatkit.app.feature.search.SearchPage
import heizige.kk.khatkit.app.feature.settings.SettingAboutPage
import heizige.kk.khatkit.app.feature.settings.AboutTerminalPage
import heizige.kk.khatkit.app.feature.settings.SettingPermissionsPage
import heizige.kk.khatkit.app.feature.settings.SettingPreferencesThemePage
import heizige.kk.khatkit.app.feature.settings.SettingThemeColorsPage
import heizige.kk.khatkit.app.feature.settings.SettingThemeListCardsPage
import heizige.kk.khatkit.app.feature.settings.SettingThemeMaterialsPage
import heizige.kk.khatkit.app.feature.settings.SettingThemeNavBarPage
import heizige.kk.khatkit.app.feature.settings.SettingPreferencesNotificationPage
import heizige.kk.khatkit.app.feature.settings.SettingPreferencesGeneralPage
import heizige.kk.khatkit.app.feature.settings.SettingPreferencesNetworkPage
import heizige.kk.khatkit.app.feature.settings.SettingPreferencesUIMessagePage
import heizige.kk.khatkit.app.feature.settings.SettingPreferencesUIFontPage
import heizige.kk.khatkit.app.feature.settings.SettingPreferencesUICodePage
import heizige.kk.khatkit.app.feature.settings.SettingPreferencesUIPage
import heizige.kk.khatkit.app.feature.settings.SettingDonatePage
import heizige.kk.khatkit.app.feature.settings.SettingFilesPage
import heizige.kk.khatkit.app.feature.settings.SettingMcpPage
import heizige.kk.khatkit.app.feature.settings.SettingMemoryPage
import heizige.kk.khatkit.app.feature.settings.SettingModelPage
import heizige.kk.khatkit.app.feature.settings.SettingPage
import heizige.kk.khatkit.app.feature.settings.SettingProviderDetailPage
import heizige.kk.khatkit.app.feature.settings.SettingProviderPage
import heizige.kk.khatkit.app.feature.settings.SettingSearchDetailPage
import heizige.kk.khatkit.app.feature.settings.SettingSearchPage
import heizige.kk.khatkit.app.feature.settings.SettingFeatureSearchPage
import heizige.kk.khatkit.app.feature.settings.SettingSpeechPage
import heizige.kk.khatkit.app.feature.settings.SettingTriggersPage
import heizige.kk.khatkit.app.feature.workflow.CreateWorkflowPage
import heizige.kk.khatkit.app.feature.settings.SettingWebPage
import heizige.kk.khatkit.app.feature.share.handler.ShareHandlerPage
import heizige.kk.khatkit.app.feature.translator.TranslatorPage
import heizige.kk.khatkit.app.feature.webview.WebViewPage
import heizige.kk.khatkit.app.feature.webview.MochiBrowserHost
import heizige.kk.khatkit.app.core.util.AppLanguage
import heizige.kk.khatkit.app.feature.splash.SplashIntroHost
import heizige.kk.khatkit.app.feature.splash.SplashIntroState
import heizige.kk.khatkit.app.feature.automation.helper.AutomationManager
import heizige.kk.khatkit.app.feature.automation.AutomationInAppHost
import heizige.kk.khatkit.app.core.ui.theme.KhatKitTheme
import heizige.kk.khatkit.app.core.util.CrashHandler
import heizige.kk.khatkit.app.core.util.openUsageAccessSettings
import dagger.hilt.android.AndroidEntryPoint
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import javax.inject.Inject
import kotlin.uuid.Uuid
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.model.AssistantMemory
import heizige.kk.khatkit.app.core.ui.components.webview.WebView
import heizige.kk.khatkit.app.feature.automation.TraceAuditPage
import heizige.kk.khatkit.app.feature.lanshare.LanSharePage
import heizige.kk.khatkit.app.feature.tools.ToolApiHealthPage



private const val TAG = "RouteActivity"

@AndroidEntryPoint
class RouteActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    @Inject
    lateinit var settingsStore: SettingsRepository

    /**
     * 深链 / ACTION_SEND 等 Intent 的目标 route。
     *
     * U7a-2 起栈归 Mochi（KkNavController）管，而 Intent 早于 Compose 就绪，所以 Activity 侧只把
     * [KkDeepLinkRoutes] 算出来的 route 存进这里，Compose 起来后由 AppRoutes 里的 LaunchedEffect 压栈。
     */
    private val pendingScreenRoute = mutableStateOf<String?>(null)
    private val pendingBrowserUrl = mutableStateOf<String?>(null)

    internal fun openBrowser(url: String): Boolean {
        if (!settingsStore.settingsFlow.value.browserSetting.enabled ||
            (!url.startsWith("https://", true) && !url.startsWith("http://", true))
        ) return false
        runOnUiThread { pendingBrowserUrl.value = url }
        return true
    }

    // Volume key listener registry — last registered handler wins
    internal val volumeKeyListeners = mutableListOf<(isVolumeUp: Boolean) -> Boolean>()

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val isVolumeUp = when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> true
                KeyEvent.KEYCODE_VOLUME_DOWN -> false
                else -> return super.dispatchKeyEvent(event)
            }
            if (volumeKeyListeners.lastOrNull()?.invoke(isVolumeUp) == true) return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        mochiEnableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // OCR2b：把动态 OCR 插件解析器接到 common 的 OcrEngineProvider 上（未装插件时返回 null，自动降级）。
        heizige.kk.khatkit.app.core.di.installOcrPluginResolver(this)
        // SSH1：远程 SSH 插件解析器（插件包未安装时返回 null，页面显示「未安装」）。
        heizige.kk.khatkit.app.core.di.installSshPluginResolver(this)
        if (CrashHandler.hasCrashed(this)) {
            startActivity(Intent(this, SafeModeActivity::class.java))
            finish()
            return
        }
        if (savedInstanceState == null) {
            handleIntent(intent)
        } else {
            pendingScreenRoute.value = savedInstanceState.getString("pending_screen_route")
        }
        // 只在从桌面冷启动时播品牌动画；分享 / 翻译 / 深链等入口直接进页面，重建也不再播。
        val splashIntro = SplashIntroState(
            active = savedInstanceState == null && intent?.action == Intent.ACTION_MAIN,
        )
        splashIntro.attach(this)
        // 等持久化设置进入组合后才交出首帧，避免先用 dummy 的 Mochi 默认色画一帧再换主题。
        var themeReady = false
        window.decorView.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (!themeReady) return false
                window.decorView.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
        setContent {
            val startupSettings by settingsStore.settingsFlow.collectAsStateWithLifecycle()
            if (startupSettings.init) return@setContent
            KhatKitTheme(syncStartupTheme = true, hostNotices = false) {
                SideEffect { themeReady = true }
                // P3a：Mochi 的 overscroll（拉伸/回弹）接管全 app 的滚动容器。
                // 放在主题内、路由外 —— 所有页面共享同一份效果，不再各自 remember。
                ui.feice.mochi.effect.overscroll.ProvideMochiOverscroll {
                // Coil 的单例 ImageLoader 不在这里配置：那是进程级单例，
                // 而这里只是其中一个 Activity 的组合，任何先跑的 Coil 用法
                // （AsyncImage / rememberAsyncImagePainter）都会把内置默认 loader 钉死，
                // 之后再调 setSingletonImageLoaderFactory 就抛
                // IllegalStateException: The singleton image loader has already been created...
                // 定义点唯一，放在 Application（KhatKitApp : SingletonImageLoader.Factory）。
                // 详见 KhatKitApp.newImageLoader 的注释与 CoilImageLoaderSourceGuardTest。
                // P3b：Kedge/Miuix 的「第二主题根」已删除（原来是
                // 旧的 Miuix/KhatKitTheme 第二主题根 + ProvideKedgeBlur + MiuixListCardStyle 分支）。
                // 现在运行期只有 MochiTheme 单树：颜色/字阶/形状/系统栏图标都由
                // core/ui/theme/Theme.kt 的 MochiTheme 提供，页面不再按风格分叉。
                val appContent: @Composable () -> Unit = {
                    AppRoutes(splashFinished = !splashIntro.active)
                }
                SplashIntroHost(splashIntro) { appContent() }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        heizige.kk.khatkit.dependency.DependencyActivity.onResume(this)
        AutomationManager.setAppInForeground(true)
    }

    override fun onPause() {
        heizige.kk.khatkit.dependency.DependencyActivity.onPause(this)
        AutomationManager.setAppInForeground(false)
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("pending_screen_route", pendingScreenRoute.value)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent) {
        val action = intent.action
        if (action == ToolShortcutHelper.ACTION) {
            ToolShortcutHelper.resolve(this, intent)?.let { pendingScreenRoute.value = ScreenRoutes.routeOf(it) }
            return
        }
        // 映射走 KkDeepLinkRoutes（逐条等价于迁移前的 when，单测覆盖 TRANSLATE / SEND / PROCESS_TEXT / conversationId）。
        val route = KkDeepLinkRoutes.routeOfIntentAction(
            action = action,
            conversationId = intent.getStringExtra(KkDeepLinkRoutes.EXTRA_CONVERSATION_ID),
            text = when (action) {
                Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
                Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
                else -> null
            },
            streamUri = if (action == Intent.ACTION_SEND) {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, android.net.Uri::class.java)?.toString()
                    ?: intent.getStringExtra(Intent.EXTRA_STREAM) // Existing internal camera shortcut.
            } else null,
        ) ?: return
        pendingScreenRoute.value = route
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Composable
    fun AppRoutes(splashFinished: Boolean = true) {
        val settings by settingsStore.settingsFlow.collectAsStateWithLifecycle()
        val tts = rememberCustomTtsState()
        val entryPoint = rememberAppEntryPoint()
        val asr = rememberCustomAsrState(settings.getSelectedASRProvider(), entryPoint.okHttpClient())
        val eventBus = entryPoint.appEventBus()
        LaunchedEffect(tts) {
            eventBus.events.collect { event ->
                when (event) {
                    is AppEvent.Speak -> tts.speak(event.text)
                    is AppEvent.OpenUsageAccessSettings -> this@RouteActivity.openUsageAccessSettings()
                    is AppEvent.ChatGenerationUpdate -> Unit // 由 ChatNotificationManager 消费
                    is AppEvent.ChatGenerationEnded -> Unit // 由 ChatNotificationManager 消费
                }
            }
        }
        val migrationState by DatabaseMigrationTracker.state.collectAsStateWithLifecycle()
        ReplaceableNavigationRoot(initialRoot = { nextChatScreen(this@RouteActivity) }) { navigator, replaceRoot ->
            RouteHost(navigator, replaceRoot, settings, tts, asr, migrationState, splashFinished)
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Composable
    private fun RouteHost(
        mochiNavigator: MochiNavigator,
        replaceRoot: (Screen) -> Unit,
        settings: Settings,
        tts: CustomTtsState,
        asr: CustomAsrState,
        migrationState: MigrationState,
        splashFinished: Boolean,
    ) {
        // ── U7a-3：导航栈全量交给 Mochi；Nav3 外壳（页面用 Nav3 渲染的那套）已整体移除 ───
        // 所有 Screen 全部由 MochiNavHost 渲染（ScreenRoutes 的 route⇄Screen 映射，单测守互逆）。
        // 页面里 94 处 navController.navigate(Screen.X) 一行未改，仍走 LocalNavController，
        // 但它背后是 MochiBackedNavStack：压栈/弹栈直接落到 KkNavController（Mochi 栈）。
        // 引导页不做根：MochiNavigator 没有 replaceRoot，根固定是会话页，没走过引导页时
        // 把 Greeting 压在上面，完成时 pop 回会话页（进程重建靠 rememberSaveable 恢复整条栈）。
        val kkNav = remember(mochiNavigator) { KkNavController(mochiNavigator) }
        val consentCompleted by rememberSharedPreferenceBoolean("greeting_completed", false)
        var greetingHandled by rememberSaveable { mutableStateOf(false) }
        val pendingRoute = pendingScreenRoute.value
        val startup = startupAction(
            loading = settings.init,
            consentCompleted = consentCompleted || greetingHandled,
            replayRequested = settings.displaySetting.mochiReplayOnboarding,
            greetingHandled = greetingHandled,
            greetingVisible = kkNav.current == Screen.Greeting,
            hasPending = pendingRoute != null,
        )
        LaunchedEffect(startup, pendingRoute) {
            when (startup) {
                StartupAction.SHOW_GREETING -> kkNav.navigate(Screen.Greeting)
                StartupAction.DELIVER_PENDING -> {
                    pendingScreenRoute.value = null
                    pendingRoute?.let(ScreenRoutes::screenOf)?.let { kkNav.navigate(it) }
                }
                StartupAction.WAIT -> Unit
            }
        }
        val mochiBackedNavigator = remember(kkNav, replaceRoot) {
            Navigator(MochiBackedNavStack(kkNav), replaceRoot)
        }

        MochiBrowserHost(settings.browserSetting, pendingBrowserUrl.value, { pendingBrowserUrl.value = null }) {
        SharedTransitionLayout {
            CompositionLocalProvider(
                LocalNavController provides mochiBackedNavigator,
                LocalKkNavController provides kkNav,
                LocalSharedTransitionScope provides this,
                LocalSettings provides settings,
                LocalTTSState provides tts,
                LocalASRState provides asr,
            ) {
                TTSController()
                // Card Markdown and forms need the same settings/nav
                // locals as pages, including when hosted in a FullscreenPopup.
                KhatKitUiHost()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .semantics { testTagsAsResourceId = true }
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    // ── U7a-3：路由全部由 MochiNavHost 渲染，Nav3 外壳已删除 ──────────
                    // route ⇄ Screen 由 [ScreenRoutes] 保证；未知 route 不画、不崩。
                    //
                    // 有页内浮层时关闭 Mochi 的 route 预测处理；PageBackGuard 成为该页唯一返回 owner，
                    // 需要跟手的浮层由它分发事件进度，普通浮层走 BackHandler。
                    // 只看栈顶页登记，避免仍在组合的下层页面拦截当前页返回。
                    val topRoute = mochiNavigator.current
                    val hasOverlay = PageBackInterceptor.hasHandlersFor(topRoute)
                    // 侧推转场期间关掉整窗录制：Mochi 在 push 首帧录整窗时可能不重绘新页，
                    // 赞助页（唯一带玻璃标签栏的推入页）会整页空白，轻点后才出现。
                    // 停稳后恢复录制；WebView 始终不录。见 WindowGlassExtensions 与 docs/manual-verification.md §5.4。
                    val windowGlass = mochiWindowGlassEnabled(
                        screen = ScreenRoutes.screenOf(topRoute),
                        transitioning = mochiNavigator.isTransitioning,
                    )
                    // 两个浮层都在导航树外。只在胶囊实际挂载期间录制背景，含按住暂停和退场动画。
                    var noticeReaders by remember { mutableIntStateOf(0) }
                    val noticeReader = remember {
                        Modifier.composed {
                            DisposableEffect(Unit) {
                                noticeReaders++
                                onDispose { noticeReaders-- }
                            }
                            Modifier
                        }
                    }
                    val noticeBackdrop = if (windowGlass && MochiTheme.materials.sheetGlass != null &&
                        MochiGraphics.level >= MochiGraphicsLevel.High
                    ) {
                        rememberMochiBackdrop()
                    } else null
                    MochiNavHost(
                        navigator = mochiNavigator,
                        modifier = Modifier.fillMaxSize().mochiBackdropSource(noticeBackdrop.takeIf { noticeReaders > 0 }),
                        windowGlass = windowGlass,
                        predictiveBack = settings.displaySetting.mochiPredictiveBack && !hasOverlay,
                    ) { route ->
                        // 页内浮层登记在 PageBackGuard 中先消费；没有本页浮层时才交给 Mochi route 返回。
                        // 每页一个子返回分发器，只有栈顶页开着：MochiNavHost 会让栈顶下面那页保持组合，
                        // 它里面的 BackHandler（侧边栏、面板、菜单、行内编辑……）原本照样挂在 Activity 上、
                        // 而且比 NavHost 的处理器登记得晚、优先级更高 —— 从侧边栏进设置，第一下返回就被
                        // 底下那页「看不见的侧边栏」吃掉去关自己，得按两次才退出设置。关掉的子分发器里的
                        // 处理器收不到返回；这页重新回到栈顶时自动开回来。
                        val isTopPage = route == mochiNavigator.current
                        val pageBackOwner = rememberNavigationEventDispatcherOwner(enabled = isTopPage)
                        CompositionLocalProvider(
                            LocalNavigationEventDispatcherOwner provides pageBackOwner,
                            LocalPageRoute provides route,
                            // 宿主为浮层暂停 route 预览，不应连带关闭 Sheet 等子组件的预览。
                            LocalMochiPredictiveBack provides settings.displaySetting.mochiPredictiveBack,
                        ) {
                            PageBackGuard(
                                route = route,
                                enabled = isTopPage,
                                predictiveBackEnabled = settings.displaySetting.mochiPredictiveBack,
                            ) {
                                if (!kkNav.popBackStack()) finish()
                            }
                        when (val screen = ScreenRoutes.screenOf(route)) {
                            // 未知 route（旧版本恢复/脏数据）：不画，交给 Mochi 栈回退，别崩。
                            null -> Unit
                            is Screen.Greeting -> GreetingPage(
                                splashFinished = splashFinished,
                                onFinish = {
                                    writeBooleanPreference("greeting_completed", true)
                                    greetingHandled = true
                                    if (!kkNav.popBackStack()) finish()
                                },
                                onExit = {
                                    if (consentCompleted) {
                                        greetingHandled = true
                                        if (!kkNav.popBackStack()) finish()
                                    } else {
                                        finish()
                                    }
                                },
                            )
                            is Screen.Chat -> ChatPage(
                                    id = Uuid.parse(screen.id),
                                    text = screen.text,
                                    files = screen.files.map { it.toUri() },
                                    nodeId = screen.nodeId?.let { Uuid.parse(it) },
                                    messageId = screen.messageId?.let { Uuid.parse(it) },
                                    cliTarget = screen.cli,
                                )
                            is Screen.ShareHandler -> ShareHandlerPage(
                                    text = screen.text,
                                    image = screen.streamUri
                                )
                            is Screen.RoleChatPanel -> ChatRolePanelPage(
                                    roleId = screen.roleId,
                                    conversationId = screen.conversationId,
                                )
                            is Screen.Assistant -> AssistantPage()
                            is Screen.AssistantDetail -> AssistantDetailPage(screen.id)
                            is Screen.AssistantBasic -> AssistantBasicPage(screen.id)
                            is Screen.AssistantPrompt -> AssistantPromptPage(screen.id)
                            is Screen.AssistantMemory -> AssistantMemoryPage(screen.id)
                            is Screen.AssistantRequest -> AssistantRequestPage(screen.id)
                            is Screen.AssistantMcp -> AssistantMcpPage(screen.id)
                            is Screen.AssistantLocalTool -> AssistantLocalToolPage(screen.id)
                            is Screen.AssistantInjections -> AssistantExtensionsPage(screen.id)
                            is Screen.Translator -> TranslatorPage()
                            is Screen.Setting -> SettingPage()
                            is Screen.Backup -> BackupPage()
                            is Screen.ImageGen -> ImageGenPage()
                            is Screen.WebView -> WebViewPage(screen.url, screen.contentId)
                            is Screen.SettingPreferencesTheme -> SettingPreferencesThemePage()
                            is Screen.SettingThemeColors -> SettingThemeColorsPage()
                            is Screen.SettingThemeMaterials -> SettingThemeMaterialsPage()
                            is Screen.SettingThemeListCards -> SettingThemeListCardsPage()
                            is Screen.SettingThemeNavBar -> SettingThemeNavBarPage()
                            is Screen.SettingPreferencesNotification -> SettingPreferencesNotificationPage()
                            is Screen.SettingPreferencesGeneral -> SettingPreferencesGeneralPage()
                            is Screen.SettingPermissions -> SettingPermissionsPage()
                            is Screen.SettingPreferencesUI -> SettingPreferencesUIPage()
                            is Screen.SettingPreferencesUIMessage -> SettingPreferencesUIMessagePage()
                            is Screen.SettingPreferencesUIFont -> SettingPreferencesUIFontPage()
                            is Screen.SettingPreferencesUICode -> SettingPreferencesUICodePage()
                            is Screen.SettingPreferencesNetwork -> SettingPreferencesNetworkPage()
                            is Screen.SettingProvider -> SettingProviderPage()
                            is Screen.SettingProviderDetail -> {
                                val id = Uuid.parse(screen.providerId)
                                SettingProviderDetailPage(id = id)
                            }
                            is Screen.SettingModels -> SettingModelPage()
                            is Screen.TraceAudit -> heizige.kk.khatkit.app.feature.automation.TraceAuditPage()
                            is Screen.SettingAbout -> SettingAboutPage()
                            is Screen.AboutTerminal -> AboutTerminalPage()
                            is Screen.SettingSearch -> SettingSearchPage()
                            is Screen.SettingFeatureSearch -> SettingFeatureSearchPage()
                            is Screen.SettingSearchDetail -> {
                                val id = Uuid.parse(screen.serviceId)
                                SettingSearchDetailPage(id)
                            }
                            is Screen.SettingSpeech -> SettingSpeechPage(openAsr = screen.openAsr)
                            is Screen.SettingMcp -> SettingMcpPage()
                            is Screen.ExploreMarket -> ExploreMarketPage()
                            is Screen.ToolCatalogue -> heizige.kk.khatkit.app.feature.extensions.ToolMigrationPage()
                            is Screen.ToolMigration -> heizige.kk.khatkit.app.feature.extensions.ToolMigrationPage(screen.name)
                            Screen.LanShare -> heizige.kk.khatkit.app.feature.lanshare.LanSharePage()
                            Screen.ToolApiHealth -> heizige.kk.khatkit.app.feature.tools.ToolApiHealthPage()
                            is Screen.ExploreCards -> ExploreCardsPage(initialQuery = screen.initialQuery)
                            is Screen.ExploreLocal -> ExploreLocalPage()
                            is Screen.ExploreCardDetail -> ExploreCardDetailPage(name = screen.name)
                            is Screen.CardRuns -> CardRunsPage()
                            is Screen.History -> HistoryPage()
                            is Screen.CardWidget -> CardWidgetPage(screen.name, screen.title)
                            is Screen.CardInteraction -> CardInteractionPage(screen.name)
                            is Screen.SettingDonate -> SettingDonatePage()
                            is Screen.SettingFiles -> SettingFilesPage()
                            is Screen.SettingMemory -> SettingMemoryPage()
                            is Screen.SettingWeb -> SettingWebPage()
                            is Screen.SettingTriggers -> SettingTriggersPage()
                            is Screen.CreateWorkflow -> CreateWorkflowPage(screen.workflowId)
                            is Screen.Debug -> DebugPage()
                            is Screen.Log -> LogPage()
                            Screen.MultiAgent -> MultiAgentPage()
                            is Screen.CliHistory -> CliHistoryPage(screen)
                            is Screen.CliWorkspace -> CliWorkspacePage(initialWorkspaceId = screen.workspaceId)
                            is Screen.Extensions -> ExtensionsPage()
                            is Screen.Plugin -> PluginHostPage(screen.pluginId)
                            is Screen.QuickMessages -> QuickMessagesPage()
                            is Screen.Prompts -> PromptPage()
                            is Screen.Skills -> SkillsPage()
                            is Screen.Workspaces -> WorkspacePage()
                            is Screen.WorkspaceDetail -> WorkspaceDetailPage(screen.id)
                            is Screen.WorkspaceTerminal -> WorkspaceTerminalPage(screen.id)
                            is Screen.WorkspaceFileEditor -> WorkspaceFileEditorPage(
                                    id = screen.id,
                                    area = WorkspaceStorageArea.valueOf(screen.area),
                                    path = screen.path,
                                )
                            is Screen.SkillDetail -> SkillDetailPage(skillName = screen.skillName)
                            is Screen.MessageSearch -> SearchPage()
                            is Screen.DownloadCenter -> DownloadCenterPage()
                            is Screen.Stats -> StatsPage()
                        }
                        }
                    }
                    CompositionLocalProvider(LocalMochiBackdrop provides noticeBackdrop) {
                        AutomationInAppHost(modifier = noticeReader)
                        KkToastHost(modifier = noticeReader)
                    }
                    if (BuildConfig.DEBUG) {
                        Text(
                            text = stringResource(R.string.dev_mode_badge),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                        )
                    }
                    AnimatedVisibility(
                        visible = migrationState is MigrationState.Migrating,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        val state = migrationState as? MigrationState.Migrating
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                KkProgressIndicator()
                                Text(
                                    text = stringResource(R.string.db_migrating),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                if (state != null) {
                                    Text(
                                        text = "v${state.from} → v${state.to}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                }
                val greetingCompleted by rememberSharedPreferenceBoolean("greeting_completed", false)
                AnnouncementHost(
                    enabled = splashFinished && greetingCompleted && migrationState is MigrationState.Idle,
                )
            }
        }
    }
    }
}

/**
 * 供需要「卡片/行 → 整页」morph 的入口使用：拿到 [KkNavController] 后调 navigate(screen, source = 锚点)，
 * 锚点由入口元素上的 mochiNavSource 上报；没有 Mochi 宿主时（预览/测试）为 null，调用方退回普通导航。
 * 普通导航继续用 LocalNavController —— 没有 source 就是 iOS 侧推。
 */
internal val LocalKkNavController = staticCompositionLocalOf<KkNavController?> { null }

/**
 * 当前正在组合的那一页 route。页内浮层登记返回时带上它，返回接管就只问「本页」的登记，
 * 下层页（Mochi 会保持组合）残留的登记不会吞掉当前页的第一次返回。
 */
internal val LocalPageRoute = staticCompositionLocalOf<String?> { null }

/** 引导页完成后要进的会话页（逻辑与迁移前的 greetingChatScreen 一致）。 */
private fun nextChatScreen(context: Context): Screen.Chat = Screen.Chat(
    id = if (context.readBooleanPreference("create_new_conversation_on_start", true)) {
        Uuid.random().toString()
    } else {
        context.readStringPreference("lastConversationId", Uuid.random().toString()) ?: Uuid.random().toString()
    }
)

/**
 * 把 Mochi 栈包成 [MutableList]<[NavKey]>，让页面里既有的 94 处 \`navController.navigate(Screen.X)\`
 * 一行都不用改就落到 Mochi 栈上。只实现 [Navigator] 真正用到的那几个操作：
 * 压栈顶 / 弹栈顶 / 读 size 与元素。换根由 [ReplaceableNavigationRoot] 处理。
 */
private class MochiBackedNavStack(private val kkNav: KkNavController) : AbstractMutableList<NavKey>() {
    override val size: Int get() = kkNav.backStack.size

    override fun get(index: Int): NavKey = kkNav.backStack[index]

    override fun add(index: Int, element: NavKey) {
        require(index == size) { "Mochi 栈只支持压栈顶" }
        val screen = element as? Screen ?: return
        kkNav.navigate(screen)
    }

    override fun removeAt(index: Int): NavKey {
        // 同一帧连按两次返回时，第二次拿到的 size 已经变了（侧推页正在 closing，被 backStack 过滤掉）。
        // 上游 4af510624 在 NavDisplay.onBack 里用 size > 1 兜的就是这一下：根页不弹，避免把栈弹空。
        val stack = kkNav.backStack
        if (stack.size <= 1) return stack.last()
        require(index == stack.size - 1) { "Mochi 栈只支持弹栈顶" }
        val removed = stack.last()
        kkNav.popBackStack()
        return removed
    }

    override fun set(index: Int, element: NavKey): NavKey =
        throw UnsupportedOperationException("Mochi 栈不支持替换栈内页")
}

/**
 * 核心页的返回 owner：普通浮层用 BackHandler；登记了预测处理器的浮层由这里统一分发手势进度，
 * 避免局部处理器与 route 返回处理器竞争同一个系统返回手势。
 */
@Composable
private fun PageBackGuard(
    route: String,
    enabled: Boolean,
    predictiveBackEnabled: Boolean,
    onPop: () -> Unit,
) {
    // 只统计「本页」登记的浮层；下层页面的登记不算（否则会把本页第一次返回吞掉）。
    val hasOverlay = PageBackInterceptor.hasHandlersFor(route)
    val hasPredictiveOverlay = PageBackInterceptor.hasPredictiveHandlersFor(route)

    // 浮层需要跟手返回时，由页面的唯一返回 owner 分发整条预测手势；普通浮层继续走 BackHandler。
    // MochiNavHost 在有浮层时已关闭 route 预测处理，避免同一手势同时驱动浮层和页面转场。
    //
    // ARCH §8 的三条铁律在这里的落点：
    //  - 松手续播：事件流正常结束 = 系统判定 commit（浮层自己收尾，route 不 pop）；
    //    事件流抛 CancellationException = 系统判定 cancel（浮层回弹，route 同样不 pop）。
    //  - 跟手效果：progress 只驱动浮层自己的本地进度，不驱动 route 过渡；route 过渡仍由
    //    MochiNavHost 内部持有（本函数只在「没有浮层」时由宿主接管手势）。
    //  - 终态幅度：浮层把 event.progress 归一化到 0..1 后映射自己的终态，不读取额外字段。
    PredictiveBackHandler(enabled = enabled && predictiveBackEnabled && hasPredictiveOverlay) { events ->
        val handled = PageBackInterceptor.interceptPredictiveFor(route, events)
        if (!handled) {
            events.collect {}
            if (!PageBackInterceptor.interceptFor(route)) onPop()
        }
    }
    BackHandler(enabled = enabled && hasOverlay && (!predictiveBackEnabled || !hasPredictiveOverlay)) {
        if (!PageBackInterceptor.interceptFor(route)) onPop()
    }
}

/** A CLI is a ChatPage backend, never an assistant database key or an executable command. */
@Serializable
data class CliChatTarget(val workspaceId: String, val agent: String, val sessionId: String? = null)

sealed interface Screen : NavKey {
    @Serializable
    data object Greeting : Screen

    @Serializable
    data class Chat(
        val id: String,
        val text: String? = null,
        val files: List<String> = emptyList(),
        val nodeId: String? = null,
        val messageId: String? = null,
        val cli: CliChatTarget? = null,
    ) : Screen

    @Serializable
    data class ShareHandler(val text: String, val streamUri: String? = null) : Screen

    /**
     * 角色聊天面板：聊天页右上角三横杠的落地页。
     *
     * @param roleId 当前角色（assistant id）。面板里的「配置 / 历史聊天 / 新建聊天」
     *   全部按它过滤，所以它是必填项。
     * @param conversationId 打开面板时所在会话的 id：面板里「重命名当前聊天」改的就是
     *   这一条。为空（例如将来有别的入口）时该 option item 不出现。
     */
    @Serializable
    data class RoleChatPanel(
        val roleId: String,
        val conversationId: String? = null,
    ) : Screen

    @Serializable
    data object TraceAudit : Screen

    @Serializable
    data object Assistant : Screen

    @Serializable
    data class AssistantDetail(val id: String) : Screen

    @Serializable
    data class AssistantBasic(val id: String) : Screen

    @Serializable
    data class AssistantPrompt(val id: String) : Screen

    @Serializable
    data class AssistantMemory(val id: String) : Screen

    @Serializable
    data class AssistantRequest(val id: String) : Screen

    @Serializable
    data class AssistantMcp(val id: String) : Screen

    @Serializable
    data class AssistantLocalTool(val id: String) : Screen

    @Serializable
    data class AssistantInjections(val id: String) : Screen

    @Serializable
    data object Translator : Screen

    @Serializable
    data object Setting : Screen

    @Serializable
    data object Backup : Screen

    @Serializable
    data object ImageGen : Screen

    @Serializable
    data class WebView(val url: String = "", val contentId: String = "") : Screen

    @Serializable
    data object SettingPreferencesTheme : Screen

    /** 主题页二级：明暗模式、纯黑、系统取色、主题色（照 Mochi 主题标签页的分组）。 */
    @Serializable
    data object SettingThemeColors : Screen

    /** 主题页二级：玻璃、按钮样式、模糊。 */
    @Serializable
    data object SettingThemeMaterials : Screen

    /** 主题页二级：列表卡片的圆角与卡片间距。 */
    @Serializable
    data object SettingThemeListCards : Screen

    /** 主题页二级：导航栏（底部导航栏样式 + 栏玻璃通透度 / 仅模糊，照 Mochi demo）。 */
    @Serializable
    data object SettingThemeNavBar : Screen

    @Serializable
    data object SettingPreferencesNotification : Screen

    @Serializable
    data object SettingPreferencesGeneral : Screen

    @Serializable
    data object SettingPreferencesUI : Screen

    @Serializable
    data object SettingPreferencesUIMessage : Screen

    @Serializable
    data object SettingPreferencesUIFont : Screen

    @Serializable
    data object SettingPreferencesUICode : Screen

    @Serializable
    data object SettingPermissions : Screen

    @Serializable
    data object SettingPreferencesNetwork : Screen

    @Serializable
    data object SettingProvider : Screen

    @Serializable
    data class SettingProviderDetail(val providerId: String) : Screen

    @Serializable
    data object SettingModels : Screen

    @Serializable
    data object SettingAbout : Screen

    /** 关于页图标彩蛋的落点：不在任何菜单里的隐藏终端（见 AboutTerminalPage）。 */
    @Serializable
    data object AboutTerminal : Screen

    @Serializable
    data object SettingSearch : Screen

    @Serializable
    data object SettingFeatureSearch : Screen

    @Serializable
    data class SettingSearchDetail(val serviceId: String) : Screen

    @Serializable
    data class SettingSpeech(val openAsr: Boolean = false) : Screen

    @Serializable
    data object SettingMcp : Screen

    @Serializable
    data object ExploreMarket : Screen

    @Serializable
    data object ToolCatalogue : Screen

    @Serializable
    data class ToolMigration(val name: String = "") : Screen

    @Serializable
    data object LanShare : Screen

    @Serializable
    data object ToolApiHealth : Screen

    /** 卡片市场二级页：[initialQuery] 从一级页带过来，保住已经输入的关键词。 */
    @Serializable
    data class ExploreCards(val initialQuery: String = "") : Screen

    /** 本地二级页：本机内容与已安装内容（不走远端市场索引）。 */
    @Serializable
    data object ExploreLocal : Screen

    /** 卡片详情二级页：只带包名，条目由市场 VM 现查（列表里没有时按名搜一次）。 */
    @Serializable
    data class ExploreCardDetail(val name: String) : Screen

    @Serializable
    data object CardRuns : Screen

    @Serializable
    data object History : Screen

    /** 欢迎页小组件点开的卡片整页：卡片用户入口的 ui.screen / ui.form / ui.show 铺在这一页里。 */
    @Serializable
    data class CardWidget(val name: String, val title: String = "") : Screen

    @Serializable
    data class CardInteraction(val name: String) : Screen

    @Serializable
    data object SettingDonate : Screen

    @Serializable
    data object SettingFiles : Screen

    /** 设置 → 数据设置 → 记忆：先选角色，再进该角色记忆面板。 */
    @Serializable
    data object SettingMemory : Screen

    @Serializable
    data object SettingWeb : Screen

    @Serializable
    data object SettingTriggers : Screen

    @Serializable
    data class CreateWorkflow(val workflowId: String? = null) : Screen

    @Serializable
    data object Debug : Screen

    @Serializable
    data object Log : Screen

    @Serializable
    data object MultiAgent : Screen

    @Serializable
    data class CliWorkspace(val workspaceId: String) : Screen

    @Serializable
    data class CliHistory(
        val workspaceId: String? = null, val cli: String? = null, val sessionId: String? = null,
    ) : Screen

    @Serializable
    data object Extensions : Screen

    /** Installed opt-in plugin UI. The host keeps plugin ids in the plugin registry. */
    @Serializable
    data class Plugin(val pluginId: String) : Screen

    @Serializable
    data object QuickMessages : Screen

    @Serializable
    data object Prompts : Screen

    @Serializable
    data object Skills : Screen

    @Serializable
    data object Workspaces : Screen

    @Serializable
    data class WorkspaceDetail(val id: String) : Screen

    @Serializable
    data class WorkspaceTerminal(val id: String) : Screen

    @Serializable
    data class WorkspaceFileEditor(val id: String, val area: String, val path: String) : Screen

    @Serializable
    data class SkillDetail(val skillName: String) : Screen

    @Serializable
    data object MessageSearch : Screen

    @Serializable
    data object DownloadCenter : Screen

    /** 用量统计页（UI-5）：7/30/90/全部的趋势、模型排行、来源拆分。 */
    @Serializable
    data object Stats : Screen

}

/**
 * 页内浮层的返回拦截登记处：登记归属 route 和普通返回回调；需要跟手预览的浮层还可登记
 * PredictiveBackHandler 事件流。RouteActivity 只分发栈顶 route 的 handler，避免和 Mochi route
 * 转场争抢同一系统手势。
 */
internal object PageBackInterceptor {
    // 两者都是 snapshot state：登记/注销要能触发 PageBackGuard 重组。
    private val handlers = mutableStateMapOf<Any, () -> Boolean>()
    private val predictiveHandlers = mutableStateMapOf<
        Any,
        suspend (kotlinx.coroutines.flow.Flow<androidx.activity.BackEventCompat>) -> Unit,
    >()
    /** token -> 登记时正在组合的那一页 route；返回只问「本页」登记的浮层。 */
    private val owners = mutableStateMapOf<Any, String?>()

    /**
     * token -> 单调递增的登记序号。SnapshotStateMap 的迭代顺序不保证等于插入顺序
     * （底层是持久化哈希结构），而 [push] 的契约是「后登记者优先」，所以顺序必须显式记录，
     * 否则 [interceptPredictiveFor]/[interceptWhere] 的「最新优先」在 JVM 单测里会随
     * identity hash 抖动（PageBackInterceptorTest.mostRecentlyRegisteredPredictiveOverlayWins）。
     */
    private val order = mutableStateMapOf<Any, Long>()
    private var nextOrder = 0L

    /** 全仓是否还有浮层登记（诊断用；返回接管只看 [hasHandlersFor]）。 */
    val hasHandlers: Boolean get() = handlers.isNotEmpty()

    /**
     * 这一页有没有浮层登记返回拦截。
     * owner == route 的登记算本页；owner == null 的旧调用点（还没接 [LocalPageRoute]）按「任意页」
     * 计，保持老行为，不因为归属改造让浮层失效。
     */
    fun hasHandlersFor(route: String?): Boolean =
        handlers.keys.any { owners[it] == null || owners[it] == route }

    /** 旧调用点：不标归属页（按「任意页」计）。 */
    fun push(token: Any, handler: () -> Boolean) = push(token, null, handler)

    /** 带归属页的登记：返回接管只问本页登记的浮层。后登记者优先。 */
    fun push(token: Any, ownerRoute: String?, handler: () -> Boolean) {
        predictiveHandlers.remove(token)
        handlers[token] = handler
        owners[token] = ownerRoute
        order[token] = nextOrder++
    }

    /** 需要跟手预览的浮层：由 PageBackGuard 的唯一 PredictiveBackHandler 分发事件流。 */
    fun pushPredictive(
        token: Any,
        ownerRoute: String?,
        handler: () -> Boolean,
        predictiveHandler: suspend (kotlinx.coroutines.flow.Flow<androidx.activity.BackEventCompat>) -> Unit,
    ) {
        push(token, ownerRoute, handler)
        predictiveHandlers[token] = predictiveHandler
    }

    fun pop(token: Any) {
        predictiveHandlers.remove(token)
        handlers.remove(token)
        owners.remove(token)
        order.remove(token)
    }

    /** 只有最上层拦截器可以预览；普通确认框不能被下面的编辑器/搜索抢走手势。 */
    fun hasPredictiveHandlersFor(route: String?): Boolean =
        latestTokenFor(route)?.let { predictiveHandlers.containsKey(it) } == true

    suspend fun interceptPredictiveFor(
        route: String?,
        events: kotlinx.coroutines.flow.Flow<androidx.activity.BackEventCompat>,
    ): Boolean {
        val token = latestTokenFor(route) ?: return false
        val predictiveHandler = predictiveHandlers[token] ?: return false
        predictiveHandler(events)
        return true
    }

    private fun latestTokenFor(route: String?): Any? =
        handlers.keys
            .filter { owners[it] == null || owners[it] == route }
            .maxByOrNull { order[it] ?: Long.MIN_VALUE }

    /** 从最新登记的往回问（全部页），任一消费即返回 true。 */
    fun intercept(): Boolean = interceptWhere(null)

    /** 只问 [route] 这一页登记的浮层；其它页（含下层仍组合着的页）的登记不参与。 */
    fun interceptFor(route: String?): Boolean = interceptWhere(route)

    private fun interceptWhere(route: String?): Boolean {
        val pending = handlers.keys.filter {
            route == null || owners[it] == null || owners[it] == route
        }
        // 显式按登记序号倒序，避免依赖 SnapshotStateMap 的迭代顺序（见 [order] 注释）。
        for (token in pending.sortedByDescending { order[it] ?: Long.MIN_VALUE }) {
            if (handlers[token]?.invoke() == true) return true
        }
        return false
    }
}
