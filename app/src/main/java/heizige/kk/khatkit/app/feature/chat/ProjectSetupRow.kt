package heizige.kk.khatkit.app.feature.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.ai.tools.projectIdentity
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.util.fileSizeToString
import heizige.kk.khatkit.app.feature.chat.data.AgentTask
import heizige.kk.khatkit.app.feature.chat.helper.canInitializeLinux
import heizige.kk.khatkit.app.feature.chat.helper.matchesSetupTarget
import heizige.kk.khatkit.workspace.RootfsInstallStage
import heizige.kk.khatkit.workspace.WorkspaceShellStatus
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.list.MochiListRow

@Composable
internal fun ProjectSetupRow(vm: ChatViewModel, task: AgentTask, assistant: Assistant, chat: Conversation, repository: WorkspaceRepository) {
    val nav = LocalNavController.current
    val spaces by remember(repository) { repository.listFlow() }.collectAsStateWithLifecycle(initialValue = null)
    val workspace = (spaces ?: return).firstOrNull { it.id == assistant.workspaceId?.toString() }
    val changed = !task.matchesSetupTarget(chat, workspace?.id)
    val ready = workspace?.shellStatus == WorkspaceShellStatus.READY.name && !changed
    val setup by vm.linuxSetup.collectAsStateWithLifecycle()
    val active = setup?.takeIf { it.branch == task.branch }
    val progress = active?.progress
    val quick = task.canInitializeLinux(chat, assistant, workspace) && setup?.progress == null
    var ask by remember(task.branch, assistant.id, workspace) { mutableStateOf(false) }
    fun manage() {
        if (workspace == null || changed) nav.navigate(Screen.AssistantBasic(assistant.id.toString()))
        else nav.navigate(Screen.WorkspaceDetail(workspace.id))
    }
    MochiListRow(
        title = stringResource(when {
            progress != null -> R.string.agent_linux_cancel
            ready -> R.string.agent_setup_continue
            quick -> R.string.agent_linux_setup
            else -> R.string.agent_project_setup
        }),
        subtitle = when {
            progress != null -> when (progress.stage) {
                RootfsInstallStage.DOWNLOADING -> stringResource(R.string.workspace_detail_downloading,
                    progress.bytesRead.fileSizeToString(), progress.totalBytes?.let { " / ${it.fileSizeToString()}" }.orEmpty())
                RootfsInstallStage.EXTRACTING -> stringResource(R.string.workspace_detail_extracting, progress.entriesExtracted, "")
                RootfsInstallStage.INSTALLED -> stringResource(R.string.agent_linux_check)
            }
            changed -> stringResource(R.string.agent_setup_changed)
            !ready && active?.error != null -> stringResource(active.error)
            workspace == null -> stringResource(R.string.agent_project_bind)
            ready -> stringResource(R.string.agent_setup_ready, workspace.name)
            workspace.shellStatus == WorkspaceShellStatus.INSTALLING.name -> stringResource(R.string.workspace_detail_shell_installing)
            else -> stringResource(R.string.agent_project_requires_shell)
        },
        chevron = true,
        onClick = {
            when {
                progress != null -> vm.cancelLinuxSetup()
                quick -> ask = true
                ready && workspace != null -> vm.continueAfterSetup(task, workspace.projectIdentity())
                else -> manage()
            }
        },
    )
    MochiDialog(
        visible = ask && quick,
        title = stringResource(R.string.agent_linux_setup),
        message = if (workspace == null) stringResource(R.string.agent_linux_create)
            else stringResource(R.string.agent_linux_install, workspace.name),
        onDismissRequest = { ask = false },
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.cancel), role = MochiDialogActionRole.Cancel) { ask = false },
            MochiDialogAction(stringResource(R.string.agent_project_setup)) { ask = false; manage() },
            MochiDialogAction(stringResource(R.string.common_install)) {
                ask = false
                vm.initializeLinux(task, assistant, workspace)
            },
        ),
    )
}
