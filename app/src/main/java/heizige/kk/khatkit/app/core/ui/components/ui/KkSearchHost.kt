package heizige.kk.khatkit.app.core.ui.components.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import heizige.kk.khatkit.app.core.ui.context.NoHeroTransition
import heizige.kk.khatkit.app.core.ui.hooks.SearchBackInterceptor
import ui.feice.mochi.basic.MochiSearchBar
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.theme.LocalMochiContentMaxWidth
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiMaterials
import ui.feice.mochi.theme.MochiMaterialsScope

/** 原位搜索和覆盖式搜索共用展开状态和返回处理，原位搜索不必再创建第二个输入框。 */
@Composable
internal fun KkSearchHost(
    query: String,
    onQueryChange: (String) -> Unit,
    content: @Composable (openSearch: () -> Unit, searching: Boolean, dismissSearch: () -> Unit) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val dismissSearch = {
        expanded = false
        focus.clearFocus()
        if (query.isNotEmpty()) onQueryChange("")
    }
    content({ expanded = true }, expanded, dismissSearch)
    SearchBackInterceptor(enabled = expanded, onDismiss = dismissSearch)
}

/** 页面保留滚动状态，搜索结果使用独立焦点和返回处理。 */
@Composable
fun KkSearchHost(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    backdropColor: Color = MochiDefaults.groupedBackground(),
    onSearch: (String) -> Unit = {},
    searchResults: @Composable ColumnScope.() -> Unit,
    content: @Composable (openSearch: () -> Unit, searching: Boolean) -> Unit,
) {
    KkSearchHost(query, onQueryChange) { openSearch, expanded, dismissSearch ->
        Box(modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxSize()
                    .focusProperties { onEnter = { if (expanded) cancelFocusChange() } }
                    .focusGroup()
                    .then(if (expanded) Modifier.clearAndSetSemantics {} else Modifier)
            ) {
                content(openSearch, expanded)
            }
            KkSearchOverlay(expanded, dismissSearch, query, onQueryChange, placeholder, backdropColor, onSearch) {
                NoHeroTransition {
                    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding(), content = searchResults)
                }
            }
        }
    }
}

/** 与 CatalogSearch 一样，正文搜索框使用纯色胶囊；结果列表自己负责滚动和 IME。 */
@Composable
internal fun KkSearchOverlay(
    expanded: Boolean,
    onDismiss: () -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    background: Color = MochiDefaults.groupedBackground(),
    onSearch: (String) -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    MochiBlurVisibility(expanded) {
        Box(
            Modifier.fillMaxSize().background(background).pointerInput(Unit) {},
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier.widthIn(max = LocalMochiContentMaxWidth.current).fillMaxSize()
                    .statusBarsPadding().padding(horizontal = MochiDefaults.PageHorizontalPadding)
            ) {
                val requester = remember { FocusRequester() }
                MochiMaterialsScope(MochiMaterials()) {
                    MochiSearchBar(
                        query = query,
                        onQueryChange = onQueryChange,
                        placeholder = placeholder,
                        modifier = Modifier.padding(vertical = MochiDefaults.PageHorizontalPadding),
                        onSearch = onSearch,
                        onCancel = onDismiss,
                        focusRequester = requester,
                        enabled = expanded,
                    )
                }
                LaunchedEffect(expanded) { if (expanded) requester.requestFocus() }
                content()
            }
        }
    }
}
