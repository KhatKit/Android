package heizige.kk.khatkit.app.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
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
import heizige.kk.khatkit.app.feature.settings.provider.LocalProviderDragHandle
import heizige.kk.khatkit.app.feature.settings.provider.ProviderReorderListScope
import heizige.kk.khatkit.app.feature.settings.provider.ProviderSectionKey
import heizige.kk.khatkit.app.feature.settings.provider.providerLazyKey
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchBar
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchHost
import heizige.kk.khatkit.app.core.ui.components.ui.rememberKkSearchBarState
import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton
import sh.calvin.reorderable.rememberReorderableLazyListState
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListLeadingStyle
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListStatusChip
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.theme.MochiTheme

@Composable
fun SettingProviderPage(vm: SettingViewModel = hiltViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val searchBarState = rememberKkSearchBarState(searchQuery, onQueryChange = { searchQuery = it })
    val listState = rememberLazyListState()
    val searchListState = rememberLazyListState()
    val filteredProviders = remember(settings.providers, searchQuery) {
        settings.providers.filter { searchQuery.isBlank() || it.name.contains(searchQuery, ignoreCase = true) }
    }

    fun moveProvider(fromKey: Any, toKey: Any) {
        val visibleKeys: List<Any> = filteredProviders.map { providerLazyKey(it.id) }
        if (fromKey !in visibleKeys || toKey !in visibleKeys) return
        vm.updateSettings { current ->
            current.copy(
                providers = current.providers.moveVisibleItem(visibleKeys, fromKey, toKey) { providerLazyKey(it.id) },
            )
        }
    }

    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        moveProvider(from.key, to.key)
    }
    val searchReorder = rememberReorderableLazyListState(searchListState) { _, _ -> }
    val dragEnabled = filteredProviders.size > 1
    val moveUpLabel = stringResource(R.string.assistant_page_move_up)
    val moveDownLabel = stringResource(R.string.assistant_page_move_down)
    val reorderDescription = stringResource(R.string.setting_provider_page_reorder)
    val reorderHint = stringResource(R.string.setting_provider_page_reorder_hint)

    val providerList: @Composable (Modifier, PaddingValues, Boolean, () -> Unit, Boolean) -> Unit =
        { modifier, innerPadding, searching, openSearch, searchEnabled ->
        LazyColumn(
            modifier = modifier.fillMaxSize().imePadding(),
            state = if (searching) searchListState else listState,
            flingBehavior = MochiScrollDefaults.flingBehavior(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 12.dp,
                bottom = innerPadding.calculateBottomPadding() + PageMetrics.BottomContentPadding,
            ),
        ) {
            if (!searching) item(key = "provider-search") {
                KkSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    state = searchBarState,
                    enabled = searchEnabled,
                    onFocusChange = { if (it.isFocused) openSearch() },
                    placeholder = stringResource(R.string.setting_provider_page_search_providers),
                    modifier = Modifier.fillMaxWidth().padding(bottom = MochiListDefaults.SectionSpacing),
                )
            }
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
            } else ProviderReorderListScope(this, if (searching) searchReorder else reorder, dragEnabled && !searching).mochiListSection(
                key = ProviderSectionKey,
            ) {
                rows(count = filteredProviders.size, key = { filteredProviders[it].id }) { index ->
                    val provider = filteredProviders[index]
                    val rowKey = providerLazyKey(provider.id)
                    val actions = buildList {
                        if (index > 0) {
                            add(CustomAccessibilityAction(moveUpLabel) {
                                moveProvider(rowKey, providerLazyKey(filteredProviders[index - 1].id))
                                true
                            })
                        }
                        if (index < filteredProviders.lastIndex) {
                            add(CustomAccessibilityAction(moveDownLabel) {
                                moveProvider(rowKey, providerLazyKey(filteredProviders[index + 1].id))
                                true
                            })
                        }
                    }
                    MochiListRow(
                        title = provider.name,
                        subtitle = stringResource(R.string.setting_provider_page_model_count, provider.models.size),
                        modifier = Modifier.semantics { customActions = actions },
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
                        trailing = if (dragEnabled && !searching) {
                            {
                                Box(
                                    modifier = LocalProviderDragHandle.current
                                        .size(44.dp)
                                        .semantics {
                                            contentDescription = reorderDescription
                                            customActions = actions
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    MochiIonicon("reorder-three-outline", modifier = Modifier.size(24.dp))
                                }
                            }
                        } else null,
                        chevron = true,
                    )
                }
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
        searchResults = { providerList(Modifier.weight(1f), PaddingValues.Zero, true, {}, false) },
    ) { openSearch, searching ->
        MochiSettingsPageScaffold(
            title = stringResource(R.string.setting_provider_page_title),
            scrollEdgeProgress = MochiScrollEdgeDefaults.progress(listState),
            scrollBehavior = scrollBehavior,
            actions = {
                AddButton(enabled = !settings.init) { added ->
                    vm.updateSettings { current -> current.copy(providers = listOf(added) + current.providers) }
                }
            },
        ) { innerPadding ->
            providerList(Modifier, innerPadding, false, openSearch, !searching)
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
