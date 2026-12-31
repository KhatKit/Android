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
            installed = { emptyList() },
            cachedCloud = { emptyList() },
            scheduleRefresh = { refresh = launch { requests++; hub.await() } },
        )
        val snapshot = withTimeout(500) { repository.snapshot(true, null) }
        assertTrue(snapshot.isEmpty())
        kotlinx.coroutines.yield()
        assertEquals(1, requests)
        assertFalse(refresh!!.isCompleted)
        refresh!!.cancel()
    }

    @Test fun localMatchSkipsRefreshAndNetworkEvenForTranslatedNames() = runBlocking {
        val name = "vibe_file_read"
        val original = card(name).let {
            it.copy(manifest = it.manifest.copy(i18n = mapOf("zh" to mapOf("name" to "读取项目文件"))))
        }
        val repo = AiCardCatalogueRepository({ listOf(original) }, { listOf(remote(name)) }, { error("refresh") })
        assertSame(original, repo.snapshot(true, null).single().card)
        for (key in listOf("", "项目文件", "READ", name)) {
            val hit = repo.search(key, key == name, 1, true, null, { true }) { error("network") }
            assertSame(original, hit.single().card)
        }
    }

    @Test fun cacheAndServerAreFallbacksWithFilteringBeforeLimit() = runBlocking {
        val repo = AiCardCatalogueRepository(
            { listOf(card("read_more"), card("manual", ai = false)) },
            { listOf(remote("cached"), remote("manual")) }, {},
        )
        assertEquals("cached", repo.search("cache", false, 1, true, null, { true }) { error("network") }.single().name)
        assertTrue(repo.search("manual", true, 1, true, null, { true }) { error("network") }.isEmpty())
        assertTrue(repo.search("cached", true, 1, false, null, { true }) { error("network") }.isEmpty())
        val result = repo.search("read", true, 1, true, null, { true }) { key ->
            assertEquals("read", key)
            listOf(remote("read_more"), remote("read"))
        }
        assertEquals("read", result.single().entry!!.name)
        val filtered = repo.search("other", false, 1, true, setOf("vflow_x", "ok"), { it != "vflow_x" }) {
            listOf(remote("hidden"), remote("vflow_x"), remote("ok"))
        }
        assertEquals("ok", filtered.single().name)
    }

    @Test fun translatedSearchMergesInstalledAndCachedAndLiveWithoutShadowing() = runBlocking {
        val cards = (1..24).map { card("tool_$it") } + card("文件")
        val repo = AiCardCatalogueRepository({ cards }, { listOf(remote("文件缓存")) }, {})
        val result = repo.search("文件", false, 5, true, null, { true }) {
            listOf(remote("文件"), remote("文件云端"), remote("文件云端"))
        }
        assertEquals(listOf("文件", "文件云端", "文件缓存"), result.map { it.name })
        assertSame(cards.last(), result.first().card)
        assertEquals("tool_24", repo.search("tool_24", true, 1, false, null, { true }) { error("offline") }.single().name)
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
