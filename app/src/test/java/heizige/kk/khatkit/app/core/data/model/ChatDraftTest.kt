package heizige.kk.khatkit.app.core.data.model

import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.util.JsonInstant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class ChatDraftTest {
    @Test
    fun `editing attachments and quotes survive a restart`() {
        val original = UIMessagePart.Image("file:///uploads/history.jpg")
        val added = UIMessagePart.Image("file:///uploads/draft.jpg")
        val draft = ChatDraft(
            text = "Updated text",
            parts = listOf(original, added),
            editingMessageId = Uuid.random(),
            editingParts = listOf(UIMessagePart.Text("Old text"), original),
            quoteSender = "User",
            quoteText = "A quote",
        )
        val decoded = JsonInstant.decodeFromString<ChatDraft>(JsonInstant.encodeToString(draft))
        assertEquals(draft, decoded)
        assertEquals(setOf(added.url), decoded.ownedFileUrls())
        assertFalse(decoded.isEmpty())
    }

    @Test
    fun `stale editing state keeps new attachments without claiming history files`() {
        val history = UIMessagePart.Image("file:///uploads/history.jpg")
        val added = UIMessagePart.Image("file:///uploads/new.jpg")
        val draft = ChatDraft(text = "Keep me", parts = listOf(history, added),
            editingMessageId = Uuid.random(), editingParts = listOf(history))
        val restored = draft.withoutEditing()
        assertEquals("Keep me", restored.text)
        assertEquals(listOf(added), restored.parts)
        assertNull(restored.editingMessageId)
        assertEquals(setOf(added.url), restored.ownedFileUrls())
    }

    @Test
    fun `quote only drafts are preserved and old drafts decode with defaults`() {
        assertTrue(ChatDraft().isEmpty())
        assertFalse(ChatDraft(quoteText = "Quoted text").isEmpty())
        assertEquals(ChatDraft(text = "Text"), JsonInstant.decodeFromString<ChatDraft>("""{"text":"Text"}"""))
    }
}
