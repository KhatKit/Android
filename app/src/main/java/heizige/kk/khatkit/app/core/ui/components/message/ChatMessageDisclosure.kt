package heizige.kk.khatkit.app.core.ui.components.message

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.ai.core.MessageRole
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.ui.ExpandedContentPadding
import heizige.kk.khatkit.app.core.ui.context.LocalSettings
import heizige.kk.khatkit.uikit.mochi.KkMotionSpecs
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import ui.feice.mochi.anim.MochiSprings
import ui.feice.mochi.effect.content.MochiBlurTransitions
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListDisclosure

/** A disclosure may precede other steps and the answer. Let its own slot move those siblings. */
@Composable
internal fun ChatMessageItemCard(
    modifier: Modifier = Modifier,
    container: Color = chatMessageBubbleColor(MessageRole.ASSISTANT, LocalSettings.current.displaySetting),
    content: @Composable () -> Unit,
) {
    MochiListCard(
        modifier = modifier,
        colors = MochiListDefaults.colors(container = container),
        animateHeight = false,
        content = content,
    )
}

@Composable
private fun MessageReveal(visible: Boolean, content: @Composable () -> Unit) {
    if (rememberKkReduceMotion()) {
        if (visible) content()
        return
    }
    MochiBlurVisibility(
        visible = visible,
        modifier = Modifier.fillMaxWidth().clipToBounds(),
        transition = MochiBlurTransitions.Appear.copy(scale = 1f),
        contentAlignment = Alignment.TopStart,
        content = content,
    )
}

@Composable
internal fun ChatMessageDisclosure(
    title: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    leading: (@Composable () -> Unit)? = null,
    value: String? = null,
    insetContent: Boolean = true,
    content: @Composable () -> Unit,
) {
    MochiListDisclosure(
        title = title,
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        leading = leading,
        value = value,
    ) {}
    // Keep the slot composed on both sides of the change, including interrupted exits.
    MessageReveal(expanded) {
        Column(if (insetContent) Modifier.padding(ExpandedContentPadding) else Modifier) { content() }
    }
}

@Composable
internal fun ChatMessageThinkingBlock(
    steps: List<ThinkingStep>,
    content: @Composable (ThinkingStep) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val stepStates = rememberSaveableStateHolder()
    val reduceMotion = rememberKkReduceMotion()
    val rows: @Composable () -> Unit = {
        val hiddenCount = (steps.size - 2).coerceAtLeast(0)
        if (hiddenCount > 0) {
            // Only the header toggles visibility. Keep all steps under one parent as new steps arrive.
            MochiListDisclosure(
                title = stringResource(R.string.chain_of_thought_show_more_steps, hiddenCount),
                expanded = expanded,
                onExpandedChange = { expanded = it },
                leading = { MochiLucideIcon("list-ordered", size = MochiListDefaults.LeadingSize) },
            ) {}
        }
        for (index in steps.indices) {
            val step = steps[index]
            val stepKey = step.stableKey(index)
            key(stepKey) {
                // Blur slots have a fresh identity on re-entry. Keep a stable composition
                // path here so rememberSaveable can restore each tool's own disclosure.
                AnimatedVisibility(
                    visible = expanded || index >= hiddenCount,
                    enter = if (reduceMotion) EnterTransition.None else expandVertically(
                        animationSpec = MochiSprings.snappy(KkMotionSpecs.OpenDurationMs),
                        expandFrom = Alignment.Top,
                    ),
                    exit = if (reduceMotion) ExitTransition.None else shrinkVertically(
                        animationSpec = MochiSprings.smooth(KkMotionSpecs.CloseDurationMs),
                        shrinkTowards = Alignment.Top,
                    ),
                ) {
                    stepStates.SaveableStateProvider(stepKey) {
                        Column { content(step) }
                    }
                }
            }
        }
    }
    if (LocalAssistantCard.current) rows() else ChatMessageItemCard(content = rows)
}

// Streaming providers can send repeated or blank IDs. Use the full block index even when collapsed.
private fun ThinkingStep.stableKey(index: Int): String = when (this) {
    is ThinkingStep.ReasoningStep -> "reasoning:$index:${reasoning.createdAt}"
    is ThinkingStep.ToolStep -> "tool:$index:${tool.toolCallId}"
    is ThinkingStep.ServerToolStep -> "server:$index:${tool.toolCallId}"
}
