package heizige.kk.khatkit.app.core.ui.components.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.MochiGlassSurface
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

/** 提示条沿用面板材质，独立于栏按钮开关。文字用主题前景色，玻璃跟随主题明暗。 */
@Composable
internal fun FeedbackSurface(
    accent: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val radius = 26.dp
    val tint = accent.copy(alpha = 0.10f)
    val shape = MochiRoundedRectangle(radius)
    val material = MochiTheme.materials.sheetGlass
    val surface = MochiTheme.colorScheme.surface
    if (material == null || LocalMochiBackdrop.current == null) {
        Box(modifier.background(tint.compositeOver(surface), shape)) { content() }
        return
    }
    MochiGlassSurface(
        modifier = modifier,
        material = material.copy(adaptive = false, fallback = surface),
        cornerRadius = radius,
    ) {
        Box(Modifier.matchParentSize().background(tint, shape))
        content()
    }
}
