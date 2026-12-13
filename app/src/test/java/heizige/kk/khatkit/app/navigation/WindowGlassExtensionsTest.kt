package heizige.kk.khatkit.app.navigation

import heizige.kk.khatkit.app.Screen
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowGlassExtensionsTest {
    @Test
    fun `window recording is off while a navigation transition runs`() {
        assertFalse(mochiWindowGlassEnabled(Screen.SettingDonate, transitioning = true))
        assertFalse(mochiWindowGlassEnabled(Screen.Setting, transitioning = true))
    }

    @Test
    fun `window recording stays off for WebViews after the transition settles`() {
        assertFalse(mochiWindowGlassEnabled(Screen.WebView(), transitioning = false))
        assertFalse(mochiWindowGlassEnabled(Screen.WebView(url = "https://example.com"), transitioning = false))
    }

    @Test
    fun `window recording resumes on a settled normal page`() {
        assertTrue(mochiWindowGlassEnabled(Screen.SettingDonate, transitioning = false))
        assertTrue(mochiWindowGlassEnabled(Screen.Chat(id = "00000000-0000-0000-0000-000000000000"), transitioning = false))
    }
}
