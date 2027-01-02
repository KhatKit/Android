package heizige.kk.khatkit.app.feature.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.ai.tools.projectIdentity
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.feature.chat.data.AgentTask
import heizige.kk.khatkit.app.feature.chat.helper.matchesSetupTarget
import heizige.kk.khatkit.workspace.WorkspaceShellStatus
import ui.feice.mochi.list.MochiListRow

@Composable
internal fun ProjectSetupRow(vm: ChatViewModel, task: AgentTask, assistant: Assistant, chat: Conversation, repository: WorkspaceRepository) {
    val nav = LocalNavController.current
    val spaces by remember(repository) { repository.listFlow() }.collectAsStateWithLifecycle(initialValue = null)
    val workspace = (spaces ?: return).firstOrNull { it.id == assistant.workspaceId?.toString() }
    val changed = !task.matchesSetupTarget(chat, workspace?.id)
    val ready = workspace?.shellStatus == WorkspaceShellStatus.READY.name && !changed
    MochiListRow(
        title = stringResource(if (ready) R.string.agent_setup_continue else R.string.agent_project_setup),
        subtitle = when {
            changed -> stringResource(R.string.agent_setup_changed)
            workspace == null -> stringResource(R.string.agent_project_bind)
            ready -> stringResource(R.string.agent_setup_ready, workspace.name)
            workspace.shellStatus == WorkspaceShellStatus.INSTALLING.name -> stringResource(R.string.workspace_detail_shell_installing)
            else -> stringResource(R.string.agent_project_requires_shell)
        },
        chevron = true,
        onClick = {
            when {
                workspace == null || changed -> nav.navigate(Screen.AssistantBasic(assistant.id.toString()))
                ready -> vm.continueAfterSetup(task, workspace.projectIdentity())
                else -> nav.navigate(Screen.WorkspaceDetail(workspace.id))
            }
        },
    )
}
