package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.app.feature.chat.components.ai.completion.WorkspaceIgnoreMatcher
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.FileTime
import java.util.UUID
import java.util.zip.CRC32
import kotlin.coroutines.CoroutineContext

internal data class SearchScope(
    val root: Path,
    val query: String,
    val glob: String?,
    val ignoreCase: Boolean,
    val offset: Int,
    val regex: Boolean = false,
    val indexVersion: Int = 1,
)

private data class SearchStamp(val modified: FileTime, val size: Long, val key: Any?)

private fun Path.stamp(): SearchStamp =
    Files.readAttributes(this, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS).let {
        SearchStamp(it.lastModifiedTime(), it.size(), it.fileKey())
    }

private data class DirectoryPosition(val count: Int, val checksum: Long)
private const val MAX_RULE_BYTES = 64 * 1024
private const val MAX_SESSION_ENTRIES = 50_000
private const val MAX_PENDING = 12_000
private val ruleNames = listOf(".gitignore", ".ignore")

private fun priority(name: String) = when (name) {
    "AGENTS.md", "CLAUDE.md", ".gitignore", ".ignore" -> 0
    "build.gradle", "build.gradle.kts", "settings.gradle.kts", "package.json", "moon.mod.json",
    "Cargo.toml", "pom.xml", "Makefile", "gradlew" -> 1
    "src", "lib", "app", "test", "tests" -> 2
    else -> when (name.substringAfterLast('.', "")) {
        "kt", "java", "mbt", "rs", "py", "ts", "js", "tsx", "go", "cpp", "c", "h" -> 2
        else -> 3
    }
}

internal class WorkspaceSearchState(val scope: SearchScope) {
    val pending = ArrayDeque<Path>().apply { addLast(scope.root) }
    private val deferredDirectories = ArrayDeque<Path>()
    private val visited = mutableMapOf<Path, SearchStamp>()
    private val positions = mutableMapOf<Path, DirectoryPosition>()
    private val rules = mutableMapOf<Path, WorkspaceIgnoreMatcher>()
    val skipped = mutableMapOf<String, Int>()
    var matchedLines = 0
    var resumeLine = 1
    var ruleBytes = 0L
        private set
    val full get() = visited.size >= MAX_SESSION_ENTRIES

    fun hasWork(): Boolean {
        if (pending.isEmpty() && deferredDirectories.isNotEmpty()) {
            pending.addLast(deferredDirectories.removeLast())
        }
        return pending.isNotEmpty()
    }

    fun skip(reason: String) { skipped[reason] = skipped.getOrDefault(reason, 0) + 1 }
    fun observe(path: Path) { visited.putIfAbsent(path, path.stamp()) }
    fun ignored(path: Path, directory: Boolean): Boolean =
        path != scope.root && rules[path.parent]?.isIgnored(scope.root.relativize(path).toString(), directory) == true

    fun loadRules(path: Path, remaining: Long): Boolean {
        if (path in rules) return true
        var matcher = rules[path.parent] ?: WorkspaceIgnoreMatcher()
        val files = ruleNames.map { path.resolve(it) }.filter { Files.isRegularFile(it, LinkOption.NOFOLLOW_LINKS) }
        if (remaining < files.size * MAX_RULE_BYTES) return false
        for (file in files) {
            observe(file)
            val length = Files.size(file)
            if (length > MAX_RULE_BYTES) {
                skip("oversized_rules")
                continue
            }
            val bytes = ByteArray(length.toInt())
            val count = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS).use { input ->
                var size = 0
                while (size < bytes.size) {
                    val read = input.read(bytes, size, bytes.size - size)
                    if (read < 0) break
                    size += read
                    ruleBytes += read
                }
                size
            }
            if (count != bytes.size) throw IOException("Ignore file changed")
            matcher = matcher.withGitignore(scope.root.relativize(path).toString(), String(bytes, 0, count, Charsets.UTF_8))
        }
        rules[path] = matcher
        return true
    }

    // Do not retain open descriptors between calls. Verify the enumerated prefix before
    // resuming: DirectoryStream does not promise the same order across opens.
    fun enqueueChildren(path: Path, capacity: Int, context: CoroutineContext): Int {
        // A directory needs space for both a child and its own continuation.
        // Park it once and drain the active batch, even if every sibling is a directory.
        if (pending.size >= MAX_PENDING - 1) {
            deferredDirectories.addLast(path)
            return 0
        }
        val position = positions.remove(path)
        val digest = CRC32()
        val children = mutableListOf<Path>()
        Files.newDirectoryStream(path).use { stream ->
            val iterator = stream.iterator()
            fun next(): Path {
                context.ensureActive()
                val child = iterator.next()
                digest.update(child.fileName.toString().toByteArray())
                digest.update(0)
                return child
            }
            if (position != null) {
                repeat(position.count) {
                    if (!iterator.hasNext()) return -1
                    next()
                }
                if (digest.value != position.checksum) return -1
            }
            val available = minOf(capacity, MAX_PENDING - pending.size - 1)
            while (children.size < available && iterator.hasNext()) children.add(next())
            if (iterator.hasNext()) {
                positions[path] = DirectoryPosition((position?.count ?: 0) + children.size, digest.value)
                pending.addLast(path)
            }
        }
        children.sortWith(compareByDescending<Path> { priority(it.fileName.toString()) }.thenByDescending { it.fileName.toString() })
        children.forEach(pending::addLast)
        return children.size
    }

    fun current(context: CoroutineContext): Boolean = try {
        visited.all { (path, stamp) ->
            context.ensureActive()
            path.stamp() == stamp
        }
    } catch (_: IOException) {
        false
    }
}

/** Only random, single-use handles cross the tool boundary. An evicted handle requires a fresh search. */
internal object WorkspaceSearchManager {
    private val sessions = linkedMapOf<String, WorkspaceSearchState>()

    @Synchronized fun save(state: WorkspaceSearchState): String {
        if (sessions.size >= 4) sessions.remove(sessions.keys.first())
        return UUID.randomUUID().toString().also { sessions[it] = state }
    }

    fun resume(handle: String, scope: SearchScope, context: CoroutineContext): WorkspaceSearchState? =
        synchronized(this) { sessions.remove(handle) }?.takeIf { it.scope == scope && it.current(context) }
}
