package heizige.kk.khatkit.app.feature.orca.data

import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS

private const val MAX_MESSAGES = 160
private const val MAX_PARTS = 640

internal fun CliHistoryScan.openCode(dir: File): List<CliHistoryEntry> {
    val database = dir.resolve("opencode.db")
    if (!database.direct()) return legacyOpenCode(dir.resolve("storage"))
    // SQLite may also open these filenames. Never let a substituted sidecar escape the workspace.
    for (suffix in listOf("-wal", "-shm", "-journal")) {
        val sidecar = dir.resolve("opencode.db$suffix")
        if (!Files.notExists(sidecar.toPath(), NOFOLLOW_LINKS) && !sidecar.direct()) return emptyList()
    }
    return runCatching {
        val flags = SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
        // Android's default corruption handler can delete the original database, even on a read.
        SQLiteDatabase.openDatabase(database.absolutePath, null, flags, DatabaseErrorHandler { }).use { db ->
            val recent = mutableListOf<CliHistoryEntry>()
            for (version in listOf(2, 1)) {
                val table = if (version == 2) "session_v2" else "session"
                val columns = db.columns(table)
                if (columns.isEmpty()) continue
                val title = if ("title" in columns) "substr(title, 1, 96)" else "NULL"
                val sql = buildString {
                    append("SELECT id, $title, time_updated FROM $table WHERE time_updated >= ? AND length(id) <= 192")
                    if (sessionId != null) append(" AND id = ?")
                    if ("parent_id" in columns) append(" AND parent_id IS NULL")
                    if ("time_archived" in columns) append(" AND time_archived IS NULL")
                    append(" ORDER BY time_updated DESC, id DESC LIMIT ${limit + 12}")
                }
                val args = listOfNotNull(since.toString(), sessionId).toTypedArray()
                val parts = version == 1 || db.columns("session_part").isNotEmpty()
                db.rawQuery(sql, args).use { sessions ->
                    var found = 0
                    while (found < limit && sessions.moveToNext()) {
                        val id = sessions.getString(0) ?: continue
                        if (!accepts(id) || recent.any { it.id == id }) continue
                        val chat = CliTranscript(id, sessions.getString(1))
                        db.readMessages(chat, version, parts)
                        val entry = chat.entry(OrcaCli.OpenCode, sessions.getLong(2)) ?: continue
                        recent += entry
                        found++
                    }
                }
            }
            recent.sortedByDescending { it.updatedAt }.take(limit)
        }
    }.getOrDefault(emptyList())
}

private fun SQLiteDatabase.columns(table: String): Set<String> = rawQuery("PRAGMA table_info($table)", null).use { cursor ->
    buildSet { while (cursor.moveToNext()) add(cursor.getString(1)) }
}

private data class OpenMessage(val id: String, val role: String?, val data: JsonObject?, val parts: MutableList<String> = mutableListOf())

/** No dependency on SQLite JSON1 (not present on every supported Android release). */
private fun SQLiteDatabase.readMessages(chat: CliTranscript, version: Int, readParts: Boolean) {
    val messages = linkedMapOf<String, OpenMessage>()
    val table = if (version == 2) "session_message" else "message"
    val role = if (version == 2) "type" else "NULL"
    val order = if (version == 2) "seq" else "id"
    // Bound each cell in SQL, before Android tries to fit the row into a CursorWindow.
    val data = "CASE WHEN length(CAST(data AS BLOB)) <= $RECORD_LIMIT THEN data END"
    val sql = "SELECT id, $role, $data FROM $table WHERE session_id = ? AND length(id) <= 192 " +
        "ORDER BY time_created DESC, $order DESC LIMIT $MAX_MESSAGES"
    var remaining = 2 * 1024 * 1024
    rawQuery(sql, arrayOf(chat.id)).use { cursor ->
        while (cursor.moveToNext()) {
            val id = cursor.getString(0) ?: continue
            val json = cursor.getString(2)
            remaining -= json?.length ?: 0
            if (remaining < 0) break
            val info = json?.historyJson()
            messages[id] = OpenMessage(id, cursor.getString(1) ?: info?.str("role"), info)
        }
    }
    if (readParts && messages.isNotEmpty()) {
        val partTable = if (version == 2) "session_part" else "part"
        val partOrder = if (version == 2) "ordinal DESC" else "time_created DESC, id DESC"
        val params = messages.keys.joinToString { "?" }
        val parts = "SELECT message_id, $data FROM $partTable WHERE message_id IN ($params) " +
            "ORDER BY $partOrder LIMIT $MAX_PARTS"
        rawQuery(parts, messages.keys.toTypedArray()).use { cursor ->
            while (cursor.moveToNext()) {
                val message = messages[cursor.getString(0)] ?: continue
                val json = cursor.getString(1) ?: continue
                remaining -= json.length
                if (remaining < 0) break
                val part = json.historyJson() ?: continue
                if (part.str("type") != "text") continue
                val text = part.body(message.role == "user")
                if (text.isNotBlank()) message.parts += text
            }
        }
    }
    for (message in messages.values.toList().asReversed()) chat.openMessage(message)
}

private fun CliTranscript.openMessage(message: OpenMessage) {
    val data = message.data ?: return
    val user = message.role == "user"
    if (!user && message.role != "assistant") return
    if (data.flag("summary") || data.flag("synthetic") || data.str("finish") == "tool-calls") return
    val inline = data["content"] ?: data["text"]
    val text = if (message.parts.isEmpty()) inline.body(user) else message.parts.asReversed().joinToString("\n")
    if (text.isBlank()) return
    if (user) ask(text) else answer(text)
}

private fun JsonObject.time(key: String) = (obj("time")?.get(key) as? JsonPrimitive)?.longOrNull

/** Pre-SQLite OpenCode uses storage/{session/<project>,message/<session>,part/<message>}. */
private fun CliHistoryScan.legacyOpenCode(storage: File): List<CliHistoryEntry> {
    fun files(dir: File) = children(dir).filter { it.extension == "json" && historyId.matches(it.nameWithoutExtension) }
    fun json(file: File) = load(file, maxBytes = RECORD_LIMIT)?.bytes?.decodeToString()?.historyJson()
    val sessions = children(storage.resolve("session")).flatMap { files(it) }
    return recent(sessions).asSequence().mapNotNull { (file, modified) ->
        val info = json(file) ?: return@mapNotNull null
        val id = info.str("id") ?: file.nameWithoutExtension
        if (!accepts(id) || info.str("parentID") != null) return@mapNotNull null
        val chat = CliTranscript(id, info.str("title"))
        val messages = files(storage.resolve("message/$id")).sortedByDescending { it.name }.take(MAX_MESSAGES)
            .mapNotNull { msg -> json(msg)?.let { msg.nameWithoutExtension to it } }
            .sortedWith(compareBy({ it.second.time("created") }, { it.first }))
        for ((key, data) in messages) {
            val role = data.str("role")
            val message = OpenMessage(key, role, data)
            if (data["content"] == null && data["text"] == null) {
                for (partFile in files(storage.resolve("part/$key")).sortedByDescending { it.name }.take(64)) {
                    val part = json(partFile) ?: continue
                    if (part.str("type") == "text") {
                        val text = part.body(role == "user")
                        if (text.isNotBlank()) message.parts += text
                    }
                }
            }
            chat.openMessage(message)
        }
        chat.entry(OrcaCli.OpenCode, info.time("updated") ?: modified)?.takeIf { it.updatedAt >= since }
    }.distinctBy { it.id }.take(limit).sortedByDescending { it.updatedAt }.toList()
}
