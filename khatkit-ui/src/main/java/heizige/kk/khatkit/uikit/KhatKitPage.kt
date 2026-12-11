package heizige.kk.khatkit.uikit

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import heizige.kk.khatkit.uikit.mochi.rememberKkIcon
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.ui.UiSheetOptions
import heizige.kk.khatkit.uikit.mochi.MochiNavigationBar
import heizige.kk.khatkit.uikit.mochi.MochiNavigationItem
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.collections.immutable.toPersistentList
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiDropdown
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.basic.MochiBarIconButton
import heizige.kk.khatkit.uikit.mochi.NavigationBarScrim
import ui.feice.mochi.navigation.MochiTitleBar
import ui.feice.mochi.theme.MochiDefaults
import heizige.kk.khatkit.uikit.mochi.MochiLargeTitleTopBar
import heizige.kk.khatkit.uikit.mochi.LocalMochiTitleScroll
import heizige.kk.khatkit.uikit.mochi.MochiPageTitleBar
import heizige.kk.khatkit.uikit.mochi.mochiTitleScroll
import heizige.kk.khatkit.uikit.mochi.rememberMochiTitleScroll
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.mochiBackdropSource
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import ui.feice.mochi.effect.mask.mochiScrollEdgeBlur
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults
import heizige.kk.khatkit.uikit.mochi.LocalMochiScrollEdgeProgress

data class KhatKitPageAction(val event: String, val label: String, val imageVector: ImageVector)
internal val LocalKhatKitContentBottomInset = compositionLocalOf { 0.dp }
internal val LocalKhatKitContentTopInset = compositionLocalOf { 0.dp }

/** The enclosing Mochi route owns back navigation. */
val LocalKhatKitPageBack = staticCompositionLocalOf<(() -> Unit)?> { null }
/** Inline page content for card routes that already own the outer title bar. */
val LocalKhatKitPageInline = staticCompositionLocalOf { false }
/** The outer route supplies its bar height as scrollable content padding. */
val LocalKhatKitPageTopInset = compositionLocalOf { 0.dp }
/** Selected card-page navigation event, supplied by the shared page host. */
internal val LocalKhatKitPageNavigationSelection = staticCompositionLocalOf<String?> { null }

/**
 * 卡片正文滚动进度的注册口（0 = 停在顶部，1 = 已滚过顶栏标题淡入距离）。
 *
 * 内联到卡片整页（[LocalKhatKitPageInline]）时，页面把自己的进度读取函数注册进来，
 * 外层 Mochi 骨架的顶栏就按它淡入标题：页内大标题（page_title / 介绍卡）滚走后才出现标题。
 * 用「注册读取器」而不是「直接给值」，是因为进度在外层骨架里读、在 [KhatKitPage] 内部算。
 */
val LocalKhatKitPageRegisterScrollProgress =
    staticCompositionLocalOf<((State<Float>) -> Unit)?> { null }
val LocalKhatKitPageRegisterScrollEdgeProgress =
    staticCompositionLocalOf<((State<Float>) -> Unit)?> { null }

/** Legacy sheet options stay parseable, but all card content occupies a page. */
@Composable
fun KhatKitPage(
    title: String,
    @Suppress("UNUSED_PARAMETER") imageVector: ImageVector,
    options: UiSheetOptions,
    @Suppress("UNUSED_PARAMETER") dismissText: String? = null,
    confirmText: String? = null,
    onConfirm: (() -> Unit)? = null,
    headerActions: List<KhatKitPageAction> = emptyList(),
    overflowActions: List<KhatKitPageAction> = emptyList(),
    @Suppress("UNUSED_PARAMETER") overflowIcon: ImageVector? = null,
    onAction: (KhatKitPageAction) -> Unit = {},
    onDismiss: () -> Unit,
    onNavigate: (String) -> Unit = {},
    scrollKey: Any? = null,
    contentKey: Any? = null,
    lazyListState: LazyListState? = null,
    pagerState: PagerState? = null,
    titleProgress: (() -> Float)? = null,
    scrollEdgeProgress: (() -> Float)? = null,
    content: @Composable (onDismiss: () -> Unit) -> Unit,
) {
    val scroll = remember(scrollKey) { ScrollState(0) }
    val density = LocalDensity.current
    val back = LocalKhatKitPageBack.current ?: {
        options.backEvent?.let(onNavigate) ?: onDismiss()
    }
    val inline = LocalKhatKitPageInline.current
    val navigation = options.navigation?.takeIf { it.items.isNotEmpty() }
    val selectedNavigationItem = LocalKhatKitPageNavigationSelection.current
    val selected = selectedNavigationItem?.takeIf { id -> navigation?.items?.any { it.event == id } == true }
        ?: pagerState?.let { navigation?.items?.getOrNull(it.targetPage)?.event }
        ?: navigation?.selected
    var navigationPending by remember(contentKey) { mutableStateOf(false) }
    var barHeight by remember { mutableStateOf(0) }
    var bottomHeight by remember { mutableStateOf(0) }
    val topInset = when {
        inline -> LocalKhatKitPageTopInset.current
        options.hideTopBar -> 0.dp
        else -> with(density) { barHeight.toDp() }
    }
    val bottomInset = with(density) { bottomHeight.toDp() }
    val paged = pagerState != null || selectedNavigationItem != null
    val collapsibleTitle = !inline && !options.hideTopBar && options.largeTopBar && !paged
    val titleScroll = rememberMochiTitleScroll()
    val titleGestures = if (collapsibleTitle) Modifier.mochiTitleScroll(titleScroll) else Modifier
    val ownsScroll = !paged && lazyListState == null
    val titleFadePx = with(density) { 72.dp.toPx() }
    // The body owns the scroll container.  Read either its ScrollState or its
    // LazyListState so both regular and lazy card screens can drive the bar.
    val progressState = remember(scroll, lazyListState, paged, titleFadePx) {
        derivedStateOf {
            if (paged) {
                1f
            } else {
                val offset = if (lazyListState != null) {
                    if (lazyListState.firstVisibleItemIndex > 0) titleFadePx
                    else lazyListState.firstVisibleItemScrollOffset.toFloat()
                } else {
                    scroll.value.toFloat()
                }
                (offset / titleFadePx).coerceIn(0f, 1f)
            }
        }
    }
    val bodyProgress = if (lazyListState != null) {
        MochiScrollEdgeDefaults.progress(lazyListState)
    } else {
        MochiScrollEdgeDefaults.progress(scroll)
    }
    val edgeProgress = scrollEdgeProgress ?: bodyProgress
    val edgeState = remember(edgeProgress) { derivedStateOf { edgeProgress() } }
    val registerEdge = LocalKhatKitPageRegisterScrollEdgeProgress.current
    DisposableEffect(registerEdge, edgeState) {
        registerEdge?.invoke(edgeState)
        onDispose { }
    }

    LaunchedEffect(options.loadMoreEvent, lazyListState, scroll, contentKey) {
        val event = options.loadMoreEvent ?: return@LaunchedEffect
        var sent = false
        snapshotFlow {
            if (lazyListState != null) {
                val layout = lazyListState.layoutInfo
                layout.totalItemsCount > 0 &&
                    (layout.visibleItemsInfo.lastOrNull()?.index ?: -1) >= layout.totalItemsCount - 2
            } else scroll.maxValue > 0 && scroll.value >= scroll.maxValue - with(density) { 64.dp.toPx() }
        }.distinctUntilChanged().collect { nearEnd ->
            if (nearEnd && !sent) {
                sent = true
                onNavigate(event)
            }
        }
    }

    // Card pages own both bars, so they cannot inherit the shell's backdrop.
    // Keep a real page source here: the bottom tab bar uses GlassRole.Bar while
    // title-bar buttons use GlassRole.Control, and both must sample the same
    // scrolling content instead of falling back to a black disk.
    val barBackdrop = rememberMochiBackdrop(background = MochiDefaults.groupedBackground())
    CompositionLocalProvider(
        LocalMochiBackdrop provides barBackdrop,
        LocalMochiScrollEdgeProgress provides edgeProgress,
    ) {
        Box(Modifier.fillMaxSize().background(MochiDefaults.groupedBackground())) {
        Column(
            Modifier.fillMaxSize()
                .then(titleGestures)
                .mochiBackdropSource(barBackdrop)
                .then(if (inline || options.hideTopBar) Modifier else Modifier.mochiScrollEdgeBlur(topInset, edgeProgress))
                .then(if (ownsScroll) Modifier.verticalScroll(scroll, flingBehavior = MochiScrollDefaults.flingBehavior()).padding(top = topInset, bottom = bottomInset) else Modifier),
        ) {
            // 内联到卡片整页时，把正文的滚动进度报给外层骨架：顶栏小标题只在页内
            // 大标题滚走之后才淡入（分页路径各自按列表算，不进这里）。
            val register = LocalKhatKitPageRegisterScrollProgress.current
            // 把这一页的滚动进度以 State 形式注册给外层骨架：State 才能在读的时候触发重组
            // （scroll.value 变了 → 骨架顶栏重组 → 标题淡入）。分页页恒为 1（标题常显）。
            DisposableEffect(register, progressState) {
                register?.invoke(progressState)
                onDispose { }
            }
            CompositionLocalProvider(
                LocalKhatKitContentTopInset provides if (ownsScroll) 0.dp else topInset,
                LocalKhatKitContentBottomInset provides if (ownsScroll) 0.dp else bottomInset,
            ) { content(onDismiss) }
        }
        // CardWidgetPage already owns the route title bar; inline content keeps
        // the same page body and actions without nesting a second title bar.
        if (!inline && !options.hideTopBar) {
            val barTitleProgress: () -> Float = {
                if (paged) titleProgress?.invoke() ?: 0f
                else if (options.largeTopBar) progressState.value
                else titleProgress?.invoke() ?: progressState.value
            }
            val bar = @Composable {
                val content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                    options.topActions.forEach { item ->
                        MochiBarIconButton(
                            onClick = { onNavigate(item.event) },
                            navId = "card.action.${item.event}", contentKey = item.icon ?: item.event,
                        ) {
                            Icon(
                                UiIconVectors.vector(item.icon ?: "more") ?: rememberKkIcon("ellipsis"),
                                contentDescription = item.label,
                            )
                        }
                    }
                    headerActions.forEach { item ->
                        MochiBarIconButton(
                            onClick = { onAction(item) },
                            navId = "card.action.${item.event}", contentKey = item.event,
                        ) { Icon(item.imageVector, contentDescription = item.label) }
                    }
                    if (overflowActions.isNotEmpty()) {
                        var expanded by remember { mutableStateOf(false) }
                        MochiDropdown(
                            expanded = expanded,
                            onExpandedChange = { expanded = it },
                            items = overflowActions.map { MochiItem(it.label) }.toPersistentList(),
                            onItemClick = { index ->
                                expanded = false
                                overflowActions.getOrNull(index)?.let(onAction)
                            },
                        ) { Icon(rememberKkIcon("ellipsis"), contentDescription = stringResource(R.string.khatkit_sheet_more_actions)) }
                    }
                }
                if (collapsibleTitle) {
                    CompositionLocalProvider(LocalMochiTitleScroll provides titleScroll) {
                        MochiPageTitleBar(
                            title = title,
                            modifier = Modifier.onSizeChanged { barHeight = it.height },
                            navigationIcon = { MochiBackButton(onClick = back) },
                            actions = content,
                            backdrop = barBackdrop,
                        )
                    }
                } else if (options.largeTopBar) {
                    MochiLargeTitleTopBar(
                        title = title,
                        modifier = Modifier.onSizeChanged { barHeight = it.height },
                        titleProgress = barTitleProgress,
                        navigationIcon = { MochiBackButton(onClick = back) },
                        actions = content,
                        backdrop = barBackdrop,
                    )
                } else {
                    MochiTitleBar(
                        title = title,
                        modifier = Modifier.onSizeChanged { barHeight = it.height },
                        background = MochiDefaults.groupedBackground(),
                        titleProgress = barTitleProgress,
                        backgroundProgress = edgeProgress,
                        navigationIcon = { MochiBackButton(onClick = back) },
                        actions = content,
                        backdrop = barBackdrop,
                    )
                }
            }
            bar()
        }
        if (navigation != null) {
            NavigationBarScrim(MochiDefaults.groupedBackground(), Modifier.align(Alignment.BottomCenter))
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { bottomHeight = it.height }) {
            if (confirmText != null && onConfirm != null) {
                MochiButton(onClick = onConfirm, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text(confirmText) }
            }
            if (navigation != null) {
                MochiNavigationBar(
                    selectedItem = selected ?: navigation.items.first().event,
                    onItemSelected = { event ->
                        if ((pagerState != null || selectedNavigationItem != null || !navigationPending) && event != selected &&
                            navigation.items.any { it.event == event && it.enabled }) {
                            if (pagerState == null && selectedNavigationItem == null) navigationPending = true
                            onNavigate(event)
                        }
                    },
                    navigationItems = navigation.items.map { item ->
                        MochiNavigationItem(
                            key = item.event, label = item.label,
                            icon = UiIconVectors.vector(item.icon ?: "apps") ?: UiIconVectors.vector("home")!!,
                            enabled = item.enabled,
                        )
                    },
                    floating = true,
                )
            } else Spacer(Modifier.navigationBarsPadding())
        }
        }
    }
}
