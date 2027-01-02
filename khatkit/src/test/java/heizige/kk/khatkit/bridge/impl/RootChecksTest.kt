package heizige.kk.khatkit.bridge.impl

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class RootChecksTest {
    @Test fun expiredObservationIsHistoryOnlyAndIsClearedOnInvalidation() = runBlocking {
        var now = 1L
        var result = RootStatus.NOT_GRANTED
        val checks = RootChecks({ now }) { result }
        val first = checks.check { true }
        assertNull(first.expiredResult)
        now += 300_000
        assertEquals(RootStatus.NOT_GRANTED, checks.current().expiredResult)
        checks.backgrounded()
        checks.backgrounded()
        assertEquals(first.checkedAt, checks.current().checkedAt)
        assertEquals(RootStatus.NOT_GRANTED, checks.current().expiredResult)
        result = RootStatus.READY
        assertNull(checks.check { true }.expiredResult)
        checks.backgrounded()
        assertEquals(RootStatus.STALE, checks.current().status)
        assertEquals(RootStatus.READY, checks.current().expiredResult)
        checks.invalidate()
        assertEquals(RootCheck(RootStatus.UNKNOWN), checks.current())
        assertNull(checks.current().expiredResult)
    }

    @Test fun leavingForegroundRequiresConfirmationAgainWithoutProbing() = runBlocking {
        var calls = 0
        val checks = RootChecks({ 1L }) { calls++; RootStatus.READY }
        checks.backgrounded()
        assertEquals(RootStatus.UNKNOWN, checks.current().status)
        val verified = checks.check { true }
        checks.backgrounded()
        assertEquals(verified.copy(status = RootStatus.STALE), checks.current())
        assertEquals(1, calls)
        assertEquals(RootStatus.READY, checks.check { true }.status)
        assertEquals(2, calls)
    }

    @Test fun uidAndExitMustBothMatch() {
        assertEquals(RootStatus.READY, rootIdentity(0, "0\n"))
        assertEquals(RootStatus.NOT_GRANTED, rootIdentity(0, "2000"))
        assertEquals(RootStatus.NOT_GRANTED, rootIdentity(1, "permission denied"))
        assertEquals(RootStatus.ERROR, rootIdentity(1, "0"))
        assertEquals(RootStatus.ERROR, rootIdentity(0, "uid=0"))
    }

    @Test fun passiveReadsNeverProbeAndExpireAfterFiveMinutes() = runBlocking {
        var now = 1L
        var calls = 0
        val checks = RootChecks({ now }) { calls++; RootStatus.READY }
        assertEquals(RootStatus.UNKNOWN, checks.current().status)
        assertEquals(RootStatus.DISABLED, checks.check { false }.status)
        assertEquals(0, calls)
        val verified = checks.check { true }
        now += 299_999
        assertEquals(verified, checks.current())
        now++
        assertEquals(verified.copy(status = RootStatus.STALE), checks.current())
        assertEquals(1, calls)
    }

    @Test fun coalesceAndDropStaleCompletions() = runBlocking {
        for (invalidate in listOf(false, true)) {
            val started = CountDownLatch(1)
            val release = CountDownLatch(1)
            var calls = 0
            val checks = RootChecks({ 1L }) {
                calls++
                started.countDown()
                check(release.await(5, TimeUnit.SECONDS))
                RootStatus.READY
            }
            val tasks = List(2) { async(start = CoroutineStart.UNDISPATCHED) { checks.check { true } } }
            assertTrue(started.await(5, TimeUnit.SECONDS))
            if (invalidate) checks.invalidate()
            release.countDown()
            val expected = if (invalidate) RootStatus.UNKNOWN else RootStatus.READY
            assertTrue(tasks.awaitAll().all { it.status == expected })
            assertEquals(1, calls)
        }
    }
}
