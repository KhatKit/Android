package heizige.kk.khatkit.app.feature.orca

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.feature.chat.helper.hasActivePendingTools
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.datastore.findModelById
import heizige.kk.khatkit.app.core.data.datastore.getAssistantById
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.feature.extensions.TerminalPluginPage
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceTerminalReadiness
import heizige.kk.khatkit.workspace.isAgentExecutable
import heizige.kk.khatkit.workspace.WorkspaceShellStatus
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold

@Composable
fun OrcaPage(vm: OrcaViewModel = hiltViewModel()) {
    val nav = LocalNavController.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val spaces by vm.spaces.collectAsStateWithLifecycle()
    val terminals by vm.terminals.allSessions.collectAsStateWithLifecycle()
    val recent = stringResource(R.string.orca_page_chats)
    var closing by remember { mutableStateOf<Pair<String, Long>?>(null) }
    val stop = stringResource(R.string.stop)
    MochiLazyCompactTitleScaffold(
        title = stringResource(R.string.orca_page_title),
        navigationIcon = { MochiBackButton(onClick = { nav.popBackStack() }) },
    ) {
        item(key = "dispatch") {
            MochiListSection {
                MochiListRow(
                    title = stringResource(R.string.orca_page_new_task),
                    subtitle = stringResource(R.string.orca_page_new_task_hint),
                    leading = { MochiLucideIcon("send") },
                    chevron = true,
                    onClick = { nav.navigate(Screen.OrcaTask) },
                )
                MochiListRow(
                    title = stringResource(R.string.orca_page_cli),
                    subtitle = stringResource(R.string.orca_page_cli_hint),
                    leading = { MochiLucideIcon("terminal") },
                    chevron = true,
                    onClick = { nav.navigate(Screen.OrcaCli("")) },
                )
            }
        }
        for (space in spaces) {
            val state = terminals[space.root] ?: continue
            if (state.tabs.isNotEmpty()) {
                mochiListSection(key = "space-${space.id}", header = space.name) {
                    rows(state.tabs, key = { "pty-${it.id}" }) { tab ->
                        val label = stringResource(R.string.workspace_terminal_tab, tab.number)
                        MochiListRow(
                            title = tab.agent ?: tab.title ?: label,
                            subtitle = if (tab.finished) {
                                stringResource(R.string.orca_page_exited, tab.session.exitStatus)
                            } else tab.title?.takeUnless { it == tab.agent } ?: label,
                            value = if (!tab.finished) stringResource(R.string.card_runs_status_running) else null,
                            leading = { MochiLucideIcon("terminal") },
                            onClick = {
                                vm.terminals.selectTab(space.root, tab.id)
                                nav.navigate(Screen.WorkspaceTerminal(space.id))
                            },
                            trailing = {
                                val close = stringResource(R.string.workspace_terminal_close_tab, tab.number)
                                MochiIconButton(
                                    onClick = { closing = space.root to tab.id },
                                    modifier = Modifier.semantics { contentDescription = close }, size = 44.dp,
                                ) { MochiLucideIcon("x") }
                            },
                        )
                    }
                }
            }
        }
        if (sessions.isNotEmpty()) {
            mochiListSection(key = "chats", header = recent) {
                rows(sessions, key = { it.conversation.id.toString() }) { row ->
                    val chat = row.conversation
                    val assistant = settings.getAssistantById(chat.assistantId)
                    val live = remember(chat.id, row.running, chat.updateAt) { vm.activeConversation(chat.id) }
                        ?.collectAsStateWithLifecycle()?.value
                    val preview = live?.messageNodes?.lastOrNull()?.currentMessage?.parts
                        ?.filterIsInstance<UIMessagePart.Text>()?.lastOrNull()?.text?.trim()?.takeLast(120)
                    MochiListRow(
                        title = assistant?.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.assistant_page_default_assistant),
                        subtitle = preview?.takeIf { it.isNotBlank() }
                            ?: chat.title.ifBlank { stringResource(R.string.chat_page_new_chat) },
                        leading = { MochiLucideIcon("message-circle") },
                        value = when {
                            live?.hasActivePendingTools() == true -> stringResource(R.string.card_runs_status_waiting)
                            row.running -> stringResource(R.string.card_runs_status_running)
                            row.failed -> stringResource(R.string.card_runs_status_failed)
                            else -> null
                        },
                        chevron = !row.running,
                        onClick = { nav.navigate(Screen.Chat(chat.id.toString())) },
                        trailing = if (row.running) ({
                            MochiIconButton(
                                onClick = { vm.stop(chat.id) },
                                modifier = Modifier.semantics { contentDescription = stop }, size = 44.dp,
                            ) { MochiLucideIcon("square") }
                        }) else null,
                    )
                }
            }
        }
    }
    val target = closing
    val tab = terminals[target?.first]?.tabs?.find { it.id == target?.second }
    MochiDialog(
        visible = tab != null,
        title = stringResource(R.string.workspace_terminal_close_confirm_title, tab?.number ?: 0),
        message = stringResource(R.string.workspace_terminal_close_confirm_message),
        onDismissRequest = { closing = null },
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.common_cancel), role = MochiDialogActionRole.Cancel),
            MochiDialogAction(stringResource(R.string.workspace_terminal_close), role = MochiDialogActionRole.Destructive) {
                if (target != null) vm.terminals.closeTab(target.first, target.second)
                closing = null
            },
        ),
    )
}

@Composable
fun OrcaTaskPage(vm: OrcaViewModel = hiltViewModel()) {
    val nav = LocalNavController.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val spaces by vm.spaces.collectAsStateWithLifecycle()
    val sending by vm.sending.collectAsStateWithLifecycle()
    val failed by vm.dispatchFailed.collectAsStateWithLifecycle()
    var task by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }
    val recipients = settings.assistants.filter { it.id.toString() in selected }.map { it.id }.toSet()
    val header = stringResource(R.string.assistant_page_title)
    MochiLazyCompactTitleScaffold(
        title = stringResource(R.string.orca_page_new_task),
        navigationIcon = { MochiBackButton(onClick = { nav.popBackStack() }) },
        actions = {
            MochiBarButton(
                text = stringResource(R.string.send), navId = "send",
                enabled = !sending && task.isNotBlank() && recipients.isNotEmpty(),
                onClick = {
                    vm.dispatch(recipients, task) { sent ->
                        selected = (recipients - sent).map { it.toString() }
                        if (selected.isEmpty()) nav.popBackStack()
                    }
                },
            )
        },
    ) {
        item(key = "prompt") {
            MochiTextField(
                value = task, onValueChange = { task = it }, modifier = Modifier.fillMaxWidth(),
                placeholder = stringResource(R.string.orca_page_task_hint), singleLine = false, enabled = !sending,
                supportingText = stringResource(R.string.orca_page_task_notice),
                error = if (failed) stringResource(R.string.error_title_send_message) else null,
            )
        }
        mochiListSection(key = "assistants", header = header) {
            rows(settings.assistants, key = { it.id.toString() }) { assistant ->
                val id = assistant.id.toString()
                val model = settings.findModelById(assistant.chatModelId ?: settings.chatModelId)
                val workspace = spaces.firstOrNull { it.id == assistant.workspaceId?.toString() }
                MochiListRow(
                    title = assistant.name.ifBlank { stringResource(R.string.assistant_page_default_assistant) },
                    subtitle = model?.displayName ?: stringResource(R.string.chat_role_panel_no_model),
                    value = workspace?.name,
                    checked = id in selected,
                    enabled = !sending && model != null,
                    onClick = { selected = if (id in selected) selected - id else selected + id },
                )
            }
        }
        item(key = "manage") {
            MochiListSection {
                MochiListRow(
                    title = stringResource(R.string.orca_page_manage_assistants), chevron = true,
                    onClick = { nav.navigate(Screen.Assistant) },
                )
            }
        }
    }
}

@Composable
fun OrcaCliPage(workspaceId: String, vm: OrcaViewModel = hiltViewModel()) {
    val nav = LocalNavController.current
    val spaces by vm.spaces.collectAsStateWithLifecycle()
    val terminals by vm.terminals.allSessions.collectAsStateWithLifecycle()
    val sessionsHeader = stringResource(R.string.orca_page_sessions)
    val selected = spaces.firstOrNull { it.id == workspaceId }
    if (selected == null) {
        TerminalPluginPage(title = stringResource(R.string.orca_page_cli), readyScreen = { Screen.OrcaCli(it) })
        return
    }
    val state = terminals[selected.root]
    val ready = selected.shellStatus == WorkspaceShellStatus.READY.name
    var custom by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(false) }
    fun launch(agent: String) {
        vm.terminals.startAgent(selected.root, selected.shellCompatibilityMode, agent)
        nav.navigate(Screen.WorkspaceTerminal(selected.id))
    }
    MochiDialog(
        visible = editing,
        title = stringResource(R.string.orca_page_custom_cli),
        onDismissRequest = { editing = false },
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.common_cancel), role = MochiDialogActionRole.Cancel),
            MochiDialogAction(
                label = stringResource(R.string.orca_page_cli), role = MochiDialogActionRole.Primary,
                enabled = ready && isAgentExecutable(custom.trim()) && state?.isCreating != true,
                onClick = { editing = false; launch(custom.trim()) },
            ),
        ),
    ) {
        MochiTextField(
            value = custom, onValueChange = { custom = it }, modifier = Modifier.fillMaxWidth(),
            placeholder = stringResource(R.string.orca_page_executable), singleLine = true,
        )
    }
    MochiLazyCompactTitleScaffold(
        title = selected.name,
        navigationIcon = { MochiBackButton(onClick = { nav.popBackStack() }) },
    ) {
        item(key = "cli") {
            MochiListSection(
                header = stringResource(R.string.orca_page_cli),
                footer = stringResource(when {
                    state?.readiness == WorkspaceTerminalReadiness.Failed -> R.string.workspace_terminal_launch_failed
                    state?.readiness == WorkspaceTerminalReadiness.NotInstalled || !ready -> R.string.workspace_terminal_not_installed
                    else -> R.string.orca_page_cli_notice
                }),
            ) {
                for (agent in listOf("claude", "codex", "gemini", "opencode", "aider")) {
                    MochiListRow(
                        title = agent, leading = { MochiLucideIcon("play") },
                        enabled = ready && state?.isCreating != true,
                        onClick = { launch(agent) },
                    )
                }
                MochiListRow(
                    title = stringResource(R.string.orca_page_custom_cli),
                    leading = { MochiLucideIcon("terminal") },
                    enabled = ready && state?.isCreating != true,
                    onClick = { editing = true },
                )
            }
        }
        item(key = "terminal") {
            MochiListSection {
                MochiListRow(
                    title = stringResource(if (ready) R.string.workspace_terminal_title else R.string.workspace_detail_install_rootfs),
                    leading = { MochiLucideIcon("terminal") }, chevron = true,
                    onClick = { nav.navigate(if (ready) Screen.WorkspaceTerminal(selected.id) else Screen.WorkspaceDetail(selected.id)) },
                )
            }
        }
        if (state != null && state.tabs.isNotEmpty()) {
            mochiListSection(key = "sessions", header = sessionsHeader) {
                rows(state.tabs.reversed(), key = { it.id }) { tab ->
                    MochiListRow(
                        title = tab.agent ?: tab.title ?: stringResource(R.string.workspace_terminal_tab, tab.number),
                        subtitle = if (tab.finished) stringResource(R.string.orca_page_exited, tab.session.exitStatus)
                            else stringResource(R.string.workspace_terminal_tab, tab.number),
                        chevron = true,
                        onClick = {
                            vm.terminals.selectTab(selected.root, tab.id)
                            nav.navigate(Screen.WorkspaceTerminal(selected.id))
                        },
                    )
                }
            }
        }
    }
}
