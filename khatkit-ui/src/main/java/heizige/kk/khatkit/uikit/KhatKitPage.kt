package heizige.kk.khatkit.uikit

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import ui.feice.mochi.basic.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.ui.UiSheetOptions
import heizige.kk.khatkit.uikit.mochi.LocalMochiScrollEdgeProgress
import heizige.kk.khatkit.uikit.mochi.MochiNavigationBar
import heizige.kk.khatkit.uikit.mochi.MochiNavigationItem
import heizige.kk.khatkit.uikit.mochi.NavigationBarScrim
import heizige.kk.khatkit.uikit.mochi.rememberKkIcon
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.flow.distinctUntilChanged
import ui.feice.mochi.basic.MochiBarGroup
import ui.feice.mochi.basic.MochiBarGroupDropdownItem
import ui.feice.mochi.basic.MochiBarGroupItem
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiBarIconDropdown
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.mochiBackdropSource
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import ui.feice.mochi.effect.mask.mochiScrollEdgeBlur
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.navigation.LocalMochiBottomBarInset
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLargeTitleScaffold
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults
import ui.feice.mochi.navigation.MochiTitleBar
import ui.feice.mochi.theme.MochiDefaults

data class KhatKitPageAction(val event: String, val label: String, val imageVector: ImageVector)

/** 卡片整页和内嵌宿主使用同一套动作标识。单项独立成圆，多项才组成胶囊。 */
@Composable
fun RowScope.KhatKitPageActions(
    options: UiSheetOptions,
    onNavigate: (String) -> Unit,
    enabled: Boolean = true,
    headerActions: List<KhatKitPageAction> = emptyList(),
    overflowActions: List<KhatKitPageAction> = emptyList(),
    onAction: (KhatKitPageAction) -> Unit = {},
) {
    val count = options.topActions.size + headerActions.size + (if (overflowActions.isEmpty()) 0 else 1)
    val grouped = count > 1
    val buttons: @Composable RowScope.() -> Unit = {
        options.topActions.forEach { item ->
            val icon = UiIconVectors.vector(item.icon ?: "more") ?: rememberKkIcon("ellipsis")
            CardBarAction(grouped, "card.action.${item.event}", icon, item.label, enabled && item.enabled) {
                onNavigate(item.event)
            }
        }
        headerActions.forEach { item ->
            CardBarAction(grouped, "card.header.${item.event}", item.imageVector, item.label, enabled) {
                onAction(item)
            }
        }
        if (overflowActions.isNotEmpty()) {
            var expanded by remember { mutableStateOf(false) }
            val items = overflowActions.map { MochiItem(it.label) }.toPersistentList()
            val select: (Int) -> Unit = { index ->
                expanded = false
                overflowActions.getOrNull(index)?.let(onAction)
            }
            val icon: @Composable () -> Unit = {
                Icon(rememberKkIcon("ellipsis"), contentDescription = stringResource(R.string.khatkit_sheet_more_actions))
            }
            if (grouped) {
                MochiBarGroupDropdownItem(
                    expanded, { expanded = it }, items, select, enabled = enabled,
                    navId = "card.overflow", contentKey = "ellipsis", icon = icon,
                )
            } else {
                MochiBarIconDropdown(
                    expanded, { expanded = it }, items, select, enabled = enabled,
                    navId = "card.overflow", contentKey = "ellipsis", icon = icon,
                )
            }
        }
    }
    if (grouped) MochiBarGroup(navId = "actions", content = buttons) else buttons()
}

@Composable
private fun RowScope.CardBarAction(
    grouped: Boolean,
    navId: String,
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val button = Modifier.semantics(mergeDescendants = true) {
        role = Role.Button
        contentDescription = label
        if (!enabled) disabled()
    }
    if (grouped) {
        MochiBarGroupItem(onClick, modifier = button, enabled = enabled, navId = navId, contentKey = icon.name) {
            Icon(icon, contentDescription = null)
        }
    } else {
        MochiBarIconButton(onClick, modifier = button, enabled = enabled, navId = navId, contentKey = icon.name) {
            Icon(icon, contentDescription = null)
        }
    }
}

internal val LocalKhatKitContentBottomInset = compositionLocalOf { 0.dp }
internal val LocalKhatKitContentTopInset = compositionLocalOf { 0.dp }
internal val LocalKhatKitContentHorizontalInset = compositionLocalOf { 16.dp }
internal val LocalKhatKitContentPageTitle = staticCompositionLocalOf<String?> { null }

/** The enclosing Mochi route owns back navigation. */
val LocalKhatKitPageBack = staticCompositionLocalOf<(() -> Unit)?> { null }
/** Inline page content for card routes that already own the outer title bar. */
val LocalKhatKitPageInline = staticCompositionLocalOf { false }
/** Optional surface supplied by embedded hosts; ordinary card pages keep their theme surface. */
val LocalKhatKitPageBackground = compositionLocalOf { Color.Unspecified }
/** The outer route supplies its bar height as scrollable content padding. */
val LocalKhatKitPageTopInset = compositionLocalOf { 0.dp }
/** Selected card-page navigation event, supplied by the shared page host. */
internal val LocalKhatKitPageNavigationSelection = staticCompositionLocalOf<String?> { null }

/** Registers observable title and edge progress with an enclosing card route. */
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
    var barHeight by remember { mutableIntStateOf(0) }
    var bottomHeight by remember { mutableIntStateOf(0) }
    var titleHeight by remember(scrollKey) { mutableIntStateOf(0) }
    val topInset = when {
        inline -> LocalKhatKitPageTopInset.current
        options.hideTopBar -> 0.dp
        else -> with(density) { barHeight.toDp() }
    }
    val bottomInset = with(density) { bottomHeight.toDp() }
    val paged = pagerState != null || selectedNavigationItem != null
    val ownsScroll = !paged && lazyListState == null
    val largeTitle = options.largeTopBar && !options.hideTopBar
    val largeScaffold = largeTitle && ownsScroll && !inline
    val bodyTitle = title.takeIf { largeTitle && !largeScaffold }
    val barTitleProgress: () -> Float = titleProgress ?: {
        when {
            !largeTitle -> 1f
            lazyListState != null -> khatKitListTitleProgress(lazyListState)
            ownsScroll -> khatKitTitleProgress(scroll.value.toFloat(), titleHeight.toFloat())
            else -> 1f
        }
    }
    val currentTitleProgress = rememberUpdatedState(barTitleProgress)
    val progressState = remember { derivedStateOf { currentTitleProgress.value() } }
    val bodyProgress = if (lazyListState != null) {
        MochiScrollEdgeDefaults.progress(lazyListState)
    } else {
        MochiScrollEdgeDefaults.progress(scroll)
    }
    val edgeProgress = scrollEdgeProgress ?: bodyProgress
    val edgeState = remember(edgeProgress) { derivedStateOf { edgeProgress() } }
    val registerTitle = LocalKhatKitPageRegisterScrollProgress.current
    val registerEdge = LocalKhatKitPageRegisterScrollEdgeProgress.current
    DisposableEffect(registerTitle, progressState) {
        registerTitle?.invoke(progressState)
        onDispose { }
    }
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

    val actions: @Composable RowScope.() -> Unit = {
        KhatKitPageActions(
            options, onNavigate, headerActions = headerActions,
            overflowActions = overflowActions, onAction = onAction,
        )
    }
    val background = LocalKhatKitPageBackground.current.takeOrElse { MochiDefaults.groupedBackground() }
    val barBackdrop = rememberMochiBackdrop(background = background)
    CompositionLocalProvider(
        LocalMochiBackdrop provides barBackdrop,
        LocalMochiScrollEdgeProgress provides edgeProgress,
        LocalKhatKitContentPageTitle provides bodyTitle,
    ) {
        Box(Modifier.fillMaxSize().background(background)) {
            if (largeScaffold) {
                CompositionLocalProvider(
                    LocalMochiBottomBarInset provides bottomInset,
                    LocalKhatKitContentTopInset provides 0.dp,
                    LocalKhatKitContentBottomInset provides 0.dp,
                    LocalKhatKitContentHorizontalInset provides 0.dp,
                ) {
                    MochiLargeTitleScaffold(
                        title = title,
                        scrollState = scroll,
                        navigationIcon = { MochiBackButton(onClick = back) },
                        actions = actions,
                        contentSpacing = 0.dp,
                    ) {
                        Box(Modifier.fillMaxWidth().mochiBackdropSource(barBackdrop)) { content(onDismiss) }
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize()
                        .mochiBackdropSource(barBackdrop)
                        .then(if (inline || options.hideTopBar) Modifier else Modifier.mochiScrollEdgeBlur(topInset, edgeProgress))
                        .then(if (ownsScroll) Modifier.verticalScroll(scroll, flingBehavior = MochiScrollDefaults.flingBehavior()).padding(top = topInset, bottom = bottomInset) else Modifier),
                ) {
                    if (ownsScroll && bodyTitle != null) {
                        KhatKitPageLargeTitle(
                            bodyTitle,
                            barTitleProgress,
                            Modifier.padding(horizontal = 16.dp).onSizeChanged { titleHeight = it.height },
                        )
                    }
                    CompositionLocalProvider(
                        LocalKhatKitContentTopInset provides if (ownsScroll) 0.dp else topInset,
                        LocalKhatKitContentBottomInset provides if (ownsScroll) 0.dp else bottomInset,
                    ) { content(onDismiss) }
                }
                if (!inline && !options.hideTopBar) {
                    MochiTitleBar(
                        title = title,
                        modifier = Modifier.onSizeChanged { barHeight = it.height },
                        titleProgress = barTitleProgress,
                        backgroundProgress = edgeProgress,
                        navigationIcon = { MochiBackButton(onClick = back) },
                        actions = actions,
                        backdrop = barBackdrop,
                    )
                }
            }
            if (navigation != null) {
                NavigationBarScrim(MochiDefaults.groupedBackground(), Modifier.align(Alignment.BottomCenter))
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { bottomHeight = it.height }) {
                if (confirmText != null && onConfirm != null) {
                    MochiButton(
                        onClick = onConfirm,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(MochiDefaults.PageHorizontalPadding),
                    ) { Text(confirmText) }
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
