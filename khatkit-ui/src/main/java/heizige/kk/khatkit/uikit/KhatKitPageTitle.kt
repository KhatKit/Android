package heizige.kk.khatkit.uikit

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.mochiBlurReveal
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.mochiOpticalLeading

/** A normal body item, matching the demo catalog's title; no height or gesture owner. */
@Composable
internal fun KhatKitPageLargeTitle(
    title: String,
    progress: () -> Float,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(top = 24.dp, bottom = 8.dp).mochiBlurReveal({ 1f - progress() })) {
        Text(
            title,
            style = MochiTheme.textStyles.largeTitle,
            maxLines = 1,
            minFontScale = 0.7f,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.mochiOpticalLeading(MochiTheme.textStyles.largeTitle),
        )
    }
}

/** Read the first title item's real size, as in DemoApp's CatalogGrid. */
internal fun khatKitListTitleProgress(state: LazyListState): Float {
    if (state.firstVisibleItemIndex > 0) return 1f
    val header = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 } ?: return 0f
    return khatKitTitleProgress(state.firstVisibleItemScrollOffset.toFloat(), header.size.toFloat())
}

internal fun khatKitTitleProgress(offset: Float, height: Float): Float {
    if (height <= 0f) return 0f
    val t = (offset / height * 2f - 1f).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
