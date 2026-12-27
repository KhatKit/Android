package heizige.kk.khatkit.app.feature.orca.data

import kotlinx.serialization.json.*
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

internal fun String.historyJson(): JsonObject? {
    if (!trimEnd().endsWith('}')) return null
    return try {
        Json.parseToJsonElement(this) as? JsonObject
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: StackOverflowError) {
        null
    }
}

internal fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
internal fun JsonObject.flag(key: String) = (this[key] as? JsonPrimitive)?.booleanOrNull == true

// Enforce display privacy even when a guest emits a raw injected prompt or hidden context.
private val hiddenBlock = Regex(
    """<(system-reminder|codex_internal_context|session_context|hook_context|goal_context|current_datetime|think|thinking)\b[^>]*>[\s\S]*?(?:</\1>|$)""",
    RegexOption.IGNORE_CASE,
)
private val injected = Regex(
    """^(?:# AGENTS\.md instructions|<INSTRUCTIONS>|<environment_context|<permissions instructions|<turn_aborted|<subagent_notification|<local-command-|<command-|<bash-|<agent-message|<teammate-message|<task-notification|<user-prompt-submit-hook|<mcp-(?:polling|resource)-update|\[Request interrupted|This session is being continued from a previous conversation)""",
    RegexOption.IGNORE_CASE,
)
private val stampFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

/** One file or DB session, one guest stream. No guest-controlled file access or query text. */
internal class CliArchiveDecoder(
    private val scan: CliHistoryScan, private val cli: OrcaCli, name: String,
    private val modified: Long, title: String?, private val parse: (String) -> String,
) {
    private val history = ArrayDeque<CliHistoryEntry>()
    private var chat = CliTranscript(name, title)
    private var started = 0L
    private var excluded = false
    private val rows = mutableListOf<JsonElement>()
    private var size = 0
    private var budget = 16 * 1024 * 1024

    init {
        send { put("begin", true); put("name", name) }
    }

    private fun send(fields: JsonObjectBuilder.() -> Unit) {
        var request = buildJsonObject { put("type", "history"); fields() }.toString()
        repeat(64) {
            val raw = parse(request)
            budget -= raw.length
            check(budget >= 0)
            val response = checkNotNull(raw.historyJson())
            check("__error" !in response && !response.flag("error"))
            for (event in response.getValue("events").jsonArray) reduce(event.jsonObject)
            if (!response.flag("more")) return
            request = """{"type":"history","next":true}"""
        }
        error("Too many history pages")
    }

    private fun reduce(event: JsonObject) {
        if (event.flag("exclude")) excluded = true
        if (excluded) return
        event.str("segment")?.let { id ->
            commit(started)
            chat = CliTranscript(id)
            started = runCatching {
                LocalDateTime.parse(event.str("stamp"), stampFormat).toInstant(ZoneOffset.UTC).toEpochMilli()
            }.getOrDefault(0L).coerceIn(0L, modified)
        }
        event.str("id")?.let { chat.id = it }
        event.str("title")?.let { chat.title = it.take(96) }
        event.str("ask")?.let {
            val question = hiddenBlock.replace(it, "").trim()
            if (!injected.containsMatchIn(question)) chat.ask(question)
        }
        event.str("answer")?.let { chat.answer(hiddenBlock.replace(it, "").trim()) }
    }

    private fun commit(time: Long) {
        if (time < scan.since || !scan.accepts(chat.id)) return
        val entry = chat.entry(cli, time) ?: return
        if (history.size == scan.limit) history.removeFirst()
        history.addLast(entry)
    }

    fun lines(chunk: HistoryChunk, offsets: Boolean = false) {
        if (!offsets) chunk.head?.let { row(JsonPrimitive(it)) }
        chunk.lines { line, offset ->
            row(if (offsets) buildJsonObject { put("line", line); put("offset", offset) } else JsonPrimitive(line))
        }
    }

    fun document(text: String) {
        var start = 0
        while (start < text.length) {
            var end = minOf(start + 65536, text.length)
            if (end < text.length && text[end - 1].isHighSurrogate()) end--
            send { put("chunk", text.substring(start, end)); put("last", end == text.length) }
            start = end
        }
    }

    fun row(value: JsonElement) {
        val bytes = value.toString().toByteArray().size
        require(bytes <= 900_000) // Never attach parts to the previous message after a skipped header.
        if (size + bytes > 96 * 1024 || rows.size >= 256) flush()
        rows.add(value)
        size += bytes
    }

    private fun flush() {
        if (rows.isNotEmpty()) send { put("rows", JsonArray(rows)) }
        rows.clear()
        size = 0
    }

    fun finish(): List<CliHistoryEntry> {
        flush()
        send { put("finish", true) }
        if (excluded) return emptyList()
        commit(modified)
        return history.reversed()
    }
}
