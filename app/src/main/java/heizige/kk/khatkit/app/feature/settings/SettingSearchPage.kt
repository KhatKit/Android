package heizige.kk.khatkit.app.feature.settings

import heizige.kk.khatkit.app.core.ui.components.ui.kkScrollEdgeFade
import heizige.kk.khatkit.uikit.mochi.KkGroupedColumn
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.basic.MochiDropdown
import androidx.compose.runtime.LaunchedEffect
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.basic.MochiItem
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import heizige.kk.khatkit.uikit.mochi.KkCard
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet
import androidx.compose.material3.Icon
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiSettingsPageScaffold
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import heizige.kk.khatkit.uikit.mochi.MochiMenuRow
import heizige.kk.khatkit.uikit.mochi.MochiMenuPopup
import heizige.kk.khatkit.uikit.mochi.MochiOptionItem
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.ui.components.ui.AutoAIIcon
import heizige.kk.khatkit.app.core.ui.components.ui.OutlinedNumberInput
import heizige.kk.khatkit.app.core.ui.components.ui.Tag
import heizige.kk.khatkit.app.core.ui.components.ui.TagType
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.context.NoHeroTransition
import heizige.kk.khatkit.app.core.util.plus
import heizige.kk.khatkit.search.SearchCommonOptions
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.search.SearchRepository
import heizige.kk.khatkit.search.SearchOptions
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableLazyListState
import sh.calvin.reorderable.rememberReorderableLazyListState
import heizige.kk.khatkit.app.core.ui.icons.utility.add
import heizige.kk.khatkit.app.core.ui.icons.utility.delete
import heizige.kk.khatkit.app.core.ui.icons.utility.edit
import heizige.kk.khatkit.app.core.ui.icons.navigation.moreVert
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiFormRow
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiFormCard
import heizige.kk.khatkit.app.core.ui.theme.listCardStyle
import heizige.kk.khatkit.app.core.ui.theme.PageMetrics
import heizige.kk.khatkit.app.feature.settings.helper.addSearchService
import heizige.kk.khatkit.app.feature.settings.helper.moveSearchService
import heizige.kk.khatkit.app.feature.settings.helper.removeSearchService
import heizige.kk.khatkit.app.core.ui.hooks.SearchBackInterceptor
import ui.feice.mochi.basic.MochiSearchBar
import ui.feice.mochi.basic.MochiSearchOverlay
import ui.feice.mochi.effect.glass.mochiBackdropSource
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults

@Composable
fun SettingSearchPage(vm: SettingViewModel = hiltViewModel()) {
    
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val lazyListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val nav = LocalNavController.current
    // U7b-2d：弹层宿主接收 sheetState（退出动画 + 页根可挂 backdrop）。
    val addSheet = rememberMochiSheetState()
    var showAddSheet by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }
    val searchBackdrop = rememberMochiBackdrop()
    val searchListState = rememberLazyListState()
    val dismissSearch = {
        searchExpanded = false
        searchQuery = ""
    }
    SearchBackInterceptor(enabled = searchExpanded, onDismiss = dismissSearch)

    // 重排按服务 id 定位；搜索结果只允许筛选，不改变原列表顺序。
    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        moveSearchService(vm = vm, settings = settings, fromServiceId = from.key, toServiceId = to.key)
    }
    val searchReorderableState = rememberReorderableLazyListState(searchListState) { _, _ -> }

    val filteredServices = remember(settings.searchServices, searchQuery, configuration) {
        if (searchQuery.isBlank()) {
            settings.searchServices
        } else {
            settings.searchServices.filter { service ->
                service.localizedDisplayName(context).contains(searchQuery.trim(), ignoreCase = true)
            }
        }
    }

    val openDetail: (SearchOptions) -> Unit = { service ->
        nav.navigate(Screen.SettingSearchDetail(service.id.toString()))
    }
    val removeService: (SearchOptions) -> Unit = { service ->
        removeSearchService(vm = vm, settings = settings, service = service)
    }

    Box(Modifier.fillMaxSize()) {
        MochiSettingsPageScaffold(
            modifier = Modifier
                .mochiBackdropSource(searchBackdrop)
                .focusProperties {
                    onEnter = { if (searchExpanded) cancelFocusChange() }
                }
                .focusGroup()
                .then(if (searchExpanded) Modifier.clearAndSetSemantics {} else Modifier),
            scrollUnderTopBar = false,
            // 正文里有固定的搜索栏 / 工具条 / 全屏视图，骨架级的交界渐隐会糊到它们
            edgeFade = false,
            title = stringResource(R.string.setting_page_search_title),
            scrollBehavior = scrollBehavior,
            actions = {
                MochiIconButton(
                    onClick = { showAddSheet = true },
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(
                        imageVector = add,
                        contentDescription = stringResource(R.string.setting_page_search_add_provider)
                    )
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                MochiSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = stringResource(R.string.setting_page_search_search_engine),
                    onFocusChange = { if (it.isFocused) searchExpanded = true },
                    enabled = !searchExpanded,
                    height = 44.dp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )

                SearchServiceList(
                    services = filteredServices,
                    settings = settings,
                    onEdit = openDetail,
                    onDelete = removeService,
                    canDelete = settings.searchServices.size > 1,
                    showCommonOptions = true,
                    onUpdateCommonOptions = { options ->
                        vm.updateSettings(settings.copy(searchCommonOptions = options))
                    },
                    listState = lazyListState,
                    reorderableState = reorderableState,
                    dragEnabled = !searchExpanded && searchQuery.isBlank(),
                    bottomPadding = innerPadding.calculateBottomPadding() +
                        PageMetrics.BottomContentPadding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .imePadding(),
                )
            }
        }
        MochiSearchOverlay(
            expanded = searchExpanded,
            enabled = searchExpanded,
            onExpandedChange = { if (!it) dismissSearch() },
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            placeholder = stringResource(R.string.setting_page_search_search_engine),
            backdrop = searchBackdrop,
        ) {
            if (searchQuery.isNotBlank()) {
                NoHeroTransition {
                    SearchServiceList(
                        services = filteredServices,
                        settings = settings,
                        onEdit = openDetail,
                        onDelete = removeService,
                        canDelete = settings.searchServices.size > 1,
                        showCommonOptions = false,
                        onUpdateCommonOptions = { options ->
                            vm.updateSettings(settings.copy(searchCommonOptions = options))
                        },
                        listState = searchListState,
                        reorderableState = searchReorderableState,
                        dragEnabled = false,
                        bottomPadding = PageMetrics.BottomContentPadding,
                        contentPadding = PaddingValues(vertical = 16.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth().navigationBarsPadding().imePadding(),
                    )
                }
            }
        }
    }

    LaunchedEffect(showAddSheet) { if (showAddSheet) addSheet.show() else addSheet.hide() }
    AddProviderSheet(
            sheetState = addSheet,
            onDismiss = { showAddSheet = false },
            onConfirm = { options ->
                showAddSheet = false
                addSearchService(vm = vm, settings = settings, service = options)
                scope.launch {
                    lazyListState.animateScrollToItem(0)
                }
            }
        )
}

/** 页面与浮层共用条目实现；搜索结果关闭重排与公共参数表单。 */
@Composable
private fun SearchServiceList(
    services: List<SearchOptions>,
    settings: Settings,
    onEdit: (SearchOptions) -> Unit,
    onDelete: (SearchOptions) -> Unit,
    canDelete: Boolean,
    showCommonOptions: Boolean,
    onUpdateCommonOptions: (SearchCommonOptions) -> Unit,
    listState: LazyListState,
    reorderableState: ReorderableLazyListState,
    dragEnabled: Boolean,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
) {
    val cards = listCardStyle()
    val haptic = LocalHapticFeedback.current

    LazyColumn(
        // 搜索栏 / 筛选条是固定的，交界渐隐加在它下面的列表上（这一页骨架级的关了）
        modifier = modifier,
        contentPadding = contentPadding + PaddingValues(bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(cards.gap),
        state = listState,
        flingBehavior = MochiScrollDefaults.flingBehavior(),
    ) {
        itemsIndexed(services, key = { _, service -> service.id }) { index, service ->
            ReorderableItem(
                state = reorderableState,
                key = service.id
            ) { isDragging ->
                KkGroupedColumn(
                    modifier = Modifier
                        .scale(if (isDragging) 0.95f else 1f)
                        .animateItem(),
                    shape = cards.indexedShape(index, services.size),
                    containerColor = MochiListDefaults.colors().container,
                    topDivider = index > 0 && cards.gap == 0.dp,
                ) {
                    SearchProviderCard(
                        service = service,
                        onEdit = { onEdit(service) },
                        onDelete = { onDelete(service) },
                        canDelete = canDelete,
                        shape = cards.indexedShape(index, services.size),
                        // 与助手/提供商列表一致：长按**整行**就能拖，不用先按住拖柄。
                        modifier = Modifier
                            .then(
                                if (dragEnabled) {
                                    Modifier.longPressDraggableHandle(
                                        onDragStarted = {
                                            haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                                        },
                                        onDragStopped = {
                                            haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                        }
                                    )
                                } else {
                                    Modifier
                                }
                            ),
                    )
                }
            }
        }

        if (showCommonOptions) {
            item("common_options") {
                // 通用选项是**另一个分组**：列表项间距已经是 cards.gap，组与组之间
                // 另外留 12dp，否则两组卡片会贴成一张（Miuix 那一支的 10dp 由
                // MochiFormCard 自己加，不需要这里再给）。
                CommonOptions(
                    settings = settings,
                    modifier = Modifier.padding(top = 12.dp),
                    onUpdate = onUpdateCommonOptions,
                )
            }
        }
    }
}

/**
 * 「新增搜索服务」面板：与「新增提供商」用同一套底部弹层（图标 + 标题 + 底部「添加 / 取消」行）。
 *
 * 改造前是 `AppDialog`：标题 + 20 个引擎的列表挤在对话框里，而 MD3 / Miuix 两个风格页
 * 共用同一份对话框，弹层外观与设置页其余弹层不同源。
 *
 * `scrollable = false` + 内容自带 `LazyColumn`：Kedge 版**忽略** `scrollable`、内容必须自己滚
 * （Miuix 分支没有滚动容器），MD3 分支据该参数不再叠第二层滚动
 * （见 `BottomSheetScrollSourceGuardTest`）。高度取 maxHeight 的 68%，20 个引擎在小屏上
 * 也不会把「添加」按钮顶出屏幕外。
 *
 * 固定 Mochi 搜索栏与一个 LazyColumn 共用有限的面板正文高度。
 */
@Composable
internal fun AddProviderSheet(
    sheetState: MochiSheetState,
    onDismiss: () -> Unit,
    onConfirm: (SearchOptions) -> Unit
) {
    val context = LocalContext.current
    val typeLabels = SearchOptions.localizedTypes(context)
    var selectedType by remember {
        mutableStateOf(SearchOptions.TYPES.keys.first())
    }
    var searchQuery by remember { mutableStateOf("") }

    PrimaryBottomSheet(
        state = sheetState,
        title = stringResource(R.string.setting_page_search_add_provider),
        imageVector = add,
        confirmText = stringResource(R.string.confirm),
        onConfirm = {
            val instance = SearchOptions.FACTORIES.getValue(selectedType)()
            onConfirm(instance)
        },
        dismissText = stringResource(R.string.cancel),
        onDismiss = onDismiss,
        scrollable = false,
    ) { _ ->
        // 引擎选择项也是选项行：MochiOptionItem 插槽版，圆角/间距与列表页同一份口径
        // （选中态只换底色，行结构与未选中完全一致）。
        val cards = listCardStyle()
        // 空关键词保留原顺序（TYPES 的插入顺序即展示顺序），有词就按显示名过滤。
        val types = remember(searchQuery, typeLabels) {
            val all = SearchOptions.TYPES.keys.toList()
            if (searchQuery.isBlank()) {
                all
            } else {
                all.filter {
                    (typeLabels[it] ?: "").contains(searchQuery.trim(), ignoreCase = true)
                }
            }
        }

        // 搜索框按字号自然增高，唯一的结果列表使用正文剩余高度。
        val engineList: @Composable (Modifier) -> Unit = { listModifier ->
            LazyColumn(
                modifier = listModifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(cards.gap),
                flingBehavior = MochiScrollDefaults.flingBehavior(),
            ) {
                if (types.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.search_page_no_results),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                        )
                    }
                }
                itemsIndexed(types) { index, type ->
                    val name = typeLabels[type] ?: stringResource(heizige.kk.khatkit.search.R.string.search_provider_unknown)
                    val isSelected = selectedType == type
                    KkGroupedColumn(
                        shape = cards.indexedShape(index, types.size),
                        containerColor = MochiListDefaults.colors().container,
                        topDivider = index > 0 && cards.gap == 0.dp,
                    ) {
                        MochiOptionItem(
                            onClick = { selectedType = type },
                            shape = cards.indexedShape(index, types.size),
                            backgroundColor = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                Color.Unspecified
                            },
                            leadingContent = {
                                AutoAIIcon(
                                    name = name,
                                    modifier = Modifier.size(28.dp)
                                )
                            },
                            titleContent = {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            },
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(),
        ) {
            KkSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = stringResource(R.string.setting_page_search_search_engine),
                modifier = Modifier.fillMaxWidth(),
            )
            engineList(Modifier.weight(1f).fillMaxWidth())
        }
    }
}

/**
 * 搜索服务的一行：图标 + 名称 + 能力徽标 + ⋮ 菜单，全部走 `MochiOptionItem` 插槽。
 *
 * 改造前是手搓的 `KkCard { Row(...) }`：外壳与行布局自己排，两种风格各写一份，
 * 且**整行不可点**（只能点右侧 ⋮ 才进详情）。现在 [onClick] 整行进编辑页，
 * 尾部控件留在 `trailingContent` 里，⋮ 自己消费点击不会冒泡到整行。
 *
 * [shape] 由调用点按 index/count 算好传入（[heizige.kk.khatkit.app.core.ui.theme.ListCardStyle.indexedShape]）：
 * 本组件不猜自己在组里的位置 —— 列表里它是分组中的一段，弹层里它是单独一行。
 */
@Composable
internal fun SearchProviderCard(
    service: SearchOptions,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    canDelete: Boolean,
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val displayName = remember(service, LocalConfiguration.current) { service.localizedDisplayName(context) }
    var showMenu by remember { mutableStateOf(false) }

    MochiOptionItem(
        onClick = onEdit,
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        // 底色走组件默认（MD3 `surfaceVariant@0.26` / Miuix `surfaceContainer`）：
        // 以前铺的 `listItemColors` 在 MD3 下等于分组底色（都是 surfaceBright），
        // 行与行之间那 2dp 缝会看不出来，整组糊成一片。
        leadingContent = {
            AutoAIIcon(
                name = service.displayName,
                modifier = Modifier.size(32.dp)
            )
        },
        titleContent = {
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        supportingContent = {
            SearchAbilityTagLine(options = service)
        },
        trailingContent = {
            MochiDropdown(
                expanded = showMenu,
                onExpandedChange = { showMenu = it },
                items = kotlinx.collections.immutable.persistentListOf(
                    MochiItem(
                        label = stringResource(R.string.edit),
                        icon = { color -> Icon(edit, contentDescription = null, tint = color) },
                    ),
                    MochiItem(
                        label = stringResource(R.string.delete),
                        destructive = true,
                        enabled = canDelete,
                        icon = { color -> Icon(delete, contentDescription = null, tint = color) },
                    ),
                ),
                onItemClick = { index ->
                    showMenu = false
                    when (index) {
                        0 -> onEdit()
                        1 -> onDelete()
                    }
                },
                onClick = { showMenu = !showMenu },
                buttonContent = {
                    Icon(
                        imageVector = moreVert,
                        contentDescription = null,
                    )
                },
            )
        },
        // 点行进搜索服务详情页（二级页）：⋮ 后面接统一的 ›
        chevron = true,
    )
}

@Composable
fun SearchAbilityTagLine(
    modifier: Modifier = Modifier,
    options: SearchOptions
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        Tag(
            type = TagType.DEFAULT,
        ) {
            Text(stringResource(R.string.search_ability_search))
        }
        if (SearchRepository.get(options).scrapingParameters(options) != null) {
            Tag(
                type = TagType.DEFAULT,
            ) {
                Text(stringResource(R.string.search_ability_scrape))
            }
        }
    }
}

/**
 * 通用选项分组：标题 + 结果数量行，一整组分段卡片。
 *
 * 改造前是 `KkCard { Column(padding 16) { 标题; MochiFormRow } }` —— 外壳自己画卡，
 * 行又自己画一张四角全圆的卡（`FormItem` 在组外按「整组只有一行」算），Miuix 下更明显：
 * 分组底色与圆角都来自 MD3 的 `KkCard`，与同页其它分组不同源。
 * 现在外壳交给 `MochiFormCard`（InlineCardGroup）：底色/圆角由组统一出，组内行只留内侧
 * 小圆角，首项上边、末项下边由整组裁切给出，两种风格一致。
 */
@Composable
internal fun CommonOptions(
    settings: heizige.kk.khatkit.app.core.data.datastore.Settings,
    modifier: Modifier = Modifier,
    onUpdate: (SearchCommonOptions) -> Unit
) {
    var commonOptions by remember(settings.searchCommonOptions) {
        mutableStateOf(settings.searchCommonOptions)
    }
    MochiFormCard(modifier = modifier) {
        // 标题是组内「不带底色的子项」，卡片底由 InlineCardGroup 那一层透出来；
        // 内边距自己补（组容器不加内边距，行组件自带 16dp 是行的）。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = stringResource(R.string.setting_page_search_common_options),
                style = MaterialTheme.typography.titleMedium
            )
        }

        MochiFormRow(
            label = {
                Text(stringResource(R.string.setting_page_search_result_size))
            }
        ) {
            OutlinedNumberInput(
                value = commonOptions.resultSize,
                onValueChange = {
                    commonOptions = commonOptions.copy(resultSize = it)
                    onUpdate(commonOptions)
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
