package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.hub.CardIndexEntry
import heizige.kk.khatkit.hub.LoadedCard
import kotlinx.coroutines.CancellationException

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
        val installed = installed()
        val local = installed.filter {
            it.manifest.supportsAi() && (enabledCards == null || it.manifest.name in enabledCards)
        }
        val cards = local.map { AiCardSpec(it.manifest.name, null, it) }
        if (!cloudDiscovery) return cards
        val localNames = installed.mapTo(hashSetOf()) { it.manifest.name }
        val remote = cachedCloud().filter {
            "ai" in it.triggers && it.name !in localNames &&
                (enabledCards == null || it.name in enabledCards)
        }.map { AiCardSpec(it.name, it, null) }
        if (enabledCards?.any { it !in localNames } ?: cards.isEmpty()) scheduleRefresh()
        return cards + remote
    }

    /** A keyword hit never causes a download. Running a named card requires an exact match. */
    suspend fun search(
        query: String,
        exact: Boolean,
        limit: Int,
        cloudDiscovery: Boolean,
        enabledCards: Set<String>?,
        allowed: (String) -> Boolean,
        fetch: suspend (String) -> List<CardIndexEntry>,
    ): List<AiCardSpec> {
        val key = query.trim()
        fun eligible(name: String) = (enabledCards == null || name in enabledCards) && allowed(name)
        if (limit <= 0 || enabledCards?.isEmpty() == true || (exact && !eligible(key))) return emptyList()
        val local = installed()
        val found = local.asSequence().filter { card ->
            val m = card.manifest
            m.supportsAi() && eligible(m.name) && when {
                exact -> m.name == key
                else -> m.name.contains(key, true) || m.description.contains(key, true) ||
                    m.i18n.values.any { translations ->
                        translations["name"]?.contains(key, true) == true ||
                            translations["description"]?.contains(key, true) == true
                    } || m.tags?.let { "${it.domain} ${it.action} ${it.scene.orEmpty()}".contains(key, true) } == true
            }
        }.sortedByDescending { it.manifest.name.equals(key, true) }
            .take(limit).map { AiCardSpec(it.manifest.name, null, it) }.toList()
        if (!cloudDiscovery || (exact && found.isNotEmpty())) return found
        val installedNames = local.mapTo(hashSetOf()) { it.manifest.name }
        if (exact && key in installedNames) return emptyList()
        fun candidates(entries: List<CardIndexEntry>, semantic: Boolean) = entries.asSequence().filter {
            "ai" in it.triggers && eligible(it.name) && it.name !in installedNames && when {
                exact -> it.name == key
                semantic -> true
                else -> it.name.contains(key, true) || it.description.contains(key, true) ||
                    it.displayName.values.values.any { title -> title.contains(key, true) } ||
                    it.descriptionI18n.values.values.any { text -> text.contains(key, true) } ||
                    it.summary.contains(key, true) || it.tags?.let { tags ->
                        "${tags.domain} ${tags.action} ${tags.scene.orEmpty()}".contains(key, true)
                    } == true
            }
        }.distinctBy { it.name }.sortedByDescending { it.name.equals(key, true) }
            .take(limit).map { AiCardSpec(it.name, it, null) }.toList()
        val cached = candidates(cachedCloud(), false)
        val live = if (key.isEmpty() || found.size + cached.size >= limit) emptyList() else try {
            candidates(fetch(key), true)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            if (found.isEmpty() && cached.isEmpty()) throw failure
            emptyList()
        }
        return (found + live + cached).distinctBy { it.name }
            .sortedByDescending { it.name.equals(key, true) }.take(limit)
    }
}
