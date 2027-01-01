package heizige.kk.khatkit.app.feature.chat

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.uikit.mochi.KkMotionSpecs
import heizige.kk.khatkit.uikit.mochi.kkPressState
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.glow.mochiPressIndication
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

private val groupSpring = ui.feice.mochi.anim.mochiSpring<IntSize>(durationMillis = 300,
    visibilityThreshold = IntSize.VisibilityThreshold)
private val groupFade = tween<Float>(durationMillis = 250, delayMillis = 40)
private val groupTurn = tween<Float>(durationMillis = 250)
private val pressFade = tween<Color>(durationMillis = 120)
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

@Composable
internal fun MochiDrawerItem(
    title: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    selected: Boolean = false, leading: @Composable () -> Unit, trailing: (@Composable () -> Unit)? = null,
) {
    val colors = MochiTheme.colorScheme
    val shape = MochiRoundedRectangle(12.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val fill by animateColorAsState(when {
        selected -> colors.secondaryContainer
        pressed -> colors.onSurface.copy(alpha = 0.08f)
        else -> Color.Transparent
    }, if (rememberKkReduceMotion()) snap() else pressFade)
    Row(
        modifier.fillMaxWidth().padding(horizontal = 12.dp).heightIn(min = 48.dp)
            .kkPressState(interaction, pressedScale = 0.98f).clip(shape).background(fill)
            .semantics { this.selected = selected }
            .clickable(interactionSource = interaction, indication = mochiPressIndication(), onClick = onClick)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(16.dp))
        Text(title, modifier = Modifier.weight(1f), style = MochiTheme.textStyles.bodyMedium,
            color = if (selected) colors.onSecondaryContainer else colors.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing?.invoke()
    }
}
