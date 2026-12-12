package heizige.kk.khatkit.app.core.ui.components.message

import androidx.compose.ui.util.fastForEachIndexed
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.ai.ui.ToolApprovalState
import heizige.kk.khatkit.app.core.util.JsonInstant
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import heizige.kk.khatkit.app.feature.genui.data.GENERATIVE_UI_TOOL_NAME

internal const val CHART_DISPLAY_TOOL_NAME = "chart_display"

/**
 * 思考步骤类型，用于分组 Reasoning、客户端 Tool 和 ServerTool
 */
sealed interface ThinkingStep {
    data class ReasoningStep(
        val reasoning: UIMessagePart.Reasoning,
    ) : ThinkingStep

    data class ToolStep(
        val tool: UIMessagePart.Tool,
    ) : ThinkingStep

    data class ServerToolStep(
        val tool: UIMessagePart.ServerTool,
    ) : ThinkingStep
}

/**
 * 该步骤是否走 `ChainOfThoughtScope.OptionItemStep` 的「圆角底块」形态（MochiOptionItem）。
 *
 * 全是圆角底块的块据此判断能否去掉卡片底与时间线槽，让底块直接铺满消息宽度；
 * `ask_user` 是交互表单（走裸行 + 输入框），不参与该形态。
 */
fun ThinkingStep.usesOptionItemStyle(): Boolean = when (this) {
    is ThinkingStep.ReasoningStep -> true
    is ThinkingStep.ServerToolStep -> true
    is ThinkingStep.ToolStep -> tool.toolName != ASK_USER_TOOL_NAME
}

/**
 * 消息部分块类型，用于保持渲染顺序
 */
sealed interface MessagePartBlock {
    data class ThinkingBlock(val steps: List<ThinkingStep>) : MessagePartBlock
    data class ContentBlock(val part: UIMessagePart, val index: Int) : MessagePartBlock
    /** 同一次消息里连续的图片与视频共用相册，不跨过文字或工具结果重排。 */
    data class MediaBlock(val parts: List<UIMessagePart>, val index: Int) : MessagePartBlock

    /** 成功执行的 chart_display 工具调用，在正文中以图表卡片展示 */
    data class ChartBlock(val tool: UIMessagePart.Tool, val index: Int) : MessagePartBlock
}

/**
 * 按原顺序合并思考步骤与媒体相册，文字、文档和图表仍是各自的内容块。
 */
fun List<UIMessagePart>.groupMessageParts(): List<MessagePartBlock> {
    val result = mutableListOf<MessagePartBlock>()
    var currentThinkingSteps = mutableListOf<ThinkingStep>()
    val currentMedia = mutableListOf<UIMessagePart>()
    var mediaStartIndex = 0

    fun flushThinkingSteps() {
        if (currentThinkingSteps.isNotEmpty()) {
            result.add(MessagePartBlock.ThinkingBlock(currentThinkingSteps.toList()))
            currentThinkingSteps = mutableListOf()
        }
    }

    fun flushMedia() {
        if (currentMedia.isNotEmpty()) {
            result.add(MessagePartBlock.MediaBlock(currentMedia.toList(), mediaStartIndex))
            currentMedia.clear()
        }
    }

    this.fastForEachIndexed { index, part ->
        if (part is UIMessagePart.Image || part is UIMessagePart.Video) {
            flushThinkingSteps()
            if (currentMedia.isEmpty()) mediaStartIndex = index
            currentMedia.add(part)
            return@fastForEachIndexed
        }
        flushMedia()
        when (part) {
            is UIMessagePart.Reasoning -> {
                currentThinkingSteps.add(ThinkingStep.ReasoningStep(part))
            }

            is UIMessagePart.Tool -> {
                if (part.toolName == GENERATIVE_UI_TOOL_NAME && !part.isPending &&
                    part.approvalState !is ToolApprovalState.Denied
                ) {
                    flushThinkingSteps()
                    result.add(MessagePartBlock.ContentBlock(part, index))
                } else if (part.isSuccessfulChartDisplay()) {
                    // chart_display 成功时切成独立块，避免被塞进思考链里
                    flushThinkingSteps()
                    result.add(MessagePartBlock.ChartBlock(part, index))
                } else {
                    currentThinkingSteps.add(ThinkingStep.ToolStep(part))
                }
            }

            is UIMessagePart.ServerTool -> {
                currentThinkingSteps.add(ThinkingStep.ServerToolStep(part))
            }

            else -> {
                flushThinkingSteps()
                result.add(MessagePartBlock.ContentBlock(part, index))
            }
        }
    }
    flushThinkingSteps()
    flushMedia()
    return result
}

private fun UIMessagePart.Tool.isSuccessfulChartDisplay(): Boolean {
    if (toolName != CHART_DISPLAY_TOOL_NAME || !isExecuted) return false
    val outputText = output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
    val result = runCatching { JsonInstant.parseToJsonElement(outputText) }.getOrNull() as? JsonObject
    return (result?.get("success") as? JsonPrimitive)?.booleanOrNull == true
}
