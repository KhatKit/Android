package heizige.kk.khatkit.app.feature.automation

import androidx.compose.ui.res.stringResource
import android.app.Dialog
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.view.WindowInsets
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.setViewTreeOnBackPressedDispatcherOwner
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.core.ui.theme.KhatKitTheme as AppTheme
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.feature.automation.helper.AutomationManager
import heizige.kk.khatkit.bridge.impl.AccessibilityBridgeHolder
import heizige.kk.khatkit.bridge.impl.AccessibilityBridgeImpl
import heizige.kk.khatkit.uikit.mochi.KkToastDefaults
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import heizige.kk.khatkit.app.core.ui.components.ui.FeedbackSurface
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import heizige.kk.khatkit.app.core.data.automation.AutomationStatus
import heizige.kk.khatkit.app.core.data.automation.ApprovalRequest

private const val TAG = "AutomationOverlay"

/** 看板内部内容切换（AnimatedContent/SizeTransform）的动画时长。 */
private const val ANIMATION_MS = 150

/** 自动化空闲/结束提示后看板保持可见的时长，到时才播放退场动画并移除视图。 */
private const val IDLE_EXIT_DELAY_MS = 3_000L

/** 无显式 finish 的运行判定"会话结束"的空闲阈值：短暂无更新即收尾，保证看板不滞留 */
private const val SESSION_END_IDLE_MS = 5_000L

/** 等待 150ms 退场动画完成后移除窗口。 */
private const val EXIT_SETTLE_MS = 200L

/**
 * 自动化状态悬浮看板：自动化（卡片 / 事件触发 / AI 设备工具）运行期间，
 * 仅显示当前步骤；授权请求期间显示请求文本、倒计时与 Mochi 审批按钮。
 * 一次运行结束（[AutomationManager.finish]）
 * 后先展示「任务完成」约 [IDLE_EXIT_DELAY_MS]，再播放 Khromia Toast（ImageToolbox 规格）同款
 * 退场动画并等待 [EXIT_SETTLE_MS] 后移除视图、[stopSelf]。空闲或结束提示期间出现新活动会取消退场。
 * 直接 AI 工具序列不调用 [AutomationManager.finish]：看板在有活动后超过 [SESSION_END_IDLE_MS]
 * 无更新即判定会话结束并走同样的完成态退场；卡片/触发运行由 [AutomationManager.begin]
 * 会话持有标记保护，但持有超过 [AutomationManager.SESSION_HOLD_TTL_MS] 无活动（含异常路径
 * 泄漏的陈旧持有）也会被强制收尾，保证悬浮板必定消失。
 * 运行期间窗口保持常亮并持有 [PowerManager.WakeLock]，空闲或销毁时释放。
 *
 * 无障碍服务在线时优先走 `TYPE_ACCESSIBILITY_OVERLAY`（层级高于状态栏/通知栏），
 * 否则回退 `TYPE_APPLICATION_OVERLAY`（需要 SYSTEM_ALERT_WINDOW）。两者都没有时
 * 直接结束，不显示也不崩溃。
 *
 * 窗口不是全屏：全屏窗口的触摸区域覆盖整个屏幕（`WindowState#getSurfaceTouchableRegion`
 * → `getTouchableRegion`），且 Android 12+ 的 `InputDispatcher#computeTouchOcclusionInfoLocked`
 * 会把全屏可见悬浮窗视为遮挡并拦截下层应用的触摸（`getTouchOcclusionMode` 对
 * `TYPE_APPLICATION_OVERLAY` 返回 USE_OPACITY、对 `TYPE_ACCESSIBILITY_OVERLAY` 返回
 * BLOCK_UNTRUSTED）。因此窗口只包裹看板，用窗口 y 偏移定位：看板以外区域触摸
 * 正常穿透，退场动画也在窗口底边处收住。
 *
 * 入场/退场使用无过冲缩放与淡入淡出，不需要扩大触摸区域容纳动画。
 */
class AutomationOverlayService : Service(), OnBackPressedDispatcherOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle = lifecycleRegistry
    override val onBackPressedDispatcher = OnBackPressedDispatcher()
    override val viewModelStore = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry = savedStateController.savedStateRegistry

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observeJob: Job? = null
    private var hiddenJob: Job? = null
    private var hideJob: Job? = null
    private var overlayView: View? = null
    private var windowManager: WindowManager? = null
    private var overlayBridge: AccessibilityBridgeImpl? = null
    private val overlayVisible = mutableStateOf(false)
    private val overlayHidden = mutableStateOf(false)
    private val overlayStatus = mutableStateOf<AutomationStatus?>(null)
    private val overlayApproval = mutableStateOf<ApprovalRequest?>(null)
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 前台服务先落地，再判断权限，避免 startForegroundService 超时
        if (!promoteToForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (AccessibilityBridgeHolder.current() == null && !Settings.canDrawOverlays(this)) {
            Log.w(TAG, "overlay permission not granted, skip")
            stopSelf()
            return START_NOT_STICKY
        }
        attachOverlay()
        if (overlayView == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        observeStatus()
        observeHidden()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        observeJob?.cancel()
        observeJob = null
        hiddenJob?.cancel()
        hiddenJob = null
        hideJob?.cancel()
        hideJob = null
        releaseWakeLock()
        detachOverlay()
        scope.cancel()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        viewModelStore.clear()
        super.onDestroy()
    }

    private fun promoteToForeground(): Boolean = try {
        ensureChannel(this)
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        true
    } catch (e: Exception) {
        Log.e(TAG, "startForeground failed", e)
        false
    }

    internal fun createOverlayWindow(): Window {
        // 局部模糊需要真正的 Window。只取 decor，仍由原来的 WindowManager 挂载，
        // 保留无障碍服务的窗口 token 和虚拟显示路由检查。
        val window = requireNotNull(Dialog(this, R.style.Theme_KhatKit_AutomationOverlay).window)
        window.decorView.apply {
            setViewTreeLifecycleOwner(this@AutomationOverlayService)
            setViewTreeViewModelStoreOwner(this@AutomationOverlayService)
            setViewTreeSavedStateRegistryOwner(this@AutomationOverlayService)
            // 非聚焦窗口没有 Activity，Mochi 菜单在收起时也要注册 BackHandler。
            setViewTreeOnBackPressedDispatcherOwner(this@AutomationOverlayService)
        }
        return window
    }

    private fun attachOverlay() {
        if (overlayView != null) return
        val manager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        // 无障碍服务在线时走 TYPE_ACCESSIBILITY_OVERLAY：层级在状态栏/通知栏之上；
        // 否则回退到 TYPE_APPLICATION_OVERLAY（需要悬浮窗权限）。
        val bridge = AccessibilityBridgeHolder.current()
        val window = createOverlayWindow()
        val view = window.decorView
        window.setContentView(ComposeView(this).apply {
            setContent {
                AutomationOverlayTheme {
                    AutomationStatusBoard(
                        status = overlayStatus.value,
                        approval = overlayApproval.value,
                        visible = overlayVisible.value,
                        hidden = overlayHidden.value,
                        onApprove = AutomationManager::approve,
                        onDeny = AutomationManager::deny,
                        onRemember = AutomationManager::approveAndRemember,
                        systemWindow = window,
                        onDismiss = { AutomationManager.hideOverlayTemporarily() },
                    )
                }
            }
        })
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (bridge != null) {
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT,
        ).apply {
            title = getString(R.string.automation_overlay_title)
            // 定位由 WindowManager 提供，窗口本身只包住可见内容，不包含底部空白。
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            x = 0
            val display = resources.displayMetrics
            val navigationBottom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                manager.currentWindowMetrics.windowInsets
                    .getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom
            } else 0
            y = (minOf(display.widthPixels, display.heightPixels) *
                KkToastDefaults.BottomScreenFraction).toInt() + navigationBottom
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
        window.attributes = params
        val attached = if (bridge != null) {
            bridge.addOverlay(view, window.attributes)
        } else {
            runCatching { manager.addView(view, window.attributes) }.isSuccess
        }
        if (!attached) {
            Log.e(TAG, "attach overlay failed (${if (bridge != null) "accessibility" else "application"})")
            return
        }
        overlayView = view
        windowManager = manager
        overlayBridge = bridge
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    private fun detachOverlay() {
        overlayVisible.value = false
        val view = overlayView ?: return
        val bridge = overlayBridge
        if (bridge != null) {
            bridge.removeOverlay(view)
        } else {
            runCatching { windowManager?.removeView(view) }
                .onFailure { Log.w(TAG, "removeView failed", it) }
        }
        overlayView = null
        windowManager = null
        overlayBridge = null
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
    }

    private fun observeStatus() {
        if (observeJob != null) return
        observeJob = scope.launch {
            combine(AutomationManager.status, AutomationManager.pendingApproval) { status, approval ->
                status to approval
            }.collect { (status, approval) ->
                if (status != null || approval != null) {
                    overlayStatus.value = status
                    overlayApproval.value = approval
                    hideJob?.cancel()
                    hideJob = null
                    if (overlayView == null) attachOverlay()
                    if (overlayView != null) {
                        overlayVisible.value = true
                        when {
                            status?.finished == true && approval == null -> {
                                // 完成态：短暂展示「任务完成」，立即释放常亮，到时退场并复位总线
                                releaseWakeLock()
                                hideJob = scope.launch {
                                    delay(IDLE_EXIT_DELAY_MS)
                                    if (AutomationManager.status.value?.finished != true) return@launch
                                    hideBoard()
                                    AutomationManager.clear()
                                }
                            }

                            approval == null && status != null -> {
                                // 没有显式 finish 的运行：空闲 SESSION_END_IDLE_MS 即视为会话结束；
                                // 有效会话持有先等到 TTL 过期再强制收尾，陈旧/泄漏的持有不会让看板滞留。
                                acquireWakeLock()
                                hideJob = scope.launch {
                                    delay(SESSION_END_IDLE_MS)
                                    val holdRemaining = AutomationManager.sessionHoldRemainingMs()
                                    if (holdRemaining > 0) delay(holdRemaining)
                                    val current = AutomationManager.status.value
                                    if (current == null || current.finished) return@launch
                                    if (AutomationManager.pendingApproval.value != null) return@launch
                                    AutomationManager.finish()
                                }
                            }

                            else -> acquireWakeLock()
                        }
                    } else if (status?.finished == true && approval == null) {
                        // 窗口未能挂载：完成态不会自行退场，直接复位总线并结束服务
                        AutomationManager.clear()
                        stopSelf()
                    }
                } else {
                    releaseWakeLock()
                    hideJob?.cancel()
                    hideJob = null
                    if (overlayView != null) {
                        // 审批结束后立即退场，避免残留可操作的过期请求。普通状态仍短暂停留。
                        hideJob = scope.launch {
                            if (overlayApproval.value == null) delay(IDLE_EXIT_DELAY_MS)
                            if (AutomationManager.status.value != null || AutomationManager.pendingApproval.value != null) {
                                return@launch
                            }
                            hideBoard()
                        }
                    } else {
                        // 完成态退场已 detach：总线复位引起的空闲分支无需再次等待
                        stopSelf()
                    }
                }
            }
        }
    }

    /** 播放退场动画、移除视图并结束服务；完成态结束时的总线复位由调用方负责。 */
    private suspend fun hideBoard() {
        if (overlayView != null) {
            overlayVisible.value = false
            delay(EXIT_SETTLE_MS)
            detachOverlay()
        }
        stopSelf()
    }

    /**
     * 订阅总线的临时隐藏标记：只驱动看板退场/进场动画，不 detach 窗口也不 stopSelf，
     * 因此隐藏期间服务保持存活、到时（或授权强制恢复）能原样播进入动画。
     */
    private fun observeHidden() {
        if (hiddenJob != null) return
        hiddenJob = scope.launch {
            AutomationManager.overlayHidden.collect { hidden ->
                overlayHidden.value = hidden
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        runCatching {
            val manager = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (wakeLock == null) {
                wakeLock = manager.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    WAKE_LOCK_TAG,
                ).apply { setReferenceCounted(false) }
            }
            wakeLock?.takeIf { !it.isHeld }?.acquire()
        }.onFailure { Log.w(TAG, "acquire wake lock failed", it) }
    }

    private fun releaseWakeLock() {
        val lock = wakeLock ?: return
        wakeLock = null
        runCatching { if (lock.isHeld) lock.release() }
            .onFailure { Log.w(TAG, "release wake lock failed", it) }
    }

    private fun buildNotification(): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            packageManager.getLaunchIntentForPackage(packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.small_icon)
            .setContentTitle(getString(R.string.automation_overlay_notification_title))
            .setContentText(getString(R.string.automation_overlay_notification_text))
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "automation_overlay"
        private const val NOTIFICATION_ID = 2003
        private const val WAKE_LOCK_TAG = "KhatKit:AutomationOverlay"

        /**
         * 启动看板服务；无障碍服务在线时无需悬浮窗权限，
         * 两者都没有则直接跳过，后台启动受限等异常也被吞掉。
         */
        fun start(context: Context) {
            if (AccessibilityBridgeHolder.current() == null && !Settings.canDrawOverlays(context)) {
                Log.w(TAG, "overlay permission not granted, skip start")
                return
            }
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, AutomationOverlayService::class.java),
                )
            }.onFailure { Log.e(TAG, "start failed", it) }
        }

        /** 应用回到前台时移除后台悬浮看板，状态仍保留在 AutomationManager。 */
        fun stop(context: Context) {
            runCatching {
                context.applicationContext.stopService(
                    Intent(context.applicationContext, AutomationOverlayService::class.java),
                )
            }.onFailure { Log.w(TAG, "stop failed", it) }
        }

        /** 幂等创建低重要性通知渠道；startForeground 前必须先有渠道。 */
        fun ensureChannel(context: Context) {
            val manager = context.applicationContext
                .getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.automation_overlay_channel),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }
}

/** 后台独立 Compose 根也读取应用选择的风格、深浅色和主题配色。 */
@Composable
internal fun AutomationOverlayTheme(content: @Composable () -> Unit) {
    AppTheme(compactWindow = true, hostNotices = false) {
        content()
    }
}

@Composable
internal fun AutomationStatusBoard(
    status: AutomationStatus?,
    approval: ApprovalRequest?,
    visible: Boolean,
    hidden: Boolean,
    onApprove: (String) -> Unit,
    onDeny: (String) -> Unit,
    onRemember: (String) -> Unit,
    onDismiss: () -> Unit,
    systemWindow: Window? = null,
    modifier: Modifier = Modifier,
) {
    val boardVisible = visible && !hidden && (status != null || approval != null)

    val visibleState = remember { MutableTransitionState(false) }
    val reduceMotion = rememberKkReduceMotion()
    LaunchedEffect(boardVisible) {
        visibleState.targetState = boardVisible
    }
    // 原位缩放不需要为移动动画扩大可触摸的窗口。
    AnimatedVisibility(
        visibleState = visibleState,
        enter = if (reduceMotion) androidx.compose.animation.EnterTransition.None else fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.96f),
        exit = if (reduceMotion) androidx.compose.animation.ExitTransition.None else fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.96f),
    ) {
        if (status != null || approval != null) {
            AutomationToast(
                modifier = modifier,
                status = status,
                approval = approval,
                onApprove = onApprove,
                onDeny = onDeny,
                onRemember = onRemember,
                onDismiss = onDismiss,
                systemWindow = systemWindow,
                boardVisible = boardVisible,
            )
        }
    }
}

/**
 * 授权剩余秒数：以 [ApprovalRequest.requestedAt] 为起点每秒刷新，
 * 与总线 [AutomationManager.APPROVAL_TIMEOUT_MS] 同基准，归零即自动拒绝触发点。
 */
@Composable
private fun rememberApprovalRemainingSeconds(approval: ApprovalRequest?): Int {
    val request = approval
    val remaining by produceState(
        initialValue = request?.let { remainingApprovalSeconds(it.requestedAt) } ?: 0,
        key1 = request?.id,
    ) {
        if (request == null) {
            value = 0
        } else {
            while (true) {
                val seconds = remainingApprovalSeconds(request.requestedAt)
                value = seconds
                if (seconds <= 0) break
                delay(1_000L)
            }
        }
    }
    return remaining
}

/** 向上取整的剩余秒数（0..60）。 */
private fun remainingApprovalSeconds(requestedAt: Long): Int {
    val remainingMs = (requestedAt + AutomationManager.APPROVAL_TIMEOUT_MS - System.currentTimeMillis())
        .coerceAtLeast(0L)
    return ((remainingMs + 999L) / 1_000L).toInt()
}

/**
 * 看板内容种类：作为 [AnimatedContent] 的 targetState 驱动内容切换与尺寸动画。
 * [Approval] 自带请求数据，过渡期间旧内容仍渲染旧请求（不会被新值覆盖）。
 */
private sealed interface BoardContent {
    data object Finished : BoardContent

    data class Approval(val request: ApprovalRequest) : BoardContent

    data object Status : BoardContent
}

/**
 * 看板容器：应用内取样页面，应用外审批由系统模糊胶囊背后的窗口。
 * 定位在宿主完成，点击区域只覆盖胶囊；长文案最多占屏幕短边的 85%。
 *
 * 内容由 [AnimatedContent] 承载：尺寸变化交给 [SizeTransform] 做容器动画，子内容
 * 始终按目标尺寸测量，避免独立内容高度动画在 WRAP_CONTENT 悬浮窗里
 * 逐帧把高度反哺测量导致抖动。
 */
@Composable
internal fun AutomationToast(
    status: AutomationStatus?,
    approval: ApprovalRequest?,
    onApprove: (String) -> Unit,
    onDeny: (String) -> Unit,
    onRemember: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    systemWindow: Window? = null,
    boardVisible: Boolean = true,
) {
    val finished = status?.finished == true && approval == null
    val content: BoardContent = when {
        finished -> BoardContent.Finished
        approval != null -> BoardContent.Approval(approval)
        else -> BoardContent.Status
    }

    val scheme = MochiTheme.colorScheme
    val tone = when {
        approval != null -> scheme.tertiary
        finished -> scheme.primary
        else -> scheme.secondary
    }
    FeedbackSurface(
        accent = tone,
        blurWindow = systemWindow?.takeIf { boardVisible && approval != null },
        modifier = modifier
            .widthIn(max = heizige.kk.khatkit.uikit.mochi.screenSizeMin * 0.85f)
            .heightIn(min = 48.dp)
            .then(if (approval == null) Modifier.clickable(onClick = onDismiss) else Modifier),
    ) {
        AnimatedContent(
            targetState = content,
            transitionSpec = {
                (fadeIn(tween(ANIMATION_MS)) togetherWith fadeOut(tween(ANIMATION_MS)))
                    .using(SizeTransform(clip = false) { _, _ -> tween(ANIMATION_MS) })
            },
            contentAlignment = Alignment.BottomCenter,
            label = "automationToastContent",
        ) { target ->
            Row(
                modifier = Modifier.padding(
                    start = 12.dp,
                    end = if (target is BoardContent.Approval) 4.dp else 16.dp,
                    top = 10.dp,
                    bottom = 10.dp,
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(tone.copy(alpha = 0.14f), MochiTheme.shapes.full),
                    contentAlignment = Alignment.Center,
                ) {
                    MochiIonicon(
                        name = when (target) {
                            BoardContent.Finished -> "checkmark-circle"
                            is BoardContent.Approval -> "shield-checkmark"
                            BoardContent.Status -> "ellipsis-horizontal-circle"
                        },
                        size = 20.dp,
                        tint = tone,
                    )
                }
                when (target) {
                    BoardContent.Finished -> {
                        Text(
                            text = stringResource(R.string.automation_task_finished),
                            style = KkToastDefaults.textStyle,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    is BoardContent.Approval -> {
                        val remainingSeconds = rememberApprovalRemainingSeconds(target.request)
                        androidx.compose.foundation.layout.Column(
                            modifier = Modifier.weight(1f, fill = false),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            AnimatedContent(
                                targetState = target.request.title,
                                transitionSpec = {
                                    (
                                        fadeIn(tween(ANIMATION_MS)) +
                                            scaleIn(tween(ANIMATION_MS), initialScale = 0.96f)
                                        ) togetherWith (
                                        fadeOut(tween(ANIMATION_MS)) +
                                            scaleOut(tween(ANIMATION_MS), targetScale = 0.96f)
                                        ) using SizeTransform(clip = false) { _, _ -> tween(ANIMATION_MS) }
                                },
                                contentAlignment = Alignment.CenterStart,
                                label = "approvalTitle",
                            ) { title ->
                                Text(
                                    text = stringResource(R.string.automation_approval_countdown, title, remainingSeconds),
                                    style = KkToastDefaults.textStyle,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = target.request.detail,
                                style = MochiTheme.textStyles.footnote,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(2.dp))
                        // 退场时保留按钮占位，关闭旧菜单并停止响应。
                        val id = target.request.id
                        ApprovalButtons(
                            systemWindow = systemWindow != null,
                            active = boardVisible && id == approval?.id,
                            onApprove = { onApprove(id) },
                            onDeny = { onDeny(id) },
                            onRemember = { onRemember(id) },
                        )
                    }

                    BoardContent.Status -> {
                        // 步骤文本每次变化都做一次淡入淡出 + 轻微垂直滑动，
                        // 尺寸变化交给 SizeTransform（clip = false），避免窗口 relayout 抖动
                        AnimatedContent(
                            targetState = listOfNotNull(status?.label, status?.detail?.takeIf { it.isNotBlank() })
                                .joinToString("\n"),
                            transitionSpec = {
                                (
                                    fadeIn(tween(ANIMATION_MS)) +
                                        scaleIn(tween(ANIMATION_MS), initialScale = 0.92f)
                                    ) togetherWith (
                                    fadeOut(tween(ANIMATION_MS)) +
                                        scaleOut(tween(ANIMATION_MS), targetScale = 0.92f)
                                    ) using SizeTransform(clip = false) { _, _ -> tween(ANIMATION_MS) }
                            },
                            contentAlignment = Alignment.Center,
                            label = "boardText",
                        ) { label ->
                            Text(
                                text = label,
                                style = KkToastDefaults.textStyle,
                                color = scheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
