package heizige.kk.khatkit.app.core.ui.components.message

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.model.AssistantAffectScope
import heizige.kk.khatkit.app.core.data.model.replaceRegexes
import heizige.kk.khatkit.app.core.ui.components.richtext.MarkdownBlock
import heizige.kk.khatkit.app.core.ui.context.LocalSettings
import ui.feice.mochi.effect.symbol.MochiSymbolEffect
import ui.feice.mochi.effect.symbol.mochiSymbolEffect
import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme
import heizige.kk.khatkit.app.core.util.extractThinkingTitle
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

enum class ReasoningCardState(val expanded: Boolean) {
    Collapsed(false),
    Preview(true),
    Expanded(true),
}

@Stable
private class ReasoningState(
    val scrollState: ScrollState,
    initialDuration: Duration,
    expansion: MutableState<ReasoningCardState>,
    userToggled: MutableState<Boolean>,
    finishedHandled: MutableState<Boolean>,
) {
    var expandState by expansion
    var userToggled by userToggled
    var finishedHandled by finishedHandled
    var duration by mutableStateOf(initialDuration)

    fun onExpandedChange(nextExpanded: Boolean) {
        userToggled = true
        expandState = if (nextExpanded) ReasoningCardState.Expanded else ReasoningCardState.Collapsed
    }
}

@Composable
private fun rememberReasoningState(reasoning: UIMessagePart.Reasoning): Pair<ReasoningState, Boolean> {
    val settings = LocalSettings.current
    val loading = reasoning.finishedAt == null
    val scrollState = rememberScrollState()
    val reduceMotion = rememberKkReduceMotion()
    val expansion = rememberSaveable(reasoning.createdAt.toString()) { mutableStateOf(ReasoningCardState.Collapsed) }
    val userToggled = rememberSaveable(reasoning.createdAt.toString()) { mutableStateOf(false) }
    val finishedHandled = rememberSaveable(reasoning.createdAt.toString()) { mutableStateOf(!loading) }

    val state = remember(reasoning.createdAt) {
        ReasoningState(
            scrollState = scrollState,
            initialDuration = reasoning.finishedAt?.let { it - reasoning.createdAt }
                ?: (Clock.System.now() - reasoning.createdAt),
            expansion = expansion,
            userToggled = userToggled,
            finishedHandled = finishedHandled,
        )
    }

    LaunchedEffect(reasoning.reasoning, loading, reduceMotion) {
        if (loading) {
            if (!state.userToggled && !state.expandState.expanded && settings.displaySetting.showThinkingContent)
                state.expandState = ReasoningCardState.Preview
            if (state.expandState == ReasoningCardState.Preview) {
                if (reduceMotion) scrollState.scrollTo(scrollState.maxValue)
                else scrollState.animateScrollTo(scrollState.maxValue)
            }
        } else {
            reasoning.finishedAt?.let { state.duration = it - reasoning.createdAt }
            if (!state.finishedHandled && state.expandState.expanded) {
                state.expandState = if (settings.displaySetting.autoCloseThinking)
                    ReasoningCardState.Collapsed
                else
                    ReasoningCardState.Expanded
            }
            state.finishedHandled = true
        }
    }

    LaunchedEffect(loading) {
        if (loading) {
            while (isActive) {
                state.duration = (reasoning.finishedAt ?: Clock.System.now()) - reasoning.createdAt
                delay(50)
            }
        }
    }

    return state to loading
}

@Composable
private fun ReasoningContent(
    reasoning: UIMessagePart.Reasoning,
    assistant: Assistant?,
    expandState: ReasoningCardState,
    scrollState: ScrollState,
    loading: Boolean,
) {
    val isPreview = expandState == ReasoningCardState.Preview
    // 思考正文用虚色：它是过程性内容，不该和正式回复抢视觉权重
    val reasoningColor = MochiTheme.colorScheme.onSurfaceVariant
    val reasoningTextStyle = MochiTheme.textStyles.bodyMedium.copy(
        fontFamily = LocalTextStyle.current.fontFamily,
        color = reasoningColor,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .let { contentModifier ->
                if (isPreview) {
                    contentModifier
                        .heightIn(max = 100.dp)
                        .mochiScrollFadeMask(scrollState)
                        .verticalScroll(
                            state = scrollState,
                            flingBehavior = MochiScrollDefaults.flingBehavior(),
                        )
                } else {
                    contentModifier
                }
            }
    ) {
        val reasoningContent = @Composable {
            // Markdown 内部有些节点直接取 LocalContentColor，这里一并压成虚色，
            // 保证整段思考正文是同一档灰，不会一半深一半浅
            CompositionLocalProvider(LocalContentColor provides reasoningColor) {
                MarkdownBlock(
                    content = reasoning.reasoning.replaceRegexes(
                        assistant = assistant,
                        scope = AssistantAffectScope.ASSISTANT,
                        visual = true,
                    ),
                    style = reasoningTextStyle,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        // 流式生成期间不启用 SelectionContainer，避免 selectable 列表并发修改导致的
        // ConcurrentModificationException（详见 ChatMessage.kt 文本块同样处理）。
        if (loading) {
            if (reasoning.reasoning.isBlank()) {
                KkLoadingSkeleton(rows = 2, avatar = false, card = false)
            } else {
                reasoningContent()
            }
        } else {
            SelectionContainer {
                reasoningContent()
            }
        }
    }
}

@Composable
fun ChatMessageReasoningStep(
    reasoning: UIMessagePart.Reasoning,
    model: Model?,
    assistant: Assistant?,
) {
    val (state, loading) = rememberReasoningState(reasoning)
    val thinkingTitle = reasoning.reasoning.extractThinkingTitle()
    val showThinkingTitle = loading && thinkingTitle != null
    ChatMessageDisclosure(
        title = if (showThinkingTitle) thinkingTitle!! else stringResource(
            R.string.deep_thinking_seconds,
            state.duration.toDouble(DurationUnit.SECONDS).toFloat(),
        ),
        expanded = state.expandState != ReasoningCardState.Collapsed,
        onExpandedChange = state::onExpandedChange,
        leading = {
            MochiIonicon(
                name = "bulb-outline",
                contentDescription = null,
                size = 20.dp,
                tint = if (loading) MochiTheme.colorScheme.primary else MochiTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.mochiSymbolEffect(
                    effect = MochiSymbolEffect.Pulse,
                    isActive = loading && !rememberKkReduceMotion(),
                ),
            )
        },
        value = state.duration.takeIf { showThinkingTitle && it > 0.seconds }
            ?.toString(DurationUnit.SECONDS, 1),
        content = {
            ReasoningContent(
                reasoning = reasoning,
                assistant = assistant,
                expandState = state.expandState,
                scrollState = state.scrollState,
                loading = loading,
            )
        },
    )
}
