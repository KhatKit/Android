package heizige.kk.khatkit.uikit.mochi

import ui.feice.mochi.anim.MochiSprings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import ui.feice.mochi.effect.elastic.mochiPressDeform
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import ui.feice.mochi.basic.Text
import heizige.kk.khatkit.uikit.mochi.KkActivityIndicator as MochiActivityIndicator
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiDropdownDefaults
import ui.feice.mochi.basic.MochiTipPopover
import ui.feice.mochi.theme.MochiTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog as NativeMochiDialog
import androidx.compose.runtime.LaunchedEffect
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.rememberMochiSheetState

/**
 * P4c：Kedge 列表行 / 弹层 / 菜单 / 反馈族的 Mochi 版。
 *
 * 参数名沿用旧 Kedge 组件，调用点只改名字。弹层用 androidx.compose.ui.window.Popup （不是 material3 Dialog/ModalBottomSheet，也不是 Kedge 的 Miuix sheet）：
 * - [MochiDialog]：保留旧内容槽，由 Mochi 对话框渲染；
 * - [MochiMenuPopup] / [MochiMenuRow]：Popup 内的菜单列表；
 * - [MochiSnackbarHost]：底部 Mochi 胶囊条。 弹层里的滚动容器一律由调用方给（BottomSheetScrollSourceGuardTest 仍按原约束校验）。
 */

/** 列表行。 */
@Composable
fun MochiListItem(
    headlineContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    overlineContent: (@Composable () -> Unit)? = null,
    supportingContent: (@Composable () -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    colors: Any? = null,
    tonalElevation: Dp? = null,
    shape: Shape? = null,
    /** 旧 Kedge 未使用，保留以兼容调用点。 */
) {
    // UI-2：与 MochiOptionItem/真行件同一套度量（最小高 52dp、水平 16dp、上下 8dp、槽间距 12dp、
    // 标题与 supporting 2dp）。纯展示行没有 onClick，所以不挂按压形变/触觉。
    val grouped = rememberKkGroupedRow()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .kkAnimateContentSize()
            .kkGroupedRowPosition(grouped)
            .heightIn(min = ui.feice.mochi.list.MochiListDefaults.RowMinHeight)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CompositionLocalProvider(LocalKkContentSizeOwner provides true) {
            leadingContent?.invoke()
            Column(
                modifier = Modifier.weight(1f).kkGroupedTextStart(grouped),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                overlineContent?.invoke()
                headlineContent()
                supportingContent?.invoke()
            }
            trailingContent?.invoke()
        }
    }
}

/** 底部弹层（Mochi 胶囊圆角 + 标题槽）。 */
@Composable
fun MochiModalBottomSheet(
    show: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    @Suppress("UNUSED_PARAMETER") miuixInsideMarginWidth: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberMochiSheetState()
    LaunchedEffect(show) { if (show) state.show() else state.hide() }
    MochiSheet(state = state, modifier = modifier, onDismiss = onDismissRequest) {
        KkSheetScaffold(
            header = { KkSheetHeader(title = title.orEmpty()) },
            onDismiss = { state.hide() },
            modifier = Modifier.weight(1f, fill = false),
            content = content,
        )
    }
}

/** 自带操作按钮的旧内容槽，使用 Mochi 的窗口、遮罩和开关动效。 */
@Composable
fun MochiDialog(
    show: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    summary: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    NativeMochiDialog(
        visible = show,
        title = title.orEmpty(),
        message = summary,
        actions = persistentListOf(),
        modifier = modifier,
        dismissOnOutsideTap = true,
        onDismissRequest = onDismissRequest,
        content = content,
    )
}

/** 菜单项数据。 */
data class MochiMenuItem(
    val label: String,
    val icon: ImageVector? = null,
    val enabled: Boolean = true,
    val destructive: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
private fun MenuList(items: List<MochiMenuItem>, onDismiss: () -> Unit) {
    Column(
        modifier = Modifier
            .background(MochiTheme.colorScheme.surfaceContainerHigh, MochiTheme.shapes.large)
            .padding(vertical = 6.dp),
    ) {
        items.forEach { item ->
            // INT2①③ + OPT1：菜单行也走 Mochi 真按压形变 + 高光 + 打开触觉（受 LocalKkEffectsEnabled 控制）。
            val effects = LocalKkEffectsEnabled.current
            val haptics = rememberKkHaptics()
            val interaction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (effects) Modifier.mochiPressDeform() else Modifier)
                    .kkPressState(interaction, enabled = effects && item.enabled)
                    .clickable(
                        enabled = item.enabled,
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                    ) {
                        if (effects) haptics.open()
                        onDismiss()
                        item.onClick()
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tint = when {
                    !item.enabled -> MochiTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    item.destructive -> MochiTheme.colorScheme.error
                    else -> MochiTheme.colorScheme.onSurface
                }
                item.icon?.let { Icon(imageVector = it, contentDescription = null, tint = tint) }
                Text(text = item.label, color = tint, style = MochiTheme.textStyles.body, modifier = Modifier.padding(start = 12.dp))
            }
        }
    }
}

@Composable
fun MochiDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    items: List<MochiMenuItem>,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset.Zero,
) {
    if (!expanded) return
    Popup(onDismissRequest = onDismissRequest, properties = PopupProperties(focusable = true)) {
        Box(modifier = modifier) { MenuList(items, onDismissRequest) }
    }
}

@Composable
fun MochiListPopup(
    show: Boolean,
    onDismissRequest: () -> Unit,
    title: String,
    items: List<MochiMenuItem>,
) {
    if (!show) return
    Popup(onDismissRequest = onDismissRequest, properties = PopupProperties(focusable = true)) {
        Column {
            Text(text = title, color = MochiTheme.colorScheme.onSurfaceVariant, style = MochiTheme.textStyles.footnote)
            MenuList(items, onDismissRequest)
        }
    }
}

/** 系统悬浮窗里的菜单。Activity 内优先用 Mochi 的同窗口菜单。 */
@Composable
fun MochiMenuPopup(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MochiTheme.colorScheme.surfaceContainerHigh,
    content: @Composable () -> Unit,
) {
    val visibility = remember { MutableTransitionState(false) }.apply { targetState = expanded }
    if (!visibility.currentState && !visibility.targetState && visibility.isIdle) return
    val motion = MochiTheme.motionScheme.menu
    val reduceMotion = rememberKkReduceMotion()
    Popup(
        alignment = Alignment.TopEnd,
        onDismissRequest = { if (expanded) onDismissRequest() },
        properties = PopupProperties(focusable = expanded),
    ) {
        AnimatedVisibility(
            visibleState = visibility,
            enter = if (reduceMotion) androidx.compose.animation.EnterTransition.None else
                scaleIn(motion.openSpatial as? FiniteAnimationSpec<Float> ?: MochiSprings.snappy(300),
                    initialScale = 0.9f, transformOrigin = TransformOrigin(1f, 0f)) +
                    fadeIn(motion.openEffects as? FiniteAnimationSpec<Float> ?: MochiSprings.snappy(300)),
            exit = if (reduceMotion) androidx.compose.animation.ExitTransition.None else
                scaleOut(motion.closeSpatial as? FiniteAnimationSpec<Float> ?: MochiSprings.snappy(300),
                    targetScale = 0.94f, transformOrigin = TransformOrigin(1f, 0f)) +
                    fadeOut(motion.closeEffects as? FiniteAnimationSpec<Float> ?: MochiSprings.snappy(300)),
        ) {
            Column(
                modifier = modifier
                    .background(containerColor, MochiTheme.shapes.large)
                    .padding(vertical = 6.dp),
            ) { content() }
        }
    }
}

/** 菜单项（槽位版）。 */
@Composable
fun MochiMenuRow(
    onClick: () -> Unit,
    text: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    selected: Boolean = false,
) {
    // INT2①③ + OPT1：列表行同样走 Mochi 真按压形变 + kkPressState 高光 + 打开触觉，受 LocalKkEffectsEnabled 控制。
    val effects = LocalKkEffectsEnabled.current
    val haptics = rememberKkHaptics()
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (effects) Modifier.mochiPressDeform() else Modifier)
            .kkPressState(interaction, enabled = effects && enabled)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = {
                    if (effects) haptics.open()
                    onClick()
                },
            )
            // UI-2：菜单行与 Mochi 列表行同度量（最小高 52dp、水平 16dp、上下 8dp）。
            .heightIn(min = ui.feice.mochi.list.MochiListDefaults.RowMinHeight)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leadingIcon?.invoke()
        Box(modifier = Modifier.padding(horizontal = 8.dp)) { text() }
        trailingIcon?.invoke()
    }
}

/** 短按执行按钮操作，长按展开提示；两种手势由同一颗 Mochi 按钮处理。 */
@Composable
fun MochiTooltipIconButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: MochiButtonStyle = MochiButtonStyle.Text,
    content: @Composable () -> Unit,
) {
    var visible by remember(enabled) { mutableStateOf(false) }
    val inBar = LocalKkBarIconButton.current
    val colors = if (inBar) kkBarButtonColors() else MochiButtonDefaults.colors(style)
    MochiTipPopover(
        title = text,
        visible = visible,
        onVisibleChange = { visible = it },
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = text },
        enabled = enabled,
        size = if (inBar) MochiButtonDefaults.BarItemSize else MochiButtonDefaults.IconSize,
        colors = MochiDropdownDefaults.iconDropdownColors(colors.container, colors.content),
        buttonContent = content,
    )
}

/** Mochi 风格的下拉刷新容器，保留 Material3 的手势状态但替换默认指示器。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MochiPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        state = state,
        modifier = modifier.fillMaxSize(),
        indicator = {
            MochiRefreshIndicator(
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        },
        content = { content() },
    )
}

@Composable
private fun MochiRefreshIndicator(
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    androidx.compose.animation.AnimatedVisibility(
        visible = isRefreshing,
        modifier = modifier.padding(top = 10.dp),
        enter = androidx.compose.animation.fadeIn(),
        exit = androidx.compose.animation.fadeOut(),
    ) {
        Box(
            modifier = Modifier
                .background(
                    MochiTheme.colorScheme.surfaceContainerHighest,
                    MochiTheme.shapes.full,
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            MochiActivityIndicator(size = 20.dp)
        }
    }
}

// ---- Snackbar / Toast 族 ----

enum class MochiSnackbarResult { Dismissed, ActionPerformed }

enum class MochiSnackbarDuration { Short, Long, Indefinite }

class MochiSnackbarHostState {
    internal var message by mutableStateOf<String?>(null)
    internal var actionLabel by mutableStateOf<String?>(null)
    internal var actionTaken by mutableStateOf(false)

    suspend fun showSnackbar(
        message: String,
        actionLabel: String? = null,
        withDismissAction: Boolean = false,
        duration: MochiSnackbarDuration = MochiSnackbarDuration.Short,
    ): MochiSnackbarResult {
        this.message = message
        this.actionLabel = actionLabel
        this.actionTaken = false
        return if (actionTaken) MochiSnackbarResult.ActionPerformed else MochiSnackbarResult.Dismissed
    }

    fun dismiss() {
        message = null
    }
}

val LocalMochiSnackbarHostState = staticCompositionLocalOf<MochiSnackbarHostState?> { null }

@Composable
fun rememberMochiSnackbarHostState(): MochiSnackbarHostState = remember { MochiSnackbarHostState() }

@Composable
fun MochiSnackbarHost(state: MochiSnackbarHostState, modifier: Modifier = Modifier) {
    val message = state.message
    AnimatedVisibility(
        visible = message != null,
        modifier = modifier,
        enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
    ) {
        message?.let { currentMessage ->
            Row(
                modifier = Modifier
                    .padding(16.dp)
                    // Replacing a visible message or its action changes only this
                    // capsule's size; entry/exit motion stays on AnimatedVisibility.
                    .kkAnimateContentSize()
                    .background(MochiTheme.colorScheme.inverseSurface, MochiTheme.shapes.full)
                    .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = currentMessage,
                    color = MochiTheme.colorScheme.inverseOnSurface,
                    style = MochiTheme.textStyles.body,
                )
                state.actionLabel?.let { label ->
                    Text(
                        text = label,
                        color = MochiTheme.colorScheme.inversePrimary,
                        style = MochiTheme.textStyles.labelMedium,
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .background(MochiTheme.colorScheme.inverseOnSurface.copy(alpha = 0.08f), MochiTheme.shapes.full)
                            .clickable {
                                state.actionTaken = true
                                state.message = null
                            }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }
}
