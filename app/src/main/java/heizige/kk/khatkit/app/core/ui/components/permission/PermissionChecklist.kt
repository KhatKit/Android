package heizige.kk.khatkit.app.core.ui.components.permission

import androidx.compose.runtime.LaunchedEffect
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetState
import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import androidx.compose.material3.Icon
import ui.feice.mochi.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.automation.ApprovalCategory
import heizige.kk.khatkit.app.core.data.automation.ApprovalPolicy
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import heizige.kk.khatkit.app.feature.automation.helper.AutomationManager
import heizige.kk.khatkit.app.core.data.ai.tools.KhatKitToolProvider
import heizige.kk.khatkit.app.feature.automation.KhatKitAccessibilityService
import heizige.kk.khatkit.app.feature.automation.AppOperationBlocklistSheet
import heizige.kk.khatkit.app.core.ui.icons.automation.bolt
import heizige.kk.khatkit.app.core.util.hasUsageStatsPermission
import heizige.kk.khatkit.bridge.impl.AllFilesAccess
import heizige.kk.khatkit.bridge.impl.ClipboardAccess
import heizige.kk.khatkit.bridge.impl.RootBridgeImpl
import heizige.kk.khatkit.bridge.impl.RootCheck
import heizige.kk.khatkit.bridge.impl.RootStatus
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import heizige.kk.khatkit.bridge.impl.ShizukuPermission
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.theme.MochiTheme
import heizige.kk.khatkit.uikit.mochi.KkSheetHeader
import heizige.kk.khatkit.uikit.mochi.KkSheetScaffold

private const val SHIZUKU_REQUEST_CODE = 0x4B4B

enum class PermissionChecklistSection {
    BASIC,
    SYSTEM,
    ADVANCED,
}

internal fun RootStatus.descriptionResource() = when (this) {
    RootStatus.DISABLED -> R.string.agent_root_app_off
    RootStatus.READY -> R.string.agent_root_ready
    RootStatus.STALE -> R.string.agent_root_stale
    RootStatus.UNKNOWN -> R.string.agent_root_notice
    RootStatus.TIMEOUT -> R.string.agent_root_timeout
    RootStatus.NOT_GRANTED -> R.string.agent_root_denied
    RootStatus.UNAVAILABLE -> R.string.agent_root_unavailable
    RootStatus.ERROR -> R.string.agent_root_failed
}

@Composable
internal fun rootStatusDescription(check: RootCheck, checking: Boolean = false): String {
    val checkedAt = check.checkedAt?.let { time ->
        val display = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(time))
        stringResource(R.string.agent_root_checked_at, display)
    }
    val status = stringResource(if (checking) R.string.agent_root_checking else check.status.descriptionResource())
    val previous = when (check.expiredResult) {
        RootStatus.READY -> stringResource(R.string.agent_root_previous_ready)
        RootStatus.NOT_GRANTED -> stringResource(R.string.agent_root_previous_denied)
        RootStatus.TIMEOUT -> stringResource(R.string.agent_root_previous_timeout)
        RootStatus.UNAVAILABLE -> stringResource(R.string.agent_root_previous_unavailable)
        RootStatus.ERROR -> stringResource(R.string.agent_root_previous_failed)
        else -> null
    }
    return listOfNotNull(status, previous, checkedAt).joinToString("\n")
}

/**
 * 权限清单：常规权限 / 系统级权限 / 高级权限三组，实时状态 + 授权按钮。
 *
 * [compact] = false 时为欢迎页整屏样式（背景、渐隐、内部滚动）；
 * [compact] = true 时适合放进 BottomSheet（由外部滚动容器负责滚动）。
 */
@Composable
fun PermissionChecklist(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    section: PermissionChecklistSection? = null,
    /** compact 模式下自带的留白；嵌进 Mochi 脚手架（已带 16dp 边距）时传零值。 */
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    header: @Composable ColumnScope.() -> Unit = {},
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val provider: KhatKitToolProvider = rememberAppEntryPoint().khatKitToolProvider()

    var clipboardEnabled by remember { mutableStateOf(ClipboardAccess.isEnabled(context)) }
    var rootEnabled by remember { mutableStateOf(provider.enableRoot) }
    val scope = rememberCoroutineScope()
    var rootCheck by remember { mutableStateOf(RootBridgeImpl.passive(rootEnabled)) }
    var checkingRoot by remember { mutableStateOf(false) }
    var shizukuAvailable by remember { mutableStateOf(ShizukuPermission.isAvailable()) }
    var shizukuGranted by remember { mutableStateOf(ShizukuPermission.isGranted()) }

    var notificationsGranted by remember { mutableStateOf(checkNotifications(context)) }
    var micGranted by remember { mutableStateOf(hasPermission(context, Manifest.permission.RECORD_AUDIO)) }
    var cameraGranted by remember { mutableStateOf(hasPermission(context, Manifest.permission.CAMERA)) }
    var calendarGranted by remember {
        mutableStateOf(
            hasPermission(context, Manifest.permission.READ_CALENDAR) &&
                hasPermission(context, Manifest.permission.WRITE_CALENDAR)
        )
    }
    var locationGranted by remember {
        mutableStateOf(
            hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) &&
                hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }
    var bluetoothGranted by remember { mutableStateOf(checkBluetoothPermission(context)) }
    var usageStatsGranted by remember { mutableStateOf(context.hasUsageStatsPermission()) }
    var exactAlarmGranted by remember { mutableStateOf(checkExactAlarm(context)) }
    var batteryIgnored by remember { mutableStateOf(checkBatteryOptimization(context)) }
    var allFilesGranted by remember { mutableStateOf(AllFilesAccess.isGranted()) }
    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var accessibilityEnabled by remember { mutableStateOf(KhatKitAccessibilityService.isEnabled(context)) }
    var listenerEnabled by remember { mutableStateOf(checkNotificationListener(context)) }
    var handsOff by remember { mutableStateOf(provider.handsOffMode) }
    var showApprovalPolicy by remember { mutableStateOf(false) }
    val blocklistSheet = rememberMochiSheetState()

    fun refresh() {
        rootEnabled = provider.enableRoot
        rootCheck = RootBridgeImpl.passive(rootEnabled)
        shizukuAvailable = ShizukuPermission.isAvailable()
        shizukuGranted = ShizukuPermission.isGranted()
        notificationsGranted = checkNotifications(context)
        micGranted = hasPermission(context, Manifest.permission.RECORD_AUDIO)
        cameraGranted = hasPermission(context, Manifest.permission.CAMERA)
        calendarGranted = hasPermission(context, Manifest.permission.READ_CALENDAR) &&
            hasPermission(context, Manifest.permission.WRITE_CALENDAR)
        locationGranted = hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) &&
            hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        bluetoothGranted = checkBluetoothPermission(context)
        usageStatsGranted = context.hasUsageStatsPermission()
        exactAlarmGranted = checkExactAlarm(context)
        batteryIgnored = checkBatteryOptimization(context)
        allFilesGranted = AllFilesAccess.isGranted()
        overlayGranted = Settings.canDrawOverlays(context)
        accessibilityEnabled = KhatKitAccessibilityService.isEnabled(context)
        listenerEnabled = checkNotificationListener(context)
        handsOff = provider.handsOffMode
    }

    LifecycleResumeEffect(Unit) {
        refresh()
        onPauseOrDispose { }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { refresh() }
    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { refresh() }

    fun openSettings(intent: Intent) {
        runCatching { settingsLauncher.launch(intent) }
            .onFailure {
                runCatching {
                    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
    }

    val packageUri = "package:${context.packageName}".toUri()
    val missingRuntime = buildList {
        if (!notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (!micGranted) add(Manifest.permission.RECORD_AUDIO)
        if (!locationGranted) {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        if (!bluetoothGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_CONNECT)
            add(Manifest.permission.BLUETOOTH_SCAN)
        }
        if (!cameraGranted) add(Manifest.permission.CAMERA)
        if (!calendarGranted) {
            add(Manifest.permission.READ_CALENDAR)
            add(Manifest.permission.WRITE_CALENDAR)
        }
    }

    val runtimeItems = buildList {
        add(
            PermissionUiItem(
                titleRes = R.string.greeting_permission_notification_title,
                descRes = R.string.greeting_permission_notification_desc,
                granted = notificationsGranted,
                actionLabelRes = R.string.greeting_permission_grant,
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                    } else {
                        refresh()
                    }
                },
            )
        )
        add(
            PermissionUiItem(
                titleRes = R.string.greeting_permission_mic_title,
                descRes = R.string.greeting_permission_mic_desc,
                granted = micGranted,
                actionLabelRes = R.string.greeting_permission_grant,
                onAction = { permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO)) },
            )
        )
        add(
            PermissionUiItem(
                titleRes = R.string.greeting_permission_location_title,
                descRes = R.string.greeting_permission_location_desc,
                granted = locationGranted,
                actionLabelRes = R.string.greeting_permission_grant,
                onAction = {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        )
                    )
                },
            )
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(
                PermissionUiItem(
                    titleRes = R.string.greeting_permission_bluetooth_title,
                    descRes = R.string.greeting_permission_bluetooth_desc,
                    granted = bluetoothGranted,
                    actionLabelRes = R.string.greeting_permission_grant,
                    onAction = {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.BLUETOOTH_CONNECT,
                                Manifest.permission.BLUETOOTH_SCAN,
                            )
                        )
                    },
                )
            )
        }
        add(
            PermissionUiItem(
                titleRes = R.string.greeting_permission_camera_title,
                descRes = R.string.greeting_permission_camera_desc,
                granted = cameraGranted,
                actionLabelRes = R.string.greeting_permission_grant,
                onAction = { permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA)) },
            )
        )
        add(
            PermissionUiItem(
                titleRes = R.string.greeting_permission_calendar_title,
                descRes = R.string.greeting_permission_calendar_desc,
                granted = calendarGranted,
                actionLabelRes = R.string.greeting_permission_grant,
                onAction = {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.READ_CALENDAR,
                            Manifest.permission.WRITE_CALENDAR,
                        )
                    )
                },
            )
        )
        add(
            PermissionUiItem(
                titleRes = R.string.greeting_permission_background_title,
                descRes = R.string.greeting_permission_background_desc,
                granted = true,
                actionLabelRes = R.string.greeting_permission_grant,
            )
        )
    }

    val specialItems = buildList {
        add(
            PermissionUiItem(
                titleRes = R.string.greeting_permission_usage_stats_title,
                descRes = R.string.greeting_permission_usage_stats_desc,
                granted = usageStatsGranted,
                actionLabelRes = R.string.greeting_permission_action_settings,
                onAction = { openSettings(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) },
            )
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(
                PermissionUiItem(
                    titleRes = R.string.greeting_permission_exact_alarm_title,
                    descRes = R.string.greeting_permission_exact_alarm_desc,
                    granted = exactAlarmGranted,
                    actionLabelRes = R.string.greeting_permission_action_settings,
                    onAction = {
                        openSettings(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri)
                        )
                    },
                )
            )
        }
        add(
            PermissionUiItem(
                titleRes = R.string.greeting_permission_battery_title,
                descRes = R.string.greeting_permission_battery_desc,
                granted = batteryIgnored,
                actionLabelRes = R.string.greeting_permission_action_settings,
                onAction = {
                    val request = Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        packageUri,
                    )
                    runCatching { settingsLauncher.launch(request) }.onFailure {
                        openSettings(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                },
            )
        )
        add(
            PermissionUiItem(
                titleRes = R.string.greeting_permission_files_title,
                descRes = R.string.greeting_permission_files_desc,
                granted = allFilesGranted,
                actionLabelRes = R.string.greeting_permission_action_settings,
                onAction = {
                    if (activity != null) {
                        AllFilesAccess.request(activity)
                    } else {
                        openSettings(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                    }
                },
            )
        )
        add(
            PermissionUiItem(
                titleRes = R.string.greeting_permission_overlay_title,
                descRes = R.string.greeting_permission_overlay_desc,
                granted = overlayGranted,
                actionLabelRes = R.string.greeting_permission_action_settings,
                onAction = {
                    runCatching {
                        settingsLauncher.launch(
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri)
                        )
                    }.onFailure {
                        openSettings(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
                    }
                },
            )
        )
        add(
            PermissionUiItem(
                titleRes = R.string.greeting_permission_listener_title,
                descRes = R.string.greeting_permission_listener_desc,
                granted = listenerEnabled,
                actionLabelRes = R.string.greeting_permission_action_settings,
                onAction = {
                    openSettings(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                },
            )
        )
    }

    val scrollState = rememberScrollState()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (compact) Modifier else Modifier.fillMaxSize())
            .then(
                if (compact) {
                    Modifier.padding(contentPadding)
                } else {
                    // 独立整页（引导页）：透出页面底色，滚动边缘渐隐与 Mochi 回弹
                    Modifier
                        .mochiScrollFadeMask(scrollState)
                        .verticalScroll(scrollState, flingBehavior = MochiScrollDefaults.flingBehavior())
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                }
            ),
        verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SectionSpacing),
    ) {
        header()

        if (section == null || section == PermissionChecklistSection.BASIC) {
            // 一键授权只覆盖 Android 运行时权限，不包含系统级访问。
            MochiListSection {
                if (missingRuntime.isNotEmpty()) {
                    MochiListRow(
                        title = stringResource(R.string.greeting_permission_grant_all, missingRuntime.size),
                        subtitle = stringResource(R.string.greeting_permissions_hint),
                        leading = {
                            Icon(
                                imageVector = bolt,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MochiTheme.colorScheme.primary,
                            )
                        },
                        chevron = true,
                        onClick = { permissionLauncher.launch(missingRuntime.toTypedArray()) },
                    )
                } else {
                    MochiListRow(
                        title = stringResource(R.string.greeting_permission_all_granted),
                        checked = true,
                    )
                }
            }

            // 常规权限：运行时权限，点了直接弹系统授权框。
            MochiListSection(header = stringResource(R.string.greeting_permissions_normal)) {
                runtimeItems.forEach { item -> PermissionRow(item) }
                // 剪贴板是应用级开关；Android 只允许在前台读取。
                MochiListRow(
                    title = stringResource(R.string.permission_clipboard_title),
                    subtitle = if (clipboardEnabled) {
                        stringResource(R.string.permission_clipboard_desc)
                    } else {
                        stringResource(R.string.permission_clipboard_disabled)
                    },
                    checked = clipboardEnabled,
                    onClick = {
                        val next = !clipboardEnabled
                        ClipboardAccess.setEnabled(context, next)
                        clipboardEnabled = next
                    },
                )
            }
        }

        if (section == null || section == PermissionChecklistSection.SYSTEM) {
            // 系统级权限：跳系统设置页授权，回来 LifecycleResumeEffect 自动刷新状态。
            MochiListSection(
                header = stringResource(R.string.greeting_permissions_special),
                footer = stringResource(R.string.greeting_permissions_hint),
            ) {
                specialItems.forEach { item -> PermissionRow(item) }
            }
        }

        if (section == null || section == PermissionChecklistSection.ADVANCED) {
            // 高危权限：无障碍 / root / Shizuku / 放手模式 / 审批策略。
            MochiListSection(header = stringResource(R.string.greeting_permissions_dangerous)) {
                PermissionDangerRow(
                    title = stringResource(R.string.greeting_permission_accessibility_title),
                    subtitle = stringResource(R.string.greeting_permission_accessibility_desc),
                    selected = accessibilityEnabled,
                    onClick = { openSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                )
                PermissionDangerRow(
                    title = stringResource(R.string.greeting_permission_root_title),
                    subtitle = stringResource(R.string.greeting_permission_root_desc),
                    selected = rootEnabled,
                    onClick = {
                        val next = !rootEnabled
                        provider.enableRoot = next
                        rootEnabled = next
                        rootCheck = RootBridgeImpl.passive(next)
                    },
                )
                if (rootEnabled) {
                    LifecycleResumeEffect(provider) {
                        val refreshCache = scope.launch {
                            while (true) {
                                rootCheck = RootBridgeImpl.passive(provider.enableRoot)
                                kotlinx.coroutines.delay(1_000L)
                            }
                        }
                        onPauseOrDispose { refreshCache.cancel() }
                    }
                    MochiListRow(
                        title = stringResource(R.string.agent_root_verify),
                        subtitle = rootStatusDescription(rootCheck, checkingRoot),
                        onClick = {
                            if (!checkingRoot) scope.launch {
                                checkingRoot = true
                                try {
                                    rootCheck = RootBridgeImpl.verify { provider.enableRoot }
                                } finally {
                                    checkingRoot = false
                                }
                            }
                        },
                    )
                }
                PermissionDangerRow(
                    title = stringResource(R.string.greeting_permission_shizuku_title),
                    subtitle = if (shizukuAvailable) {
                        stringResource(R.string.greeting_permission_shizuku_desc)
                    } else {
                        stringResource(R.string.greeting_permission_shizuku_desc) + stringResource(R.string.permission_shizuku_not_running)
                    },
                    selected = shizukuGranted,
                    enabled = shizukuAvailable,
                    onClick = {
                        if (!shizukuGranted && shizukuAvailable && activity != null) {
                            ShizukuPermission.request(activity, SHIZUKU_REQUEST_CODE) { granted ->
                                shizukuGranted = granted
                                shizukuAvailable = ShizukuPermission.isAvailable()
                            }
                        } else {
                            refresh()
                        }
                    },
                )
                PermissionDangerRow(
                    title = stringResource(R.string.approval_hands_off_title),
                    subtitle = stringResource(R.string.approval_hands_off_desc) +
                        " " + stringResource(
                            if (handsOff) R.string.approval_status_on else R.string.approval_status_off
                        ),
                    selected = handsOff,
                    onClick = {
                        val next = !handsOff
                        provider.handsOffMode = next
                        handsOff = next
                    },
                )
                MochiListRow(
                    title = stringResource(R.string.automation_blocklist_title),
                    subtitle = stringResource(R.string.automation_blocklist_summary),
                    chevron = true,
                    onClick = { blocklistSheet.show() },
                )
                MochiListRow(
                    title = stringResource(R.string.approval_sheet_title),
                    subtitle = stringResource(R.string.approval_sheet_desc),
                    chevron = true,
                    onClick = { showApprovalPolicy = true },
                )
            }
        }
    }

    AppOperationBlocklistSheet(blocklistSheet)

    // U7b-6：state 由这里持有，去 if 门控。
    val approvalSheet = rememberMochiSheetState()
    LaunchedEffect(showApprovalPolicy) { if (showApprovalPolicy) approvalSheet.show() else approvalSheet.hide() }
    ApprovalPolicySheet(
        sheetState = approvalSheet,
        onDismiss = { showApprovalPolicy = false },
    )
}

/** 放宽审批到「允许」须确认；收紧不需要等待。 */
@Composable
private fun ApprovalPolicySheet(sheetState: MochiSheetState, onDismiss: () -> Unit) {
    // U7b-6：直连 MochiSheet（state 由调用方持有）。
    MochiSheet(state = sheetState, onDismiss = onDismiss) {
        KkSheetScaffold(
            header = { KkSheetHeader(title = stringResource(R.string.approval_sheet_title)) },
            onDismiss = { sheetState.hide() },
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SectionSpacing),
        ) {
            MochiListSection(footer = stringResource(R.string.approval_sheet_desc)) {
                ApprovalCategory.entries.forEach { category ->
                    var policy by remember(category) { mutableStateOf(AutomationManager.policyOf(category)) }
                    var confirming by remember(category) { mutableStateOf(false) }
                    fun change(next: ApprovalPolicy) {
                        policy = next
                        AutomationManager.setPolicy(category, next)
                    }
                    ConfirmAccess(confirming, stringResource(category.labelRes),
                        stringResource(R.string.approval_allow_confirm), { confirming = false }) {
                        change(ApprovalPolicy.ALLOW)
                    }
                    val options = ApprovalPolicy.entries
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = MochiListDefaults.RowPadding, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(category.labelRes),
                            style = MochiTheme.textStyles.subhead,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                        )
                        MochiSegmentedControl(
                            selectedIndex = options.indexOf(policy).coerceAtLeast(0),
                            onSelect = { index ->
                                val next = options.getOrNull(index) ?: return@MochiSegmentedControl
                                if (next != policy && next == ApprovalPolicy.ALLOW) confirming = true
                                else change(next)
                            },
                            items = options.map { stringResource(it.labelRes) }.toImmutableList(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

private data class PermissionUiItem(
    @StringRes val titleRes: Int,
    @StringRes val descRes: Int,
    val granted: Boolean,
    @StringRes val actionLabelRes: Int,
    val onAction: (() -> Unit)? = null,
)

/** 权限行：已授权给对勾，未授权给「›」并点进授权流程。 */
@Composable
private fun PermissionRow(item: PermissionUiItem) {
    MochiListRow(
        title = stringResource(item.titleRes),
        subtitle = stringResource(item.descRes),
        checked = item.granted,
        chevron = !item.granted,
        onClick = item.onAction,
    )
}

/** 高危权限行：标题用警示色，授权状态给对勾。 */
@Composable
private fun PermissionDangerRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    var confirming by remember(selected, enabled) { mutableStateOf(false) }
    ConfirmAccess(confirming, title, subtitle, { confirming = false }, onClick)
    MochiListRow(
        title = title,
        subtitle = subtitle,
        checked = selected,
        enabled = enabled,
        destructive = true,
        onClick = { if (selected) onClick() else confirming = true },
    )
}

@Composable
private fun ConfirmAccess(
    visible: Boolean, title: String, message: String, dismiss: () -> Unit, grant: () -> Unit,
) {
    MochiDialog(visible = visible, title = title, message = message, onDismissRequest = dismiss,
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.cancel), role = MochiDialogActionRole.Cancel),
            MochiDialogAction(stringResource(R.string.confirm), role = MochiDialogActionRole.Destructive) {
                if (visible) grant()
            },
        ))
}

private fun hasPermission(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

private fun checkBatteryOptimization(context: Context): Boolean {
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
    return powerManager.isIgnoringBatteryOptimizations(context.packageName)
}

private fun checkBluetoothPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        (
            hasPermission(context, Manifest.permission.BLUETOOTH_CONNECT) &&
                hasPermission(context, Manifest.permission.BLUETOOTH_SCAN)
            )

private fun checkExactAlarm(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
    return alarmManager.canScheduleExactAlarms()
}

private fun checkNotificationListener(context: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

private fun checkNotifications(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
