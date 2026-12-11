package heizige.kk.khatkit.app.feature.assistant.detail

import org.junit.Assert.assertEquals
import org.junit.Test

class AssistantCardCapabilityTest {
    @Test fun disablingOneLegacyAllSelectionRetainsOtherInstalledCards() {
        val installed = setOf("a", "b")
        val first = selectedCardsAfterToggle(null, installed, "a", false)
        assertEquals(setOf("b"), first)
        val second = selectedCardsAfterToggle(emptySet(), installed, "a", true)
        assertEquals(setOf("a"), second)
        assertEquals(setOf("b"), first)
        assertEquals(setOf("cloud", "b"), selectedCardsAfterToggle(setOf("cloud", "a", "b"), installed, "a", false))
    }
}
