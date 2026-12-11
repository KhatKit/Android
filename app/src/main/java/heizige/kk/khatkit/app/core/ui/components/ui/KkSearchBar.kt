package heizige.kk.khatkit.app.core.ui.components.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.core.ui.hooks.SearchBackInterceptor
import ui.feice.mochi.basic.MochiSearchBar

@Stable
class KkSearchBarState internal constructor() {
    internal var focused by mutableStateOf(false)
}

/** 搜索栏是懒列表项时，在页面层持有返回登记，滚出屏幕后仍能清空当前筛选。 */
@Composable
fun rememberKkSearchBarState(
    query: String,
    onQueryChange: (String) -> Unit,
    enabled: Boolean = true,
): KkSearchBarState {
    val state = remember { KkSearchBarState() }
    val focusManager = LocalFocusManager.current
    SearchBackInterceptor(enabled = enabled && (state.focused || query.isNotEmpty())) {
        state.focused = false
        onQueryChange("")
        focusManager.clearFocus()
    }
    return state
}

/** 在库搜索栏之外只补应用的页内返回归属，不复制搜索样式或焦点动效。 */
@Composable
fun KkSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onSearch: (String) -> Unit = {},
    state: KkSearchBarState = rememberKkSearchBarState(query, onQueryChange, enabled),
    onFocusChange: (FocusState) -> Unit = {},
) {
    DisposableEffect(state) {
        onDispose { state.focused = false }
    }
    MochiSearchBar(
        query = query,
        onQueryChange = onQueryChange,
        placeholder = placeholder,
        modifier = modifier,
        enabled = enabled,
        height = 44.dp,
        onFocusChange = {
            state.focused = it.isFocused
            onFocusChange(it)
        },
        onSearch = onSearch,
    )
}
