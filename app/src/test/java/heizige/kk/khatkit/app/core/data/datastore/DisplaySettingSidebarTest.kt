package heizige.kk.khatkit.app.core.data.datastore

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class DisplaySettingSidebarTest {
    @Test
    fun `existing settings keep the push sidebar when the new field is absent`() {
        val restored = Json.decodeFromString<DisplaySetting>(
            """{"navBarCollapseOnScroll":false}""",
        )

        assertEquals(ChatSidebarStyle.PUSH, restored.chatSidebarStyle)
        assertEquals(false, restored.navBarCollapseOnScroll)
    }

    @Test
    fun `floating sidebar survives settings serialization`() {
        val restored = Json.decodeFromString<DisplaySetting>(
            Json.encodeToString(DisplaySetting(chatSidebarStyle = ChatSidebarStyle.FLOATING)),
        )

        assertEquals(ChatSidebarStyle.FLOATING, restored.chatSidebarStyle)
    }
}
