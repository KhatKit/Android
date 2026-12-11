package heizige.kk.khatkit.app.feature.tools

import heizige.kk.khatkit.app.core.data.model.ToolCategory
import heizige.kk.khatkit.app.core.util.toolCategory
import heizige.kk.khatkit.hub.CardIndexEntry
import heizige.kk.khatkit.hub.CardTags
import org.junit.Assert.assertEquals
import org.junit.Test

class CardIdentityTest {
    @Test
    fun categoryUsesSpecificNameHintsBeforeBroadDomain() {
        assertEquals(ToolCategory.IMAGE, tool(name = "image_compress", domain = "media").toolCategory())
        assertEquals(ToolCategory.TEXT, tool(name = "translate_page", domain = "net").toolCategory())
        assertEquals(ToolCategory.WEB, tool(name = "dns_lookup", domain = "net").toolCategory())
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
