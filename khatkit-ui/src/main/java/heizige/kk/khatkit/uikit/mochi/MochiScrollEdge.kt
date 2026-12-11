package heizige.kk.khatkit.uikit.mochi

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource

/** The body and its toolbar read the same scroll-edge progress. */
val LocalMochiScrollEdgeProgress = staticCompositionLocalOf<() -> Float> { { 0f } }

/** Fallback for shells that cannot access their child's actual scrolling state. */
@Composable
fun rememberMochiPageScrollState(): MochiPageScrollState {
    val offset = rememberSaveable { mutableFloatStateOf(0f) }
    return remember(offset) { MochiPageScrollState(offset) }
}

/**
 * Observes vertical scrolling already consumed by descendants. It never consumes
 * dragging or flinging and does not control title geometry or scroll position.
 * Pages with a known ScrollState/LazyListState should use MochiScrollEdgeDefaults.progress.
 */
class MochiPageScrollState internal constructor(
    private val offset: MutableFloatState = mutableFloatStateOf(0f),
) {
    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (available.y > 0f) {
                // Reconcile layout/programmatic changes once descendants report their top edge.
                offset.floatValue = 0f
            } else if (consumed.y.isFinite()) {
                offset.floatValue = (offset.floatValue - consumed.y).coerceAtLeast(0f)
            }
            return Offset.Zero
        }
    }

    fun edgeProgress(extentPx: Float): Float {
        if (!extentPx.isFinite() || extentPx <= 0f) return 0f
        val t = (offset.floatValue / extentPx).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
