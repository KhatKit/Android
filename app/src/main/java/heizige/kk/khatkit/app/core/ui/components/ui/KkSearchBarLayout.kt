package heizige.kk.khatkit.app.core.ui.components.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.SubcomposeLayout
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.LocalMochiGlassShadow
import ui.feice.mochi.effect.glass.MochiNoGlassShadow
import ui.feice.mochi.effect.glass.mochiBackdropSource
import ui.feice.mochi.effect.glass.rememberMochiBarBackdrop
import ui.feice.mochi.navigation.mochiNavOccluder
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.basic.mochiBlurSheetHeader

/**
 * 没有标题骨架的搜索区域：先画滚动内容，再画搜索栏，二者不会录进同一取样层。
 * [content] 将传入的顶部留白放进列表 contentPadding，内容即可滚过搜索栏背后。
 * 纯色背景、无玻璃主题和低图形档位的回退均由 Mochi 决定。
 */
@Composable
fun KkSearchBarLayout(
    modifier: Modifier = Modifier,
    background: Color = MochiDefaults.groupedBackground(),
    /** Read the actual result scroller in the draw phase, including programmatic jumps. */
    scrollFraction: () -> Float = { 0f },
    searchBar: @Composable () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    val backdrop = rememberMochiBarBackdrop(background)
    val headerFallback = background.compositeOver(MochiTheme.colorScheme.surfaceContainer)
    SubcomposeLayout(modifier) { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val bar = subcompose("search") {
            CompositionLocalProvider(
                LocalMochiBackdrop provides backdrop,
                LocalMochiGlassShadow provides MochiNoGlassShadow,
            ) {
                Column(Modifier.mochiNavOccluder()) { searchBar() }
            }
        }.single().measure(loose)
        val body = subcompose("results") {
            androidx.compose.foundation.layout.Box(
                Modifier
                    .mochiBlurSheetHeader(
                        headerHeightPx = { bar.height.toFloat() },
                        scrollFraction = scrollFraction,
                        fallbackColor = headerFallback,
                    )
                    .mochiBackdropSource(backdrop)
            ) {
                content(PaddingValues(top = bar.height.toDp()))
            }
        }.single().measure(loose)
        layout(body.width, maxOf(body.height, bar.height)) {
            body.place(0, 0)
            bar.place(0, 0)
        }
    }
}
