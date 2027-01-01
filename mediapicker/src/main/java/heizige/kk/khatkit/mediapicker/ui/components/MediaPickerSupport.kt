/*
 * 媒体选择器内部的小工具集。
 *
 * 对应 ImageToolbox 的 `core/ui/widget/enhanced`、`core/ui/widget/modifier` 里
 * 只被选择器用到的那几处（Apache-2.0, T8RIN）：带触感的 combinedClickable、容器底色混合。
 */

package heizige.kk.khatkit.mediapicker.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Indication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import ui.feice.mochi.effect.glow.mochiPressIndication
import ui.feice.mochi.utils.rememberMochiHaptics

/** 半透明容器底色：按 [color] 自身 alpha 决定覆盖程度。 */
fun suggestContainerColorBy(color: Color): Color =
    color.copy(alpha = if (color.alpha > 0.5f) 0.4f else 0.2f)

/** 线性混合（粘性头底色 = surfaceContainer 与 primary 混一点再半透明）。 */
fun Color.blend(other: Color, ratio: Float): Color = Color(
    red = red * (1 - ratio) + other.red * ratio,
    green = green * (1 - ratio) + other.green * ratio,
    blue = blue * (1 - ratio) + other.blue * ratio,
    alpha = alpha * (1 - ratio) + other.alpha * ratio,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.hapticsCombinedClickable(
    interactionSource: MutableInteractionSource? = null,
    indication: Indication? = mochiPressIndication(),
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val haptics = rememberMochiHaptics()
    Modifier.combinedClickable(
        interactionSource = interactionSource ?: remember { MutableInteractionSource() },
        indication = indication,
        enabled = enabled,
        onClickLabel = onClickLabel,
        role = role,
        onLongClickLabel = onLongClickLabel,
        onLongClick = onLongClick?.let {
            {
                haptics.longPress()
                it()
            }
        },
        // The library owns feedback; disable the platform's additional long-press pulse.
        hapticFeedbackEnabled = false,
        onClick = onClick,
    )
}
