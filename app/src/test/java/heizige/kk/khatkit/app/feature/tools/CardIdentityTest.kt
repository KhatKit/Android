package heizige.kk.khatkit.app.feature.tools

import heizige.kk.khatkit.app.core.data.model.ToolCategory
import heizige.kk.khatkit.app.core.util.toolCategory
import heizige.kk.khatkit.app.feature.chat.helper.toolHeaderIcon
import heizige.kk.khatkit.hub.CardIndexEntry
import heizige.kk.khatkit.hub.CardTags
import heizige.kk.khatkit.ui.UiNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardIdentityTest {
    @Test
    fun categoryUsesSpecificNameHintsBeforeBroadDomain() {
        assertEquals(ToolCategory.IMAGE, tool(name = "image_compress", domain = "media").toolCategory())
        assertEquals(ToolCategory.TEXT, tool(name = "translate_page", domain = "net").toolCategory())
        assertEquals(ToolCategory.WEB, tool(name = "dns_lookup", domain = "net").toolCategory())
    }

    @Test
    fun headerIconIsTakenFromTheBannerButNotFromTheBody() {
        val icon = UiNode("Icon", mapOf("name" to "bolt", "size" to 38), emptyList())
        val title = UiNode("Text", mapOf("text" to "Title"), emptyList())
        val banner = UiNode("Column", emptyMap(), listOf(icon, title))
        assertEquals("bolt", banner.toolHeaderIcon())
        assertNull(banner.copy(children = listOf(title, icon)).toolHeaderIcon())
        assertNull(banner.copy(children = listOf(icon.copy(props = mapOf("name" to "bolt", "size" to 20)), title)).toolHeaderIcon())
    }

    private fun tool(
        name: String = "tool",
        domain: String = "other",
        hasUi: Boolean = true,
        hasWidget: Boolean = false,
        triggers: List<String> = listOf("user"),
        description: String = "",
    ) = CardIndexEntry(
        name = name, version = "1.0.0", url = "", hasUi = hasUi, hasWidget = hasWidget, triggers = triggers,
        description = description, tags = CardTags(domain, "read"),
    )
}
