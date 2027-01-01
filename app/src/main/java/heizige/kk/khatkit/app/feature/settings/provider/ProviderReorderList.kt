package heizige.kk.khatkit.app.feature.settings.provider

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.uikit.mochi.rememberKkHaptics
import sh.calvin.reorderable.DragGestureDetector
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableLazyListState
import sh.calvin.reorderable.rememberReorderableLazyListState
import ui.feice.mochi.list.mochiListSection
import kotlin.uuid.Uuid

private const val ProviderSectionKey = "providers"

private fun providerLazyKey(id: Uuid): String = "mochi-section:$ProviderSectionKey:$id"

/** Keep intermediate moves local. The destination is a slot in the original order, not
 * necessarily the last row crossed (e.g. after reversing direction). */
@Composable
internal fun <T> providerSection(
    listState: LazyListState,
    providers: List<T>,
    id: (T) -> Uuid,
    onMove: (visible: List<Uuid>, from: Uuid, to: Uuid) -> Unit,
    row: @Composable (T, Modifier) -> Unit,
): LazyListScope.() -> Unit {
    val byId = providers.associateBy(id)
    val original = byId.keys.toList()
    var order by remember(original) { mutableStateOf(original) }
    val state = rememberReorderableLazyListState(listState) { from, to ->
        val source = order.indexOfFirst { providerLazyKey(it) == from.key }
        val target = order.indexOfFirst { providerLazyKey(it) == to.key }
        if (source >= 0 && target >= 0 && source != target) {
            order = order.toMutableList().apply { add(target, removeAt(source)) }
        }
    }
    val moveUp = stringResource(R.string.assistant_page_move_up)
    val moveDown = stringResource(R.string.assistant_page_move_down)
    val displayed = order
    return {
        val scope = if (displayed.size < 2) this else ProviderReorderListScope(this, state) { key, dropped ->
            val target = order.indexOfFirst { providerLazyKey(it) == key }
            if (dropped && target >= 0 && original[target] != order[target]) {
                onMove(original, order[target], original[target])
            } else {
                order = original
            }
        }
        scope.mochiListSection(key = ProviderSectionKey) {
            rows(count = displayed.size, key = { displayed[it] }) { index ->
                val current = displayed[index]
                val actions = buildList {
                    if (index > 0) add(CustomAccessibilityAction(moveUp) {
                        onMove(original, current, displayed[index - 1])
                        true
                    })
                    if (index < displayed.lastIndex) add(CustomAccessibilityAction(moveDown) {
                        onMove(original, current, displayed[index + 1])
                        true
                    })
                }
                row(byId.getValue(current), Modifier.semantics { customActions = actions })
            }
        }
    }
}

/**
 * Keep Mochi's lazy section geometry, dividers and press handling while letting the existing
 * lazy-list drag engine move the complete segment and scroll at the viewport edges.
 * Mochi's column reorder modifier requires sibling rows and cannot reorder lazy section segments.
 */
private class ProviderReorderListScope(
    private val delegate: LazyListScope,
    private val state: ReorderableLazyListState,
    private val finish: (Any, Boolean) -> Unit,
) : LazyListScope by delegate {
    override fun items(
        count: Int,
        key: ((Int) -> Any)?,
        contentType: (Int) -> Any?,
        itemContent: @Composable LazyItemScope.(Int) -> Unit,
    ) {
        val reorderState = state
        delegate.items(count, key, contentType) { index ->
            val lazyItemScope = this
            val itemKey = requireNotNull(key) { "Provider rows require stable keys" }(index)
            val onFinish by rememberUpdatedState(this@ProviderReorderListScope.finish)
            val haptics = rememberKkHaptics()
            // The built-in longPressDraggableHandle calls onDragStopped for both up and cancel.
            val detector = remember(itemKey) {
                DragGestureDetector { start, end, cancel, drag ->
                    detectDragGesturesAfterLongPress(
                        onDragStart = start,
                        onDragEnd = { end(); onFinish(itemKey, true) },
                        onDragCancel = { cancel(); onFinish(itemKey, false) },
                        onDrag = drag,
                    )
                }
            }
            ReorderableItem(state = reorderState, key = itemKey) {
                // Keep the gesture outside the segment: its inner slots change at section edges.
                Box(Modifier.draggableHandle(dragGestureDetector = detector, onDragStarted = { haptics.longPress() })) {
                    itemContent(lazyItemScope, index)
                }
            }
        }
    }
}
