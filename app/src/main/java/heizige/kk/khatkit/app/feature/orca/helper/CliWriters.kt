package heizige.kk.khatkit.app.feature.orca.helper

import heizige.kk.khatkit.app.feature.orca.data.CliHistoryEntry
import heizige.kk.khatkit.app.feature.orca.data.resumeArguments
import kotlin.uuid.Uuid

/** Keeps the native identity reserved during the gap between stdio shutdown and first PTY resize. */
internal class CliWriters {
    data class Key(val root: String, val agent: String, val native: String)
    private val terminal = mutableMapOf<Key, Uuid>()

    @Synchronized fun reserve(key: Key, tab: Uuid): Boolean {
        if (key in terminal || tab in terminal.values) return false
        terminal[key] = tab
        return true
    }

    @Synchronized fun reserved(key: Key) = key in terminal
    @Synchronized fun release(tab: Uuid) { terminal.entries.removeAll { it.value == tab } }
}

internal fun CliLiveState.canHandoff(entry: CliHistoryEntry, agent: String): Boolean =
    chat.canControl && !exited && queued.isEmpty() && question == null && approval == null &&
        session == entry.id && entry.cli.executable == agent && entry.turns.isNotEmpty() &&
        entry.resumeArguments() != null
