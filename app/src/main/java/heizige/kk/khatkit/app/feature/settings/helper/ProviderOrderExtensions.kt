package heizige.kk.khatkit.app.feature.settings.helper

/**
 * Reorder the visible slots while retaining every hidden item in its original slot.
 * IDs are resolved against the current settings so an in-flight settings update cannot overwrite
 * a provider's credentials, models or enabled state with a stale UI snapshot.
 */
internal fun <T, K> List<T>.moveVisibleItem(
    visibleKeys: List<K>,
    fromKey: K,
    toKey: K,
    keyOf: (T) -> K,
): List<T> {
    val visible = visibleKeys.toSet()
    val currentVisible = filter { keyOf(it) in visible }.toMutableList()
    val from = currentVisible.indexOfFirst { keyOf(it) == fromKey }
    val to = currentVisible.indexOfFirst { keyOf(it) == toKey }
    if (from < 0 || to < 0 || from == to) return this
    currentVisible.add(to, currentVisible.removeAt(from))
    val reordered = currentVisible.iterator()
    return map { if (keyOf(it) in visible) reordered.next() else it }
}
