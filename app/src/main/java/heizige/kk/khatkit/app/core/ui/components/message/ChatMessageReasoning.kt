package heizige.kk.khatkit.app.core.ui.components.message

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import heizige.kk.khatkit.app.core.ui.components.ui.LocalChainTitleHighlight
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import heizige.kk.khatkit.app.core.ui.components.ui.ChainOfThoughtScope
import heizige.kk.khatkit.app.core.ui.context.LocalSettings
import ui.feice.mochi.effect.symbol.MochiSymbolEffect
import ui.feice.mochi.effect.symbol.mochiSymbolEffect
import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurText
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
) {
    var expandState by mutableStateOf(ReasoningCardState.Collapsed)
    var duration by mutableStateOf(initialDuration)

    fun onExpandedChange(nextExpanded: Boolean, loading: Boolean) {
        expandState = if (loading) {
            if (nextExpanded) ReasoningCardState.Expanded else ReasoningCardState.Preview
        } else {
            if (nextExpanded) ReasoningCardState.Expanded else ReasoningCardState.Collapsed
        }
    }
}

@Composable
private fun rememberReasoningState(reasoning: UIMessagePart.Reasoning): Pair<ReasoningState, Boolean> {
    val settings = LocalSettings.current
    val loading = reasoning.finishedAt == null
    val scrollState = rememberScrollState()
    val reduceMotion = rememberKkReduceMotion()

    val state = remember(reasoning.createdAt) {
        ReasoningState(
            scrollState = scrollState,
            initialDuration = reasoning.finishedAt?.let { it - reasoning.createdAt }
                ?: (Clock.System.now() - reasoning.createdAt)
        )
    }

    LaunchedEffect(reasoning.reasoning, loading, reduceMotion) {
        if (loading) {
            if (!state.expandState.expanded && settings.displaySetting.showThinkingContent)
                state.expandState = ReasoningCardState.Preview
            if (reduceMotion) scrollState.scrollTo(scrollState.maxValue)
            else scrollState.animateScrollTo(scrollState.maxValue)
        } else {
            if (state.expandState.expanded) {
                state.expandState = if (settings.displaySetting.autoCloseThinking)
                    ReasoningCardState.Collapsed
                else
                    ReasoningCardState.Expanded
            }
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
fun ChainOfThoughtScope.ChatMessageReasoningStep(
    reasoning: UIMessagePart.Reasoning,
    model: Model?,
    assistant: Assistant?,
) {
    val (state, loading) = rememberReasoningState(reasoning)
    val thinkingTitle = reasoning.reasoning.extractThinkingTitle()
    val showThinkingTitle = loading && thinkingTitle != null
    val chatFontFamily = LocalTextStyle.current.fontFamily

    // 与工具调用行同一套皮：圆角底块（左图标 + 标题 + 可点击展开），
    // 展开/折叠由尾部上下箭头表达（见 ChainOfThoughtScope.OptionItemStep）。
    // `wrapContent = true`：展开的思考内容落在这一块之内（与标题行同一张卡），
    // 而不是块外的第二张卡 —— 工具行仍用默认值，观感不变。
    ControlledOptionItemStep(
        expanded = state.expandState != ReasoningCardState.Collapsed,
        onExpandedChange = { state.onExpandedChange(it, loading) },
        wrapContent = true,
        icon = {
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
        label = {
            if (showThinkingTitle) {
                ReasoningTitle(title = thinkingTitle!!)
            } else {
                Text(
                    text = stringResource(
                        R.string.deep_thinking_seconds,
                        state.duration.toDouble(DurationUnit.SECONDS).toFloat()
                    ),
                    style = MochiTheme.textStyles.titleMedium.copy(fontFamily = chatFontFamily),
                    color = if (LocalChainTitleHighlight.current) MochiTheme.colorScheme.primary else MochiTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        extra = {
            if (showThinkingTitle && state.duration > 0.seconds) {
                Text(
                    text = state.duration.toString(DurationUnit.SECONDS, 1),
                    style = MochiTheme.textStyles.footnote.copy(fontFamily = chatFontFamily),
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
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


@Composable
private fun ReasoningTitle(title: String) {
    val chatFontFamily = LocalTextStyle.current.fontFamily
    MochiBlurText(
        text = title,
        style = MochiTheme.textStyles.titleMedium.copy(fontFamily = chatFontFamily),
        color = if (LocalChainTitleHighlight.current) MochiTheme.colorScheme.primary else MochiTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}
