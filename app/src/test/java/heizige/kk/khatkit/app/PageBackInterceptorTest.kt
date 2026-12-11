package heizige.kk.khatkit.app

import androidx.activity.BackEventCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PageBackInterceptorTest {
    @Test
    fun predictiveOverlayIsScopedAndUsesTheRegisteredHandler() = runBlocking {
        val token = Any()
        var predictiveCalled = false
        try {
            PageBackInterceptor.pushPredictive(
                token = token,
                ownerRoute = "chat",
                handler = { true },
                predictiveHandler = { events ->
                    events.collect {}
                    predictiveCalled = true
                },
            )

            assertTrue(PageBackInterceptor.hasHandlersFor("chat"))
            assertTrue(PageBackInterceptor.hasPredictiveHandlersFor("chat"))
            assertFalse(PageBackInterceptor.hasPredictiveHandlersFor("settings"))
            assertTrue(PageBackInterceptor.interceptFor("chat"))
            assertTrue(
                PageBackInterceptor.interceptPredictiveFor(
                    route = "chat",
                    events = emptyFlow<BackEventCompat>(),
                ),
            )
            assertTrue(predictiveCalled)
        } finally {
            PageBackInterceptor.pop(token)
        }

        assertFalse(PageBackInterceptor.hasPredictiveHandlersFor("chat"))
    }

    @Test
    fun mostRecentlyRegisteredPredictiveOverlayWins() = runBlocking {
        val first = Any()
        val second = Any()
        var firstCalled = false
        var secondCalled = false
        try {
            PageBackInterceptor.pushPredictive(
                token = first,
                ownerRoute = "chat",
                handler = { true },
                predictiveHandler = { events -> events.collect {}; firstCalled = true },
            )
            PageBackInterceptor.pushPredictive(
                token = second,
                ownerRoute = "chat",
                handler = { true },
                predictiveHandler = { events -> events.collect {}; secondCalled = true },
            )

            assertTrue(PageBackInterceptor.interceptPredictiveFor("chat", emptyFlow()))
            assertTrue(secondCalled)
            assertFalse(firstCalled)
        } finally {
            PageBackInterceptor.pop(first)
            PageBackInterceptor.pop(second)
        }
    }

    @Test
    fun overlaysRegisteredOnAnotherRouteAreNotIntercepted() = runBlocking {
        val token = Any()
        var called = false
        try {
            PageBackInterceptor.pushPredictive(
                token = token,
                ownerRoute = "settings",
                handler = { true },
                predictiveHandler = { events -> events.collect {}; called = true },
            )

            assertFalse(PageBackInterceptor.hasHandlersFor("chat"))
            assertFalse(PageBackInterceptor.hasPredictiveHandlersFor("chat"))
            assertFalse(PageBackInterceptor.interceptPredictiveFor("chat", emptyFlow()))
            assertFalse(PageBackInterceptor.interceptFor("chat"))
            assertFalse(called)
        } finally {
            PageBackInterceptor.pop(token)
        }
    }

    @Test
    fun ordinaryOverlayAbovePredictiveOverlayOwnsBackUntilDismissed() = runBlocking {
        val editor = Any()
        val confirmation = Any()
        var editorPreviewed = false
        var confirmationDismissed = false
        try {
            PageBackInterceptor.pushPredictive(
                token = editor,
                ownerRoute = "chat",
                handler = { true },
                predictiveHandler = { events -> events.collect {}; editorPreviewed = true },
            )
            PageBackInterceptor.push(confirmation, "chat") {
                confirmationDismissed = true
                true
            }

            assertTrue(PageBackInterceptor.hasHandlersFor("chat"))
            assertFalse(PageBackInterceptor.hasPredictiveHandlersFor("chat"))
            assertFalse(PageBackInterceptor.interceptPredictiveFor("chat", emptyFlow()))
            assertFalse(editorPreviewed)
            assertFalse(confirmationDismissed)
            assertTrue(PageBackInterceptor.interceptFor("chat"))
            assertTrue(confirmationDismissed)

            PageBackInterceptor.pop(confirmation)
            assertTrue(PageBackInterceptor.hasPredictiveHandlersFor("chat"))
            assertTrue(PageBackInterceptor.interceptPredictiveFor("chat", emptyFlow()))
            assertTrue(editorPreviewed)
        } finally {
            PageBackInterceptor.pop(confirmation)
            PageBackInterceptor.pop(editor)
        }
    }

    @Test
    fun overlayOnCoveredRouteDoesNotChangeTopRoutePredictivePriority() = runBlocking {
        val search = Any()
        val coveredDialog = Any()
        var previewed = false
        try {
            PageBackInterceptor.pushPredictive(
                token = search,
                ownerRoute = "downloads",
                handler = { true },
                predictiveHandler = { events -> events.collect {}; previewed = true },
            )
            PageBackInterceptor.push(coveredDialog, "chat") { true }

            assertTrue(PageBackInterceptor.hasPredictiveHandlersFor("downloads"))
            assertTrue(PageBackInterceptor.interceptPredictiveFor("downloads", emptyFlow()))
            assertTrue(previewed)
        } finally {
            PageBackInterceptor.pop(coveredDialog)
            PageBackInterceptor.pop(search)
        }
    }

    @Test
    fun replacingPredictiveRegistrationWithOrdinaryHandlerClearsPreview() = runBlocking {
        val token = Any()
        var stalePreviewed = false
        var ordinaryHandled = false
        try {
            PageBackInterceptor.pushPredictive(
                token = token,
                ownerRoute = "chat",
                handler = { true },
                predictiveHandler = { events -> events.collect {}; stalePreviewed = true },
            )
            PageBackInterceptor.push(token, "chat") {
                ordinaryHandled = true
                true
            }

            assertFalse(PageBackInterceptor.hasPredictiveHandlersFor("chat"))
            assertFalse(PageBackInterceptor.interceptPredictiveFor("chat", emptyFlow()))
            assertFalse(stalePreviewed)
            assertTrue(PageBackInterceptor.interceptFor("chat"))
            assertTrue(ordinaryHandled)
        } finally {
            PageBackInterceptor.pop(token)
        }
    }

    @Test
    fun cancelledGesturePreservesOverlayAndDoesNotRunCommitOrOrdinaryBack() = runBlocking {
        val token = Any()
        val cancellation = CancellationException("gesture cancelled")
        val progresses = mutableListOf<Float>()
        var committed = false
        var ordinaryHandled = false
        try {
            PageBackInterceptor.pushPredictive(
                token = token,
                ownerRoute = "chat",
                handler = { ordinaryHandled = true; true },
                predictiveHandler = { events ->
                    events.collect { progresses += it.progress }
                    committed = true
                },
            )
            try {
                PageBackInterceptor.interceptPredictiveFor(
                    "chat",
                    flow {
                        emit(BackEventCompat(0f, 0f, 0.5f, BackEventCompat.EDGE_LEFT))
                        emit(BackEventCompat(0f, 0f, 1f, BackEventCompat.EDGE_LEFT))
                        throw cancellation
                    },
                )
                fail("gesture cancellation must propagate to the back owner")
            } catch (actual: CancellationException) {
                assertSame(cancellation, actual)
            }

            assertEquals(listOf(0.5f, 1f), progresses)
            assertFalse(committed)
            assertFalse(ordinaryHandled)
            assertTrue(PageBackInterceptor.hasPredictiveHandlersFor("chat"))
        } finally {
            PageBackInterceptor.pop(token)
        }
    }
}
