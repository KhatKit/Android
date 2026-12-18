package heizige.kk.khatkit.app.feature.orca

import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.model.GroupChat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class OrcaPanelTest {
    @Test fun keepsOlderRunningJobsAndOnlyRecentDirectChats() {
        val chats = List(12) { Conversation.ofId(Uuid.random()) }
        val group = Conversation.ofId(Uuid.random()).copy(type = GroupChat.TYPE_GROUP)
        val running = setOf(chats[11].id, chats[10].id, group.id)
        val rows = panelConversations(listOf(group) + chats, running, mapOf(chats[0].id to Long.MAX_VALUE, chats[1].id to 0L))
        assertEquals(chats.takeLast(2) + chats.take(8), rows.map { it.conversation })
        assertTrue(rows.take(2).all { it.running })
        assertTrue(rows[2].failed)
        assertFalse(rows[2].running)
        assertFalse(rows[3].failed)
    }
}
