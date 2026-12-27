package heizige.kk.khatkit.app.feature.orca.data

import heizige.kk.khatkit.app.feature.workspace.helper.cliDisplayQuestion
import java.io.File
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardOpenOption.READ

internal data class CliHistoryTurn(val question: String, val reply: String)

internal data class CliHistoryEntry(
    val cli: OrcaCli,
    val id: String,
    val title: String,
    val updatedAt: Long,
    val turns: List<CliHistoryTurn>,
)

/** A snapshot of native transcripts only. No prompt index, command history or terminal output. */
internal class CliHistoryReader(
    private val linuxDir: File,
    private val filesDir: File,
    private val parse: (String) -> String,
) {
    fun read(
        cli: OrcaCli,
        since: Long = 0L,
        limit: Int = 20,
        sessionId: String? = null,
    ): List<CliHistoryEntry> {
        if (limit <= 0 || sessionId != null && !historyId.matches(sessionId)) return emptyList()
        val scan = CliHistoryScan(since, limit.coerceAtMost(64), sessionId, parse)
        val home = linuxDir.resolve("root")
        return when (cli) {
            OrcaCli.OpenCode -> scan.openCode(home.resolve(".local/share/opencode"))
            OrcaCli.Aider -> {
                val file = filesDir.resolve(".aider.chat.history.md")
                if (!file.direct() || file.lastModified() < since) return emptyList()
                val chunk = scan.load(file, tail = true) ?: return emptyList()
                scan.decode(cli, "", file.lastModified()) { lines(chunk, offsets = true) }
            }
            else -> scan.transcripts(cli, home)
        }
    }
}

internal val historyId = Regex("[a-zA-Z0-9][a-zA-Z0-9._-]{0,191}")
internal const val MESSAGE_LIMIT = 32 * 1024
internal const val RECORD_LIMIT = 256 * 1024
private const val FILE_LIMIT = 2 * 1024 * 1024

/** One budget per call, including failed candidates. Never descend an arbitrary directory tree. */
internal class CliHistoryScan(
    val since: Long, val limit: Int, val sessionId: String?, private val parse: (String) -> String,
) {
    private var remainingPaths = 4096
    private var remainingFiles = 1024
    private var remainingBytes = 16 * 1024 * 1024

    fun accepts(id: String): Boolean = historyId.matches(id) && (sessionId == null || id == sessionId)

    fun decode(cli: OrcaCli, name: String, time: Long, title: String? = null,
               feed: CliArchiveDecoder.() -> Unit): List<CliHistoryEntry> {
        val decoder = CliArchiveDecoder(this, cli, name, time, title, parse)
        decoder.feed()
        return decoder.finish()
    }

    fun children(dir: File): List<File> {
        if (remainingPaths <= 0 || !dir.direct(directory = true)) return emptyList()
        return runCatching {
            Files.newDirectoryStream(dir.toPath()).use { stream ->
                stream.asSequence().take(remainingPaths).map { it.toFile() }.toList().also {
                    remainingPaths -= it.size
                }
            }
        }.getOrDefault(emptyList())
    }

    fun recent(files: List<File>): List<HistoryFile> = files.mapNotNull { file ->
        if (!file.direct()) return@mapNotNull null
        val updatedAt = file.lastModified()
        if (updatedAt < since) null else HistoryFile(file, updatedAt)
    }.sortedWith(
        // A filename is only a lookup hint (Gemini even abbreviates the UUID). Verify the native ID below.
        compareByDescending<HistoryFile> { sessionId != null && sessionId.take(8) in it.file.name }
            .thenByDescending { it.updatedAt }.thenByDescending { it.file.name },
    ).take(96)

    /** JSONL files can be huge. Read a complete-line tail plus the first line for native metadata. */
    fun load(file: File, tail: Boolean = false, maxBytes: Int = FILE_LIMIT): HistoryChunk? {
        if (remainingBytes <= 0 || remainingFiles-- <= 0 || !file.direct()) return null
        return runCatching {
            FileChannel.open(file.toPath(), READ, NOFOLLOW_LINKS).use { channel ->
                val size = channel.size()
                if (size == 0L || !tail && size > maxBytes) return null
                fun read(offset: Long, count: Int): ByteArray {
                    require(count <= remainingBytes)
                    remainingBytes -= count
                    val buf = ByteBuffer.allocate(count)
                    channel.position(offset)
                    while (buf.hasRemaining()) check(channel.read(buf) > 0)
                    return buf.array()
                }
                val offset = (size - maxBytes).coerceAtLeast(0)
                val head = if (offset > 0) {
                    val bytes = read(0, minOf(maxBytes, RECORD_LIMIT))
                    bytes.indexOf(10).takeIf { it >= 0 }?.let { bytes.decodeToString(0, it) }
                } else null
                HistoryChunk(read(offset, (size - offset).toInt()), offset, head)
            }
        }.getOrNull()
    }

    fun transcripts(cli: OrcaCli, home: File): List<CliHistoryEntry> {
        val files = when (cli) {
            OrcaCli.Claude -> children(home.resolve(".claude/projects")).flatMap { children(it) }
                .filter { it.extension == "jsonl" && !it.name.startsWith("agent-") }
            OrcaCli.Codex -> {
                val root = children(home.resolve(".codex/sessions"))
                fun List<File>.dates(width: Int) = filter { it.name.length == width && it.name.all(Char::isDigit) }
                    .sortedByDescending { it.name }
                val dated = root.dates(4).flatMap { year ->
                    children(year).dates(2).flatMap { month ->
                        children(month).dates(2).flatMap { day -> children(day) }
                    }
                }
                (root + dated).filter { it.name.startsWith("rollout-") && it.extension == "jsonl" }
            }
            OrcaCli.Gemini -> children(home.resolve(".gemini/tmp")).flatMap { children(it.resolve("chats")) }
                .filter { it.name.startsWith("session-") && (it.extension == "json" || it.extension == "jsonl") }
            else -> return emptyList()
        }
        return recent(files).asSequence().mapNotNull { (file, time) ->
            val chunk = load(file, tail = file.extension == "jsonl") ?: return@mapNotNull null
            decode(cli, file.nameWithoutExtension, time) {
                if (file.extension == "jsonl") lines(chunk) else document(chunk.bytes.decodeToString())
            }.singleOrNull()
        }.distinctBy { it.id }.take(limit).toList()
    }
}

internal data class HistoryFile(val file: File, val updatedAt: Long)

/** Reject substituted directories as well as a substituted leaf. Recheck just before opening. */
internal fun File.direct(directory: Boolean = false): Boolean = runCatching {
    val path = toPath()
    val expected = if (directory) Files.isDirectory(path, NOFOLLOW_LINKS) else Files.isRegularFile(path, NOFOLLOW_LINKS)
    expected && canonicalFile == absoluteFile
}.getOrDefault(false)

internal class HistoryChunk(val bytes: ByteArray, private val offset: Long, val head: String?) {
    fun lines(consume: (String, Long) -> Unit) {
        var start = 0
        for (i in 0..bytes.size) {
            if (i < bytes.size && bytes[i] != 10.toByte()) continue
            if ((start > 0 || offset == 0L) && i - start <= RECORD_LIMIT) {
                consume(bytes.decodeToString(start, i).removeSuffix("\r"), offset + start)
            }
            start = i + 1
        }
    }
}

/** Each new user message opens a distinct turn, even when its text equals the previous one. */
internal class CliTranscript(var id: String, var title: String? = null) {
    private val turns = ArrayDeque<CliHistoryTurn>()
    private var firstQuestion: String? = null
    val last: CliHistoryTurn? get() = turns.lastOrNull()

    fun ask(text: String) {
        if (text.isBlank()) return
        firstQuestion = firstQuestion ?: cliDisplayQuestion(text).take(96)
        if (turns.size == 40) turns.removeFirst()
        turns.addLast(CliHistoryTurn(text.take(MESSAGE_LIMIT), ""))
    }

    /** Later assistant messages supersede progress narration; blocks within one message stay together. */
    fun answer(text: String) {
        val turn = last ?: return
        turns[turns.lastIndex] = turn.copy(reply = text.take(MESSAGE_LIMIT))
    }

    fun entry(cli: OrcaCli, updatedAt: Long): CliHistoryEntry? {
        if (turns.isEmpty()) return null
        val label = (title?.takeIf { it.isNotBlank() } ?: firstQuestion.orEmpty()).trim().take(96).substringBefore('\n')
        return CliHistoryEntry(cli, id, label, updatedAt, turns.toList())
    }
}
