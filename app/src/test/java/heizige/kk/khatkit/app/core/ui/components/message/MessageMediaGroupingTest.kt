package heizige.kk.khatkit.app.core.ui.components.message

import heizige.kk.khatkit.ai.ui.ServerToolStatus
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.feature.genui.data.GENERATIVE_UI_TOOL_NAME
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageMediaGroupingTest {
    @Test
    fun `mixed photos and videos share an album without moving the caption`() {
        val media = listOf(
            UIMessagePart.Image("file:///photo.jpg"),
            UIMessagePart.Video("file:///movie.mp4"),
            UIMessagePart.Image("file:///other.jpg"),
        )
        val caption = UIMessagePart.Text("这组三张放在一起")
        val blocks = (media + caption).groupMessageParts()

        assertEquals(2, blocks.size)
        assertEquals(media, (blocks[0] as MessagePartBlock.MediaBlock).parts)
        assertEquals(caption, (blocks[1] as MessagePartBlock.ContentBlock).part)
        assertEquals(3, (blocks[1] as MessagePartBlock.ContentBlock).index)
    }

    @Test
    fun `albums never cross text documents or thinking steps`() {
        val original = listOf(
            UIMessagePart.Image("first"),
            UIMessagePart.Text("前面的图片"),
            UIMessagePart.Video("second"),
            UIMessagePart.Document("file", "notes.pdf", "application/pdf"),
            UIMessagePart.Reasoning("推理"),
            UIMessagePart.Tool("tool", "search_web", "{}"),
            UIMessagePart.ServerTool("server", "search", status = ServerToolStatus.COMPLETED),
            UIMessagePart.Image("third"),
            UIMessagePart.Audio("audio"),
        )
        val blocks = original.groupMessageParts()

        assertEquals(original, blocks.flatMap { it.originalParts() })
        assertEquals(listOf(0, 2, 7), blocks.filterIsInstance<MessagePartBlock.MediaBlock>().map { it.index })
        assertEquals(3, blocks.filterIsInstance<MessagePartBlock.ThinkingBlock>().single().steps.size)
    }

    @Test
    fun `successful chart stays between its surrounding albums`() {
        val chart = UIMessagePart.Tool(
            toolCallId = "chart",
            toolName = CHART_DISPLAY_TOOL_NAME,
            input = "{}",
            output = listOf(UIMessagePart.Text("""{"success":true}""")),
        )
        val original = listOf(UIMessagePart.Image("before"), chart, UIMessagePart.Video("after"))
        val blocks = original.groupMessageParts()

        assertTrue(blocks[1] is MessagePartBlock.ChartBlock)
        assertEquals(original, blocks.flatMap { it.originalParts() })
    }

    @Test
    fun `executed generative UI stays inline including errors while pending calls stay in thinking`() {
        val pending = UIMessagePart.Tool("pending", GENERATIVE_UI_TOOL_NAME, "{}")
        val complete = pending.copy(toolCallId = "complete", output = listOf(UIMessagePart.Text("""{"success":true}""")))
        val failed = pending.copy(toolCallId = "error", output = listOf(UIMessagePart.Text("""{"success":false}""")))
        val parts = listOf(pending, complete, failed, UIMessagePart.Text("After UI"))
        val blocks = parts.groupMessageParts()

        assertTrue(blocks[0] is MessagePartBlock.ThinkingBlock)
        assertEquals(listOf(complete, failed), blocks.drop(1).take(2).map { (it as MessagePartBlock.ContentBlock).part })
        assertEquals(parts, blocks.flatMap { it.originalParts() })
    }

    @Test
    fun `duplicate urls and pending generated images are retained`() {
        val original = listOf(
            UIMessagePart.Image(""),
            UIMessagePart.Image("data:image/png;base64,"),
            UIMessagePart.Image("same"),
            UIMessagePart.Image("same"),
        )
        assertEquals(original, original.groupMessageParts().flatMap { it.originalParts() })
        assertTrue(emptyList<UIMessagePart>().groupMessageParts().isEmpty())
    }

    private fun MessagePartBlock.originalParts(): List<UIMessagePart> = when (this) {
        is MessagePartBlock.MediaBlock -> parts
        is MessagePartBlock.ContentBlock -> listOf(part)
        is MessagePartBlock.ChartBlock -> listOf(tool)
        is MessagePartBlock.ThinkingBlock -> steps.map {
            when (it) {
                is ThinkingStep.ReasoningStep -> it.reasoning
                is ThinkingStep.ToolStep -> it.tool
                is ThinkingStep.ServerToolStep -> it.tool
            }
        }
    }
}
