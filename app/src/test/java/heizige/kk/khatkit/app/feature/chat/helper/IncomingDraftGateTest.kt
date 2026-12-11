package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.feature.chat.hooks.ChatInputState
import org.junit.Assert.*
import org.junit.Test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class IncomingDraftGateTest {
    @Test fun leavingPageDoesNotCancelOrDuplicateConversationImport() = runBlocking {
        val gate = IncomingDraftGate()
        val copyReady = CompletableDeferred<Unit>()
        val finished = CompletableDeferred<Unit>()
        val owner = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        var copied = 0
        var completed = 0
        try {
            val page = launch(start = CoroutineStart.UNDISPATCHED) {
                gate.launchOnce(owner, "shared draft", listOf("content://a.pdf")) {
                    copied++
                    copyReady.await()
                    completed++
                    finished.complete(Unit)
                }
                awaitCancellation()
            }
            page.cancel()
            assertNull(gate.launchOnce(owner, "shared draft", listOf("content://a.pdf")) { copied++ })
            copyReady.complete(Unit)
            finished.await()
            assertEquals(1, copied)
            assertEquals(1, completed)
        } finally {
            owner.cancel()
        }
    }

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
