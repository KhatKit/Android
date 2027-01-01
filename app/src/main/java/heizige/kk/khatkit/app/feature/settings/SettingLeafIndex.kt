package heizige.kk.khatkit.app.feature.settings

import heizige.kk.khatkit.app.feature.settings.data.SettingSearchEntry
import java.text.Normalizer

private val separators = Regex("[^\\p{L}\\p{N}\\p{M}]+")

private fun normalize(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFKC).lowercase().replace(separators, " ").trim()

/** Build once for the active locale. Only the query needs normalizing while typing. */
internal class SettingSearchIndex(entries: List<SettingSearchEntry>) {
    private val pages = entries.filter { it.anchor == null }
    private val rows = entries.map(::Row)

    fun search(query: String): List<SettingSearchEntry> {
        if (query.isBlank()) return pages
        val phrase = normalize(query)
        if (phrase.isEmpty()) return emptyList()
        val words = phrase.split(' ').distinct()
        return rows.mapNotNull { row -> row.rank(phrase, words)?.let { it to row.entry } }
            .sortedBy { it.first }
            .map { it.second }
            // Same-name page and control (e.g. Theme): prefer the directly addressable control.
            .distinctBy { it.destination to it.title }
    }

    private class Row(val entry: SettingSearchEntry) {
        private val titles = listOf(entry.title, entry.englishTitle).map(::normalize).filter(String::isNotBlank).distinct()
        private val compactTitles = titles.map { it.replace(" ", "") }
        private val keywords = normalize(entry.keywords)
        private val description = normalize(entry.description)
        private val path = normalize(entry.pageTitle)

        fun rank(phrase: String, words: List<String>): Int? {
            if (phrase in titles) return if (entry.anchor != null) 0 else 1
            if (titles.any { it.startsWith(phrase) }) return 2
            if (titles.any { phrase in it } || compactTitles.any { phrase in it }) return 3
            var worst = 0
            for (word in words) {
                val match = when {
                    compactTitles.any { word in it } -> 4
                    word in keywords -> 5
                    word in description -> 6
                    word in path -> 7
                    else -> return null
                }
                worst = maxOf(worst, match)
            }
            return worst
        }
    }
}

internal fun SettingSearchEntry.supportingLine(): String? =
    pageTitle.ifBlank { description }.takeIf { it.isNotBlank() }
