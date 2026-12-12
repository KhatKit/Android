package heizige.kk.khatkit.app.feature.genui

import heizige.kk.khatkit.ai.ui.ToolApprovalState
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.ui.components.message.MessagePartBlock
import heizige.kk.khatkit.app.core.ui.components.message.groupMessageParts
import heizige.kk.khatkit.app.feature.genui.data.GENERATIVE_UI_TOOL_NAME
import heizige.kk.khatkit.app.feature.genui.data.GenerativeUiResult
import heizige.kk.khatkit.app.feature.genui.data.generativeUiResult
import heizige.kk.khatkit.app.feature.genui.data.generativeUiRetryMessage
import heizige.kk.khatkit.app.feature.genui.data.parseGenerativeUiSpec
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.*
import org.junit.Test

class GenerativeUiResultTest {
    private fun tool(output: String? = null) = UIMessagePart.Tool(
        toolCallId = "tip-form",
        toolName = GENERATIVE_UI_TOOL_NAME,
        input = "{}",
        output = output?.let { listOf(UIMessagePart.Text(it)) }.orEmpty(),
    )

    @Test fun pendingSuccessfulAndFailedCallsKeepOneInlinePosition() {
        val pending = tool()
        val ready = tool("""{"tree":{"kind":"Text","text":"Bill"}}""")
        val failed = tool("""{"success":false,"error":"INVALID_GENERATIVE_UI","diagnostic":"Icon.name: unknown icon calculator"}""")
        assertEquals(GenerativeUiResult.Pending, pending.generativeUiResult())
        assertTrue(ready.generativeUiResult() is GenerativeUiResult.Ready)
        assertEquals(
            GenerativeUiResult.Failed("INVALID_GENERATIVE_UI", "Icon.name: unknown icon calculator"),
            failed.generativeUiResult(),
        )
        listOf(pending, ready, failed).forEach {
            assertEquals(listOf(MessagePartBlock.ContentBlock(it, 0)), listOf(it).groupMessageParts())
        }
        // Pending approval must keep its approve/deny controls instead of showing a spinner.
        val approval = pending.copy(approvalState = ToolApprovalState.Pending)
        assertTrue(listOf(approval).groupMessageParts().single() is MessagePartBlock.ThinkingBlock)
    }

    @Test fun invalidStoredResultsRetainTheDiagnosticAndNeverRenderAFailedTree() {
        val invalid = tool("""{"tree":{"kind":"Icon","name":"calculator"}}""").generativeUiResult()
        assertTrue(invalid is GenerativeUiResult.Failed)
        assertTrue((invalid as GenerativeUiResult.Failed).diagnostic.contains("Icon.name"))
        val withTree = """{"success":false,"tree":{"kind":"Text","text":"Must not render"}}"""
        assertTrue(tool(withTree).generativeUiResult() is GenerativeUiResult.Failed)
        assertThrows(IllegalArgumentException::class.java) {
            parseGenerativeUiSpec(Json.parseToJsonElement(withTree))
        }
        assertTrue(tool("not JSON").generativeUiResult() is GenerativeUiResult.Failed)
        assertTrue(tool().copy(output = listOf(UIMessagePart.Text(""))).generativeUiResult() is GenerativeUiResult.Failed)
    }

    @Test fun retryPreservesTheFailedCallAndDiagnosticAndRejectsOtherCalls() {
        val failed = tool("""{"success":false,"error":"INVALID_GENERATIVE_UI","diagnostic":"Text.fontSize: unknown property"}""")
        val retry = Json.parseToJsonElement(failed.generativeUiRetryMessage()).jsonObject
        assertEquals("generative_ui_retry", retry["type"]?.jsonPrimitive?.content)
        assertEquals("tip-form", retry["tool_call_id"]?.jsonPrimitive?.content)
        assertEquals("Text.fontSize: unknown property", retry["diagnostic"]?.jsonPrimitive?.content)
        assertEquals("{}", retry["arguments"].toString())
        assertThrows(IllegalStateException::class.java) { tool().generativeUiRetryMessage() }
        assertThrows(IllegalStateException::class.java) {
            tool("""{"tree":{"kind":"Text","text":"Ready"}}""").generativeUiRetryMessage()
        }
        assertThrows(IllegalArgumentException::class.java) {
            failed.copy(toolName = "another_tool").generativeUiRetryMessage()
        }
    }

    @Test fun runtimeErrorsRemainDistinctAndDiagnosticsAreBounded() {
        assertEquals(
            GenerativeUiResult.Failed("WASM_UNAVAILABLE", "Runtime unavailable"),
            tool("""{"success":false,"error":"WASM_UNAVAILABLE","message":"Runtime unavailable"}""").generativeUiResult(),
        )
        val failure = tool("""{"success":false,"diagnostic":"${"x".repeat(2000)}"}""")
            .generativeUiResult() as GenerativeUiResult.Failed
        assertEquals(500, failure.diagnostic.length)
    }
}
