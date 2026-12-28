package heizige.kk.khatkit.uikit.mochi

import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiChip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.uikit.mochi.SegmentedItem
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiProgressDefaults
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiButton as RealMochiButton
import ui.feice.mochi.navigation.mochiNavOccluder

/**
 * U4c：把最后一批 Kedge 专有组件换成 material3 骨架的本地壳。
 *
 * 命名以 Kk 开头，避免与已删的 Kedge/Khromia 同名；调用点只改 import + 组件名。
 * 圆角/配色全部来自 U2 Bridge（MaterialTheme），不再由组件自己决定。
 */

enum class KkProgressIndicatorType { Circular, Linear }

/** All indeterminate loading uses Mochi's activity indicator, including legacy call sites. */
@Composable
fun KkActivityIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    color: Color = MochiProgressDefaults.activityColor(),
) {
    val reduceMotion = rememberKkReduceMotion()
    MochiActivityIndicator(
        modifier = modifier,
        size = size,
        color = color,
        reveal = if (reduceMotion) ({ 1f }) else null,
    )
}

@Composable
fun KkProgressIndicator(
    modifier: Modifier = Modifier,
    progress: Float? = null,
    type: KkProgressIndicatorType = KkProgressIndicatorType.Circular,
    color: Color? = null,
    trackColor: Color? = null,
    strokeWidth: Dp? = null,
) {
    val amount = progress?.takeIf(Float::isFinite)?.coerceIn(0f, 1f)
    if (amount == null) {
        if (type == KkProgressIndicatorType.Linear) {
            Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                KkActivityIndicator(color = color ?: MochiProgressDefaults.activityColor())
            }
        } else {
            KkActivityIndicator(
                modifier = modifier,
                size = 28.dp,
                color = color ?: MochiProgressDefaults.activityColor(),
            )
        }
        return
    }
    val progressColor = color ?: MochiTheme.colorScheme.primary
    val progressTrack = trackColor
        ?: progressColor.copy(alpha = progressColor.alpha * MochiProgressDefaults.TrackAlpha)
    when (type) {
        KkProgressIndicatorType.Circular -> MochiProgressRing(
            progress = amount,
            modifier = modifier,
            strokeWidth = strokeWidth ?: 3.dp,
            color = progressColor,
            trackColor = progressTrack,
        )
        KkProgressIndicatorType.Linear -> MochiProgressBar(
            progress = amount,
            modifier = modifier,
            color = progressColor,
            trackColor = progressTrack,
            height = strokeWidth ?: 6.dp,
        )
    }
}

@Composable
fun KkProgressIndicator(
    modifier: Modifier = Modifier,
    progress: () -> Float,
    type: KkProgressIndicatorType = KkProgressIndicatorType.Circular,
    color: Color? = null,
    trackColor: Color? = null,
    strokeWidth: Dp? = null,
) = KkProgressIndicator(modifier, progress(), type, color, trackColor, strokeWidth)

/** 单选分段控件：material3 SingleChoiceSegmentedButtonRow。 */
@Composable
fun KkSingleChoiceSegmentedRow(
    items: List<SegmentedItem>,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") fillWidth: Boolean = true,
) {
    // SW1：单选分段控件换 Mochi 真组件（滑块式选中块 + 触觉）。Mochi 的 items 是纯文本，
    // SegmentedItem.label 本就是 String，映射即可；带图标/自定义 slot 的调用点见文件末尾说明。
    MochiSegmentedControl(
        selectedIndex = items.indexOfFirst { it.selected },
        onSelect = { index -> items.getOrNull(index)?.onClick?.invoke() },
        items = kotlinx.collections.immutable.persistentListOf(*items.map { it.label }.toTypedArray()),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Independent choices use the library's wrapping, accessible multi-select chips. */
@Composable
fun KkMultiChoiceSegmentedRow(
    items: List<SegmentedItem>,
    modifier: Modifier = Modifier,
) {
    MochiChipGroup(
        modifier = modifier.fillMaxWidth(),
        wrap = true,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
    ) {
        items.forEach { item ->
            MochiChip(
                label = item.label,
                selected = item.selected,
                onClick = item.onClick,
                enabled = item.enabled,
                showCheck = true,
            )
        }
    }
}

@Composable
fun KkFloatingActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    contentColor: Color? = null,
    content: @Composable () -> Unit,
) {
    MochiIconButton(
        onClick = onClick,
        modifier = modifier,
        variant = MochiIconButtonVariant.Filled,
        content = content,
    )
}

@Composable
fun KkExtendedFloatingActionButton(
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    icon: @Composable () -> Unit,
    text: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    RealMochiButton(
        onClick = onClick,
        modifier = modifier.mochiNavOccluder(),
        enabled = enabled,
        colors = ui.feice.mochi.basic.MochiButtonDefaults.colors().copy(
            container = containerColor,
            content = contentColor,
        ),
    ) {
        ButtonContent {
            icon()
            androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
            text()
        }
    }
}

/** 浮动工具栏：material3 没有等价物，用 Surface + Row 的行内工具栏。 */
@Composable
fun KkFloatingToolbar(
    expanded: Boolean = true,
    modifier: Modifier = Modifier,
    leadingContent: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    if (!expanded) return
    Surface(
        modifier = modifier,
        shape = androidx.compose.material3.MaterialTheme.shapes.large,
        tonalElevation = 3.dp,
        shadowElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            leadingContent?.invoke()
            content()
        }
    }
}

@Composable
fun KkAssistChip(
    onClick: () -> Unit,
    label: String? = null,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") containerColor: Color? = null,
) {
    // CH1：内容是纯文本，直接走 MochiChip（Mochi 的 Chip 自带按压/形变反馈）。
    MochiChip(
        label = label.orEmpty(),
        selected = false,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        leadingIcon = leadingIcon,
    )
}

/** 旧 KedgeMiuixSurface 的替代：MD3 Surface。 */
@Composable
fun KkSurfaceContainer(
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = androidx.compose.material3.MaterialTheme.shapes.large,
    color: Color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable () -> Unit,
) {
    Surface(modifier = modifier, shape = shape, color = color, content = content)
}
