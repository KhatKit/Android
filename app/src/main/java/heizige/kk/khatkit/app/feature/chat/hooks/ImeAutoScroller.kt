package heizige.kk.khatkit.app.feature.chat.hooks

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity

@Composable
fun ImeLazyListAutoScroller(
    lazyListState: LazyListState,
    canScroll: (delta: Int) -> Boolean = { true },
) {
    val ime = WindowInsets.ime
    val localDensity = LocalDensity.current
    val allowsScroll by rememberUpdatedState(canScroll)
    var imeHeight by remember { mutableIntStateOf(0) }
    LaunchedEffect(lazyListState) {
        snapshotFlow {
            ime.getBottom(localDensity)
        }.collect { keyboardHeight ->
            val delta = keyboardHeight - imeHeight
            if (allowsScroll(delta)) {
                lazyListState.scrollBy(delta.toFloat())
            }
            imeHeight = keyboardHeight
        }
    }
}
