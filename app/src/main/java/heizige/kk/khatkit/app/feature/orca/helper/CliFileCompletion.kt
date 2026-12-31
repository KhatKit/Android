package heizige.kk.khatkit.app.feature.orca.helper

import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal fun cliFileQuery(draft: String): String? {
    val at = draft.lastIndexOf('@')
    if (at < 0 || at > 0 && !draft[at - 1].isWhitespace() || draft.length - at > 129) return null
    return draft.substring(at + 1).takeUnless { it.any(Char::isWhitespace) }
}

internal fun completeCliFile(draft: String, path: String): String {
    val token = if (path.any(Char::isWhitespace)) "\"$path\"" else path
    return draft.substringBeforeLast('@') + token + " "
}

private val excluded = setOf("build", "target", "node_modules", "out", "vendor")

/** Names only. Do not expand symlinks or pass the draft to a process or a search provider. */
internal suspend fun cliFileMatches(root: Path, query: String): List<String> {
    val pending = ArrayDeque<Path>()
    pending.add(root)
    val matches = mutableListOf<String>()
    var remaining = 6000
    while (pending.isNotEmpty() && remaining > 0) {
        val dir = pending.removeFirst()
        if (dir.toRealPath() != dir || !dir.startsWith(root)) continue
        Files.newDirectoryStream(dir).use { entries ->
            for (file in entries) {
                if (--remaining < 0) break
                currentCoroutineContext().ensureActive()
                val name = file.fileName.toString()
                if (name.startsWith('.') || name.any { it.isISOControl() || it == '"' }) continue
                val path = root.relativize(file).toString()
                if (Files.isDirectory(file, NOFOLLOW_LINKS)) {
                    if (name !in excluded && file.nameCount - root.nameCount < 24) pending.add(file)
                } else if (path.contains(query, ignoreCase = true) && Files.isRegularFile(file, NOFOLLOW_LINKS)) {
                    matches.add(path)
                }
            }
        }
    }
    return matches.sortedWith(compareBy<String> { !it.substringAfterLast('/').startsWith(query, true) }
        .thenBy { it.length }.thenBy { it }).take(5)
}
