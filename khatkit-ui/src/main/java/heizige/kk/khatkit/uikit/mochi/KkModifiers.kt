package heizige.kk.khatkit.uikit.mochi

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ui.feice.mochi.effect.overscroll.ProvideMochiOverscroll
import ui.feice.mochi.effect.mask.MochiFadeAmount
import ui.feice.mochi.effect.mask.MochiFadeEdges
import ui.feice.mochi.effect.mask.mochiFadeMask
import ui.feice.mochi.effect.content.mochiAnimateHeight

/** Descendants let the card own its height instead of chasing an already animated size. */
val LocalKkContentSizeOwner = staticCompositionLocalOf { false }

/** Size transitions for custom content; Mochi cards keep their native height animation. */
fun Modifier.kkAnimateContentSize(
    @Suppress("UNUSED_PARAMETER") alignment: Alignment = Alignment.TopStart,
    enabled: Boolean = true,
): Modifier = composed {
    mochiAnimateHeight(
        enabled = enabled && !LocalKkContentSizeOwner.current && !rememberKkReduceMotion(),
    )
}

/** Legacy physical-edge arguments delegate to Mochi's smooth, isolated alpha mask. */
fun Modifier.fadingEdge(
    top: Dp = 0.dp,
    bottom: Dp = 0.dp,
    left: Dp = 0.dp,
    right: Dp = 0.dp,
    strength: Float = 1f,
): Modifier {
    if (top <= 0.dp && bottom <= 0.dp && left <= 0.dp && right <= 0.dp) return this
    return composed {
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        mochiFadeMask(
            edges = MochiFadeEdges(
                top = top,
                bottom = bottom,
                start = if (rtl) right else left,
                end = if (rtl) left else right,
            ),
            amount = MochiFadeAmount { strength.coerceIn(0f, 1f) },
        )
    }
}

/**
 * 当前组合已经在一张「卡片页导航栈」的窗口里。
 *
 * 卡片页（全屏 `ui.screen`）叠层时，页面栈只创建**一个**内容容器，每一层页面用这个 local 告诉
 * [KkFullscreenPopup]「别再开新窗口，直接画进当前窗口」——页面才能真正叠在一起、
 * 一起做推入/退出动画，而不是每层各创建一个窗口。
 */
val LocalKkInsidePageStack = staticCompositionLocalOf { false }

/**
 * U4f1：替代 Khromia 的 `FullscreenPopup`。material3 Dialog + usePlatformDefaultWidth=false。
 * passThroughTouches 无法在 Dialog 上表达（Dialog 窗口总是吃触摸），保留参数仅为调用点零改动。
 */
@Composable
fun KkFullscreenPopup(
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") passThroughTouches: Boolean = false,
    content: @Composable () -> Unit,
) {
    if (LocalKkInsidePageStack.current) {
        // 叠页面：窗口由卡片页导航栈开，这里只画内容。
        ProvideMochiOverscroll {
            Box(modifier = modifier.fillMaxSize()) { content() }
        }
        return
    }
    Dialog(
        onDismissRequest = { onDismiss?.invoke() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // Dialog 是独立窗口，组合根的 ProvideMochiOverscroll 传不进来：在窗口内再 provide 一次，
        // 全屏弹层里的列表才有 Mochi 的橡皮筋越界（否则只有平台默认拉伸）。
        ProvideMochiOverscroll {
            Box(modifier = modifier.fillMaxSize()) { content() }
        }
    }
}

/** 提示/状态文案的通用样式占位（替代 Khromia KkToastDefaults 的取色）。 */
object KkToastDefaults {
    const val Alpha: Float = 0.95f
    const val SHORT_DURATION: Long = Toast.SHORT_DURATION

    val color: Color
        @Composable get() = MaterialTheme.colorScheme.surfaceContainerHigh

    val contentColor: Color
        @Composable get() = MaterialTheme.colorScheme.onSurface

    /** 上游：卡片底部留白 = 屏幕短边 * 0.2f。 */
    const val BottomScreenFraction: Float = 0.2f

    /** 上游：卡片最大宽度 = 屏幕短边 * 0.7f。 */
    const val MaxWidthScreenFraction: Float = 0.7f

    /** 提示文字样式（沿用 Mochi 的正文级字阶）。 */
    val textStyle: androidx.compose.ui.text.TextStyle
        @Composable get() = MaterialTheme.typography.bodyMedium
}

/** 屏幕短边（dp），替代 Khromia 的 screenSizeMin。 */
val screenSizeMin: Dp
    @Composable get() = with(androidx.compose.ui.platform.LocalConfiguration.current) {
        androidx.compose.ui.unit.Dp(minOf(screenWidthDp, screenHeightDp).toFloat())
    }
