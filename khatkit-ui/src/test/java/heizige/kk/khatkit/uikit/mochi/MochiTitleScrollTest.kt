package heizige.kk.khatkit.uikit.mochi

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import kotlinx.coroutines.CoroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.EmptyCoroutineContext

class MochiTitleScrollTest {
    private val scope = CoroutineScope(EmptyCoroutineContext)
    private val drag = NestedScrollSource.UserInput

    @Test
    fun collapsingTitleDoesNotPretendThatContentScrolledUnderTheBar() {
        val state = MochiTitleScroll(scope)
        state.updateHeight(80)

        assertEquals(-80f, state.onPreScroll(Offset(0f, -80f), drag).y, 0f)
        assertEquals(1f, state.progress, 0f)
        assertEquals(0f, state.scrollEdgeProgress(16f), 0f)
    }

    @Test
    fun compactBarTracksConsumedContentAndClearsAtTheTop() {
        val state = MochiTitleScroll(scope)
        assertEquals(Offset.Zero, state.onPreScroll(Offset(0f, -8f), drag))

        state.onPostScroll(Offset(0f, -8f), Offset.Zero, drag)
        val halfway = state.scrollEdgeProgress(16f)
        assertTrue(halfway > 0f && halfway < 1f)

        state.onPostScroll(Offset(0f, -24f), Offset.Zero, drag)
        assertEquals(1f, state.scrollEdgeProgress(16f), 0f)

        state.onPostScroll(Offset(0f, 32f), Offset(0f, 2f), drag)
        assertEquals(0f, state.scrollEdgeProgress(16f), 0f)
    }

    @Test
    fun unconsumedDragsAndHorizontalScrollingDoNotEnableBlur() {
        val state = MochiTitleScroll(scope)
        state.onPostScroll(Offset.Zero, Offset(0f, -100f), drag)
        state.onPostScroll(Offset(-100f, 0f), Offset.Zero, drag)
        assertEquals(0f, state.scrollEdgeProgress(16f), 0f)
    }

    @Test
    fun returningTowardTheTopFadesTheEdgeBeforeTheTitleExpands() {
        val state = MochiTitleScroll(scope)
        state.updateHeight(80)
        state.onPreScroll(Offset(0f, -80f), drag)
        state.onPostScroll(Offset(0f, -16f), Offset.Zero, drag)

        state.onPostScroll(Offset(0f, 8f), Offset.Zero, drag)
        assertTrue(state.scrollEdgeProgress(16f) in 0.01f..0.99f)
        assertEquals(1f, state.progress, 0f)

        state.onPostScroll(Offset(0f, 8f), Offset(0f, 40f), drag)
        assertEquals(0f, state.scrollEdgeProgress(16f), 0f)
        assertTrue(state.progress < 1f)
    }

    @Test
    fun restoredBodyPositionAlsoRestoresTheEdgeMaterial() {
        val state = MochiTitleScroll(scope, mutableFloatStateOf(48f))
        assertEquals(1f, state.scrollEdgeProgress(16f), 0f)
        state.onPostScroll(Offset(0f, 48f), Offset.Zero, drag)
        assertEquals(0f, state.scrollEdgeProgress(16f), 0f)
    }
}
