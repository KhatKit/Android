package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.hub.CardIndexEntry
import heizige.kk.khatkit.hub.LoadedCard

internal data class AiCardSpec(
    val name: String,
    val entry: CardIndexEntry?,
    val card: LoadedCard?,
)

/**
 * The generation path reads local state only. Refresh is scheduled without awaiting it,
 * and the returned immutable snapshot belongs to that generation.
 */
internal class AiCardCatalogueRepository(
    private val installed: () -> List<LoadedCard>,
    private val cachedCloud: () -> List<CardIndexEntry>,
    private val scheduleRefresh: () -> Unit,
) {
    fun snapshot(cloudDiscovery: Boolean, enabledCards: Set<String>?): List<AiCardSpec> {
        val local = installed().filter {
            it.manifest.supportsAi() && (enabledCards == null || it.manifest.name in enabledCards)
        }
        val cards = local.map { AiCardSpec(it.manifest.name, null, it) }
        if (!cloudDiscovery) return cards
        val localNames = local.mapTo(hashSetOf()) { it.manifest.name }
        val remote = cachedCloud().filter {
            "ai" in it.triggers && it.name !in localNames &&
                (enabledCards == null || it.name in enabledCards)
        }.map { AiCardSpec(it.name, it, null) }
        scheduleRefresh()
        return cards + remote
    }
}
