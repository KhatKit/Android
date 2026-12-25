package heizige.kk.khatkit.app.feature.orca

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import heizige.kk.khatkit.app.feature.chat.cliChatRoute
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.datastore.findModelById
import heizige.kk.khatkit.app.core.data.datastore.getAssistantById
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.feature.orca.data.selectedWorkspace
import heizige.kk.khatkit.workspace.WorkspaceShellStatus
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarIconButton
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
fun OrcaPage(initialWorkspaceId: String? = null, vm: OrcaViewModel = hiltViewModel()) {
    val nav = LocalNavController.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val spaces by vm.spaces.collectAsStateWithLifecycle()
    val terminals by vm.terminals.allSessions.collectAsStateWithLifecycle()
    val inventories by vm.cli.inventories.collectAsStateWithLifecycle()
    var selectedId by rememberSaveable { mutableStateOf(initialWorkspaceId ?: vm.cli.lastWorkspaceId) }
    val space = selectedWorkspace(spaces, selectedId)
    LaunchedEffect(space?.id, space?.shellStatus, space?.shellCompatibilityMode) {
        if (space != null) {
            selectedId = space.id
            vm.cli.lastWorkspaceId = space.id
            if (space.shellStatus == WorkspaceShellStatus.READY.name) vm.cli.refresh(space.id, automatic = true)
        }
    }
    val recent = stringResource(R.string.orca_page_chats)
    var closing by remember { mutableStateOf<Pair<String, Long>?>(null) }
    val stop = stringResource(R.string.stop)
    MochiLazyCompactTitleScaffold(
        title = stringResource(R.string.orca_page_title),
        navigationIcon = { MochiBackButton(onClick = { nav.popBackStack() }) },
        actions = {
            val history = stringResource(R.string.orca_history_title)
            MochiBarIconButton(
                modifier = Modifier.semantics { contentDescription = history },
                navId = "orca-history", contentKey = "history",
                onClick = { nav.navigate(Screen.OrcaHistory(space?.id)) },
            ) { MochiLucideIcon("history") }
            val newTask = stringResource(R.string.orca_page_new_task)
            MochiBarIconButton(
                modifier = Modifier.semantics { contentDescription = newTask },
                navId = "orca-task", contentKey = "plus",
                onClick = { nav.navigate(Screen.OrcaTask) },
            ) { MochiLucideIcon("plus") }
        },
    ) {
        item(key = "cli") {
            OrcaCliPanel(
                spaces, space, inventories[space?.id], terminals[space?.root], vm,
                onSelect = { selectedId = it },
            )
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
                                nav.navigate(tab.cliChatRoute(space.id) ?: Screen.WorkspaceTerminal(space.id))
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
