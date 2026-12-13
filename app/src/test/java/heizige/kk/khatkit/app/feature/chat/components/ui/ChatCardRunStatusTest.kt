package heizige.kk.khatkit.app.feature.chat.components.ui

import heizige.kk.khatkit.app.core.data.db.entity.CardRunEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatCardRunStatusTest {
    private val run = CardRunEntity(
        id = "run",
        cardName = "download",
        cardVersion = "1",
        trigger = CardRunEntity.USER_TRIGGER,
        status = CardRunEntity.SUCCEEDED,
        startedAt = 100L,
        updatedAt = 1_100L,
        endedAt = 1_000L,
    )

    @Test
    fun immediateReentryHidesEveryTerminalStateEvenAfterMetadataChanges() {
        for (status in listOf(
            CardRunEntity.SUCCEEDED, CardRunEntity.FAILED,
            CardRunEntity.INTERRUPTED, CardRunEntity.CANCELLED,
        )) {
            val completed = run.copy(status = status)
            assertEquals(0L, completed.noticeRemainingMillis(openedAt = 1_001L, now = 1_100L))
            assertEquals(0L, completed.noticeRemainingMillis(openedAt = 1_000L, now = 1_100L))
        }
    }

    @Test
    fun delayedEmissionOnlyGetsRemainderOfFiveSeconds() {
        assertEquals(5_000L, run.noticeRemainingMillis(openedAt = 500L, now = 1_000L))
        assertEquals(500L, run.noticeRemainingMillis(openedAt = 500L, now = 5_500L))
        assertEquals(0L, run.noticeRemainingMillis(openedAt = 500L, now = 6_000L))
        assertEquals(0L, run.noticeRemainingMillis(openedAt = 500L, now = 7_000L))
    }

    @Test
    fun missingFinishTimeUsesLastUpdate() {
        val legacy = run.copy(endedAt = null)
        assertEquals(4_900L, legacy.noticeRemainingMillis(openedAt = 1_000L, now = 1_200L))
        assertEquals(0L, legacy.noticeRemainingMillis(openedAt = 1_101L, now = 1_200L))
    }

    @Test
    fun activeTasksStartedBeforeEntryStayVisibleUntilCompletion() {
        for (status in listOf(
            CardRunEntity.QUEUED, CardRunEntity.PREPARING,
            CardRunEntity.RUNNING, CardRunEntity.WAITING_USER,
        )) {
            val active = run.copy(status = status, endedAt = null)
            assertNull(active.noticeRemainingMillis(openedAt = 2_000L, now = 10_000L))
            val finished = active.copy(status = CardRunEntity.SUCCEEDED, endedAt = 10_000L)
            assertEquals(4_990L, finished.noticeRemainingMillis(openedAt = 2_000L, now = 10_010L))
        }
    }
}
