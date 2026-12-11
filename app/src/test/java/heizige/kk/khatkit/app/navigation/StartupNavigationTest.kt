package heizige.kk.khatkit.app.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class StartupNavigationTest {
    @Test fun shareAndRestoredStackWaitForConsent() {
        assertEquals(StartupAction.WAIT, startupAction(true, false, false, false, false, true))
        assertEquals(StartupAction.SHOW_GREETING, startupAction(false, false, false, false, false, true))
        assertEquals(StartupAction.WAIT, startupAction(false, false, false, false, true, true))
        assertEquals(StartupAction.DELIVER_PENDING, startupAction(false, true, false, true, false, true))
        assertEquals(StartupAction.WAIT, startupAction(false, true, false, true, false, false))
    }

    @Test fun replayDoesNotLoopAfterFinishing() {
        assertEquals(StartupAction.SHOW_GREETING, startupAction(false, true, true, false, false, true))
        assertEquals(StartupAction.WAIT, startupAction(false, true, true, false, true, true))
        assertEquals(StartupAction.DELIVER_PENDING, startupAction(false, true, true, true, false, true))
        assertEquals(StartupAction.WAIT, startupAction(false, true, true, true, false, false))
    }
}
