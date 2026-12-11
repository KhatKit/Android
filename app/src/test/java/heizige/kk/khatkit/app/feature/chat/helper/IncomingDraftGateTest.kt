package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.feature.chat.hooks.ChatInputState
import org.junit.Assert.*
import org.junit.Test

class IncomingDraftGateTest {
    @Test fun returningFromConfigurationKeepsEditedTextAndAttachments() {
        val gate = IncomingDraftGate()
        val state = ChatInputState()
        val attachments = listOf("content://share/a.pdf")
        fun enter() {
            if (gate.claim("original", attachments)) {
                state.setMessageText("original")
                state.messageContent = listOf(UIMessagePart.Document("file:///a.pdf", "a.pdf"))
            }
        }
        enter()
        state.setMessageText("edited before connecting")
        val before = state.getContents()
        enter()
        assertEquals(before, state.getContents())
        assertEquals(2, state.getContents().size)
        assertFalse(state.isEmpty())
        assertTrue(gate.claim("a different incoming draft", attachments))
    }
}
