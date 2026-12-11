package heizige.kk.khatkit.app.feature.settings

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import heizige.kk.khatkit.app.feature.settings.data.SettingLeafEntries
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.ui.components.ui.CardGroup
import heizige.kk.khatkit.app.core.ui.components.ui.SettingFocusController
import heizige.kk.khatkit.app.navigation.ScreenRoutes
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiSettingsPageScaffold
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.icons.ai.autoAwesome
import heizige.kk.khatkit.app.core.ui.icons.settings.barChart
import heizige.kk.khatkit.app.core.ui.icons.automation.bolt
import heizige.kk.khatkit.app.core.ui.icons.utility.campaign
import heizige.kk.khatkit.app.core.ui.icons.utility.celebration
import heizige.kk.khatkit.app.core.ui.icons.settings.database
import heizige.kk.khatkit.app.core.ui.icons.utility.dns
import heizige.kk.khatkit.app.core.ui.icons.settings.favorite
import heizige.kk.khatkit.app.core.ui.icons.files.inventory2
import heizige.kk.khatkit.app.core.ui.icons.settings.language
import heizige.kk.khatkit.app.core.ui.icons.settings.memory
import heizige.kk.khatkit.app.core.ui.icons.settings.notifications
import heizige.kk.khatkit.app.core.ui.icons.settings.palette
import heizige.kk.khatkit.app.core.ui.icons.ai.psychology
import heizige.kk.khatkit.app.core.ui.icons.utility.search
import heizige.kk.khatkit.app.core.ui.icons.settings.settings
import heizige.kk.khatkit.app.core.ui.icons.files.shelves
import heizige.kk.khatkit.app.core.ui.icons.utility.travelExplore
import heizige.kk.khatkit.app.core.ui.icons.utility.verifiedUser
import heizige.kk.khatkit.app.core.util.plus
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchBar
import heizige.kk.khatkit.app.core.ui.components.ui.rememberKkSearchBarState
import heizige.kk.khatkit.app.feature.settings.data.SettingSearchEntry
import heizige.kk.khatkit.app.core.data.model.Assistant



@Composable
fun SettingFeatureSearchPage() {
    val navController = LocalNavController.current
    var query by remember { mutableStateOf("") }
    val searchBarState = rememberKkSearchBarState(query, onQueryChange = { query = it })
    val entries = rememberSettingSearchEntries()
    // 选项级结果（「最小选项」）跟页面级结果一起筛：同一份过滤口径，页面级排在前面，
    // 选项级按归属页分组接在后面（见 filteredSettingResults）。
    val leafEntries = SettingLeafEntries.entries()
    val filteredEntries = remember(query, entries, leafEntries) {
        filteredSettingResults(query, entries, leafEntries)
    }

    MochiSettingsPageScaffold(
        title = stringResource(R.string.search_picker_title),
        scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(),
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = innerPadding + PaddingValues(
                start = 8.dp,
                top = 12.dp,
                end = 8.dp,
                bottom = 8.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        ) {
            item("search") {
                KkSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    state = searchBarState,
                    modifier = Modifier.padding(horizontal = 8.dp),
                    placeholder = stringResource(R.string.search_picker_title),
                )
            }
            item("results") {
                CardGroup(
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) {
                    filteredEntries.forEach { entry ->
                        item(
                            onClick = {
                                entry.anchor?.let { anchor ->
                                    SettingFocusController.request(
                                        route = ScreenRoutes.routeOf(entry.destination),
                                        anchor = anchor,
                                    )
                                }
                                navController.navigate(entry.destination)
                            },
                            chevron = true,
                            leadingContent = {
                                Icon(
                                    imageVector = entry.icon,
                                    contentDescription = null,
                                )
                            },
                            supportingContent = entry.supportingLine()
                                ?.let { line -> { Text(line) } },
                            headlineContent = { Text(entry.title) },
                        )
                    }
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
