package heizige.kk.khatkit.app.core.ui.components.message

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.ai.core.MessageRole
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.ui.ExpandedContentPadding
import heizige.kk.khatkit.app.core.ui.context.LocalSettings
import heizige.kk.khatkit.uikit.mochi.LocalKkContentSizeOwner
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListDisclosure

/** The same card/disclosure pair used by Mochi's About demo. Only the card animates height. */
@Composable
internal fun ChatMessageItemCard(
    modifier: Modifier = Modifier,
    container: Color = chatMessageBubbleColor(MessageRole.ASSISTANT, LocalSettings.current.displaySetting),
    content: @Composable () -> Unit,
) {
    val ownsHeight = !LocalKkContentSizeOwner.current
    val reduceMotion = rememberKkReduceMotion()
    MochiListCard(
        modifier = modifier,
        colors = MochiListDefaults.colors(container = container),
        animateHeight = ownsHeight && !reduceMotion,
    ) {
        CompositionLocalProvider(LocalKkContentSizeOwner provides true, content = content)
    }
}

@Composable
internal fun ChatMessageDisclosure(
    title: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    leading: (@Composable () -> Unit)? = null,
    value: String? = null,
    content: @Composable () -> Unit,
) {
    MochiListDisclosure(
        title = title,
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        leading = leading,
        value = value,
    ) {
        Box(Modifier.padding(ExpandedContentPadding)) { content() }
    }
}

@Composable
internal fun ChatMessageThinkingBlock(
    steps: List<ThinkingStep>,
    content: @Composable (ThinkingStep) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val stepStates = rememberSaveableStateHolder()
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
        val firstVisible = if (expanded) 0 else hiddenCount
        for (index in firstVisible until steps.size) {
            val step = steps[index]
            val stepKey = step.stableKey(index)
            key(stepKey) {
                stepStates.SaveableStateProvider(stepKey) { content(step) }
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
