package heizige.kk.khatkit.app.feature.settings

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import heizige.kk.khatkit.app.feature.settings.data.SettingLeafEntries
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.ui.SettingFocusController
import heizige.kk.khatkit.app.navigation.ScreenRoutes
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiSettingsPageScaffold
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchBar
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchHost
import heizige.kk.khatkit.app.feature.settings.data.SettingSearchEntry
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
@Composable
fun SettingFeatureSearchPage() {
    val listState = rememberLazyListState()
    var query by remember { mutableStateOf("") }
    val entries = rememberSettingSearchEntries()
    // 选项级结果（「最小选项」）跟页面级结果一起筛：同一份过滤口径，页面级排在前面，
    // 选项级按归属页分组接在后面（见 filteredSettingResults）。
    val leafEntries = SettingLeafEntries.entries()
    val filteredEntries = remember(query, entries, leafEntries) {
        filteredSettingResults(query, entries, leafEntries)
    }

    KkSearchHost(
        query = query,
        onQueryChange = { query = it },
        placeholder = stringResource(R.string.search_picker_title),
        searchResults = { SettingSearchResults(filteredEntries, Modifier.weight(1f)) },
    ) { openSearch, searching ->
        MochiSettingsPageScaffold(
            scrollEdgeProgress = MochiScrollEdgeDefaults.progress(listState),
            title = stringResource(R.string.search_picker_title),
            scrollUnderTopBar = true,
            edgeFade = false,
            searchBar = {
                KkSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    enabled = !searching,
                    onFocusChange = { if (it.isFocused) openSearch() },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    placeholder = stringResource(R.string.search_picker_title),
                )
            },
        ) { innerPadding ->
            SettingSearchResults(filteredEntries, listState = listState, contentPadding = innerPadding)
        }
    }
}

@Composable
internal fun SettingSearchResults(
    entries: List<SettingSearchEntry>,
    modifier: Modifier = Modifier.fillMaxSize(),
    listState: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues.Zero,
) {
    val nav = LocalNavController.current
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 8.dp,
        ),
        flingBehavior = MochiScrollDefaults.flingBehavior(),
    ) {
        if (entries.isEmpty()) {
            item("empty") {
                MochiEmptyState(
                    title = stringResource(R.string.search_page_no_results),
                    icon = { MochiIonicon("search") },
                )
            }
        } else {
            mochiListSection(key = "settings-results") {
                rows(entries) { entry ->
                    MochiListRow(
                        title = entry.title,
                        subtitle = entry.supportingLine(),
                        leading = { Icon(entry.icon, contentDescription = null) },
                        chevron = true,
                        onClick = {
                            entry.anchor?.let { anchor ->
                                SettingFocusController.request(ScreenRoutes.routeOf(entry.destination), anchor)
                            }
                            nav.navigate(entry.destination)
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun rememberSettingSearchEntries(): List<SettingSearchEntry> {
    return heizige.kk.khatkit.app.feature.settings.data.settingNavigationGroups.flatMap { group ->
        val path = stringResource(group.title)
        group.entries.map { entry ->
            SettingSearchEntry(
                title = stringResource(entry.title),
                description = path,
                keywords = listOfNotNull(
                    entry.description?.let { stringResource(it) },
                    entry.keywords?.let { stringResource(it) },
                ).joinToString(" "),
                icon = entry.screen.leafIcon(),
                destination = entry.screen,
                pageTitle = path,
            )
        }
    }
}
