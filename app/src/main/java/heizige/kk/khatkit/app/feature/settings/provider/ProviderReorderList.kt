package heizige.kk.khatkit.app.feature.settings.provider

import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableLazyListState

internal const val ProviderSectionKey = "providers"

internal fun providerLazyKey(id: Any): String = "mochi-section:$ProviderSectionKey:$id"

internal val LocalProviderDragHandle = compositionLocalOf<Modifier> { Modifier }

/**
 * Keep Mochi's lazy section geometry, dividers and press handling while letting the existing
 * lazy-list drag engine move the complete segment and scroll at the viewport edges.
 * Mochi's column reorder modifier requires sibling rows and cannot reorder lazy section segments.
 */
internal class ProviderReorderListScope(
    private val delegate: LazyListScope,
    private val state: ReorderableLazyListState,
    private val dragEnabled: Boolean,
) : LazyListScope by delegate {
    override fun items(
        count: Int,
        key: ((Int) -> Any)?,
        contentType: (Int) -> Any?,
        itemContent: @Composable LazyItemScope.(Int) -> Unit,
    ) {
        val reorderState = state
        val canDrag = dragEnabled
        delegate.items(count, key, contentType) { index ->
            val lazyItemScope = this
            val itemKey = requireNotNull(key) { "Provider rows require stable keys" }(index)
            ReorderableItem(state = reorderState, key = itemKey, enabled = canDrag) {
                CompositionLocalProvider(
                    LocalProviderDragHandle provides Modifier.longPressDraggableHandle(enabled = canDrag),
                ) {
                    itemContent(lazyItemScope, index)
                }
            }
        }
    }
}
