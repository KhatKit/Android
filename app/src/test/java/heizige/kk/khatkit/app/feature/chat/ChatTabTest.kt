package heizige.kk.khatkit.app.feature.chat

import heizige.kk.khatkit.app.CliChatTarget
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.feature.chat.data.ChatTab
import heizige.kk.khatkit.app.feature.chat.data.neighbourOf
import heizige.kk.khatkit.app.feature.chat.data.openTab
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatTabTest {
    private val chat = ChatTab("a", assistantId = "role")
    private val live = ChatTab("b", CliChatTarget("work", "agent"), "Project")
    private val bound = live.copy(cli = live.cli!!.copy(sessionId = "session"))

    @Test
    fun revisitsKeepOrderAndOnlyRestoreTheDestination() {
        val tabs = listOf(chat, bound).openTab(chat).openTab(live.copy(workspace = ""))
        assertEquals(listOf(chat, bound), tabs)
        val restored = Json.decodeFromString<List<ChatTab>>(Json.encodeToString(tabs))
        assertEquals(tabs, restored)
        assertEquals(Screen.Chat("a"), restored.first().route)
        assertEquals(Screen.Chat("b", cli = bound.cli), restored.last().route)
    }

    @Test
    fun distinctBackendsWorkspacesAndUnboundProcessesRemainSeparate() {
        val tabs = listOf(
            chat, live.copy(id = chat.id), live, bound.copy(id = "c"),
            bound.copy(id = "d", cli = bound.cli!!.copy(workspaceId = "other")),
            bound.copy(id = "e", cli = bound.cli.copy(agent = "other")),
        )
        assertEquals(tabs, tabs.fold(emptyList<ChatTab>()) { list, tab -> list.openTab(tab) })
    }

    @Test
    fun nativeSessionBindsOnceEvenWhenHistoryHadADifferentRoute() {
        val history = bound.copy(id = "history")
        val tabs = listOf(chat, live, history).openTab(bound)
        assertEquals(listOf(chat, bound), tabs)
        assertEquals(listOf(chat, history), tabs.openTab(history))
        assertEquals(listOf(chat), tabs.filterNot(history::matches))
    }

    @Test
    fun closingCurrentPrefersNextThenPreviousThenNewChat() {
        val last = ChatTab("c")
        val tabs = listOf(chat, live, last)
        assertEquals(last, tabs.neighbourOf(live))
        assertEquals(live, tabs.neighbourOf(last))
        assertNull(listOf(chat).neighbourOf(chat))
    }

    @Test
    fun emptyLoadingStateRetainsATitleButAnotherConversationDoesNotInheritIt() {
        val titled = bound.copy(title = "Fix sidebar")
        assertEquals(listOf(titled), listOf(titled).openTab(live))
        val other = chat.copy(id = "other")
        assertEquals(listOf(other), listOf(chat.copy(title = "Old chat")).openTab(other))
    }

    @Test
    fun projectKeepsOneChatPerRoleAndSeveralCliProcesses() {
        val other = ChatTab("other", assistantId = "otherRole")
        val secondChat = chat.copy(id = "second")
        val secondProcess = live.copy(id = "process")
        val roles = mapOf("role" to "work", "otherRole" to "elsewhere")
        val all = listOf(chat, other, secondChat, live, secondProcess, ChatTab("unbound"))
        val grouped = all.fold(emptyList<ChatTab>()) { tabs, tab -> tabs.openTab(tab) }.groupBy { it.projectId(roles) }
        val project = grouped.getValue("work")
        assertEquals(listOf(secondChat, live, secondProcess), project)
        assertEquals(live, project.neighbourOf(secondChat))
        assertEquals(listOf(other), grouped["elsewhere"])
        assertEquals(listOf(ChatTab("unbound")), grouped[null])
        val rebound = roles + ("role" to "elsewhere")
        assertEquals("elsewhere", chat.projectId(rebound))
        assertEquals("work", live.projectId(rebound))
    }
}
