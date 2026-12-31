package heizige.kk.khatkit.app.core.data.ai

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Consecutive reads may overlap; effects are barriers on both sides.
 * Completion runs in the caller's coroutine so a Flow can persist and emit before the next effect.
 */
internal suspend fun <T, R> executeToolsInOrder(
    items: List<T>,
    parallelSafe: (T) -> Boolean,
    execute: suspend (T) -> R,
    onCompleted: suspend (List<R>) -> Unit = {},
): List<R> {
    val results = mutableListOf<R>()
    var index = 0
    while (index < items.size) {
        val completed = if (parallelSafe(items[index])) {
            val first = index
            while (index < items.size && index - first < 4 && parallelSafe(items[index])) index++
            coroutineScope {
                items.subList(first, index).map { item -> async { execute(item) } }.awaitAll()
            }
        } else {
            listOf(execute(items[index++]))
        }
        onCompleted(completed)
        results += completed
    }
    return results
}
