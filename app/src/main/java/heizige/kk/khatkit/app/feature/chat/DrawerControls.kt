package heizige.kk.khatkit.app.feature.chat

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.uikit.mochi.KkMotionSpecs
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.theme.MochiTheme

private val groupSpring = ui.feice.mochi.anim.mochiSpring<IntSize>(durationMillis = 300,
    visibilityThreshold = IntSize.VisibilityThreshold)
private val groupFade = tween<Float>(durationMillis = 250, delayMillis = 40)
private val groupTurn = tween<Float>(durationMillis = 250)
private val switchSpec = tween<Float>(KkMotionSpecs.OpenDurationMs)

@Composable
internal fun ExpandAgentContent(expanded: Boolean, content: @Composable () -> Unit) {
    if (rememberKkReduceMotion()) {
        if (expanded) content()
        return
    }
    // Start at the restored state, including rows first composed by the lazy list.
    val state = remember { MutableTransitionState(expanded) }
    state.targetState = expanded
    AnimatedVisibility(
        visibleState = state,
        enter = expandVertically(groupSpring, expandFrom = Alignment.Top) + fadeIn(groupFade),
        exit = shrinkVertically(groupSpring, shrinkTowards = Alignment.Top) + fadeOut(groupTurn),
    ) { content() }
}

@Composable
internal fun DisclosureArrow(expanded: Boolean) {
    val target = if (expanded) 90f else 0f
    val angle by animateFloatAsState(target, if (rememberKkReduceMotion()) snap() else groupTurn)
    MochiLucideIcon("chevron-right", size = 20.dp, modifier = Modifier.graphicsLayer { rotationZ = angle },
        tint = MochiTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun WorkflowGlyph(showChat: Boolean) {
    val progress by animateFloatAsState(if (showChat) 1f else 0f,
        if (rememberKkReduceMotion()) snap() else switchSpec)
    Box(contentAlignment = Alignment.Center) {
        MochiLucideIcon("workflow", modifier = Modifier.graphicsLayer { alpha = 1f - progress; rotationZ = 15f * progress })
        MochiLucideIcon("message-circle", modifier = Modifier.graphicsLayer { alpha = progress; rotationZ = -15f * (1f - progress) })
    }
}
