package heizige.kk.khatkit.app.core.ui.components.ui

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import heizige.kk.khatkit.app.core.ui.context.NoHeroTransition
import heizige.kk.khatkit.app.core.ui.hooks.SearchBackInterceptor
import ui.feice.mochi.basic.MochiSearchOverlay
import ui.feice.mochi.effect.glass.mochiBackdropSource
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import ui.feice.mochi.theme.MochiTheme

/** 页面只提供搜索结果；背景模糊、下拉收起和进退场统一交给 Mochi。 */
@Composable
fun KkSearchHost(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    backdropColor: Color = MochiTheme.colorScheme.background,
    onSearch: (String) -> Unit = {},
    searchResults: @Composable ColumnScope.() -> Unit,
    content: @Composable (openSearch: () -> Unit, searching: Boolean) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val backdrop = rememberMochiBackdrop(background = backdropColor)
    val focusManager = LocalFocusManager.current
    val dismissSearch = {
        expanded = false
        if (query.isNotEmpty()) onQueryChange("")
    }
    LaunchedEffect(expanded) { if (expanded) focusManager.clearFocus() }

    Box(modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .mochiBackdropSource(backdrop)
                .focusProperties { onEnter = { if (expanded) cancelFocusChange() } }
                .focusGroup()
                .then(if (expanded) Modifier.clearAndSetSemantics {} else Modifier)
        ) {
            content({ expanded = true }, expanded)
        }
        SearchBackInterceptor(enabled = expanded, onDismiss = dismissSearch)
        // 浮层在页面录制之后绘制；只给浮层这份来源，避免正文搜索框取样到自己。
        CompositionLocalProvider(LocalMochiBackdrop provides backdrop) {
            MochiSearchOverlay(
                expanded = expanded,
                enabled = expanded,
                onExpandedChange = { if (!it) dismissSearch() },
                query = query,
                onQueryChange = onQueryChange,
                placeholder = placeholder,
                onSearch = onSearch,
                backdrop = backdrop,
            ) {
                val overlayScope = this
                NoHeroTransition {
                    Box(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
                        with(overlayScope) { searchResults() }
                    }
                }
            }
        }
    }
}
