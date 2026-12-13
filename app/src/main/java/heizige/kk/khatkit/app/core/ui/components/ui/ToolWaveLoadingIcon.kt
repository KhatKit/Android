package heizige.kk.khatkit.app.core.ui.components.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.uikit.mochi.KkMotionSpecs
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import ui.feice.mochi.anim.MochiSprings
import ui.feice.mochi.effect.content.MochiMorphIcon
import ui.feice.mochi.theme.LocalContentColor
import ui.feice.mochi.theme.MochiTheme

/** A fixed slot keeps the title still while a running tool grows and gains a background. */
@Composable
fun ToolWaveLoadingIcon(
    loading: Boolean,
    icon: ImageVector,
    activity: Animatable<Float, AnimationVector1D> = remember { Animatable(0f) },
) {
    val reduceMotion = rememberKkReduceMotion()
    val colors = MochiTheme.colorScheme
    val tint = LocalContentColor.current.copy(alpha = 0.7f)
    val spring = MochiSprings.snappy<Float>(KkMotionSpecs.OpenDurationMs)

    LaunchedEffect(loading, reduceMotion) {
        val target = if (loading) 1f else 0f
        if (reduceMotion) activity.snapTo(target) else activity.animateTo(target, spring)
    }

    Box(
        modifier = Modifier
            .requiredSize(32.dp)
            .clip(MochiTheme.shapes.small)
            .drawBehind {
                drawRect(
                    color = colors.primaryContainer,
                    alpha = activity.value.coerceIn(0f, 1f),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        MochiMorphIcon(
            icon = icon,
            tint = lerp(tint, colors.onPrimaryContainer, activity.value.coerceIn(0f, 1f)),
            size = 20.dp,
            spec = if (reduceMotion) snap() else spring,
            modifier = Modifier.graphicsLayer {
                val scale = 1f + 0.2f * activity.value
                scaleX = scale
                scaleY = scale
            },
        )
    }
}
