package heizige.kk.khatkit.app.core.ui.components.ui.mochi

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import heizige.kk.khatkit.app.core.ui.components.nav.BackButton
import kotlinx.collections.immutable.ImmutableList
import ui.feice.mochi.basic.MochiTabRow

/**
 * 「顶栏 + Tab 条 + Pager」三段式页面的统一骨架。
 *
 * 顶栏与 Tab 条复用 Mochi 控件；Tab 轨道透出页面底色，pager 内容由 [pageContent] 提供。
 */
@Composable
fun MochiTabPageScaffold(
    title: String,
    titles: ImmutableList<String>,
    pagerState: PagerState,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = { BackButton() },
    scrollableTab: Boolean = false,
    rail: (@Composable () -> Unit)? = null,
    pageContent: @Composable (Modifier) -> Unit,
) {
    MochiSettingsPageScaffold(
        // 标签行固定在顶栏下方，页内滚动不会经过顶栏。
        scrollUnderTopBar = false,
        title = title,
        modifier = modifier,
        navigationIcon = navigationIcon,
        rail = rail,
        edgeFade = false,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            MochiTabRow(
                tabs = titles,
                state = pagerState,
                scrollable = scrollableTab,
            )
            pageContent(Modifier.weight(1f))
        }
    }
}
