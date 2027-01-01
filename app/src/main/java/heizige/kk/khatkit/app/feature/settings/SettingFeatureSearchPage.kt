package heizige.kk.khatkit.app.feature.settings

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchBar
import heizige.kk.khatkit.app.core.ui.components.ui.LocalSettingFocusKey
import heizige.kk.khatkit.app.core.ui.components.ui.SettingFocusController
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiSettingsPageScaffold
import heizige.kk.khatkit.app.core.ui.components.ui.settingAnchor
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.util.plus
import heizige.kk.khatkit.app.feature.settings.data.settingSearchEntries
import heizige.kk.khatkit.app.navigation.ScreenRoutes
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSectionHeader
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults
import ui.feice.mochi.theme.MochiDefaults
import java.util.Locale

/** 先让 LazyColumn 组合目标分组，行上的高亮和 bringIntoView 才能生效。 */
@Composable
internal fun ScrollToSettingGroup(state: LazyListState, index: Int, @StringRes vararg titles: Int) {
    val target = LocalSettingFocusKey.current ?: return
    if (titles.any { settingAnchor(it) == target }) {
        LaunchedEffect(state, target, index) { state.scrollToItem(index) }
    }
}

/** Shared by the settings overlay and the standalone search route. */
internal class SettingSearchState(val list: LazyListState, initial: String) {
    var query by mutableStateOf(initial)
        private set

    fun change(value: String) {
        if (value == query) return
        query = value
        list.requestScrollToItem(0)
    }
}

@Composable
internal fun rememberSettingSearchState(): SettingSearchState {
    val list = rememberLazyListState()
    return rememberSaveable(saver = Saver<SettingSearchState, String>(
        save = { it.query }, restore = { SettingSearchState(list, it) },
    )) { SettingSearchState(list, "") }
}

@Composable
fun SettingFeatureSearchPage() {
    val state = rememberSettingSearchState()
    val title = stringResource(R.string.search_picker_title)
    MochiSettingsPageScaffold(
        title = title,
        scrollEdgeProgress = MochiScrollEdgeDefaults.progress(state.list),
        searchBar = {
            KkSearchBar(
                query = state.query, onQueryChange = state::change, placeholder = title,
                modifier = Modifier.padding(horizontal = MochiDefaults.PageHorizontalPadding, vertical = 8.dp),
            )
        },
    ) { insets ->
        SettingSearchResults(
            state, Modifier.imePadding(),
            insets + PaddingValues(horizontal = MochiDefaults.PageHorizontalPadding),
        )
    }
}

@Composable
internal fun SettingSearchResults(
    state: SettingSearchState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues.Zero,
) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val index = remember(context, config) {
        val english = context.createConfigurationContext(Configuration(config).apply { setLocale(Locale.ENGLISH) })
        SettingSearchIndex(settingSearchEntries(context.resources, english.resources))
    }
    val query = state.query
    val browsing = query.isBlank()
    val sections = remember(index, query) {
        val entries = index.search(query)
        entries.groupBy { if (browsing) it.pageTitle else "" }
    }
    val nav = LocalNavController.current
    val focus = LocalFocusManager.current
    LazyColumn(
        state = state.list,
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding + PaddingValues(bottom = MochiDefaults.SectionSpacing),
        flingBehavior = MochiScrollDefaults.flingBehavior(),
    ) {
        if (browsing) item("examples") {
            Column {
                MochiListSectionHeader(stringResource(R.string.setting_search_examples))
                MochiChipGroup(contentPadding = PaddingValues.Zero, wrap = true) {
                    listOf(
                        R.string.setting_mochi_topbar_style, R.string.setting_theme_sidebar_style,
                        R.string.setting_mochi_language_select, R.string.setting_display_page_font_size_title,
                    ).forEach { id ->
                        val text = stringResource(id)
                        MochiChip(label = text, selected = false, onClick = { state.change(text) })
                    }
                }
            }
        }
        if (sections.isEmpty()) item("empty") {
            MochiEmptyState(
                title = stringResource(R.string.setting_search_empty, query.trim().take(60)),
                message = stringResource(R.string.setting_search_empty_hint),
                icon = { MochiLucideIcon("search") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        sections.forEach { (path, entries) ->
            if (browsing) item("gap:$path") { Spacer(Modifier.height(MochiDefaults.SectionSpacing)) }
            mochiListSection(key = "settings:$path", header = path.takeIf { browsing }) {
                rows(entries, key = { "${ScreenRoutes.routeOf(it.destination)}:${it.anchor}" }) { entry ->
                    MochiListRow(
                        title = entry.title,
                        subtitle = if (browsing) null else entry.supportingLine(),
                        leading = { MochiLucideIcon(entry.icon) },
                        chevron = true,
                        onClick = {
                            focus.clearFocus()
                            entry.anchor?.let { SettingFocusController.request(ScreenRoutes.routeOf(entry.destination), it) }
                            nav.navigate(entry.destination)
                        },
                    )
                }
            }
        }
    }
}
