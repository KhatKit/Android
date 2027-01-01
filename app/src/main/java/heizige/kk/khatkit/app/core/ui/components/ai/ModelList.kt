package heizige.kk.khatkit.app.core.ui.components.ai

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import ui.feice.mochi.effect.glow.mochiPressGlow
import ui.feice.mochi.effect.glow.rememberMochiGlowState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastAny
import androidx.compose.ui.util.fastFilter
import androidx.compose.ui.util.fastForEach
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.ai.provider.Modality
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.ModelAbility
import heizige.kk.khatkit.ai.provider.ModelType
import heizige.kk.khatkit.ai.provider.ProviderSetting
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.datastore.findModelById
import heizige.kk.khatkit.app.core.data.datastore.findProvider
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import heizige.kk.khatkit.app.core.ui.components.ui.AutoAIIcon
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchBar
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchBarLayout
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet
import heizige.kk.khatkit.app.core.ui.components.ui.Tag
import heizige.kk.khatkit.app.core.ui.components.ui.TagType
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.hooks.rememberSharedPreferenceString
import heizige.kk.khatkit.app.core.ui.icons.ai.psychology
import heizige.kk.khatkit.app.core.ui.icons.media.photo
import heizige.kk.khatkit.app.core.ui.icons.navigation.arrowForward
import heizige.kk.khatkit.app.core.ui.icons.navigation.chevronRight
import heizige.kk.khatkit.app.core.ui.icons.navigation.close
import heizige.kk.khatkit.app.core.ui.icons.navigation.keyboardArrowDown
import heizige.kk.khatkit.app.core.ui.icons.settings.favorite as favoriteIcon
import heizige.kk.khatkit.app.core.ui.icons.settings.memory
import heizige.kk.khatkit.app.core.ui.icons.settings.title
import heizige.kk.khatkit.app.core.ui.icons.social.HeartIcon
import heizige.kk.khatkit.app.core.ui.icons.utility.build
import heizige.kk.khatkit.app.core.ui.icons.utility.dragIndicator
import heizige.kk.khatkit.app.core.ui.theme.listCardStyle
import heizige.kk.khatkit.app.core.util.toDp
import heizige.kk.khatkit.uikit.mochi.KkAssistChip
import heizige.kk.khatkit.uikit.mochi.KkGroupedColumn
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import heizige.kk.khatkit.uikit.mochi.MochiTextButton
import heizige.kk.khatkit.uikit.mochi.fadingEdge
import heizige.kk.khatkit.uikit.mochi.rememberKkHaptics
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListLeadingStyle
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionHeader
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.basic.MochiContextMenu
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.icons.MochiLucideIcon
import heizige.kk.khatkit.app.core.ui.components.ui.ItemContextPreview
import heizige.kk.khatkit.app.core.util.writeClipboardText
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import ui.feice.mochi.effect.content.MochiMorphIcon



class ModelListState internal constructor(
    modelId: Uuid?,
    providers: List<ProviderSetting>,
    type: ModelType,
    additionalTypes: Set<ModelType> = emptySet(),
) {
    var additionalTypes by mutableStateOf(additionalTypes)
        private set
    var modelId by mutableStateOf(modelId)
        private set

    var providers by mutableStateOf(providers)
        private set

    var type by mutableStateOf(type)
        private set

    var visible by mutableStateOf(false)
        private set

    val currentModel: Model?
        get() = modelId?.let { providers.findModelById(it) }

    val filteredProviders: List<ProviderSetting>
        get() = providers.fastFilter { provider ->
            provider.enabled && provider.models.fastAny { model -> model.type == type || model.type in additionalTypes }
        }

    fun open() {
        visible = true
    }

    fun close() {
        visible = false
    }

    internal fun update(
        modelId: Uuid?,
        providers: List<ProviderSetting>,
        type: ModelType,
        additionalTypes: Set<ModelType> = emptySet(),
    ) {
        this.modelId = modelId
        this.providers = providers
        this.type = type
        this.additionalTypes = additionalTypes
    }
}

@Composable
fun rememberModelListState(
    modelId: Uuid?,
    providers: List<ProviderSetting>,
    type: ModelType,
    additionalTypes: Set<ModelType> = emptySet(),
): ModelListState {
    return remember {
        ModelListState(
            modelId = modelId,
            providers = providers,
            type = type,
            additionalTypes = additionalTypes,
        )
    }.also {
        it.update(
            modelId = modelId,
            providers = providers,
            type = type,
            additionalTypes = additionalTypes,
        )
    }
}

@Composable
fun ModelSelector(
    modelId: Uuid?,
    providers: List<ProviderSetting>,
    type: ModelType,
    modifier: Modifier = Modifier,
    onlyIcon: Boolean = false,
    allowClear: Boolean = false,
    additionalTypes: Set<ModelType> = emptySet(),
    onSelect: (Model) -> Unit
) {
    val state = rememberModelListState(
        modelId = modelId,
        providers = providers,
        type = type,
        additionalTypes = additionalTypes,
    )

    ModelSelectorButton(
        state = state,
        modifier = modifier,
        onlyIcon = onlyIcon,
        allowClear = allowClear,
        onClear = { onSelect(Model()) },
    )

    ModelListSheet(
        state = state,
        onSelect = onSelect,
    )
}

@Composable
internal fun ModelSelectorButton(
    state: ModelListState,
    modifier: Modifier = Modifier,
    onlyIcon: Boolean = false,
    allowClear: Boolean = false,
    onClear: () -> Unit = {},
) {
    val model = state.currentModel

    if (!onlyIcon) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MochiTextButton(
                onClick = {
                    state.open()
                },
                modifier = modifier,
                shapes = ButtonDefaults.shapes(),
            ) {
                model?.modelId?.let {
                    AutoAIIcon(
                        it, Modifier
                            .padding(end = 4.dp)
                            .size(36.dp),
                        color = Color.Transparent
                    )
                }
                Text(
                    text = model?.displayName ?: stringResource(R.string.model_list_select_model),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (allowClear && model != null) {
                MochiIconButton(
                    onClick = onClear,
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(
                        imageVector = close,
                        contentDescription = stringResource(R.string.model_list_clear_model)
                    )
                }
            }
        }
    } else {
        MochiIconButton(
            onClick = {
                state.open()
            },
            shapes = IconButtonDefaults.shapes(),
        ) {
            CompositionLocalProvider(
                LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                if (model != null) {
                    AutoAIIcon(
                        modifier = Modifier.size(36.dp),
                        name = model.modelId,
                        color = Color.Transparent
                    )
                } else {
                    Icon(
                        imageVector = psychology,
                        contentDescription = stringResource(R.string.setting_model_page_chat_model),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun ModelListSheet(
    state: ModelListState,
    onSelect: (Model) -> Unit,
) {
    // U7b-2c：不再用 "if (!visible) return" 提前返回（那会杀掉收起动画），显隐交给 MochiSheet 状态。
    PrimaryBottomSheet(
        visible = state.visible,
        title = stringResource(R.string.model_list_select_model),
        imageVector = memory,
        onDismiss = {
            state.close()
        },
        scrollable = false,
    ) { dismiss ->
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ModelList(
                currentModel = state.modelId,
                providers = state.filteredProviders,
                modelType = state.type,
                additionalTypes = state.additionalTypes,
                onSelect = {
                    onSelect(it)
                    dismiss()
                },
                onDismiss = {
                    dismiss()
                }
            )
        }
    }
}

@Composable
private fun ColumnScope.ModelList(
    currentModel: Uuid? = null,
    providers: List<ProviderSetting>,
    modelType: ModelType,
    additionalTypes: Set<ModelType> = emptySet(),
    onSelect: (Model) -> Unit,
    onDismiss: () -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()
    val settingsStore = rememberAppEntryPoint().settingsStore()
    val settings = settingsStore.settingsFlow.collectAsStateWithLifecycle()

    // 拖动排序时先改这份本地顺序，松手再写回设置。设置是异步回到界面的，拖到边缘自动滚动时拖拽库每帧都会按
    // 旧布局再算一次移动，直接改设置会让顺序被反复改回去，看起来就是来回抽搐
    var draggingFavoriteOrder by remember { mutableStateOf<List<Uuid>?>(null) }
    val favoriteModels =
        (draggingFavoriteOrder ?: settings.value.favoriteModels).mapNotNull { modelId ->
            val model = settings.value.providers.findModelById(modelId) ?: return@mapNotNull null
            if (model.type != modelType && model.type !in additionalTypes) return@mapNotNull null
            val provider = model.findProvider(providers = settings.value.providers, checkOverwrite = false) ?: return@mapNotNull null
            model to provider
        }

    var searchKeywords by remember { mutableStateOf("") }

    // 折叠的供应商（持久化），搜索时全部展开
    var collapsedProvidersPref by rememberSharedPreferenceString("model_list_collapsed_providers", "")
    val collapsedProviders =
        remember(collapsedProvidersPref) { collapsedProvidersPref.orEmpty().split(",").filter { it.isNotBlank() }.toSet() }
    fun isCollapsed(provider: ProviderSetting): Boolean = searchKeywords.isBlank() && provider.id.toString() in collapsedProviders

    fun toggleCollapsed(provider: ProviderSetting) {
        val id = provider.id.toString()
        collapsedProvidersPref = (if (id in collapsedProviders) collapsedProviders - id else collapsedProviders + id).joinToString(",")
    }

    val typeFilteredModelsByProvider =
        remember(providers, modelType, additionalTypes) {
            providers.associate { provider -> provider.id to provider.models.fastFilter { it.type == modelType || it.type in additionalTypes } }
        }

    val searchFilteredModelsByProvider =
        remember(providers, modelType, additionalTypes, searchKeywords) {
            providers.associate { provider ->
                provider.id to provider.models.fastFilter {
                    (it.type == modelType || it.type in additionalTypes) && it.displayName.contains(searchKeywords, true)
                }
            }
        }

    val visibleModelsByProvider =
        remember(providers, searchFilteredModelsByProvider, collapsedProviders, searchKeywords) {
            providers.associate { provider ->
                provider.id to if (isCollapsed(provider)) emptyList() else searchFilteredModelsByProvider[provider.id].orEmpty()
            }
        }

    // 计算当前选中模型的位置
    val selectedModelPosition =
        remember(currentModel, favoriteModels, providers, typeFilteredModelsByProvider) {
            if (currentModel == null) return@remember 0

            var position = 0

            // 跳过无providers提示
            if (providers.isEmpty()) {
                position += 1
            }

            // 检查是否在收藏列表中
            val favoriteIndex = favoriteModels.indexOfFirst { it.first.id == currentModel }
            if (favoriteIndex >= 0) {
                if (favoriteModels.isNotEmpty()) {
                    position += 1 // favorite header
                }
                position += favoriteIndex
                return@remember position
            }

            // 跳过收藏列表
            if (favoriteModels.isNotEmpty()) {
                position += 1 // favorite header
                position += favoriteModels.size
            }

            // 在providers中查找
            for (provider in providers) {
                position += 1 // provider header
                val models = typeFilteredModelsByProvider[provider.id].orEmpty()
                val modelIndex = models.indexOfFirst { it.id == currentModel }
                val collapsed = isCollapsed(provider)
                if (modelIndex >= 0) {
                    // 折叠时定位到供应商标题
                    if (collapsed) return@remember position - 1
                    position += modelIndex
                    return@remember position
                }
                if (!collapsed) position += models.size
            }

            0
        }

    val lazyListState = rememberLazyListState(initialFirstVisibleItemIndex = selectedModelPosition)
    val reorderableState =
        rememberReorderableLazyListState(lazyListState) { from, to ->
            // 列表里只显示当前类型的收藏，下标和完整的收藏列表对不上，按 key 找到对应的模型再移动
            val ids = (draggingFavoriteOrder ?: settings.value.favoriteModels).toMutableList()
            val fromPos = ids.indexOfFirst { "favorite:$it" == from.key }
            val toPos = ids.indexOfFirst { "favorite:$it" == to.key }
            if (fromPos >= 0 && toPos >= 0) {
                ids.add(toPos, ids.removeAt(fromPos))
                draggingFavoriteOrder = ids
            }
        }
    val haptics = rememberKkHaptics()

    val providerPositions =
        remember(providers, favoriteModels, visibleModelsByProvider) {
            var currentIndex = 0
            if (providers.isEmpty()) {
                currentIndex = 1 // no providers item
            }
            if (favoriteModels.isNotEmpty()) {
                currentIndex += 1 // favorite header
                currentIndex += favoriteModels.size // favorite models
            }

            providers
                .map { provider ->
                    val position = currentIndex
                    currentIndex += 1 // provider header
                    currentIndex += visibleModelsByProvider[provider.id].orEmpty().size
                    provider.id to position
                }
                .toMap()
        }

    // 列表独立占用搜索框和供应商筛选条之间的剩余高度。
    val modelList: @Composable (Modifier, PaddingValues) -> Unit = { listModifier, padding ->
        // 每组逐行懒加载；收藏排序需要 LazyItemScope，保留既有分段壳，行内容统一使用 Mochi。
        val cards = listCardStyle()
        LazyColumn(
            state = lazyListState,
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 8.dp,
            ),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
            // U8：长列表底部淡出，和 Mochi 的滚动边缘观感一致（顶部有 sticky 分组标题，不加顶边淡出）。
            modifier = listModifier.fadingEdge(bottom = 8.dp),
        ) {
            if (providers.isEmpty()) {
                item { MochiListSection { MochiListRow(title = stringResource(R.string.model_list_no_providers)) } }
            }

            if (favoriteModels.isNotEmpty()) {
                stickyHeader {
                    MochiListSectionHeader(
                        text = stringResource(R.string.model_list_favorite),
                        modifier = Modifier.background(MochiTheme.colorScheme.surfaceContainer),
                    )
                }

                itemsIndexed(items = favoriteModels, key = { _, favorite -> "favorite:${favorite.first.id}" }) { index, (model, provider) ->
                    ReorderableItem(state = reorderableState, key = "favorite:${model.id}") { isDragging ->
                        KkGroupedColumn(
                            shape = cards.indexedShape(index, favoriteModels.size),
                            containerColor = MochiListDefaults.colors().container,
                            topDivider = index > 0,
                        ) {
                            ModelItem(
                                modifier = Modifier.scale(if (isDragging) 0.95f else 1f),
                                model = model,
                                onSelect = onSelect,
                                providerSetting = provider,
                                select = model.id == currentModel,
                                onDismiss = { onDismiss() },
                                tail = {
                                    MochiIconButton(
                                        onClick = {
                                            coroutineScope.launch {
                                                settingsStore.update { settings ->
                                                    settings.copy(favoriteModels = settings.favoriteModels.filter { it != model.id })
                                                }
                                            }
                                        },
                                        shapes = IconButtonDefaults.shapes(),
                                    ) {
                                        Icon(
                                            HeartIcon,
                                            contentDescription = stringResource(R.string.tools_unfavorite),
                                            modifier = Modifier.size(20.dp),
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                },
                                dragHandle = {
                                    Icon(
                                        imageVector = dragIndicator,
                                        contentDescription = null,
                                        modifier =
                                            Modifier.longPressDraggableHandle(
                                                onDragStarted = { haptics.longPress() },
                                                onDragStopped = {
                                                    haptics.confirm()
                                                    // 松手才写回设置：写盘时界面已经收到新设置，这时再撤掉本地顺序不会闪回旧顺序；
                                                    // 写盘期间可能已经开始下一次拖动，那时的本地顺序要留给下一次松手保存
                                                    val order = draggingFavoriteOrder
                                                    if (order != null) {
                                                        coroutineScope.launch {
                                                            settingsStore.update { it.copy(favoriteModels = order) }
                                                            if (draggingFavoriteOrder === order) draggingFavoriteOrder = null
                                                        }
                                                    }
                                                },
                                            ),
                                    )
                                },
                            )
                        }
                    }
                }
            }

            providers.fastForEach { providerSetting ->
                val collapsed = isCollapsed(providerSetting)
                // 保留粘性分组标题与折叠行为；行数不变，筛选条与选中项定位仍使用同一索引。
                stickyHeader(key = "header:${providerSetting.id}") {
                    MochiListSection {
                        MochiListRow(
                            title = providerSetting.name,
                            onClick = { toggleCollapsed(providerSetting) },
                            leading = {
                                MochiMorphIcon(
                                    icon = if (collapsed) chevronRight else keyboardArrowDown,
                                    tint = MochiTheme.colorScheme.primary,
                                )
                            },
                            trailing = {
                                ProviderBalanceText(
                                    providerSetting = providerSetting,
                                    style = MochiTheme.textStyles.body,
                                    color = MochiTheme.colorScheme.primary,
                                )
                            },
                        )
                    }
                }

                mochiListSection(key = "provider-models:${providerSetting.id}") {
                    rows(visibleModelsByProvider[providerSetting.id].orEmpty(), key = { it.id }) { model ->
                        val favorite = settings.value.favoriteModels.contains(model.id)
                        ModelItem(
                            model = model,
                            onSelect = onSelect,
                            providerSetting = providerSetting,
                            select = currentModel == model.id,
                            onDismiss = { onDismiss() },
                            tail = {
                                val favoriteAction = stringResource(
                                    if (favorite) R.string.tools_unfavorite else R.string.model_list_add_favorite,
                                )
                                MochiIconButton(
                                    modifier = Modifier.semantics { contentDescription = favoriteAction },
                                    onClick = {
                                        coroutineScope.launch {
                                            settingsStore.update { settings ->
                                                if (favorite) {
                                                    settings.copy(favoriteModels = settings.favoriteModels.filter { it != model.id })
                                                } else {
                                                    settings.copy(favoriteModels = settings.favoriteModels + model.id)
                                                }
                                            }
                                        }
                                    },
                                    shapes = IconButtonDefaults.shapes(),
                                ) {
                                    MochiMorphIcon(
                                        icon = if (favorite) HeartIcon else favoriteIcon,
                                        tint = if (favorite) MochiTheme.colorScheme.primary else MochiTheme.colorScheme.onSurfaceVariant,
                                        size = 20.dp,
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    // 搜索框、模型表和供应商筛选条共用弹层正文的有限高度，避免搜索结果槽按整屏扩展，
    // 与弹层正文中的模型列表重叠。
    val providerBadgeListState = rememberLazyListState()
    LaunchedEffect(lazyListState) {
        // 当 LazyColumn 滚动时，筛选条也跟随滚动到当前供应商。
        snapshotFlow { lazyListState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .debounce(100)
            .collect { index ->
                if (index > 0) {
                    val currentProvider = providerPositions.entries.findLast { index > it.value }
                    val providerIndex = providers.indexOfFirst { it.id == currentProvider?.key }
                    if (providerIndex >= 0) {
                        providerBadgeListState.animateScrollToItem(providerIndex)
                    } else {
                        providerBadgeListState.requestScrollToItem(0)
                    }
                } else {
                    providerBadgeListState.requestScrollToItem(0)
                }
            }
    }

    val focusManager = LocalFocusManager.current
    KkSearchBarLayout(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        scrollFraction = ui.feice.mochi.navigation.MochiScrollEdgeDefaults.progress(lazyListState),
        searchBar = {
            KkSearchBar(
                query = searchKeywords,
                onQueryChange = { searchKeywords = it },
                placeholder = stringResource(R.string.model_list_search_placeholder),
                modifier = Modifier.fillMaxWidth(),
                onSearch = { focusManager.clearFocus() },
            )
        },
    ) { padding ->
        modelList(Modifier.fillMaxSize(), padding)
    }
    if (providers.isNotEmpty()) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().mochiScrollFadeMask(providerBadgeListState, vertical = false),
            state = providerBadgeListState,
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        ) {
            items(providers, key = { it.id }) { provider ->
                KkAssistChip(
                    onClick = {
                        val position = providerPositions[provider.id] ?: 0
                        coroutineScope.launch { lazyListState.animateScrollToItem(position) }
                    },
                    label = provider.name,
                    leadingIcon = { AutoAIIcon(name = provider.name, modifier = Modifier.size(16.dp)) },
                )
            }
        }
    }
}

@Composable
private fun ModelItem(
    model: Model,
    providerSetting: ProviderSetting,
    select: Boolean,
    onSelect: (Model) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    tail: @Composable RowScope.() -> Unit = {},
    dragHandle: @Composable (RowScope.() -> Unit)? = null,
) {
    val navController = LocalNavController.current
    val context = LocalContext.current
    val reduceMotion = rememberKkReduceMotion()
    val openProvider = {
        onDismiss()
        navController.navigate(Screen.SettingProviderDetail(providerSetting.id.toString()))
    }
    // Favorites reserve long press for their drag handle; preview stays on ordinary provider rows.
    val previewEnabled = !reduceMotion && dragHandle == null
    MochiContextMenu(
        enabled = previewEnabled,
        modifier = modifier,
        shape = MochiTheme.shapes.extraLarge,
        items = listOf(
            MochiItem(stringResource(R.string.copy), icon = { MochiLucideIcon("copy", tint = it) }),
            MochiItem(stringResource(R.string.setting_provider_page_title), icon = { MochiLucideIcon("settings", tint = it) }),
        ),
        onItemClick = {
            if (it == 0) context.writeClipboardText(model.modelId) else openProvider()
        },
        onPreviewClick = { onSelect(model) },
        preview = {
            ItemContextPreview(
                title = model.displayName,
                subtitle = model.modelId,
                details = listOf(providerSetting.name),
                footer = {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ModelTypeTag(model)
                        ModelModalityTag(model)
                        ModelAbilityTag(model)
                    }
                },
            )
        },
    ) {
        MochiListRow(
            title = model.displayName,
            onClick = if (previewEnabled) ({ onSelect(model) }) else null,
            checked = select,
            modifier = if (previewEnabled) Modifier else
                Modifier.mochiPressGlow(rememberMochiGlowState(), androidx.compose.ui.graphics.RectangleShape)
                    .combinedClickable(
                        onLongClick = { openProvider() },
                        onClick = { onSelect(model) },
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ),
            leadingStyle = MochiListLeadingStyle.Tile,
            leadingSize = 40.dp,
            leading = { AutoAIIcon(name = model.modelId, modifier = Modifier.size(40.dp)) },
            status = {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ModelTypeTag(model = model)

                    ModelModalityTag(model = model)

                    ModelAbilityTag(model = model)
                }
            },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    tail()
                    dragHandle?.invoke(this)
                }
            },
        )
    }
}

@Composable
fun ModelTypeTag(model: Model) {
    val label = when (model.type) {
        ModelType.CHAT -> R.string.setting_provider_page_chat_model
        ModelType.EMBEDDING -> R.string.setting_provider_page_embedding_model
        ModelType.IMAGE -> R.string.setting_provider_page_image_model
        ModelType.VIDEO -> R.string.setting_provider_page_video_model
    }
    Tag(stringResource(label), TagType.INFO)
}

@Composable
fun ModelModalityTag(model: Model) {
    Tag {
        model.inputModalities.fastForEach { modality ->
            Icon(
                imageVector = when (modality) {
                    Modality.TEXT -> title
                    Modality.IMAGE -> photo
                },
                contentDescription = null,
                modifier = Modifier
                    .size(LocalTextStyle.current.lineHeight.toDp())
                    .padding(1.dp)
            )
        }
        Icon(
            imageVector = arrowForward,
            contentDescription = null,
            modifier = Modifier.size(LocalTextStyle.current.lineHeight.toDp())
        )
        model.outputModalities.fastForEach { modality ->
            Icon(
                imageVector = when (modality) {
                    Modality.TEXT -> title
                    Modality.IMAGE -> photo
                },
                contentDescription = null,
                modifier = Modifier
                    .size(LocalTextStyle.current.lineHeight.toDp())
                    .padding(1.dp)
            )
        }
    }
}

@Composable
fun ModelAbilityTag(model: Model) {
    model.abilities.fastForEach { ability ->
        when (ability) {
            ModelAbility.TOOL -> {
                Tag {
                    Icon(
                        imageVector = build,
                        contentDescription = stringResource(R.string.explore_market_badge_tool_call),
                        modifier = Modifier.size(LocalTextStyle.current.lineHeight.toDp())
                    )
                }
            }

            ModelAbility.REASONING -> {
                Tag {
                    Icon(
                        painter = rememberVectorPainter(psychology),
                        contentDescription = stringResource(R.string.explore_market_badge_reasoning),
                        modifier = Modifier.size(LocalTextStyle.current.lineHeight.toDp()),
                    )
                }
            }
        }
    }
}
