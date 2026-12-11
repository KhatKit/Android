package heizige.kk.khatkit.app.feature.webview

import heizige.kk.khatkit.app.core.data.datastore.BrowserExternalPolicy
import heizige.kk.khatkit.app.core.data.datastore.BrowserSetting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import ui.feice.mochi.basic.MochiBrowserDismissStyle
import ui.feice.mochi.basic.MochiBrowserExternalPolicy

class MochiBrowserBehaviorTest {
    @Test
    fun `persisted external app policies reach the library without changing semantics`() {
        val policies = mapOf(
            BrowserExternalPolicy.ASK to MochiBrowserExternalPolicy.Ask,
            BrowserExternalPolicy.ALLOW to MochiBrowserExternalPolicy.Allow,
            BrowserExternalPolicy.BLOCK to MochiBrowserExternalPolicy.Block,
        )
        policies.forEach { (saved, expected) ->
            assertEquals(expected, BrowserSetting(externalPolicy = saved).mochiBehavior().externalPolicy)
        }
    }

    @Test
    fun `browser presentation settings reach the actual view behavior`() {
        val behavior = BrowserSetting(dismissWithDone = true, collapseBarsOnScroll = false).mochiBehavior()

        assertEquals(MochiBrowserDismissStyle.Done, behavior.dismissStyle)
        assertFalse(behavior.collapseBarsOnScroll)
        assertEquals(MochiBrowserDismissStyle.Close, BrowserSetting().mochiBehavior().dismissStyle)
    }
}
