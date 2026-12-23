package heizige.kk.khatkit.app.feature.workspace.data

import com.termux.terminal.TerminalSession
import heizige.kk.khatkit.app.feature.workspace.helper.TerminalChatSession
import heizige.kk.khatkit.app.feature.workspace.helper.WorkspaceTerminalSessionClient

internal data class WorkspaceTerminalTabsState(
    val tabs: List<WorkspaceTerminalTab> = emptyList(),
    val selectedTabId: Long? = null,
    val readiness: WorkspaceTerminalReadiness = WorkspaceTerminalReadiness.Loading,
    val isCreating: Boolean = false,
    val nextTabNumber: Int = 1,
) {
    fun select(tabId: Long, asChat: Boolean? = null): WorkspaceTerminalTabsState {
        if (tabs.none { it.id == tabId }) return this
        return copy(
            selectedTabId = tabId,
            tabs = if (asChat == null) tabs else tabs.map { tab ->
                if (tab.id == tabId && tab.chat != null) tab.copy(showChat = asChat) else tab
            },
        )
    }

    fun runningAgent(executable: String): WorkspaceTerminalTab? =
        tabs.firstOrNull { it.id == selectedTabId && it.agent == executable && !it.finished }
            ?: tabs.lastOrNull { it.agent == executable && !it.finished }

    fun isChatSelected(tabId: Long): Boolean = !isCreating && selectedTabId == tabId &&
        tabs.any { it.id == tabId && it.showChat && it.chat != null && !it.finished }
}

internal data class WorkspaceTerminalTab(
    val id: Long,
    val number: Int,
    val session: TerminalSession,
    val client: WorkspaceTerminalSessionClient,
    val title: String? = null,
    val agent: String? = null,
    val finished: Boolean = false,
    val chat: TerminalChatSession? = null,
    val showChat: Boolean = false,
)

internal enum class WorkspaceTerminalReadiness {
    Loading,
    Ready,
    NotInstalled,
    Failed,
}
