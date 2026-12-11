package heizige.kk.khatkit.uikit.mochi

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.junit.Assert.assertEquals
import org.junit.Test

class MochiPageScrollStateTest {
    private val drag = NestedScrollSource.UserInput

    @Test
    fun observesConsumedScrollWithoutConsumingGestures() {
        val state = MochiPageScrollState()
        val observer = state.nestedScrollConnection
        assertEquals(Offset.Zero, observer.onPreScroll(Offset(0f, -80f), drag))
        assertEquals(0f, state.edgeProgress(16f), 0f)
        assertEquals(Offset.Zero, observer.onPostScroll(Offset(0f, -8f), Offset.Zero, drag))
        assertEquals(0.5f, state.edgeProgress(16f), 0f)
        observer.onPostScroll(Offset(0f, -24f), Offset.Zero, drag)
        assertEquals(1f, state.edgeProgress(16f), 0f)
    }

    @Test
    fun unconsumedUpwardAndHorizontalDragsLeaveProgressUnchanged() {
        val state = MochiPageScrollState(mutableFloatStateOf(8f))
        val observer = state.nestedScrollConnection
        observer.onPostScroll(Offset.Zero, Offset(0f, -100f), drag)
        observer.onPostScroll(Offset(-100f, 0f), Offset.Zero, drag)
        assertEquals(0.5f, state.edgeProgress(16f), 0f)
    }

    @Test
    fun reachingTheTopResynchronizesProgressAfterContentShrinks() {
        val state = MochiPageScrollState(mutableFloatStateOf(48f))
        val observer = state.nestedScrollConnection
        assertEquals(Offset.Zero, observer.onPostScroll(Offset.Zero, Offset(0f, 12f), drag))
        assertEquals(0f, state.edgeProgress(16f), 0f)
    }

    @Test
    fun downwardConsumedScrollReturnsToTopWithoutUnderflow() {
        val state = MochiPageScrollState(mutableFloatStateOf(16f))
        val observer = state.nestedScrollConnection
        assertEquals(Offset.Zero, observer.onPostScroll(Offset(0f, 8f), Offset.Zero, drag))
        assertEquals(0.5f, state.edgeProgress(16f), 0f)
        observer.onPostScroll(Offset(0f, 40f), Offset(0f, 10f), drag)
        assertEquals(0f, state.edgeProgress(16f), 0f)
    }

    @Test
    fun observesConsumedFlingScroll() {
        val state = MochiPageScrollState()
        state.nestedScrollConnection.onPostScroll(Offset(0f, -16f), Offset.Zero, NestedScrollSource.SideEffect)
        assertEquals(1f, state.edgeProgress(16f), 0f)
    }

    @Test
    fun restoredBodyOffsetRestoresProgress() {
        val state = MochiPageScrollState(mutableFloatStateOf(48f))
        assertEquals(1f, state.edgeProgress(16f), 0f)
        state.nestedScrollConnection.onPostScroll(Offset(0f, 48f), Offset.Zero, drag)
        assertEquals(0f, state.edgeProgress(16f), 0f)
    }

    @Test
    fun invalidExtentAndNonFiniteScrollDoNotCreateInvalidProgress() {
        val state = MochiPageScrollState()
        state.nestedScrollConnection.onPostScroll(Offset(0f, Float.NaN), Offset.Zero, drag)
        state.nestedScrollConnection.onPostScroll(Offset(0f, Float.NEGATIVE_INFINITY), Offset.Zero, drag)
        for (extent in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY, 16f)) {
            assertEquals(0f, state.edgeProgress(extent), 0f)
        }
    }
}
