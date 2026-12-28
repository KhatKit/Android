package heizige.kk.khatkit.app.feature.chat.data

import heizige.kk.khatkit.app.CliChatTarget
import heizige.kk.khatkit.app.Screen
import kotlinx.serialization.Serializable

/** Keep only a destination, never share payloads, search anchors, editors or processes. */
@Serializable
internal data class ChatTab(
    val id: String,
    val cli: CliChatTarget? = null,
    val workspace: String = "",
    val assistantId: String? = null,
) {
    val route: Screen.Chat get() = Screen.Chat(id, cli = cli)

    // CLI owns its workspace. Regular chats follow the role's actual workspace binding,
    // including changes made after the tab was opened.
    fun projectId(roleProjects: Map<String, String?>): String? =
        cli?.workspaceId ?: assistantId?.let(roleProjects::get)

    // History allocates a new route UUID each time. A live CLI may acquire its native ID later.
    fun matches(other: ChatTab): Boolean {
        if (cli == null || other.cli == null) return cli == other.cli && id == other.id
        return cli.workspaceId == other.cli.workspaceId && cli.agent == other.cli.agent &&
            (id == other.id || cli.sessionId != null && cli.sessionId == other.cli.sessionId)
    }
}

internal fun List<ChatTab>.openTab(tab: ChatTab): List<ChatTab> {
    val index = indexOfFirst(tab::matches)
    if (index < 0) return this + tab
    val previous = this[index]
    val updated = tab.copy(
        cli = tab.cli?.let { it.copy(sessionId = it.sessionId ?: previous.cli?.sessionId) },
        workspace = tab.workspace.ifBlank { previous.workspace },
    )
    if (previous == updated) return this
    // A previously unbound live tab can now match an already open history tab.
    return mapIndexedNotNull { i, item ->
        when {
            i == index -> updated
            updated.matches(item) -> null
            else -> item
        }
    }
}

/** Prefer the next neighbour, then the previous one. Null means the last tab was closed. */
internal fun List<ChatTab>.neighbourOf(tab: ChatTab): ChatTab? {
    val index = indexOfFirst(tab::matches)
    if (index < 0) return null
    return getOrNull(index + 1) ?: getOrNull(index - 1)
}
