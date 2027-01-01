package heizige.kk.khatkit.app.core.ui.shell

import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.core.data.datastore.MochiLayout
import heizige.kk.khatkit.app.core.data.datastore.MochiNavigation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabPlacementTest {
    @Test fun dualPaneNeedsRoomForBothSides() {
        assertFalse(MochiLayout.PHONE.useTwoColumns(1024.dp))
        assertFalse(MochiLayout.TABLET.useTwoColumns(639.dp))
        assertTrue(MochiLayout.TABLET.useTwoColumns(640.dp))
        assertFalse(MochiLayout.AUTO.useTwoColumns(839.dp))
        assertTrue(MochiLayout.AUTO.useTwoColumns(840.dp))
    }

    @Test fun manualPlacementPreservesRoomForContent() {
        assertEquals(TabPlacement.Bottom, tabPlacement(960.dp, MochiLayout.PHONE, MochiNavigation.SIDEBAR))
        assertEquals(TabPlacement.Rail, tabPlacement(390.dp, MochiLayout.TABLET, MochiNavigation.SIDEBAR))
        assertEquals(TabPlacement.Sidebar, tabPlacement(720.dp, MochiLayout.TABLET, MochiNavigation.SIDEBAR))
        assertEquals(TabPlacement.Rail, tabPlacement(1024.dp, MochiLayout.AUTO, MochiNavigation.RAIL))
    }

    @Test fun tabBarRailAndSidebarFollowAvailablePaneWidth() {
        for ((width, expected) in listOf(360 to TabPlacement.Bottom, 599 to TabPlacement.Bottom,
            600 to TabPlacement.Rail, 839 to TabPlacement.Rail, 840 to TabPlacement.Sidebar,
            1280 to TabPlacement.Sidebar)) {
            assertEquals("width=$width", expected, tabPlacement(width.dp))
        }
    }
}
