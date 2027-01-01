package heizige.kk.khatkit.app.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.ai.provider.ProviderSetting
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.ui.components.ui.AutoAIIcon
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiSettingsPageScaffold
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.hooks.EditStateContent
import heizige.kk.khatkit.app.core.ui.hooks.useEditState
import heizige.kk.khatkit.app.core.ui.icons.utility.add
import heizige.kk.khatkit.app.core.ui.theme.PageMetrics
import heizige.kk.khatkit.app.feature.settings.components.ProviderConfigure
import heizige.kk.khatkit.app.feature.settings.helper.moveVisibleItem
import heizige.kk.khatkit.app.feature.settings.provider.providerSection
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchBar
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchHost
import heizige.kk.khatkit.app.core.ui.components.ui.rememberKkSearchBarState
import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListLeadingStyle
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListStatusChip
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.theme.MochiTheme

@Composable
fun SettingProviderPage(vm: SettingViewModel = hiltViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val searchBarState = rememberKkSearchBarState(searchQuery, onQueryChange = { searchQuery = it })
    val listState = rememberLazyListState()
    val searchListState = rememberLazyListState()
    val filteredProviders = remember(settings.providers, searchQuery) {
        settings.providers.filter { searchQuery.isBlank() || it.name.contains(searchQuery, ignoreCase = true) }
    }

    val dragEnabled = filteredProviders.size > 1
    val reorderHint = stringResource(R.string.setting_provider_page_reorder_hint)

    val providerList: @Composable (Modifier, PaddingValues, Boolean) -> Unit =
        { modifier, innerPadding, searching ->
        val activeList = if (searching) searchListState else listState
        val section = providerSection(
            listState = activeList,
            providers = filteredProviders,
            id = { it.id },
            onMove = { visible, from, to ->
                vm.updateSettings { current ->
                    current.copy(providers = current.providers.moveVisibleItem(visible, from, to) { it.id })
                }
            },
        ) { provider, rowModifier ->
            MochiListRow(
                title = provider.name,
                subtitle = stringResource(R.string.setting_provider_page_model_count, provider.models.size),
                modifier = rowModifier,
                onClick = { navController.navigate(Screen.SettingProviderDetail(provider.id.toString())) },
                leading = {
                    AutoAIIcon(provider.name, modifier = Modifier.size(MochiListDefaults.LeadingSize))
                },
                leadingStyle = MochiListLeadingStyle.Tile,
                status = {
                    MochiListStatusChip(
                        text = stringResource(
                            if (provider.enabled) R.string.setting_provider_page_enabled
                            else R.string.setting_provider_page_disabled,
                        ),
                        containerColor = if (provider.enabled) MochiTheme.colorScheme.secondaryContainer
                        else MochiTheme.colorScheme.errorContainer,
                        contentColor = if (provider.enabled) MochiTheme.colorScheme.onSecondaryContainer
                        else MochiTheme.colorScheme.onErrorContainer,
                    )
                },
                chevron = true,
            )
        }
        LazyColumn(
            modifier = modifier.fillMaxSize().imePadding(),
            state = activeList,
            flingBehavior = MochiScrollDefaults.flingBehavior(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 12.dp,
                bottom = innerPadding.calculateBottomPadding() + PageMetrics.BottomContentPadding,
            ),
        ) {
            if (settings.init) {
                item(key = "providers-loading") {
                    KkLoadingSkeleton(Modifier.fillMaxWidth(), rows = 5)
                }
            } else if (filteredProviders.isEmpty()) {
                item(key = "providers-empty") {
                    MochiEmptyState(
                        title = stringResource(
                            if (searchQuery.isBlank()) R.string.model_list_no_providers
                            else R.string.search_page_no_results,
                        ),
                        icon = { MochiIonicon(if (searchQuery.isBlank()) "server" else "search", size = 36.dp) },
                    )
                }
            } else {
                section()
            }
            // Keep the instructional footer outside the last draggable segment.
            if (dragEnabled && !searching) {
                item(key = "providers-reorder-hint") {
                    MochiListSectionFooter(reorderHint)
                }
            }
        }
    }

    KkSearchHost(
        query = searchQuery,
        onQueryChange = { searchQuery = it },
        placeholder = stringResource(R.string.setting_provider_page_search_providers),
        searchResults = { providerList(Modifier.weight(1f), PaddingValues.Zero, true) },
    ) { openSearch, searching ->
        MochiSettingsPageScaffold(
            title = stringResource(R.string.setting_provider_page_title),
            scrollEdgeProgress = MochiScrollEdgeDefaults.progress(listState),
            searchBar = {
                KkSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    state = searchBarState,
                    enabled = !searching,
                    onFocusChange = { if (it.isFocused) openSearch() },
                    placeholder = stringResource(R.string.setting_provider_page_search_providers),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
            },
            actions = {
                AddButton(enabled = !settings.init) { added ->
                    vm.updateSettings { current -> current.copy(providers = listOf(added) + current.providers) }
                }
            },
        ) { innerPadding ->
            providerList(Modifier, innerPadding, false)
        }
    }
}

@Composable
private fun AddButton(enabled: Boolean, onAdd: (ProviderSetting) -> Unit) {
    val dialogState = useEditState<ProviderSetting> {
        onAdd(it.copyProvider(name = it.name.trim()))
    }
    MochiBarIconButton(
        onClick = { dialogState.open(ProviderSetting.OpenAI()) },
        enabled = enabled,
        navId = "provider.add",
        contentKey = "add",
    ) {
        MochiIonicon("add", contentDescription = stringResource(R.string.setting_provider_page_add_provider))
    }
    PrimaryBottomSheet(
        visible = dialogState.isEditing,
        title = stringResource(R.string.setting_provider_page_add_provider),
        imageVector = add,
        confirmText = stringResource(R.string.setting_provider_page_add),
        onConfirm = dialogState::confirm,
        dismissText = stringResource(R.string.cancel),
        onDismiss = dialogState::dismiss,
        scrollable = false,
    ) {
        dialogState.EditStateContent { current, update ->
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior())) {
                ProviderConfigure(current, onEdit = update)
            }
        }
    }
}
