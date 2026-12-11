package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.ai.transformers.WORKSPACE_PROJECT_ROOT
import heizige.kk.khatkit.app.core.data.ai.transformers.loadWorkspaceInstructions
import heizige.kk.khatkit.app.core.data.ai.transformers.normalizeWorkspacePath
import heizige.kk.khatkit.app.core.data.files.FilesManager
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import kotlin.coroutines.CoroutineContext

private const val DEFAULT_READ_LIMIT = 16 * 1024
private const val MAX_READ_LIMIT = 32 * 1024
private const val MAX_FULL_HASH_BYTES = 8L * 1024 * 1024
private const val MAX_READ_OFFSET = 64L * 1024 * 1024
private const val MAX_PAGE_LIMIT = 100
private const val MAX_SEARCH_SCANNED_ENTRIES = 10_000
private const val MAX_SEARCH_SCANNED_BYTES = 8L * 1024 * 1024
private const val MAX_SEARCH_LINE_CHARS = 4 * 1024
private const val MAX_SEARCH_QUERY_CHARS = 256
private const val MAX_SEARCH_OFFSET = 10_000L
private val READ_IMAGE_EXTENSIONS = setOf(
    "png", "jpg", "jpeg", "gif", "webp", "bmp", "svg", "heic", "heif", "avif", "ico",
)

fun createWorkspaceReadTools(
    workspaceId: String,
    repository: WorkspaceRepository,
    filesManager: FilesManager,
    cwd: String? = null,
    needsApproval: (String) -> Boolean = { false },
): List<Tool> = listOf(
    Tool(
        name = "workspace_read_file",
        description = "Read a Rootfs file at an absolute path, including /workspace, /skills and /upload. " +
            "Text offset/limit are UTF-8 byte counts (default limit 16384, maximum 32768). " +
            "Use next_offset to continue. A full-file SHA-256 is returned for files up to 8 MiB. " +
            "Supported image files are returned as images, up to 8 MiB.",
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("path", stringProperty("Absolute path inside Rootfs"))
                    put("offset", integerProperty("Starting UTF-8 byte offset, default 0", 0, MAX_READ_OFFSET))
                    put("limit", integerProperty("Maximum UTF-8 bytes per page, default 16384", 4, MAX_READ_LIMIT.toLong()))
                },
                required = listOf("path"),
            )
        },
        parallelSafe = true,
        needsApproval = { needsApproval("workspace_read_file") },
        execute = { input ->
            val params = input.jsonObject
            val path = resolveWorkspaceReadPath(params.readString("path") ?: error("path is required")) {
                repository.resolveProjectPath(workspaceId, it)
            }
            val size = repository.rootfsFileSize(workspaceId, path)
            if (path.substringAfterLast('.', "").lowercase() in READ_IMAGE_EXTENSIONS) {
                require(size <= MAX_FULL_HASH_BYTES) { "Image exceeds 8 MiB; use a smaller image" }
                val bytes = boundedImageBytes(size) { repository.exportRootfsFile(workspaceId, path, it) }
                val uris = filesManager.createChatFilesByByteArrays(listOf(bytes))
                listOf(
                    UIMessagePart.Image(uris.first().toString()),
                    UIMessagePart.Text(buildJsonObject {
                        put("path", path)
                        put("file_size", bytes.size)
                        put("sha256", sha256(bytes))
                    }.toString()),
                )
            } else {
                val offset = params.optionalLong("offset", 0, 0, MAX_READ_OFFSET)
                val limit = params.optionalLong("limit", DEFAULT_READ_LIMIT.toLong(), 4, MAX_READ_LIMIT.toLong()).toInt()
                val slice = readWorkspaceFileSlice(size, offset, limit) {
                    repository.exportRootfsFile(workspaceId, path, it)
                }
                val rules = if (path == WORKSPACE_PROJECT_ROOT || path.startsWith("$WORKSPACE_PROJECT_ROOT/")) {
                    repository.loadWorkspaceInstructions(workspaceId, cwd, targetPath = path)
                } else {
                    null
                }
                listOf(UIMessagePart.Text(buildJsonObject {
                    put("path", path)
                    put("offset_unit", "utf8_bytes")
                    put("offset", slice.offset)
                    put("next_offset", slice.nextOffset)
                    put("file_size", slice.fileSize)
                    put("text", slice.text)
                    put("has_more", slice.hasMore)
                    put("truncated", slice.hasMore)
                    put("slice_sha256", slice.sliceSha256)
                    slice.fileSha256?.let { put("sha256", it) }
                    if (slice.fileSha256 == null) put("full_hash_unavailable", "File exceeds 8 MiB; slice_sha256 covers only this page")
                    rules?.let {
                        put("instructions_complete", it.complete)
                        if (it.instructions.isNotEmpty() || it.issues.isNotEmpty()) put("instructions", it.toPrompt())
                    }
                }.toString()))
            }
        },
    ),
    Tool(
        name = "workspace_list_files",
        description = "List files and directories inside /workspace without executing shell commands. " +
            "Results are sorted by name; offset is a zero-based entry index. Follow next_offset for another page.",
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("path", stringProperty("Absolute /workspace directory or path relative to the current directory; default current directory"))
                    put("offset", integerProperty("Entry offset, default 0", 0, MAX_SEARCH_OFFSET))
                    put("limit", integerProperty("Entries per page, default 50", 1, MAX_PAGE_LIMIT.toLong()))
                },
            )
        },
        parallelSafe = true,
        needsApproval = { needsApproval("workspace_list_files") },
        execute = { input ->
            val params = input.jsonObject
            val path = normalizeWorkspacePath(params.readString("path") ?: ".", cwd)
            val file = repository.resolveProjectPath(workspaceId, path)
            val page = withContext(Dispatchers.IO) {
                listWorkspaceFiles(
                    file,
                    params.optionalLong("offset", 0, 0, MAX_SEARCH_OFFSET).toInt(),
                    params.optionalLong("limit", 50, 1, MAX_PAGE_LIMIT.toLong()).toInt(),
                    currentCoroutineContext(),
                )
            }
            listOf(UIMessagePart.Text(buildJsonObject {
                put("path", path)
                put("entries", buildJsonArray {
                    page.entries.forEach { entry ->
                        add(buildJsonObject {
                            put("name", entry.name)
                            put("path", "$path/${entry.name}".replace("//", "/"))
                            put("is_directory", entry.isDirectory)
                            put("is_symlink", entry.isSymlink)
                            put("size_bytes", entry.sizeBytes)
                        })
                    }
                })
                put("has_more", page.hasMore)
                page.nextOffset?.let { put("next_offset", it) }
                put("scan_limit_reached", page.scanLimitReached)
            }.toString()))
        },
    ),
    Tool(
        name = "workspace_search",
        description = "Search UTF-8 text inside /workspace with bounded file traversal and literal text matching. " +
            "Does not follow symlinks or execute shell commands. Optional glob filters paths relative to the search directory. " +
            "offset counts matching lines, not bytes; follow next_offset. scan_limit_reached means results are partial.",
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("query", stringProperty("Literal text to find, 1 to 256 characters"))
                    put("path", stringProperty("Absolute /workspace path or path relative to current directory; default current directory"))
                    put("glob", stringProperty("Optional file glob such as **/*.kt or *.py, relative to path"))
                    put("ignore_case", buildJsonObject { put("type", "boolean"); put("description", "Ignore letter case, default false") })
                    put("offset", integerProperty("Matching-line offset, default 0", 0, MAX_SEARCH_OFFSET))
                    put("limit", integerProperty("Matching lines per page, default 50", 1, MAX_PAGE_LIMIT.toLong()))
                },
                required = listOf("query"),
            )
        },
        parallelSafe = true,
        needsApproval = { needsApproval("workspace_search") },
        execute = { input ->
            val params = input.jsonObject
            val path = normalizeWorkspacePath(params.readString("path") ?: ".", cwd)
            val file = repository.resolveProjectPath(workspaceId, path)
            val query = params.readString("query") ?: error("query is required")
            val page = withContext(Dispatchers.IO) {
                searchWorkspaceFiles(
                    root = file,
                    query = query,
                    glob = params.readString("glob"),
                    ignoreCase = params.readString("ignore_case")?.toBooleanStrictOrNull() ?: false,
                    offset = params.optionalLong("offset", 0, 0, MAX_SEARCH_OFFSET).toInt(),
                    limit = params.optionalLong("limit", 50, 1, MAX_PAGE_LIMIT.toLong()).toInt(),
                    coroutineContext = currentCoroutineContext(),
                )
            }
            listOf(UIMessagePart.Text(buildJsonObject {
                put("path", path)
                put("matches", buildJsonArray {
                    page.matches.forEach { match ->
                        add(buildJsonObject {
                            put("path", if (file.isFile) path else "$path/${match.path}".replace("//", "/"))
                            put("line", match.line)
                            put("text", match.text)
                            put("line_truncated", match.truncated)
                        })
                    }
                })
                put("has_more", page.hasMore)
                page.nextOffset?.let { put("next_offset", it) }
                put("scan_limit_reached", page.scanLimitReached)
                put("scanned_files", page.scannedFiles)
                put("unreadable_files", page.unreadableFiles)
            }.toString()))
        },
    ),
)

internal data class WorkspaceFileSlice(
    val text: String,
    val offset: Long,
    val nextOffset: Long,
    val fileSize: Long,
    val hasMore: Boolean,
    val sliceSha256: String,
    val fileSha256: String?,
)

internal suspend fun readWorkspaceFileSlice(
    fileSize: Long,
    offset: Long,
    limit: Int,
    export: suspend (OutputStream) -> Unit,
): WorkspaceFileSlice {
    require(fileSize >= 0) { "File size is invalid" }
    require(offset in 0..MAX_READ_OFFSET) { "offset exceeds the 64 MiB read range" }
    require(limit in 4..MAX_READ_LIMIT) { "limit must be between 4 and $MAX_READ_LIMIT UTF-8 bytes" }
    require(offset <= fileSize) { "offset exceeds file size" }
    val stream = FileSliceOutputStream(offset, limit, fileSize <= MAX_FULL_HASH_BYTES, currentCoroutineContext())
    var completed = false
    try {
        export(stream)
        completed = true
    } catch (_: FileSliceComplete) {
        // A large file only needs to be streamed as far as the requested page.
    }
    require(!stream.hashWholeFile || completed) { "File grew while reading; read it again before editing" }
    if (completed) require(stream.position == fileSize) { "File changed while reading; read it again before editing" }
    val bytes = stream.slice.toByteArray()
    var start = 0
    if (offset > 0) {
        while (start < bytes.size && bytes[start].toInt() and 0xC0 == 0x80) start++
    }
    var end = bytes.size
    // Do not replace a multibyte character with U+FFFD when the page boundary cuts it.
    if (offset + end < fileSize) {
        while (end > start && !isCompleteUtf8End(bytes, start, end)) end--
    }
    val content = bytes.copyOfRange(start, end)
    val text = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(content)).toString()
    val actualOffset = offset + start
    val nextOffset = offset + end
    return WorkspaceFileSlice(
        text = text,
        offset = actualOffset,
        nextOffset = nextOffset,
        fileSize = fileSize,
        hasMore = nextOffset < fileSize,
        sliceSha256 = sha256(content),
        fileSha256 = if (completed && stream.hashWholeFile) stream.digest.digest().hex() else null,
    )
}

private class FileSliceComplete : RuntimeException(null, null, false, false)

private class FileSliceOutputStream(
    private val offset: Long,
    private val limit: Int,
    val hashWholeFile: Boolean,
    private val coroutineContext: CoroutineContext,
) : OutputStream() {
    var position = 0L
        private set
    val slice = ByteArrayOutputStream(limit)
    val digest: MessageDigest = MessageDigest.getInstance("SHA-256")

    override fun write(value: Int) = write(byteArrayOf(value.toByte()), 0, 1)

    override fun write(bytes: ByteArray, off: Int, len: Int) {
        coroutineContext.ensureActive()
        val scanCap = if (hashWholeFile) MAX_FULL_HASH_BYTES + 1 else offset + limit
        val accepted = minOf(len.toLong(), (scanCap - position).coerceAtLeast(0)).toInt()
        if (hashWholeFile && accepted > 0) digest.update(bytes, off, accepted)
        val start = maxOf(position, offset)
        val end = minOf(position + accepted, offset + limit)
        if (end > start) slice.write(bytes, off + (start - position).toInt(), (end - start).toInt())
        position += accepted
        if (accepted < len || (!hashWholeFile && position >= offset + limit)) throw FileSliceComplete()
    }
}

private fun isCompleteUtf8End(bytes: ByteArray, start: Int, end: Int): Boolean {
    var lead = end - 1
    while (lead >= start && bytes[lead].toInt() and 0xC0 == 0x80) lead--
    if (lead < start) return false
    val first = bytes[lead].toInt() and 0xFF
    val expected = when {
        first and 0x80 == 0 -> 1
        first and 0xE0 == 0xC0 -> 2
        first and 0xF0 == 0xE0 -> 3
        first and 0xF8 == 0xF0 -> 4
        else -> return true // The strict decoder will report malformed input.
    }
    return end - lead >= expected
}

private suspend fun boundedImageBytes(size: Long, export: suspend (OutputStream) -> Unit): ByteArray {
    val coroutineContext = currentCoroutineContext()
    val stream = object : ByteArrayOutputStream(size.toInt()) {
        override fun write(value: Int) {
            coroutineContext.ensureActive()
            require(count.toLong() + 1 <= MAX_FULL_HASH_BYTES) { "Image grew beyond 8 MiB while reading" }
            super.write(value)
        }
        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            coroutineContext.ensureActive()
            require(count.toLong() + length <= MAX_FULL_HASH_BYTES) { "Image grew beyond 8 MiB while reading" }
            super.write(bytes, offset, length)
        }
    }
    export(stream)
    return stream.toByteArray()
}

internal data class WorkspaceListedFile(val name: String, val isDirectory: Boolean, val isSymlink: Boolean, val sizeBytes: Long)
internal data class WorkspaceFilePage(
    val entries: List<WorkspaceListedFile>,
    val hasMore: Boolean,
    val nextOffset: Int?,
    val scanLimitReached: Boolean,
)

internal fun listWorkspaceFiles(
    directory: File,
    offset: Int,
    limit: Int,
    coroutineContext: CoroutineContext,
): WorkspaceFilePage {
    require(directory.isDirectory) { "Path is not a directory" }
    require(offset in 0..MAX_SEARCH_OFFSET && limit in 1..MAX_PAGE_LIMIT) { "Invalid list page" }
    val files = ArrayList<WorkspaceListedFile>()
    var scanLimitReached = false
    var scannedEntries = 0
    Files.newDirectoryStream(directory.toPath()).use { stream ->
        val iterator = stream.iterator()
        while (iterator.hasNext()) {
            coroutineContext.ensureActive()
            if (scannedEntries >= MAX_SEARCH_SCANNED_ENTRIES) {
                scanLimitReached = true
                break
            }
            val path = iterator.next()
            scannedEntries++
            if (path.fileName.toString().startsWith(".l2s.")) continue
            val symlink = Files.isSymbolicLink(path)
            files.add(
                WorkspaceListedFile(
                    path.fileName.toString(),
                    !symlink && Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS),
                    symlink,
                    if (!symlink && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) Files.size(path) else 0,
                ),
            )
        }
    }
    files.sortWith(compareBy<WorkspaceListedFile> { !it.isDirectory }.thenBy { it.name })
    val page = files.drop(offset).take(limit)
    val hasMore = offset + page.size < files.size
    return WorkspaceFilePage(page, hasMore, if (hasMore) offset + page.size else null, scanLimitReached)
}

internal data class WorkspaceTextMatch(val path: String, val line: Int, val text: String, val truncated: Boolean)
internal data class WorkspaceSearchPage(
    val matches: List<WorkspaceTextMatch>,
    val hasMore: Boolean,
    val nextOffset: Int?,
    val scanLimitReached: Boolean,
    val scannedFiles: Int,
    val unreadableFiles: Int,
)

internal fun searchWorkspaceFiles(
    root: File,
    query: String,
    glob: String?,
    ignoreCase: Boolean,
    offset: Int,
    limit: Int,
    coroutineContext: CoroutineContext,
): WorkspaceSearchPage {
    require(query.isNotEmpty() && query.length <= MAX_SEARCH_QUERY_CHARS && '\n' !in query && '\u0000' !in query) {
        "query must be 1 to 256 characters of single-line literal text"
    }
    require(offset in 0..MAX_SEARCH_OFFSET && limit in 1..MAX_PAGE_LIMIT) { "Invalid search page" }
    val matcher = glob?.takeIf { it.isNotBlank() }?.let {
        require(it.length <= 256 && '\u0000' !in it) { "glob is invalid" }
        FileSystems.getDefault().getPathMatcher("glob:$it")
    }
    val shortMatcher = glob?.takeIf { it.startsWith("**/") }
        ?.let { FileSystems.getDefault().getPathMatcher("glob:${it.removePrefix("**/")}") }
    val rootPath = root.canonicalFile.toPath()
    val pending = ArrayDeque<Path>()
    pending.add(rootPath)
    val matches = mutableListOf<WorkspaceTextMatch>()
    var entries = 0
    var scannedFiles = 0
    var unreadableFiles = 0
    var scannedBytes = 0L
    var matchedLines = 0
    var partial = false
    var hasMore = false
    search@ while (pending.isNotEmpty()) {
        coroutineContext.ensureActive()
        if (entries >= MAX_SEARCH_SCANNED_ENTRIES) {
            partial = true
            break
        }
        val path = pending.removeLast()
        entries++
        if (Files.isSymbolicLink(path) || path.fileName?.toString()?.startsWith(".l2s.") == true) continue
        try {
            if (!path.toRealPath().startsWith(rootPath)) {
                unreadableFiles++
                continue
            }
        } catch (_: IOException) {
            unreadableFiles++
            continue
        }
        if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
            if (path != rootPath && path.fileName.toString() in setOf(".git", "node_modules", ".gradle", "build")) continue
            try {
                val children = mutableListOf<Path>()
                Files.newDirectoryStream(path).use { stream ->
                    val iterator = stream.iterator()
                    while (iterator.hasNext()) {
                        coroutineContext.ensureActive()
                        if (children.size + entries + pending.size >= MAX_SEARCH_SCANNED_ENTRIES) {
                            partial = true
                            break
                        }
                        children.add(iterator.next())
                    }
                }
                children.sortByDescending { it.fileName.toString() }
                children.forEach(pending::addLast)
            } catch (_: java.io.IOException) {
                unreadableFiles++
            }
            continue
        }
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) continue
        val relative = if (root.isFile) path.fileName else rootPath.relativize(path)
        if (matcher != null && !matcher.matches(relative) && shortMatcher?.matches(relative) != true) continue
        val length = try {
            Files.size(path)
        } catch (_: java.io.IOException) {
            unreadableFiles++
            continue
        }
        if (length > MAX_SEARCH_SCANNED_BYTES - scannedBytes) {
            partial = true
            continue
        }
        scannedFiles++
        try {
            var lineNumber = 1
            var lineLength = 0
            var binary = false
            val visible = StringBuilder()
            val textMatcher = LiteralLineMatcher(query, ignoreCase)
            var lineMatched = false
            val input = object : FilterInputStream(Files.newInputStream(path, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
                override fun read(): Int {
                    coroutineContext.ensureActive()
                    if (scannedBytes >= MAX_SEARCH_SCANNED_BYTES) throw SearchScanComplete()
                    return super.read().also { if (it >= 0) scannedBytes++ }
                }

                override fun read(bytes: ByteArray, off: Int, len: Int): Int {
                    coroutineContext.ensureActive()
                    val remaining = MAX_SEARCH_SCANNED_BYTES - scannedBytes
                    if (remaining <= 0) throw SearchScanComplete()
                    val read = `in`.read(bytes, off, minOf(len.toLong(), remaining).toInt())
                    if (read > 0) scannedBytes += read
                    return read
                }
            }
            val reader = InputStreamReader(
                input,
                Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT),
            )
            reader.use {
                val chars = CharArray(4096)
                while (true) {
                    coroutineContext.ensureActive()
                    val count = it.read(chars)
                    if (count < 0) break
                    for (index in 0 until count) {
                        val char = chars[index]
                        if (char == '\u0000') {
                            binary = true
                            break
                        }
                        if (char == '\n') {
                            if (lineMatched) {
                                if (matchedLines++ >= offset) {
                                    matches.add(WorkspaceTextMatch(relative.toString().replace(File.separatorChar, '/'), lineNumber, visible.toString().trimEnd('\r'), lineLength > visible.length))
                                    if (matches.size > limit) {
                                        hasMore = true
                                        break
                                    }
                                }
                            }
                            lineNumber++
                            lineLength = 0
                            visible.setLength(0)
                            textMatcher.reset()
                            lineMatched = false
                        } else {
                            lineLength++
                            if (visible.length < MAX_SEARCH_LINE_CHARS) visible.append(char)
                            if (!lineMatched) {
                                lineMatched = textMatcher.accept(char)
                            }
                        }
                    }
                    if (hasMore || binary) break
                }
                if (!binary && !hasMore && lineLength > 0 && lineMatched && matchedLines++ >= offset) {
                    matches.add(WorkspaceTextMatch(relative.toString().replace(File.separatorChar, '/'), lineNumber, visible.toString(), lineLength > visible.length))
                    if (matches.size > limit) hasMore = true
                }
            }
        } catch (_: SearchScanComplete) {
            partial = true
            break@search
        } catch (_: IOException) {
            unreadableFiles++
        }
        if (hasMore) break@search
    }
    return WorkspaceSearchPage(matches.take(limit), hasMore, if (hasMore) offset + limit else null, partial, scannedFiles, unreadableFiles)
}

private class SearchScanComplete : IOException()

/** Linear-time literal matching keeps a long single-line file from multiplying the scan budget. */
private class LiteralLineMatcher(query: String, private val ignoreCase: Boolean) {
    private fun fold(char: Char): Char = if (ignoreCase) char.lowercaseChar() else char
    private val needle = query.map(::fold).toCharArray()
    private val fallback = IntArray(needle.size).also { table ->
        var matched = 0
        for (index in 1 until needle.size) {
            while (matched > 0 && needle[index] != needle[matched]) matched = table[matched - 1]
            if (needle[index] == needle[matched]) matched++
            table[index] = matched
        }
    }
    private var matched = 0

    fun reset() {
        matched = 0
    }

    fun accept(value: Char): Boolean {
        val char = fold(value)
        while (matched > 0 && char != needle[matched]) matched = fallback[matched - 1]
        if (char == needle[matched]) matched++
        if (matched != needle.size) return false
        matched = fallback[matched - 1]
        return true
    }
}

/**
 * Resolve lexical aliases before selecting a Rootfs mount, then apply the same project
 * validation as list/search/write. Rootfs exports also accept non-project mounts.
 */
internal suspend fun resolveWorkspaceReadPath(
    path: String,
    validateProjectPath: suspend (String) -> Unit,
): String {
    require(path.startsWith("/") && path.none { it.code < 32 || it.code == 127 } && '\\' !in path) {
        "path must be an absolute Rootfs path using forward slashes"
    }
    // The legacy Rootfs resolver trims its argument; reject ambiguous filenames.
    require(path == path.trim()) { "Rootfs paths cannot have surrounding whitespace" }
    val segments = mutableListOf<String>()
    path.split('/').forEach { segment ->
        when (segment) {
            "", "." -> Unit
            ".." -> {
                require(segments.isNotEmpty()) { "Path escapes Rootfs" }
                segments.removeAt(segments.lastIndex)
            }
            else -> segments.add(segment)
        }
    }
    val normalized = "/" + segments.joinToString("/")
    if (normalized == WORKSPACE_PROJECT_ROOT || normalized.startsWith("$WORKSPACE_PROJECT_ROOT/")) {
        validateProjectPath(normalizeWorkspacePath(normalized))
    }
    return normalized
}

private fun JsonObject.readString(name: String): String? = this[name]?.jsonPrimitive?.contentOrNull

private fun JsonObject.optionalLong(name: String, default: Long, minimum: Long, maximum: Long): Long {
    val value = this[name] ?: return default
    val number = value.jsonPrimitive.longOrNull ?: error("$name must be an integer")
    require(number in minimum..maximum) { "$name must be between $minimum and $maximum" }
    return number
}

private fun stringProperty(description: String) = buildJsonObject {
    put("type", "string")
    put("description", description)
}

private fun integerProperty(description: String, min: Long, max: Long) = buildJsonObject {
    put("type", "integer")
    put("description", description)
    put("minimum", min)
    put("maximum", max)
}

private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).hex()
private fun ByteArray.hex(): String = joinToString("") { "%02x".format(it.toInt() and 0xff) }
