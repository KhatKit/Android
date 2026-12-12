package heizige.kk.khatkit.app.feature.chat

import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.feature.chat.hooks.ChatInputState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class ChatInputQuoteTest {
    @Test
    fun restoredEditingDraftKeepsTextPartOrderAndHistoryAttachments() {
        val state = ChatInputState()
        val image = UIMessagePart.Image("file:///history.png")
        val added = UIMessagePart.Audio("file:///new.wav")
        state.editingMessage = Uuid.random()
        state.setContents(listOf(UIMessagePart.Text("first"), image, UIMessagePart.Text("last")))
        state.messageContent = state.messageContent + added
        state.setMessageText("changed")

        val restored = ChatInputState().also { it.restoreDraft(state.toDraft()) }
        assertEquals(state.getContents(), restored.getContents())
        assertEquals(state.editingMessage, restored.editingMessage)
        assertFalse(restored.shouldDeleteFileOnRemove(image))
        assertTrue(restored.shouldDeleteFileOnRemove(added))
    }

    @Test
    fun multilineSelectionStaysInQuoteAndAttachmentsKeepTheirOrder() {
        val state = ChatInputState()
        val image = UIMessagePart.Image("file:///image.png")
        val document = UIMessagePart.Document("file:///notes.txt", "notes.txt", "text/plain")
        state.messageContent = listOf(image, document)
        state.setMessageText("Explain this")
        state.setQuote("Assistant", "selected line\n\nanother line")

        assertEquals(
            listOf(
                UIMessagePart.Text("> Assistant: selected line\n> \n> another line\n\nExplain this"),
                image,
                document,
            ),
            state.getContents(),
        )
        state.clearInput()
        assertNull(state.quote)
        assertTrue(state.isEmpty())
    }

    @Test
    fun dismissingQuotePreservesDraftAndAttachments() {
        val state = ChatInputState()
        val audio = UIMessagePart.Audio("file:///voice.wav")
        state.messageContent = listOf(audio)
        state.setMessageText("Voice transcript")
        state.setQuote("Me", "selection")
        state.clearQuote()

        assertEquals(listOf(UIMessagePart.Text("Voice transcript"), audio), state.getContents())
    }

    @Test
    fun editingClearsPendingQuoteAndKeepsEarlierTextParts() {
        val state = ChatInputState()
        state.setQuote("Assistant", "selection")
        state.editingMessage = Uuid.random()
        val image = UIMessagePart.Image("file:///old.png")
        state.setContents(listOf(UIMessagePart.Text("first"), image, UIMessagePart.Text("last")))
        state.setMessageText("edited")
        state.setQuote("Assistant", "should be ignored")

        assertNull(state.quote)
        assertEquals(
            listOf(UIMessagePart.Text("first"), image, UIMessagePart.Text("edited")),
            state.getContents(),
        )
    }

    @Test
    fun quoteOnlyCanBeSentButBlankSelectionCannot() {
        val state = ChatInputState()
        state.setQuote("Me", " \n ")
        assertTrue(state.isEmpty())
        state.setQuote("Me", "selected")
        assertFalse(state.isEmpty())
        assertEquals(listOf(UIMessagePart.Text("> Me: selected")), state.getContents())
    }
}
