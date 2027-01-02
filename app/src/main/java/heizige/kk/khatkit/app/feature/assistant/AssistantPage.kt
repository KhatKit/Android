package heizige.kk.khatkit.app.feature.assistant

import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiEmptyState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import heizige.kk.khatkit.app.core.ui.context.NoHeroTransition
import androidx.compose.foundation.lazy.LazyListScope
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import androidx.compose.material3.Icon
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet // 项目内转发，按风格分流：Miuix 走 MochiPrimaryBottomSheet
import androidx.compose.material3.Text
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipDefaults
import ui.feice.mochi.basic.MochiIconDropdown
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.icons.MochiLucideIcon
import kotlinx.collections.immutable.persistentListOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import heizige.kk.khatkit.uikit.mochi.rememberKkHaptics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.LocalKkNavController
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.datastore.getCurrentChatModel
import heizige.kk.khatkit.app.core.data.datastore.findModelProviderName
import heizige.kk.khatkit.app.core.data.model.RoleTemplates
import heizige.kk.khatkit.app.core.data.ai.tools.AgentDevicePolicy
import heizige.kk.khatkit.app.core.data.ai.tools.AgentOrigin
import heizige.kk.khatkit.ai.provider.ModelType
import heizige.kk.khatkit.app.core.ui.components.ai.ModelSelector
import heizige.kk.khatkit.app.core.ui.components.ui.Select
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.ui.components.nav.BackButton
import heizige.kk.khatkit.app.core.ui.components.ui.RikkaConfirmDialog
import heizige.kk.khatkit.app.core.ui.icons.utility.edit
import heizige.kk.khatkit.app.core.ui.components.ui.UIAvatar
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.hooks.EditState
import heizige.kk.khatkit.app.core.ui.hooks.EditStateContent
import heizige.kk.khatkit.app.core.ui.hooks.useEditState
import heizige.kk.khatkit.app.core.ui.hooks.SearchBackInterceptor
import heizige.kk.khatkit.app.feature.assistant.detail.AssistantImporter
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlin.uuid.Uuid
import androidx.compose.foundation.lazy.items as lazyItems
import heizige.kk.khatkit.app.core.ui.icons.utility.contentCopy
import heizige.kk.khatkit.app.core.ui.icons.utility.delete
import heizige.kk.khatkit.app.core.ui.icons.ai.neurology
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchBar
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchOverlay
import heizige.kk.khatkit.app.core.ui.components.ai.ReasoningSettingRow
import ui.feice.mochi.basic.MochiListTextFieldRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.basic.MochiContextMenu
import heizige.kk.khatkit.app.core.ui.components.ui.ItemContextPreview
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion

@Composable
fun AssistantPage(vm: AssistantViewModel = hiltViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext
    var personalId by remember { mutableStateOf<Uuid?>(null) }
    val createState = useEditState<Assistant> {
        AgentDevicePolicy(app, it.id).initialize(if (it.id == personalId) AgentOrigin.PERSONAL else AgentOrigin.RESTRICTED)
        vm.addAssistant(it)
    }
    val navController = LocalNavController.current
    val mochiNavController = LocalKkNavController.current
    val reduceMotion = rememberKkReduceMotion()

    // 搜索关键词状态
    var searchQuery by remember { mutableStateOf("") }
    // 全屏搜索保留关键词与标签过滤口径，视觉与下拉收起交给 Mochi。
    var searchExpanded by remember { mutableStateOf(false) }
    // 标签过滤状态
    var selectedTagIds by remember { mutableStateOf(emptySet<Uuid>()) }
    // 仅删除需要确认；复制与切换当前角色在条目菜单里直接完成。
    var deleteTarget by remember { mutableStateOf<Assistant?>(null) }

    // 根据搜索关键词和选中的标签过滤助手
    val filteredAssistants = remember(settings.assistants, selectedTagIds, searchQuery) {
        settings.assistants.filter { assistant ->
            val matchesSearch = searchQuery.isBlank() ||
                assistant.name.contains(searchQuery, ignoreCase = true) ||
                assistant.description.contains(searchQuery, ignoreCase = true) ||
                assistant.id.toString().contains(searchQuery, ignoreCase = true)
            val matchesTags = selectedTagIds.isEmpty() ||
                assistant.tags.any { tagId -> tagId in selectedTagIds }
            matchesSearch && matchesTags
        }
    }

    val listState = rememberLazyListState()
    val searchListState = rememberLazyListState()
    val dismissSearch = {
        searchExpanded = false
        searchQuery = ""
    }
    SearchBackInterceptor(enabled = searchExpanded, onDismiss = dismissSearch)

    // 页面与搜索结果共用业务条目，两个容器分别持有滚动状态。
    val assistantItems: LazyListScope.(Boolean) -> Unit = { searchResults ->
        if (filteredAssistants.isEmpty()) {
            item(key = "assistant-empty") {
                val filtering = searchQuery.isNotBlank() || selectedTagIds.isNotEmpty()
                MochiEmptyState(
                    title = stringResource(
                        if (filtering) R.string.role_drawer_empty_search else R.string.role_drawer_empty
                    ),
                    icon = { MochiIonicon(if (filtering) "search-outline" else "people-outline") },
                )
            }
        }
        lazyItems(
            items = filteredAssistants,
            key = { it.id.toString() },
            contentType = { "role-nameplate" },
        ) { assistant ->
            val assistantIndex = settings.assistants.indexOfFirst { it.id == assistant.id }
            val memoryCount by remember(assistant.id) {
                vm.getMemoryCount(assistant.id)
            }.collectAsStateWithLifecycle()
            val isCurrent = assistant.id == settings.assistantId
            val sourceKey = "role-nameplate:" +
                (if (searchResults) "search:" else "list:") + assistant.id
            // Preview contains metadata only; the live nameplate owns swipe/actions/source registration.
            val editAssistant = { navController.navigate(Screen.AssistantDetail(id = assistant.id.toString())) }
            MochiContextMenu(
                enabled = !reduceMotion,
                shape = MochiTheme.shapes.extraLarge,
                items = listOf(
                    MochiItem(stringResource(R.string.assistant_page_edit_role), icon = { MochiLucideIcon("pencil", tint = it) }),
                    MochiItem(
                        stringResource(if (isCurrent) R.string.assistant_page_current_assistant else R.string.assistant_page_set_current),
                        enabled = !isCurrent,
                        icon = { MochiLucideIcon("user-check", tint = it) },
                    ),
                    MochiItem(stringResource(R.string.assistant_page_clone), icon = { MochiLucideIcon("copy", tint = it) }),
                ),
                onItemClick = {
                    when (it) {
                        0 -> editAssistant()
                        1 -> if (!isCurrent) vm.setCurrentAssistant(assistant)
                        2 -> vm.copyAssistant(assistant)
                    }
                },
                onPreviewClick = { editAssistant() },
                preview = {
                    ItemContextPreview(
                        title = assistant.name.ifBlank { stringResource(R.string.assistant_page_default_assistant) },
                        subtitle = assistant.description,
                        details = buildList {
                            if (isCurrent) add(stringResource(R.string.assistant_page_current_assistant))
                            if (assistant.enableMemory) add(stringResource(R.string.assistant_page_memory_count, memoryCount))
                            addAll(assistant.tags.mapNotNull { id -> settings.assistantTags.find { it.id == id }?.name })
                        },
                    )
                },
            ) {
                AssistantRoleNameplate(
                    assistant = assistant,
                    settings = settings,
                    memoryCount = memoryCount,
                    isCurrent = isCurrent,
                    sourceKey = sourceKey,
                    onClick = {
                        val screen = Screen.AssistantDetail(id = assistant.id.toString())
                        if (mochiNavController != null) {
                            mochiNavController.navigate(screen, source = sourceKey)
                        } else {
                            navController.navigate(screen)
                        }
                    },
                    onDelete = { deleteTarget = assistant },
                    actions = {
                        AssistantRoleActions(
                            isCurrent = isCurrent,
                            canMoveUp = assistantIndex > 0,
                            canMoveDown = assistantIndex >= 0 && assistantIndex < settings.assistants.lastIndex,
                            onAction = { action ->
                                when (action) {
                                    0 -> if (!isCurrent) vm.setCurrentAssistant(assistant)
                                    1 -> navController.navigate(
                                        Screen.AssistantDetail(id = assistant.id.toString())
                                    )
                                    2 -> vm.copyAssistant(assistant)
                                    3 -> vm.copyAssistant(assistant, copyMemories = true)
                                    4 -> vm.moveAssistant(assistant, -1)
                                    5 -> vm.moveAssistant(assistant, 1)
                                    6 -> deleteTarget = assistant
                                }
                            },
                        )
                    },
                )
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        MochiLazyCompactTitleScaffold(
            title = stringResource(R.string.assistant_page_title),
            listState = listState,
            contentSpacing = 12.dp,
            navigationIcon = { BackButton() },
            actions = {
                MochiBarIconButton(
                    onClick = {
                        createState.open(
                            Assistant(
                                chatModelId = settings.getCurrentChatModel()?.id,
                                enableMemory = true,
                                autoExtractMemory = true,
                                enableRecentChatsReference = true,
                            ).also { personalId = it.id }
                        )
                    },
                    navId = "assistant.add",
                    contentKey = "plus",
                ) {
                    MochiLucideIcon("plus", contentDescription = stringResource(R.string.assistant_page_new))
                }
            },
            modifier = Modifier
                .focusProperties {
                    onEnter = { if (searchExpanded) cancelFocusChange() }
                }
                .focusGroup()
                .then(if (searchExpanded) Modifier.clearAndSetSemantics {} else Modifier),
            searchBar = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    KkSearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = stringResource(R.string.assistant_page_search_placeholder),
                        onFocusChange = { if (it.isFocused) searchExpanded = true },
                        enabled = !searchExpanded,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    AssistantTagsFilterRow(
                        settings = settings,
                        vm = vm,
                        selectedTagIds = selectedTagIds,
                        onUpdateSelectedTagIds = { selectedTagIds = it },
                    )
                }
            },
        ) {
            assistantItems(false)
        }
        KkSearchOverlay(
            expanded = searchExpanded,
            onDismiss = dismissSearch,
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            placeholder = stringResource(R.string.assistant_page_search_placeholder),
        ) {
            if (searchQuery.isNotBlank()) {
                NoHeroTransition {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth().navigationBarsPadding().imePadding(),
                        state = searchListState,
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        flingBehavior = MochiScrollDefaults.flingBehavior(),
                    ) {
                        assistantItems(true)
                    }
                }
            }
        }
    }

    AssistantCreationSheet(createState, settings) { personalId = null }

    RikkaConfirmDialog(
        show = deleteTarget != null,
        title = stringResource(R.string.assistant_page_delete),
        confirmText = stringResource(R.string.confirm),
        dismissText = stringResource(R.string.cancel),
        onConfirm = {
            deleteTarget?.let(vm::removeAssistant)
            deleteTarget = null
        },
        onDismiss = { deleteTarget = null },
    ) {
        Text(stringResource(R.string.assistant_page_delete_dialog_text))
    }
}

@Composable
private fun AssistantTagsFilterRow(
    settings: Settings,
    vm: AssistantViewModel,
    selectedTagIds: Set<Uuid>,
    onUpdateSelectedTagIds: (Set<Uuid>) -> Unit
) {
    val haptic = rememberKkHaptics()
    if (settings.assistantTags.isNotEmpty()) {
        val tagsListState = rememberLazyListState()
        val tagsReorderableState = rememberReorderableLazyListState(tagsListState) { from, to ->
            val newTags = settings.assistantTags.toMutableList().apply {
                add(to.index, removeAt(from.index))
            }
            vm.updateSettings(settings.copy(assistantTags = newTags))
        }

        LazyRow(
            contentPadding = PaddingValues(0.dp),
            horizontalArrangement = Arrangement.spacedBy(MochiChipDefaults.Spacing),
            modifier = Modifier
                .fillMaxWidth()
                .mochiScrollFadeMask(tagsListState, vertical = false),
            state = tagsListState,
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        ) {
            lazyItems(items = settings.assistantTags, key = { tag -> tag.id }) { tag ->
                ReorderableItem(
                    state = tagsReorderableState, key = tag.id
                ) { _ ->
                    MochiChip(
                        label = tag.name,
                        selected = tag.id in selectedTagIds,
                        showCheck = true,
                        onClick = {
                            onUpdateSelectedTagIds(
                                if (tag.id in selectedTagIds) selectedTagIds - tag.id
                                else selectedTagIds + tag.id
                            )
                        },
                        modifier = Modifier.longPressDraggableHandle(
                            onDragStarted = {
                                haptic.dragStarted()
                            },
                            onDragStopped = {
                                haptic.dragStopped()
                            },
                        ),
                    )
                }
            }
        }
    }

}

@Composable
private fun AssistantCreationSheet(state: EditState<Assistant>, settings: Settings, onImport: () -> Unit) {
    PrimaryBottomSheet(
        visible = state.isEditing,
        title = stringResource(R.string.assistant_page_new),
        imageVector = neurology,
        confirmText = stringResource(R.string.assistant_page_save),
        onConfirm = state::confirm,
        onDismiss = state::dismiss,
    ) {
        state.EditStateContent { assistant, update ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val templates =
                    listOf(stringResource(R.string.assistant_page_template_custom), stringResource(R.string.assistant_page_template_kitty))
                val kitty = RoleTemplates.kitty(modelId = assistant.chatModelId, id = assistant.id)
                MochiListSection {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(MochiListDefaults.RowPadding),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        UIAvatar(
                            value = assistant.avatar,
                            name = assistant.name,
                            avatarShape = assistant.avatarShape,
                            defaultIconName = settings.findModelProviderName(assistant.chatModelId ?: settings.chatModelId),
                            avatarColor = assistant.avatarColor,
                            onUpdate = { update(assistant.copy(avatar = it)) },
                            modifier = Modifier.size(64.dp),
                        )
                        Select(
                            options = templates,
                            selectedOption = if (assistant.systemPrompt == kitty.systemPrompt) templates[1] else templates[0],
                            onOptionSelected = { template ->
                                update(
                                    if (template == templates[1]) kitty
                                    else
                                        Assistant(
                                            id = assistant.id,
                                            chatModelId = assistant.chatModelId,
                                            enableMemory = true,
                                            autoExtractMemory = true,
                                            enableRecentChatsReference = true,
                                        )
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    MochiListTextFieldRow(
                        value = assistant.name,
                        onValueChange = { update(assistant.copy(name = it)) },
                        label = stringResource(R.string.assistant_page_name),
                        placeholder = stringResource(R.string.assistant_page_role_name_placeholder),
                        singleLine = true,
                    )

                    MochiListTextFieldRow(
                        value = assistant.description,
                        onValueChange = { update(assistant.copy(description = it)) },
                        label = stringResource(R.string.assistant_page_duties),
                        placeholder = stringResource(R.string.assistant_page_duties_placeholder),
                        singleLine = false,
                        maxLines = 5,
                    )
                }
                MochiListSection {
                    Column(Modifier.padding(MochiListDefaults.RowPadding)) {
                        ModelSelector(
                            modelId = assistant.chatModelId,
                            providers = settings.providers,
                            type = ModelType.CHAT,
                            onSelect = { update(assistant.copy(chatModelId = it.id)) },
                        )
                    }
                    ReasoningSettingRow(
                        reasoningLevel = assistant.reasoningLevel,
                        onUpdateReasoningLevel = { update(assistant.copy(reasoningLevel = it)) },
                    )
                }
                MochiListSection {
                    Column(Modifier.padding(MochiListDefaults.RowPadding)) {
                        AssistantImporter(
                            assistant = assistant,
                            onUpdate = {
                                onImport()
                                update(it)
                                state.confirm()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistantRoleActions(
    isCurrent: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onAction: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val currentLabel = stringResource(
        if (isCurrent) R.string.assistant_page_current_assistant else R.string.assistant_page_set_current
    )
    MochiIconDropdown(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        items = persistentListOf(
            MochiItem(
                label = currentLabel,
                enabled = !isCurrent,
                icon = { tint ->
                    MochiIonicon(
                        if (isCurrent) "checkmark-circle" else "person-circle-outline",
                        size = 20.dp,
                        tint = tint,
                    )
                },
            ),
            MochiItem(
                label = stringResource(R.string.assistant_page_edit_role),
                icon = { tint -> Icon(edit, contentDescription = null, tint = tint) },
            ),
            MochiItem(
                label = stringResource(R.string.assistant_page_clone),
                icon = { tint -> Icon(contentCopy, contentDescription = null, tint = tint) },
            ),
            MochiItem(
                label = stringResource(R.string.assistant_page_clone_with_memories_action),
                icon = { tint -> MochiIonicon("copy-outline", size = 20.dp, tint = tint) },
            ),
            MochiItem(
                label = stringResource(R.string.assistant_page_move_up),
                enabled = canMoveUp,
                icon = { tint -> MochiIonicon("arrow-up", size = 20.dp, tint = tint) },
            ),
            MochiItem(
                label = stringResource(R.string.assistant_page_move_down),
                enabled = canMoveDown,
                icon = { tint -> MochiIonicon("arrow-down", size = 20.dp, tint = tint) },
            ),
            MochiItem(
                label = stringResource(R.string.assistant_page_delete),
                destructive = true,
                icon = { tint -> Icon(delete, contentDescription = null, tint = tint) },
            ),
        ),
        onItemClick = { index ->
            expanded = false
            onAction(index)
        },
        size = 44.dp,
    ) {
        MochiLucideIcon("ellipsis-vertical", contentDescription = stringResource(R.string.assistant_page_actions))
    }
}
