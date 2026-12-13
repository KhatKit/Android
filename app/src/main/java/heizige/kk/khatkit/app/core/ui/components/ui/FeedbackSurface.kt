package heizige.kk.khatkit.app.core.ui.components.ui

import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.MochiGlassSurface
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiGlassStyle
import ui.feice.mochi.theme.MochiGraphics
import ui.feice.mochi.theme.MochiTheme
import java.util.function.Consumer

/** 提示条沿用面板材质，独立于栏按钮开关。文字用主题前景色，玻璃跟随主题明暗。 */
@Composable
internal fun FeedbackSurface(
    accent: Color,
    modifier: Modifier = Modifier,
    blurWindow: Window? = null,
    content: @Composable () -> Unit,
) {
    val radius = 26.dp
    val tint = accent.copy(alpha = 0.10f)
    val shape = MochiRoundedRectangle(radius)
    val material = MochiTheme.materials.sheetGlass
    val surface = MochiTheme.colorScheme.surface
    if (material == null || LocalMochiBackdrop.current == null) {
        val background = if (material != null && blurWindow != null &&
            rememberWindowBlur(blurWindow, radius, material.style)
        ) {
            surface.copy(alpha = if (material.style == MochiGlassStyle.Regular) 0.70f else 0.80f)
        } else {
            surface
        }
        Box(modifier.background(tint.compositeOver(background), shape)) { content() }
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

/** 只用于刚好包住提示条的独立窗口。系统按窗口背景的圆角轮廓模糊，背景色仍由 Compose 绘制。 */
@Composable
private fun rememberWindowBlur(window: Window, radius: Dp, style: MochiGlassStyle): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !window.decorView.isHardwareAccelerated) return false
    val manager = window.context.getSystemService(WindowManager::class.java) ?: return false
    val density = LocalDensity.current
    val corner = with(density) { radius.toPx() }
    val blur = when (style) {
        MochiGlassStyle.Regular -> 16.dp
        MochiGlassStyle.Thick -> 24.dp
        MochiGlassStyle.Frosted -> 28.dp
    }
    val pixels = with(density) { (blur * MochiGraphics.blurScale).roundToPx().coerceAtMost(150) }
    var enabled by remember(window, corner, pixels) { mutableStateOf(false) }
    DisposableEffect(window, manager, corner, pixels) {
        val previous = window.decorView.background
        val listener = Consumer<Boolean> { enabled = it }
        window.setBackgroundDrawable(GradientDrawable().apply {
            setColor(android.graphics.Color.TRANSPARENT)
            cornerRadius = corner
        })
        window.setBackgroundBlurRadius(pixels)
        manager.addCrossWindowBlurEnabledListener(listener)
        onDispose {
            manager.removeCrossWindowBlurEnabledListener(listener)
            window.setBackgroundBlurRadius(0)
            window.setBackgroundDrawable(previous)
        }
    }
    return enabled
}
