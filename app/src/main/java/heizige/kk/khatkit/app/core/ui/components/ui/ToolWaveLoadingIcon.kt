package heizige.kk.khatkit.app.core.ui.components.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.uikit.mochi.KkMotionSpecs
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ui.feice.mochi.anim.MochiSprings
import ui.feice.mochi.effect.content.MochiMorphIcon
import ui.feice.mochi.theme.LocalContentColor
import ui.feice.mochi.theme.MochiTheme
import kotlin.math.PI
import kotlin.math.sin

/**
 * 工具始终占 20dp；执行时保留缩小的图标，完成/取消后波纹淡出、图标回弹。
 * 一个弹簧进度同时拥有缩放与透明度；仅 loading 时订阅波纹帧时钟。
 */
@Composable
fun ToolWaveLoadingIcon(
    loading: Boolean,
    icon: ImageVector,
) {
    val reduceMotion = rememberKkReduceMotion()
    val activity = remember { Animatable(0f) }
    var phase by remember { mutableFloatStateOf(0f) }
    val ringPath = remember { Path() }
    val colors = MochiTheme.colorScheme
    val tint = LocalContentColor.current.copy(alpha = 0.7f)
    val spring = MochiSprings.snappy<Float>(KkMotionSpecs.OpenDurationMs)

    LaunchedEffect(loading, reduceMotion) {
        if (reduceMotion) {
            // 系统关闭动画时直接保留完整图标，不订阅帧、不做缩放或波动。
            activity.snapTo(0f)
            return@LaunchedEffect
        }
        launch {
            // Effect 被打断后 Animatable 从当前值和速度继续，不重置进度。
            activity.animateTo(if (loading) 1f else 0f, spring)
        }
        if (loading) {
            var previousFrame = withFrameNanos { it }
            while (isActive) {
                withFrameNanos { frame ->
                    val elapsedMillis = (frame - previousFrame) / 1_000_000f
                    // 两组波形（含 1.7 倍频）的公共周期为 20π，环绕时形状连续。
                    phase = (phase + elapsedMillis * (2f * PI.toFloat() / 2400f)) %
                        (20f * PI.toFloat())
                    previousFrame = frame
                }
            }
        }
        // loading=false 不再推进相位，保留当前轮廓直到弹簧淡出完成。
    }

    Box(
        modifier = Modifier.requiredSize(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val opacity = if (reduceMotion) 0f else activity.value.coerceIn(0f, 1f)
            if (opacity > 0f) {
                val p = phase
                val pulse = sin(p)
                // 最大轮廓（含半个线宽）小于 10dp，不侵入标题或相邻行。
                ringPath.rewind()
                ringPath.appendBlob(
                    center = center,
                    radius = (8.9f + 0.2f * pulse).dp.toPx(),
                    amplitude = 0.045f,
                    phase = p,
                )
                drawPath(
                    path = ringPath,
                    color = colors.primary,
                    alpha = 0.38f * opacity,
                    style = Stroke(width = 0.7.dp.toPx()),
                )
                ringPath.rewind()
                ringPath.appendBlob(
                    center = center,
                    radius = (8.05f - 0.15f * pulse).dp.toPx(),
                    amplitude = 0.055f,
                    phase = -p + PI.toFloat(),
                )
                drawPath(
                    path = ringPath,
                    color = colors.secondary,
                    alpha = 0.24f * opacity,
                    style = Stroke(width = 0.6.dp.toPx()),
                )
            }
        }
        MochiMorphIcon(
            icon = icon,
            tint = tint,
            size = 20.dp,
            spec = if (reduceMotion) snap() else spring,
            modifier = Modifier.graphicsLayer {
                val progress = if (reduceMotion) 0f else activity.value
                val scale = 1f - 0.24f * progress
                scaleX = scale
                scaleY = scale
            },
        )
    }
}
