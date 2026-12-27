package heizige.kk.khatkit.app.feature.orca

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.CliChatTarget
import heizige.kk.khatkit.app.feature.orca.data.CliHistoryEntry
import heizige.kk.khatkit.app.feature.orca.data.CliHistoryRepository
import heizige.kk.khatkit.app.feature.orca.data.OrcaCli
import heizige.kk.khatkit.app.feature.workspace.helper.WorkspaceTerminalSessionManager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.theme.MochiDefaults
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
    internal val workspaces: WorkspaceRepository,
    internal val history: CliHistoryRepository,
    internal val terminals: WorkspaceTerminalSessionManager,
    internal val live: heizige.kk.khatkit.app.feature.orca.helper.CliSessionManager,
    internal val adapters: heizige.kk.khatkit.app.feature.orca.data.CliAdapterRepository,
) : ViewModel() {
    internal val spaces = workspaces.listFlow().stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)
}

private data class HistoryRow(val space: WorkspaceEntity, val entry: CliHistoryEntry)

/** CLI history is local to a workspace, not to the currently selected KhatKit assistant.
 * Routes contain IDs only. Opening an old transcript never starts a process by itself. */
@Composable
internal fun OrcaHistoryPage(route: Screen.OrcaHistory, vm: OrcaHistoryViewModel = hiltViewModel()) {
    val nav = LocalNavController.current
    // Old saved history-detail routes also land in the single ChatPage.
    if (route.sessionId != null && route.workspaceId != null && route.cli != null) {
        LaunchedEffect(route) {
            nav.navigate(Screen.Chat(Uuid.random().toString(), cli = CliChatTarget(route.workspaceId, route.cli, route.sessionId))) {
                popUpTo(route) { inclusive = true }
            }
        }
        return
    }
    val spaces by vm.spaces.collectAsStateWithLifecycle()
    val selected = spaces?.filter { route.workspaceId == null || it.id == route.workspaceId }
    val results by produceState<List<HistoryRow>?>(null, route, selected) {
        value = null
        val targets = selected ?: return@produceState
        val summaries = mutableListOf<HistoryRow>()
        for (space in targets) {
            for (cli in OrcaCli.entries) {
                if (route.cli != null && route.cli != cli.executable) continue
                val entries = vm.history.read(space.root, cli, limit = 20)
                for (entry in entries) {
                    // Retain only titles in the browser. Re-read the chosen record on navigation.
                    summaries += HistoryRow(space, entry.copy(turns = emptyList()))
                }
            }
        }
        value = summaries.sortedByDescending { it.entry.updatedAt }
    }
    var filter by rememberSaveable(route) { mutableStateOf(route.cli) }
    val days = remember(results, filter) {
        val date = DateFormat.getDateInstance(DateFormat.MEDIUM)
        results.orEmpty().filter { filter == null || it.entry.cli.executable == filter }
            .groupBy { date.format(Date(it.entry.updatedAt)) }
    }
    val time = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }
    MochiLazyCompactTitleScaffold(
        title = stringResource(R.string.orca_history_title),
        navigationIcon = { MochiBackButton(onClick = { nav.popBackStack() }) },
    ) {
        if (route.cli == null && !results.isNullOrEmpty()) {
            item(key = "filter") {
                MochiChipGroup(modifier = Modifier.fillMaxWidth(), bleed = MochiDefaults.PageHorizontalPadding) {
                    MochiChip(
                        label = stringResource(R.string.tools_scope_all),
                        selected = filter == null, onClick = { filter = null },
                    )
                    for (cli in OrcaCli.entries) {
                        MochiChip(
                            label = cliDisplayName(cli.executable),
                            selected = filter == cli.executable, onClick = { filter = cli.executable },
                        )
                    }
                }
            }
        }
        if (results == null) {
            item(key = "loading") {
                MochiListSection {
                    MochiListRow(title = stringResource(R.string.orca_history_loading), loading = true)
                }
            }
        } else if (days.isEmpty()) {
            item(key = "empty") {
                MochiEmptyState(
                    title = filter?.let { stringResource(R.string.orca_history_filtered_empty, cliDisplayName(it)) }
                        ?: stringResource(R.string.orca_history_empty),
                    message = selected?.singleOrNull()?.name,
                )
            }
        }
        for ((day, entries) in days) {
            mochiListSection(key = day, header = day) {
                rows(entries, key = { "${it.space.id}:${it.entry.cli}:${it.entry.id}" }) { row ->
                    val entry = row.entry
                    val space = row.space
                    val name = cliDisplayName(entry.cli.executable)
                    MochiListRow(
                        title = entry.title.ifBlank { name },
                        subtitle = if (entry.title.isBlank()) space.name else stringResource(R.string.orca_history_source, name, space.name),
                        value = time.format(Date(entry.updatedAt)),
                        chevron = true,
                        onClick = {
                            nav.navigate(Screen.Chat(
                                Uuid.random().toString(),
                                cli = CliChatTarget(space.id, entry.cli.executable, entry.id),
                            ))
                        },
                    )
                }
            }
        }
    }
}
