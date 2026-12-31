package heizige.kk.khatkit.app.feature.orca

import heizige.kk.khatkit.app.feature.orca.data.*
import heizige.kk.khatkit.app.feature.orca.helper.*
import heizige.kk.khatkit.app.feature.workspace.helper.TerminalChatState
import kotlin.uuid.Uuid
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class CliWritersTest {
    @Test fun onlyOneTerminalCanAcquireAnIdentity() = runBlocking {
        val writers = CliWriters()
        val key = CliWriters.Key("project", "codex", "native")
        val tabs = List(64) { Uuid.random() }
        val winner = tabs.map { tab ->
            async(Dispatchers.Default) { tab.takeIf { writers.reserve(key, tab) } }
        }.awaitAll().filterNotNull().single()
        assertTrue(writers.reserve(key.copy(root = "other"), Uuid.random()))
        assertTrue(writers.reserve(key.copy(agent = "claude"), Uuid.random()))
        writers.release(tabs.first { it != winner })
        assertFalse(writers.reserve(key, Uuid.random()))
        writers.release(winner)
        assertTrue(writers.reserve(key, Uuid.random()))
    }

    @Test fun onlyAnIdleSessionWithAValidatedNativeRecordCanTransfer() {
        val state = CliLiveState(TerminalChatState(ready = true), session = "thread-1")
        val entry = CliHistoryEntry(OrcaCli.Codex, "thread-1", "", 0L, listOf(CliHistoryTurn("q", "a")))
        assertTrue(state.canHandoff(entry, "codex"))
        assertEquals(listOf("resume", "thread-1"), entry.resumeArguments())
        assertFalse(state.canHandoff(entry, "claude"))
        assertFalse(state.canHandoff(entry.copy(id = "other"), "codex"))
        assertFalse(state.canHandoff(entry.copy(turns = emptyList()), "codex"))
        assertFalse(state.copy(queued = listOf("next")).canHandoff(entry, "codex"))
        assertFalse(state.copy(chat = state.chat.copy(sending = true)).canHandoff(entry, "codex"))
        assertFalse(state.copy(chat = state.chat.copy(busy = true)).canHandoff(entry, "codex"))
        assertFalse(state.copy(session = "--bad").canHandoff(entry.copy(id = "--bad"), "codex"))
    }
}
