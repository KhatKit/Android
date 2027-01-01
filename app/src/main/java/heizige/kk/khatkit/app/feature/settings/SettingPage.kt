package heizige.kk.khatkit.app.feature.settings

import heizige.kk.khatkit.app.core.ui.shell.AdaptiveColumns
import heizige.kk.khatkit.app.core.ui.shell.CenteredContent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.datastore.getCurrentChatModel
import heizige.kk.khatkit.app.core.ui.components.nav.BackButton
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchHost
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiSettingsPageScaffold
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.icons.chat.groups
import heizige.kk.khatkit.app.core.ui.icons.social.TencentQQIcon
import heizige.kk.khatkit.app.core.ui.theme.PageMetrics
import heizige.kk.khatkit.app.core.util.joinQQGroup
import heizige.kk.khatkit.app.core.util.plus
import heizige.kk.khatkit.app.core.util.writeClipboardText
import heizige.kk.khatkit.app.feature.settings.data.settingNavigationGroups
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import heizige.kk.khatkit.uikit.mochi.Toast
import ui.feice.mochi.basic.MochiSearchBar
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurTransitions
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults
import ui.feice.mochi.theme.MochiDefaults

@Composable
internal fun SettingsSearchScaffold(
    gridState: LazyGridState,
    content: @Composable (PaddingValues) -> Unit,
) {
    val search = rememberSettingSearchState()
    val gridEdge = MochiScrollEdgeDefaults.progress(gridState)
    val resultsEdge = MochiScrollEdgeDefaults.progress(search.list)
    KkSearchHost(search.query, search::change) { openSearch, searching, dismissSearch ->
        MochiSettingsPageScaffold(
            title = stringResource(R.string.settings),
            contentMaxWidth = Dp.Infinity,
            navigationIcon = { BackButton(onClick = if (searching) dismissSearch else null) },
            scrollEdgeProgress = if (searching) resultsEdge else gridEdge,
            searchBar = {
                MochiSearchBar(
                    query = search.query,
                    onQueryChange = search::change,
                    onFocusChange = { if (it.isFocused) openSearch() },
                    onCancel = dismissSearch,
                    placeholder = stringResource(R.string.search_picker_title),
                    modifier = Modifier.padding(horizontal = MochiDefaults.PageHorizontalPadding, vertical = 8.dp),
                )
            },
        ) { padding ->
            // 搜索框留在标题栏，只有正文切换；输入时不重复播放入场。
            MochiBlurCrossfade(searching, Modifier.fillMaxSize(), transition = MochiBlurTransitions.Subtle) { results ->
                if (results) {
                    CenteredContent {
                        SettingSearchResults(
                            search, Modifier.imePadding(),
                            padding + PaddingValues(horizontal = MochiDefaults.PageHorizontalPadding),
                        )
                    }
                } else {
                    content(padding)
                }
            }
        }
    }
}

@Composable
fun SettingPage(vm: SettingViewModel = hiltViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    val nav = LocalNavController.current
    val community = rememberMochiSheetState()

    SettingsSearchScaffold(gridState) { padding ->
        SettingsGroupGrid(padding, gridState) {
            if (settings.getCurrentChatModel() == null) {
                item("connectModel", span = { GridItemSpan(maxLineSpan) }) {
                    MochiListSection(
                        footer = stringResource(R.string.chat_welcome_model_required),
                    ) {
                        MochiListRow(
                            title = stringResource(R.string.chat_welcome_connect_model),
                            onClick = { nav.navigate(Screen.SettingProvider) },
                            chevron = true,
                        )
                    }
                }
            }
            settingNavigationGroups.forEach { group ->
                item(group.title) {
                    MochiListSection(
                        header = stringResource(group.title),
                    ) {
                        group.entries.forEach { entry ->
                            MochiListRow(
                                title = stringResource(entry.title),
                                subtitle = entry.description?.let { stringResource(it) },
                                leading = { MochiLucideIcon(entry.icon) },
                                chevron = true,
                                onClick = { nav.navigate(entry.screen) },
                                trailing = if (entry.screen == Screen.SettingAbout) ({
                                    MochiIconButton(onClick = { community.show() }) {
                                        Icon(TencentQQIcon, stringResource(R.string.setting_qq_a11y))
                                    }
                                }) else null,
                            )
                        }
                    }
                }
            }
        }
    }
    QQGroupBottomSheet(community) { community.hide() }
}

@Composable
internal fun SettingsGroupGrid(insets: PaddingValues, state: LazyGridState, content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit) {
    AdaptiveColumns { twoColumns ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (twoColumns) 2 else 1),
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = insets + PaddingValues(
                start = MochiDefaults.PageHorizontalPadding, end = MochiDefaults.PageHorizontalPadding,
                top = PageMetrics.TopContentPadding,
                bottom = 8.dp + PageMetrics.BottomContentPadding,
            ),
            horizontalArrangement = Arrangement.spacedBy(MochiDefaults.PageHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(MochiDefaults.SectionSpacing),
            content = content,
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        )
    }
}

private data class QQGroup(
    @androidx.annotation.StringRes val name: Int,
    val key: String? = null,
    val number: String? = null,
    val icon: @Composable () -> ImageVector = { TencentQQIcon },
)

private val QQ_GROUPS = listOf(
    QQGroup(R.string.setting_qq_group, number = "186172128"),
)

@Composable
internal fun QQGroupBottomSheet(sheetState: MochiSheetState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    PrimaryBottomSheet(
        state = sheetState,
        title = stringResource(R.string.setting_join_group),
        imageVector = groups,
        onDismiss = onDismiss,
    ) { dismiss ->
        MochiListSection {
            QQ_GROUPS.forEach { group ->
                MochiListRow(
                    title = stringResource(group.name),
                    subtitle = group.number,
                    onClick = {
                        if (group.number != null) {
                            if (context.writeClipboardText(group.number)) Toast.show(resources.getString(R.string.setting_group_copied))
                        } else {
                            context.joinQQGroup(group.key)
                        }
                        dismiss()
                    },
                    leading = { Icon(imageVector = group.icon(), contentDescription = null, tint = MaterialTheme.colorScheme.secondary) },
                )
            }
        }
    }
}
