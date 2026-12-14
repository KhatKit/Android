package heizige.kk.khatkit.app.feature.automation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchBar
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchBarLayout
import heizige.kk.khatkit.app.feature.automation.data.BlocklistApp
import heizige.kk.khatkit.app.feature.automation.data.loadBlocklistApps
import heizige.kk.khatkit.bridge.impl.AppOperationBlocklistRepository
import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton
import heizige.kk.khatkit.uikit.mochi.KkSheetHeader
import heizige.kk.khatkit.uikit.mochi.KkSheetScaffold
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults

@Composable
internal fun AppOperationBlocklistSheet(state: MochiSheetState) {
    MochiSheet(state = state, onDismiss = { state.hide() }) {
        val context = LocalContext.current
        val repository = remember(context) { AppOperationBlocklistRepository(context) }
        var blocked by remember(repository) { mutableStateOf(repository.packages) }
        var query by rememberSaveable { mutableStateOf("") }
        // Keep rows stable while toggling. Reopen to see blocked apps first.
        val apps by produceState<List<BlocklistApp>?>(null, repository) {
            value = loadBlocklistApps(context.packageManager, repository.packages)
        }
        val results = remember(apps, query) {
            val term = query.trim()
            apps.orEmpty().filter { it.label.contains(term, true) || it.packageName.contains(term, true) }
        }
        val listState = rememberLazyListState()
        KkSheetScaffold(
            header = { KkSheetHeader(title = stringResource(R.string.automation_blocklist_title)) },
            onDismiss = { state.hide() },
            modifier = Modifier.weight(1f),
            scrollable = false,
        ) {
            KkSearchBarLayout(
                modifier = Modifier.fillMaxSize(),
                scrollFraction = MochiScrollEdgeDefaults.progress(listState),
                searchBar = {
                    KkSearchBar(
                        query = query,
                        onQueryChange = { query = it },
                        placeholder = stringResource(R.string.automation_blocklist_search),
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
            ) { padding ->
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = 8.dp),
                    flingBehavior = MochiScrollDefaults.flingBehavior(),
                ) {
                    item("hint") { MochiListSectionFooter(stringResource(R.string.automation_blocklist_hint)) }
                    if (apps == null) {
                        item("loading") { KkLoadingSkeleton(Modifier.fillMaxWidth(), rows = 5) }
                    } else if (results.isEmpty()) {
                        item("empty") {
                            MochiEmptyState(
                                title = stringResource(R.string.search_page_no_results),
                                icon = { MochiIonicon("search") },
                            )
                        }
                    } else {
                        mochiListSection(key = "apps") {
                            rows(results, key = { it.packageName }) { app ->
                                val checked = app.packageName in blocked
                                MochiListRow(
                                    title = app.label,
                                    subtitle = app.packageName.takeUnless { it == app.label },
                                    checked = checked,
                                    onClick = {
                                        repository.setBlocked(app.packageName, !checked)
                                        blocked = repository.packages
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
