package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.card.CardManifest
import heizige.kk.khatkit.engine.EngineKind
import heizige.kk.khatkit.hub.CardIndexEntry
import heizige.kk.khatkit.hub.LoadedCard
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class AiCardCatalogueRepositoryTest {
    private fun card(name: String, version: String = "1.0.0", ai: Boolean = true) = LoadedCard(
        CardManifest(name = name, version = version, triggers = if (ai) listOf("ai") else listOf("user")),
        File("unused"), "return $version", EngineKind.JS,
    )
    private fun remote(name: String) = CardIndexEntry(name, "2.0.0", url = "/$name.zip")

    @Test fun disabledDiscoveryNeverReadsHubCacheOrSchedulesNetwork() {
        val repository = AiCardCatalogueRepository(
            installed = { listOf(card("local"), card("manual", ai = false)) },
            cachedCloud = { error("Hub must not be consulted") },
            scheduleRefresh = { error("Hub must not be scheduled") },
        )
        assertEquals(listOf("local"), repository.snapshot(false, null).map { it.name })
        assertTrue(repository.snapshot(false, emptySet()).isEmpty())
    }

    @Test fun discoveryRefreshDoesNotBlockOrdinaryConversationOnHub() = runBlocking {
        val hub = CompletableDeferred<Unit>()
        var requests = 0
        var refresh: kotlinx.coroutines.Job? = null
        val repository = AiCardCatalogueRepository(
            installed = { listOf(card("local")) },
            cachedCloud = { emptyList() },
            scheduleRefresh = { refresh = launch { requests++; hub.await() } },
        )
        val snapshot = withTimeout(500) { repository.snapshot(true, null) }
        assertEquals(listOf("local"), snapshot.map { it.name })
        kotlinx.coroutines.yield()
        assertEquals(1, requests)
        assertFalse(refresh!!.isCompleted)
        refresh!!.cancel()
    }

    @Test fun eachAssistantHasItsOwnSelectionAndGenerationKeepsItsImplementation() {
        val original = card("local")
        var installed = listOf(original, card("other"))
        var cache = listOf(remote("local"), remote("cloud"), remote("hidden").copy(triggers = listOf("user")))
        val repository = AiCardCatalogueRepository({ installed }, { cache }, {})
        val first = repository.snapshot(true, setOf("local", "cloud"))
        assertEquals(listOf("local", "cloud"), first.map { it.name })
        assertSame(original, first.first().card)
        assertNull(first.first().entry)
        installed = listOf(card("local", "3.0.0"))
        cache = emptyList()
        assertEquals("1.0.0", first.first().card!!.manifest.version)
        assertEquals("2.0.0", first.last().entry!!.version)
        assertEquals(listOf("local"), repository.snapshot(false, setOf("local")).map { it.name })
    }
}
