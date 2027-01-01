package heizige.kk.khatkit.app.core.util

import java.net.UnknownHostException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckManagerTest {
    @Test fun concurrentRetriesShareOneRequestAndReplaceTheCachedFailure() = runBlocking {
        var count = 0
        val gate = CompletableDeferred<Unit>()
        val checks = UpdateCheckManager(this) {
            if (++count == 1) throw UnknownHostException()
            gate.await()
            UpdateCheckResponse()
        }
        assertEquals(0, count)
        checks.state.first { it is UiState.Error }
        val drawer = async(start = CoroutineStart.UNDISPATCHED) { checks.checkNow() }
        val about = async(start = CoroutineStart.UNDISPATCHED) { checks.checkNow() }
        gate.complete(Unit)
        assertEquals(UiState.Success(UpdateCheckResponse()), drawer.await())
        assertEquals(drawer.await(), about.await())
        assertEquals(drawer.await(), checks.state.value)
        assertEquals(2, count)
    }

    @Test fun failedRefreshKeepsKnownMandatoryUpdate() = runBlocking {
        var count = 0
        val checks = UpdateCheckManager(this) {
            if (++count > 1) throw UnknownHostException()
            UpdateCheckResponse(hasUpdate = true, forceUpdate = true)
        }
        val available = checks.checkNow()
        assertEquals(available, checks.state.value)
        assertTrue(checks.checkNow() is UiState.Error)
        assertEquals(available, checks.state.value)
        assertEquals(2, count)
    }
}
