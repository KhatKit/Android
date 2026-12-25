package heizige.kk.khatkit.app.feature.orca.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

internal fun String.historyJson(): JsonObject? {
    // A live writer can leave an incomplete last record. Don't lose earlier complete records.
    if (!trimEnd().endsWith('}')) return null
    return try {
        Json.parseToJsonElement(this) as? JsonObject
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: StackOverflowError) {
        null // Pathological nesting in a damaged record.
    }
}

internal fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
internal fun JsonObject.flag(key: String) = (this[key] as? JsonPrimitive)?.booleanOrNull == true
private fun JsonObject.items(key: String) = (this[key] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()

private val hiddenBlock = Regex(
    """<(system-reminder|codex_internal_context|session_context|hook_context|goal_context|current_datetime|think|thinking)\b[^>]*>[\s\S]*?(?:</\1>|$)""",
    RegexOption.IGNORE_CASE,
)
private val injected = Regex(
    """^(?:# AGENTS\.md instructions|<INSTRUCTIONS>|<environment_context|<permissions instructions|<turn_aborted|<subagent_notification|<local-command-|<command-|<bash-|<agent-message|<teammate-message|<task-notification|<user-prompt-submit-hook|<mcp-(?:polling|resource)-update|\[Request interrupted|This session is being continued from a previous conversation)""",
    RegexOption.IGNORE_CASE,
)

internal fun String.visibleText(user: Boolean): String {
    val text = if ('<' in this) hiddenBlock.replace(this, "").trim() else trim()
    if (!user) return text
    return if (injected.containsMatchIn(text)) "" else text
}

/** Allow only text parts. Never stringify an unknown object or recurse through tool results. */
internal fun JsonElement?.body(user: Boolean): String {
    fun part(value: JsonElement?): String? = when (value) {
        is JsonPrimitive -> value.takeIf { it.isString }?.content
        is JsonObject -> when {
            value.flag("synthetic") || value.flag("ignored") || value.flag("thought") -> null
            value.str("type") in listOf(null, "text", "Text", if (user) "input_text" else "output_text") -> value.str("text")
            else -> null
        }
        else -> null
    }
    val parts = if (this is JsonArray) this else listOf(this)
    return parts.asSequence().mapNotNull(::part).map { it.visibleText(user) }.filter { it.isNotBlank() }
        .joinToString("\n").take(MESSAGE_LIMIT)
}

internal fun HistoryChunk.claude(fileId: String): CliTranscript {
    val chat = CliTranscript(fileId)
    var lastUserId: String? = null
    lines { line, _ ->
        val row = line.historyJson() ?: return@lines
        if (row.flag("isMeta") || row.flag("isSidechain") || row.flag("isCompactSummary") || row.flag("isApiErrorMessage")) return@lines
        row.str("sessionId")?.let { chat.id = it }
        when (val type = row.str("type")) {
            "custom-title" -> chat.title = row.str("customTitle")
            "ai-title" -> if (chat.title == null) chat.title = row.str("aiTitle")
            "user", "assistant" -> {
                val msg = row.obj("message") ?: return@lines
                if (msg.str("role")?.let { it != type } == true || msg.str("model") == "<synthetic>") return@lines
                val parts = msg.items("content")
                if (type == "user") {
                    if (row["toolUseResult"] != null || parts.any { it.str("type") == "tool_result" }) return@lines
                    val uuid = row.str("uuid")
                    if (uuid != null && uuid == lastUserId) return@lines
                    val text = msg["content"].body(true)
                    if (text.isNotEmpty()) {
                        lastUserId = uuid
                        chat.ask(text)
                    }
                } else if (msg.str("stop_reason") == "tool_use" || parts.any { it.str("type") == "tool_use" }) {
                    chat.answer("")
                } else {
                    val text = msg["content"].body(false)
                    if (text.isNotEmpty()) chat.answer(text)
                }
            }
        }
    }
    return chat
}

private val rolloutName = Regex("""^rollout-(?:\d{4}-\d\d-\d\dT\d\d-\d\d-\d\d-)?""")

internal fun HistoryChunk.codex(fileId: String): CliTranscript? {
    val chat = CliTranscript(fileId.replaceFirst(rolloutName, ""))
    var metadata: JsonObject? = null
    var userSource: String? = null
    fun consume(row: JsonObject) {
        val payload = row.obj("payload") ?: return
        val source = row.str("type") ?: return
        if (source == "session_meta" && metadata == null) {
            metadata = payload
            payload.str("id")?.let { chat.id = it }
            return
        }
        val message = when (source) {
            "response_item" -> {
                if (payload.str("type") != "message") return
                payload
            }
            "event_msg" -> if (payload.str("type") == "item_completed") payload.obj("item") ?: return else payload
            else -> return
        }
        val user = when (message.str("type")) {
            "user_message", "UserMessage" -> true
            "agent_message", "AgentMessage" -> false
            "message" -> when (message.str("role")) {
                "user" -> true
                "assistant" -> false
                else -> return
            }
            else -> return
        }
        if (!user && message.str("phase")?.let { it != "final_answer" } == true) return
        var text = (message["content"] ?: message["message"]).body(user)
        if (user && (text.startsWith('#') || text.startsWith('<'))) {
            text = text.substringAfterLast("\n## My request for Codex:\n").substringAfterLast("\n## My request:\n").trim()
        }
        if (text.isBlank()) return
        if (user) {
            // A rollout commonly writes each prompt twice, once in each representation (in either order).
            val last = chat.last
            if (userSource != null && userSource != source && last?.question == text && last.reply.isEmpty()) {
                userSource = null
            } else {
                chat.ask(text)
                userSource = source
            }
        } else chat.answer(text)
    }
    head?.historyJson()?.let(::consume)
    lines { line, _ -> line.historyJson()?.let(::consume) }
    val origin = metadata?.str("source") ?: metadata?.obj("source")?.keys?.singleOrNull()
    val thread = metadata?.str("thread_source") ?: metadata?.str("threadSource")
    if (origin == "subagent" || origin == "internal" || thread in setOf("subagent", "guardian_review", "memory_consolidation")) return null
    return chat
}

internal fun HistoryChunk.gemini(jsonLines: Boolean): CliTranscript? {
    val chat = CliTranscript("")
    // JSONL appends the same id as a tool call / message progresses; keep its original position.
    val messages = linkedMapOf<String, Pair<Boolean, String>>()
    var subagent = false
    var serial = 0
    fun message(record: JsonObject) {
        val id = record.str("id") ?: "#${serial++}"
        val user = when (record.str("type")) {
            "user" -> true
            "gemini" -> false
            else -> messages[id]?.first ?: return
        }
        val content = record["displayContent"] ?: record["content"] ?: return
        val text = content.body(user)
        if (user && (text.startsWith('/') || text.startsWith('?'))) return
        messages[id] = user to text
        if (messages.size > 256) messages.remove(messages.keys.first())
    }
    fun consume(row: JsonObject) {
        val data = row.obj("\$set") ?: row
        data.str("sessionId")?.let { chat.id = it }
        if (data.str("kind") == "subagent") subagent = true
        if (data["messages"] is JsonArray) {
            messages.clear()
            data.items("messages").forEach(::message)
        } else if (data.str("type") != null) message(data)
        row.obj("\$patch")?.let { patch ->
            message(patch)
            patch.items("updates").forEach(::message)
            (patch["removeIds"] as? JsonArray)?.forEach { messages.remove((it as? JsonPrimitive)?.content) }
        }
        row.str("\$rewindTo")?.let { id ->
            if (id !in messages) messages.clear() else messages.keys.dropWhile { it != id }.forEach(messages::remove)
        }
    }
    if (jsonLines) {
        head?.historyJson()?.let(::consume)
        lines { line, _ -> line.historyJson()?.let(::consume) }
    } else bytes.decodeToString().historyJson()?.let(::consume)
    if (subagent || chat.id.isBlank()) return null
    for ((user, text) in messages.values) {
        if (text.isBlank()) continue
        if (user) chat.ask(text) else chat.answer(text)
    }
    return chat
}
