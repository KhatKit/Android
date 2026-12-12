package heizige.kk.khatkit.app.feature.chat

import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.app.core.data.model.MessageNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatScrollAnchorTest {
    private fun user(text: String) = MessageNode(messages = listOf(UIMessage.user(text)))

    @Test
    fun `every send requests a scroll including the second and later messages`() {
        val state = ChatScrollAnchorState(followReply = true)
        val first = user("First")
        state.anchorNextUserMessage(emptyList())
        state.onMessagesChanged(listOf(first))
        assertEquals(1, state.scrollRequest)
        assertNull(state.nodeId)
        state.anchorNextUserMessage(listOf(first))
        state.onMessagesChanged(listOf(first))
        assertEquals(1, state.scrollRequest)
        state.onMessagesChanged(listOf(first, user("Second")))
        assertEquals(2, state.scrollRequest)
        assertNull(state.nodeId)
    }

    @Test
    fun `pinning waits for the new user node and guards keyboard close until anchored`() {
        val state = ChatScrollAnchorState()
        val first = user("First")
        val second = user("Second")
        state.anchorNextUserMessage(listOf(first))
        state.onMessagesChanged(listOf(first))
        assertNull(state.nodeId)
        state.onMessagesChanged(listOf(first, second))
        assertEquals(second.id, state.nodeId)
        assertFalse(state.allowsImeScroll(-10))
        state.scrollPending = false
        state.pinned = true
        assertFalse(state.allowsImeScroll(-10))
        assertTrue(state.allowsImeScroll(10))
    }
}
