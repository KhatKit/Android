package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.app.feature.chat.data.ProjectResult
import heizige.kk.khatkit.app.feature.chat.data.failProject
import java.io.File
import java.nio.file.Files

private const val MAX_SYMBOL_FILE_BYTES = 256 * 1024L
private const val MAX_SYMBOL_ENTRIES = 20_000
private const val MAX_SYMBOL_FILES = 2_000
private const val MAX_SYMBOL_TOTAL_BYTES = 32 * 1024 * 1024L
private val ignoredSymbolDirectories = setOf(".git", ".gradle", ".idea", ".kotlin", "_build", "build", "node_modules", "target")
private val sourceExtensions = setOf(
    "c", "cc", "cpp", "cs", "dart", "go", "gradle", "h", "hpp", "java", "js", "jsx",
    "kt", "kts", "lua", "mbt", "mjs", "php", "py", "rb", "rs", "scala", "sc", "swift",
    "ts", "tsx",
)
private val symbolDeclarationKeywords = setOf(
    "class", "const", "def", "enum", "fn", "fun", "func", "function", "interface", "let", "macro",
    "object", "struct", "trait", "type", "typealias", "val", "var",
)

private data class ProjectSymbolLocation(val line: Int, val column: Int, val declaration: Boolean)

/** In-memory per-file inverted index. Recheck content, including same-size edits with preserved mtime. */
private object ProjectSymbolIndex {
    private data class Entry(val fingerprint: ByteArray, val tokens: Map<String, List<ProjectSymbolLocation>>, val weight: Int)
    private val entries = LinkedHashMap<String, Entry>(128, .75f, true)
    private var weight = 0

    fun locations(file: File, source: String, query: String): List<ProjectSymbolLocation> {
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(source.toByteArray())
        synchronized(this) {
            val entry = entries[file.path]
            if (entry != null && entry.fingerprint.contentEquals(hash)) return entry.tokens[query].orEmpty()
        }
        val tokens = mutableMapOf<String, MutableList<ProjectSymbolLocation>>()
        var size = 128
        projectTokens(source, file.extension.lowercase()).forEach { (token, location) ->
            if (token.length <= 256) {
                size += 64
                tokens.getOrPut(token) { size += 160 + token.length * 2; mutableListOf() }.add(location)
            }
        }
        synchronized(this) {
            weight -= entries.remove(file.path)?.weight ?: 0
            entries[file.path] = Entry(hash, tokens, size)
            weight += size
            while (entries.size > 2000 || weight > 12 * 1024 * 1024) {
                weight -= entries.remove(entries.keys.first())!!.weight
            }
        }
        return tokens[query].orEmpty()
    }
}

internal fun searchProjectSymbols(
    root: File, relative: String, query: String, definitions: Boolean, limit: Int,
): ProjectResult {
    require(query.length in 1..256 && query.matches(Regex("[\\p{L}_$][\\p{L}\\p{N}_$]*")))
    if (!root.exists()) failProject("NOT_FOUND")
    require(relative.split('/').none { it in ignoredSymbolDirectories })
    val matches = mutableListOf<ProjectResult>()
    var scanned = 0
    var remaining = MAX_SYMBOL_TOTAL_BYTES
    var visited = 0
    var truncated = false
    val files = root.walkTopDown().maxDepth(32)
        .onEnter { it.name !in ignoredSymbolDirectories && !Files.isSymbolicLink(it.toPath()) }
        .onFail { _, _ -> truncated = true }
    for (file in files) {
        if (++visited > MAX_SYMBOL_ENTRIES || scanned >= MAX_SYMBOL_FILES) {
            truncated = true
            break
        }
        if (file.extension.lowercase() !in sourceExtensions || !file.isFile || file.canonicalFile != file) continue
        val size = file.length()
        if (size > MAX_SYMBOL_FILE_BYTES || size > remaining) {
            truncated = true
            continue
        }
        remaining -= size
        val text = try {
            file.readBytes().decodeToString(throwOnInvalidSequence = true)
        } catch (_: java.io.IOException) {
            truncated = true
            continue
        }
        scanned++
        val path = listOf(relative, file.relativeTo(root).invariantSeparatorsPath)
            .filter(String::isNotEmpty).joinToString("/")
        val lines by lazy { text.split('\n') }
        for (hit in ProjectSymbolIndex.locations(file, text, query)) {
            if (hit.declaration != definitions) continue
            val index = hit.line - 1
            matches += mapOf("path" to path, "line" to hit.line, "column" to hit.column,
                "text" to lines[index].take(512),
                "before" to lines.getOrNull(index - 1)?.take(512),
                "after" to lines.getOrNull(index + 1)?.take(512))
            if (matches.size == limit) break
        }
        if (matches.size == limit) {
            truncated = true
            break
        }
    }
    return mapOf("ok" to true, "matches" to matches, "scanned_files" to scanned, "truncated" to truncated)
}

/** Small language-agnostic lexer: skip comments and literals, then identify declarations by keyword. */
private fun projectTokens(source: String, extension: String) = sequence {
    var previous = ""
    var index = 0
    var line = 1
    var lineStart = 0

    fun advance() {
        if (source[index++] == '\n') {
            line++
            lineStart = index
        }
    }
    fun identifierStart(char: Char) = char == '$' || Character.isJavaIdentifierStart(char)
    fun identifierPart(char: Char) = char == '$' || Character.isJavaIdentifierPart(char)

    while (index < source.length) {
        val char = source[index]
        when {
            char == '\n' -> advance()
            char.isWhitespace() -> index++
            char == '/' && source.getOrNull(index + 1) == '/' -> {
                while (index < source.length && source[index] != '\n') index++
            }
            char == '/' && source.getOrNull(index + 1) == '*' -> {
                index += 2
                var depth = 1
                while (index < source.length && depth > 0) {
                    when {
                        source[index] == '/' && source.getOrNull(index + 1) == '*' -> {
                            depth++
                            index += 2
                        }
                        source[index] == '*' && source.getOrNull(index + 1) == '/' -> {
                            depth--
                            index += 2
                        }
                        else -> advance()
                    }
                }
            }
            char == '#' || (extension == "lua" && source.startsWith("--", index)) -> {
                while (index < source.length && source[index] != '\n') index++
            }
            char == '"' || char == '\'' || char == '`' -> {
                val quote = char
                val triple = quote != '`' && source.startsWith("$quote$quote$quote", index)
                // Rust lifetimes ('a) are identifiers, not character literals.
                val lifetime = extension == "rs" && quote == '\'' && source.getOrNull(index + 1)?.let(::identifierStart) == true &&
                    run {
                        var end = index + 2
                        while (end < source.length && identifierPart(source[end])) end++
                        source.getOrNull(end) != '\''
                    }
                if (lifetime) {
                    index++
                } else {
                    repeat(if (triple) 3 else 1) { if (index < source.length) advance() }
                    while (index < source.length) {
                        when {
                            !triple && source[index] == quote -> {
                                advance()
                                break
                            }
                            triple && source.startsWith("$quote$quote$quote", index) -> {
                                repeat(3) { advance() }
                                break
                            }
                            source[index] == '\\' && !triple -> {
                                advance()
                                if (index < source.length) advance()
                            }
                            else -> advance()
                        }
                    }
                }
            }
            identifierStart(char) -> {
                val start = index
                while (index < source.length && identifierPart(source[index])) index++
                val token = source.substring(start, index)
                yield(token to ProjectSymbolLocation(line, start - lineStart + 1, previous in symbolDeclarationKeywords))
                previous = token
            }
            else -> index++
        }
    }
}
