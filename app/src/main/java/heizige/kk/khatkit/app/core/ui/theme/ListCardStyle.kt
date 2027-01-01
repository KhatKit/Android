package heizige.kk.khatkit.app.core.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.core.data.datastore.Settings
import ui.feice.mochi.shape.MochiRoundedRectangle

/**
 * 全局列表卡片圆角与间距（照搬 KodeHead）。
 *
 * 组内规则：首项上圆角、末项下圆角用 [largeCorner]（默认 26dp，Mochi 的 SectionCorner），
 * 其余角用 [smallCorner]（默认 0），项间距 [gap]（默认 0）。gap 为 0 时整组是一张 Mochi
 * 分组卡片（行间分隔线），见 `CardGroup` / `InlineCardGroup`。
 * 数值可在 设置 → 界面 → 列表卡片样式 中自定义。
 */
data class ListCardStyle(
    val largeCorner: Dp = 26.dp,
    val smallCorner: Dp = 0.dp,
    val gap: Dp = 0.dp,
    /**
     * Miuix 模式下每项都是独立圆角卡片（不分组）。
     * 见 `Theme.kt`：Miuix 用 largeCorner=20dp / gap=12dp / 每项同圆角。
     */
    val independentItems: Boolean = false,
) {
    fun groupItemShape(isFirst: Boolean, isLast: Boolean): Shape = when {
        independentItems -> MochiRoundedRectangle(largeCorner)
        else -> when {
            isFirst && isLast -> MochiRoundedRectangle(largeCorner)
            isFirst -> MochiRoundedRectangle(
                topStart = largeCorner,
                topEnd = largeCorner,
                bottomStart = smallCorner,
                bottomEnd = smallCorner,
            )

            isLast -> MochiRoundedRectangle(
                topStart = smallCorner,
                topEnd = smallCorner,
                bottomStart = largeCorner,
                bottomEnd = largeCorner,
            )

            else -> MochiRoundedRectangle(smallCorner)
        }
    }

    fun indexedShape(index: Int, count: Int): Shape =
        groupItemShape(isFirst = index == 0, isLast = index == count - 1)
}

/**
 * Miuix 观感的列表卡片样式：**同一组内的选项是合在一起的**——项之间不留间距，
 * 首项只圆上边、末项只圆下边，中间项四角为直角，整组看是一张卡片。
 *
 * 与 MD3 分组的区别只在配色/圆角大小（走 Miuix 的 surfaceContainer 与 20dp），
 * 分组形态本身一致；所以不要开 [ListCardStyle.independentItems]，也不要有 [ListCardStyle.gap]。
 *
 * Miuix 主题分支要用这个值——通过 [LocalListCardStyle] 下发。注意 Miuix 走的是
 * `:khatkit-ui` 的 KhatKitTheme，不经过 `core/ui/theme/Theme.kt`，所以下发点放在
 * RouteActivity 的 Miuix 分支里。
 */
val MiuixListCardStyle = ListCardStyle(
    largeCorner = 20.dp,
    smallCorner = 0.dp,
    gap = 0.dp,
    independentItems = false,
)

val LocalListCardStyle = staticCompositionLocalOf { ListCardStyle() }

// Kk 兼容行使用 Mochi ListSegments 的默认缝与内角；已有自定义间距时保留原尺寸。
internal fun Settings.resolveListStyle(separate: Boolean): ListCardStyle {
    val defaultSegments = separate && listCardGap == 0f
    return ListCardStyle(
        largeCorner = if (defaultSegments && listCardLargeCorner == 26f) 20.dp else listCardLargeCorner.dp,
        smallCorner = if (defaultSegments && listCardSmallCorner == 0f) 4.dp else listCardSmallCorner.dp,
        gap = if (separate) listCardGap.takeIf { it > 0f }?.dp ?: 2.dp else 0.dp,
    )
}

@Composable
@ReadOnlyComposable
fun listCardStyle(): ListCardStyle = LocalListCardStyle.current
