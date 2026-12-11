package heizige.kk.khatkit.app.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.datastore.getCurrentChatModel
import heizige.kk.khatkit.app.core.ui.components.ui.InlineCardGroup
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchBar
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet
import heizige.kk.khatkit.app.core.ui.components.ui.SettingFocusController
import heizige.kk.khatkit.app.core.ui.components.ui.rememberKkSearchBarState
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiSettingsPageScaffold
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.icons.chat.groups
import heizige.kk.khatkit.app.core.ui.icons.social.TencentQQIcon
import heizige.kk.khatkit.app.core.ui.theme.PageMetrics
import heizige.kk.khatkit.app.core.util.joinQQGroup
import heizige.kk.khatkit.app.core.util.plus
import heizige.kk.khatkit.app.core.util.writeClipboardText
import heizige.kk.khatkit.app.feature.settings.data.SettingLeafEntries
import heizige.kk.khatkit.app.feature.settings.data.settingNavigationGroups
import heizige.kk.khatkit.app.navigation.ScreenRoutes
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import heizige.kk.khatkit.uikit.mochi.MochiOptionItem
import heizige.kk.khatkit.uikit.mochi.Toast
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults

@Composable
fun SettingPage(vm: SettingViewModel = hiltViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    val nav = LocalNavController.current
    var query by rememberSaveable { mutableStateOf("") }
    val searchState = rememberKkSearchBarState(query, onQueryChange = { query = it })
    val pages = rememberSettingSearchEntries()
    val leaves = SettingLeafEntries.entries()
    val results = remember(query, pages, leaves) { filteredSettingResults(query, pages, leaves) }
    val community = rememberMochiSheetState()

    MochiSettingsPageScaffold(
        title = stringResource(R.string.settings),
        titleProgress = { 1f },
        scrollUnderTopBar = true,
        scrollEdgeProgress = MochiScrollEdgeDefaults.progress(gridState),
    ) { padding ->
        SettingsGroupGrid(padding, gridState) {
            item("settingsSearch", span = { GridItemSpan(maxLineSpan) }) {
                KkSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    state = searchState,
                    placeholder = stringResource(R.string.search_picker_title),
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            if (query.isNotBlank()) {
                item("searchResults", span = { GridItemSpan(maxLineSpan) }) {
                    MochiListSection(Modifier.padding(horizontal = 8.dp)) {
                        results.forEach { entry ->
                            MochiListRow(
                                title = entry.title,
                                subtitle = entry.supportingLine(),
                                chevron = true,
                                onClick = {
                                    entry.anchor?.let {
                                        SettingFocusController.request(ScreenRoutes.routeOf(entry.destination), it)
                                    }
                                    nav.navigate(entry.destination)
                                },
                            )
                        }
                    }
                }
            } else {
                if (settings.getCurrentChatModel() == null) {
                    item("connectModel", span = { GridItemSpan(maxLineSpan) }) {
                        MochiListSection(
                            modifier = Modifier.padding(horizontal = 8.dp),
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
                            modifier = Modifier.padding(horizontal = 8.dp),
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
    }
    QQGroupBottomSheet(community) { community.hide() }
}

@Composable
private fun SettingsGroupGrid(insets: PaddingValues, state: LazyGridState, content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (maxWidth >= 840.dp) 2 else 1),
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = insets + PaddingValues(
                start = 8.dp, end = 8.dp, top = PageMetrics.TopContentPadding,
                bottom = 8.dp + PageMetrics.BottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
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
internal fun QQGroupBottomSheet(
    sheetState: MochiSheetState,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    PrimaryBottomSheet(
        state = sheetState,
        title = stringResource(R.string.setting_join_group),
        imageVector = groups,
        onDismiss = onDismiss,
    ) { dismiss ->
        InlineCardGroup(
            modifier = Modifier
                .fillMaxWidth(),
        ) {
            val cards = heizige.kk.khatkit.app.core.ui.theme.listCardStyle()
            QQ_GROUPS.forEachIndexed { index, group ->
                MochiOptionItem(
                    shape = cards.indexedShape(index, QQ_GROUPS.size),
                    onClick = {
                        if (group.number != null) {
                            if (context.writeClipboardText(group.number)) Toast.show(resources.getString(R.string.setting_group_copied))
                        } else {
                            context.joinQQGroup(group.key)
                        }
                        dismiss()
                    },
                    leadingContent = {
                        Icon(
                            imageVector = group.icon(),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    },
                    titleContent = { Text(stringResource(group.name)) },
                    supportingContent = group.number?.let { number ->
                        { Text(number) }
                    },
                )
            }
        }
    }
}
