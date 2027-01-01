package heizige.kk.khatkit.app.feature.workspace.data

import heizige.kk.khatkit.terminal.api.TerminalSession
import heizige.kk.khatkit.app.feature.workspace.helper.TerminalChatSession
import heizige.kk.khatkit.app.feature.workspace.helper.WorkspaceTerminalSessionClient

internal data class WorkspaceTerminalTabsState(
    val tabs: List<WorkspaceTerminalTab> = emptyList(),
    val selectedTabId: Long? = null,
    val readiness: WorkspaceTerminalReadiness = WorkspaceTerminalReadiness.Loading,
    val isCreating: Boolean = false,
    val nextTabNumber: Int = 1,
) {
    fun select(tabId: Long): WorkspaceTerminalTabsState =
        if (tabs.any { it.id == tabId }) copy(selectedTabId = tabId) else this

    fun runningAgent(executable: String): WorkspaceTerminalTab? =
        tabs.firstOrNull { it.id == selectedTabId && it.agent == executable && !it.finished }
            ?: tabs.lastOrNull { it.agent == executable && !it.finished }

    fun isChatSelected(tabId: Long): Boolean = !isCreating && selectedTabId == tabId &&
        tabs.any { it.id == tabId && it.chat != null && !it.finished }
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
    val release: heizige.kk.khatkit.app.feature.orca.data.CliRelease? = null,
)

internal enum class WorkspaceTerminalReadiness {
    Loading,
    Ready,
    NotInstalled,
    PluginMissing,
    Failed,
}
