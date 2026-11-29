package heizige.kk.khatkit.app.feature.settings.helper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ProviderOrderExtensionsTest {
    @Test
    fun filteredReorderRetainsHiddenProvidersInTheirSlots() {
        val providers = listOf("first", "hidden-a", "second", "hidden-b", "third")

        assertEquals(
            listOf("third", "hidden-a", "first", "hidden-b", "second"),
            providers.moveVisibleItem(listOf("first", "second", "third"), "third", "first") { it },
        )
    }

    @Test
    fun reorderUsesLatestProviderValues() {
        data class Provider(val id: String, val token: String)
        val first = Provider("first", "updated-token")
        val second = Provider("second", "current-token")
        val providers = listOf(first, second)

        val reordered = providers.moveVisibleItem(listOf("first", "second"), "second", "first") { it.id }

        assertSame(second, reordered[0])
        assertSame(first, reordered[1])
    }

    @Test
    fun concurrentRemovalOrUnrelatedLazyHeaderDoesNotMoveAnItem() {
        val providers = listOf("first", "second")

        assertSame(
            providers,
            providers.moveVisibleItem(listOf("first", "second", "removed"), "removed", "first") { it },
        )
        assertSame(
            providers,
            providers.moveVisibleItem(listOf("first", "second"), "provider-search", "first") { it },
        )
    }
}
