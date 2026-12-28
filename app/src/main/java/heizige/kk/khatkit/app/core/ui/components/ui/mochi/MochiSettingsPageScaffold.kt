package heizige.kk.khatkit.app.core.ui.components.ui.mochi

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import heizige.kk.khatkit.app.LocalPageRoute
import heizige.kk.khatkit.app.core.ui.components.nav.BackButton
import heizige.kk.khatkit.app.core.ui.components.ui.LocalSettingFocusKey
import heizige.kk.khatkit.app.core.ui.components.ui.rememberSettingFocusKey
import heizige.kk.khatkit.app.core.ui.shell.LocalKkBarBackdrop
import heizige.kk.khatkit.uikit.mochi.KkBarIconScope
import ui.feice.mochi.navigation.MochiTitleBar
import ui.feice.mochi.theme.LocalMochiContentMaxWidth
import ui.feice.mochi.theme.MochiDefaults
import heizige.kk.khatkit.uikit.mochi.LocalMochiScrollEdgeProgress
import heizige.kk.khatkit.app.core.ui.shell.MochiPageScaffold

/**
 * 设置/详情类页面的统一骨架：Mochi 标题栏 + Mochi 分组页底色，正文拿到 PaddingValues。
 *
 * 顶栏沿用 Mochi 的安全区、按钮及标题转场，
 * 页面底色取 MochiDefaults.groupedBackground，正文左右边距由各页面自己负责 ——
 * 与 Mochi 分组列表 MochiListSection 的 16dp 外边对齐即可。
 *
 * 自持滚动的分组页使用固定紧凑顶栏；[titleProgress] 可连接正文介绍标题的实际位置。
 * 仅无分组标题、无滚动容器的根页可用 [largeTitle]，由库骨架拥有滚动。
 */
@Composable
fun MochiSettingsPageScaffold(
    title: String,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = { BackButton() },
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    rail: (@Composable () -> Unit)? = null,
    floatingActionButton: @Composable () -> Unit = {},
    floatingActionButtonPosition: androidx.compose.material3.FabPosition =
        androidx.compose.material3.FabPosition.End,
    /** 短正文的大标题由库骨架提供；自持 LazyList/Grid 的页面保持 false。 */
    largeTitle: Boolean = false,
    showTopBar: Boolean = true,
    /** 是否启用正文底边的渐隐。 */
    edgeFade: Boolean = true,
    /**
     * 顶栏小标题的显隐进度（0 = 藏起来，1 = 完全显示）。
     *
     * 页面正文自带滚动容器、又希望「栏里的标题等正文大标题滚走后再出现」时传它：
     * 由页面读自己的滚动状态算进度（例如 CardWidgetPage 的正文进度登记）。
     * 不传时紧凑标题常显；库大标题骨架自行完成正文与顶栏的交接。
     */
    titleProgress: (() -> Float)? = null,
    /**
     * 允许正文滚过顶栏下方。列表将顶部留白作为 contentPadding 使用。
     */
    scrollUnderTopBar: Boolean = true,
    /** 栏下渐进模糊的进度；默认读取正文滚动，与标题显隐独立。 */
    scrollEdgeProgress: (() -> Float)? = null,
    /**
     * 盖在顶栏上的内容槽（例如聊天页那种「点搜索，标题位置换成输入框」）。
     *
     * 在栏的同一个 Box 里画，接收 BoxScope，调用点自己 align 到栏里要盖的位置；
     * 栏里的按钮仍然在上面吃触摸，所以标题区可以放心放输入框。
     */
    overlayTitle: (@Composable androidx.compose.foundation.layout.BoxScope.() -> Unit)? = null,
    /** 顶栏背景内的搜索栏；与标题共享材质，正文把 innerPadding 作为列表 contentPadding 使用。 */
    searchBar: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    // 设置搜索定位：搜索页在 navigate 之前请求「本页的哪一行」，这里消费掉并下发给组内的行。
    // 锚点由行自己声明（CardGroup 的 anchor / settingItem 的标题资源派生），未命中就是 null，
    // 所有行的行为与改造前一致。
    val focusKey = rememberSettingFocusKey(LocalPageRoute.current)
    MochiPageScaffold(
        modifier = modifier,
        title = title.takeIf { showTopBar && largeTitle },
        largeTitle = largeTitle,
        navigationIcon = navigationIcon,
        actions = actions,
        topBar = {
            Box(Modifier.fillMaxWidth()) {
                if (showTopBar) {
                    MochiTitleBar(
                        title = title,
                        navigationIcon = { KkBarIconScope { navigationIcon() } },
                        actions = { KkBarIconScope { actions() } },
                        background = MochiDefaults.groupedBackground(),
                        backdrop = LocalKkBarBackdrop.current,
                        titleProgress = titleProgress ?: { 1f },
                        backgroundProgress = LocalMochiScrollEdgeProgress.current,
                        bottomContent = searchBar?.let { search ->
                            {
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                    val width = if (rail == null) Modifier.widthIn(max = LocalMochiContentMaxWidth.current) else Modifier
                                    Column(width.fillMaxWidth()) { search() }
                                }
                            }
                        },
                    )
                } else {
                    searchBar?.invoke()
                }
                overlayTitle?.invoke(this)
            }
        },
        bottomBar = bottomBar,
        rail = rail,
        floatingActionButton = floatingActionButton,
        floatingActionButtonPosition = floatingActionButtonPosition,
        containerColor = MochiDefaults.groupedBackground(),
        edgeFade = edgeFade,
        scrollUnderTopBar = scrollUnderTopBar && showTopBar,
        scrollEdgeProgress = scrollEdgeProgress,
    ) { innerPadding ->
        CompositionLocalProvider(LocalSettingFocusKey provides focusKey) {
            // 与 Mochi 标题骨架一致：背景和顶栏铺满窗口，只限制单栏正文宽度。
            if (rail == null && showTopBar && !largeTitle) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.widthIn(max = LocalMochiContentMaxWidth.current).fillMaxWidth()) {
                        content(innerPadding)
                    }
                }
            } else {
                content(innerPadding)
            }
        }
    }
}

/** 与 Mochi 分组卡片一致的内容左右边距（页面正文自己 padding 时用它，别再写死 16dp）。 */
val MochiPageContentPadding = PaddingValues(horizontal = MochiDefaults.PageHorizontalPadding)
