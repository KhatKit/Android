package heizige.kk.khatkit.app.feature.orca.data

import java.io.File
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private const val HEADER = "# aider chat started"
private val startedAt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
private val fenceStart = Regex("""^ {0,3}(`{3,}|~{3,})""")

internal fun CliHistoryScan.aider(file: File): List<CliHistoryEntry> {
    if (!file.direct() || file.lastModified() < since) return emptyList()
    val modified = file.lastModified()
    val chunk = load(file, tail = true) ?: return emptyList()
    val history = ArrayDeque<CliHistoryEntry>()
    var chat: CliTranscript? = null
    var started = 0L
    val prompt = StringBuilder()
    val answer = StringBuilder()
    var multiline = false
    var fence: String? = null

    fun finishTurn() {
        val question = prompt.toString().trim()
        if (question.isNotEmpty() && question != "<blank>" && !question.startsWith('/')) {
            chat?.ask(question)
            chat?.answer(answer.toString().visibleText(false))
        }
        prompt.clear()
        answer.clear()
        multiline = false
    }

    fun finishSession(updated: Long) {
        finishTurn()
        if (updated < since) return
        val entry = chat?.entry(OrcaCli.Aider, updated) ?: return
        if (history.size == limit) history.removeFirst()
        history.addLast(entry)
    }

    chunk.lines { line, offset ->
        val marker = fenceStart.find(line)?.groupValues?.get(1)
        val active = fence
        when {
            active != null -> if (marker?.startsWith(active) == true && line.trim() == marker) fence = null
            marker != null -> fence = marker
            line.startsWith(HEADER) -> {
                // Byte offsets distinguish starts within the same second and remain stable after appends.
                finishSession(started)
                val stamp = line.removePrefix(HEADER).trim().removePrefix("at ")
                started = runCatching { LocalDateTime.parse(stamp, startedAt).toInstant(ZoneOffset.UTC).toEpochMilli() }
                    .getOrDefault(0L).coerceIn(0L, modified)
                val id = "aider-$offset"
                chat = if (accepts(id)) CliTranscript(id) else null
                return@lines
            }
            line.startsWith("#### ") -> {
                if (!multiline) finishTurn()
                if (prompt.length < MESSAGE_LIMIT) prompt.appendLine(line.substring(5).removeSuffix("  "))
                multiline = true
                return@lines
            }
            line.startsWith('>') -> {
                multiline = false
                return@lines
            }
        }
        multiline = false
        if (prompt.isNotEmpty() && answer.length < MESSAGE_LIMIT) answer.appendLine(line)
    }
    // Only the last segment can inherit the file mtime; appends must not reactivate old chats.
    finishSession(modified)
    return history.reversed()
}
