package heizige.kk.khatkit.app.feature.orca

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.feature.chat.CliConversationPage
import heizige.kk.khatkit.app.feature.orca.data.CliHistoryEntry
import heizige.kk.khatkit.app.feature.orca.data.CliHistoryRepository
import heizige.kk.khatkit.app.feature.orca.data.OrcaCli
import heizige.kk.khatkit.app.feature.orca.data.resumeArguments
import heizige.kk.khatkit.app.feature.workspace.helper.TerminalTranscript
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceTerminalReadiness
import heizige.kk.khatkit.app.feature.workspace.helper.WorkspaceTerminalSessionManager
import heizige.kk.khatkit.workspace.WorkspaceShellStatus
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject
import kotlin.uuid.Uuid

@HiltViewModel
class OrcaHistoryViewModel @Inject constructor(
    workspaces: WorkspaceRepository,
    internal val history: CliHistoryRepository,
    internal val terminals: WorkspaceTerminalSessionManager,
) : ViewModel() {
    internal val spaces = workspaces.listFlow().stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)
}

private data class HistoryRow(val space: WorkspaceEntity, val entry: CliHistoryEntry)

/** CLI history is local to a workspace, not to the currently selected KhatKit assistant.
 * Routes contain IDs only. Opening an old transcript never starts a process by itself. */
@Composable
internal fun OrcaHistoryPage(route: Screen.OrcaHistory, vm: OrcaHistoryViewModel = hiltViewModel()) {
    val nav = LocalNavController.current
    val spaces by vm.spaces.collectAsStateWithLifecycle()
    val selected = spaces?.filter { route.workspaceId == null || it.id == route.workspaceId }
    val detail = route.sessionId != null
    val results by produceState<List<HistoryRow>?>(null, route, selected) {
        val targets = selected ?: return@produceState
        val summaries = mutableListOf<HistoryRow>()
        for (space in targets) {
            for (cli in OrcaCli.entries) {
                if (route.cli != null && route.cli != cli.executable) continue
                val entries = vm.history.read(space.root, cli, sessionId = route.sessionId, limit = if (detail) 1 else 20)
                for (entry in entries) {
                    // Retain only titles in the browser. Re-read the chosen record on navigation.
                    summaries += HistoryRow(space, if (detail) entry else entry.copy(turns = emptyList()))
                }
            }
        }
        value = summaries.sortedByDescending { it.entry.updatedAt }
    }
    val selectedRow = results?.singleOrNull()?.takeIf { detail }
    if (selectedRow != null) {
        val (space, entry) = selectedRow
        val conversation = remember(entry) {
            Conversation.ofId(Uuid.random(), messages = TerminalTranscript(entry.cli).history(entry.turns))
        }
        val sessions by vm.terminals.allSessions.collectAsStateWithLifecycle()
        val tabs = sessions[space.root]
        var opening by remember(entry.id) { mutableStateOf(false) }
        var failed by remember(entry.id) { mutableStateOf(false) }
        val active = tabs?.tabs.orEmpty().firstOrNull {
            !it.finished && it.agent == entry.cli.executable && it.chat?.sessionId?.value == entry.id
        }
        val resume = active != null || (entry.resumeArguments() != null && space.shellStatus == WorkspaceShellStatus.READY.name)
        // Wait for the exact requested tab. Navigating before it exists can briefly show
        // another shell or create a new, empty one. Never navigate on a failed launch.
        LaunchedEffect(opening, active?.id, tabs?.readiness, tabs?.isCreating) {
            if (!opening) return@LaunchedEffect
            if (active != null) {
                opening = false
                vm.terminals.selectTab(space.root, active.id, asChat = true)
                nav.navigate(Screen.WorkspaceTerminal(space.id))
            } else if (tabs?.isCreating != true && tabs?.readiness in listOf(
                    WorkspaceTerminalReadiness.Failed, WorkspaceTerminalReadiness.NotInstalled,
                )) {
                opening = false
                failed = true
            } else {
                kotlinx.coroutines.delay(12_000)
                opening = false
                failed = true
            }
        }
        CliConversationPage(
            conversation, entry.cli.executable, space.name, onBack = { nav.popBackStack() },
        ) {
            Column(Modifier.navigationBarsPadding()) {
                MochiListSection {
                    MochiListRow(
                        title = stringResource(when {
                            opening -> R.string.workspace_terminal_loading
                            failed -> R.string.workspace_terminal_launch_failed
                            resume -> R.string.orca_page_resume
                            else -> R.string.orca_history_read_only
                        }),
                        loading = opening, chevron = resume, enabled = resume && !opening && tabs?.isCreating != true,
                        onClick = {
                            opening = resume && vm.terminals.resumeChat(space.root, space.shellCompatibilityMode, entry)
                            failed = !opening
                        },
                    )
                }
            }
        }
        return
    }
    val time = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    MochiLazyCompactTitleScaffold(
        title = stringResource(R.string.orca_history_title),
        navigationIcon = { MochiBackButton(onClick = { nav.popBackStack() }) },
    ) {
        if (results.isNullOrEmpty()) {
            item(key = "empty") {
                MochiListSection {
                    MochiListRow(
                        title = stringResource(when {
                            results == null -> R.string.orca_history_loading
                            detail -> R.string.orca_history_missing
                            else -> R.string.orca_history_empty
                        }), loading = results == null,
                    )
                }
            }
        }
        for ((space, entries) in results.orEmpty().groupBy { it.space }) {
            mochiListSection(key = space.id, header = space.name) {
                rows(entries, key = { "${space.id}:${it.entry.cli}:${it.entry.id}" }) { row ->
                    val entry = row.entry
                    MochiListRow(
                        title = entry.title.ifBlank { entry.cli.executable },
                        subtitle = stringResource(R.string.orca_page_cli_mode, entry.cli.executable, time.format(Date(entry.updatedAt))),
                        leading = { MochiLucideIcon("terminal") }, chevron = true,
                        onClick = { nav.navigate(Screen.OrcaHistory(space.id, entry.cli.executable, entry.id)) },
                    )
                }
            }
        }
    }
}
