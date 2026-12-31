package heizige.kk.khatkit.app.core.data.db.fts

import android.util.Log
import androidx.room.withTransaction
import heizige.kk.khatkit.app.core.data.db.createMessageFtsTable
import heizige.kk.khatkit.app.core.util.replaceLoneSurrogates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.db.AppDatabase
import heizige.kk.khatkit.app.core.data.model.Conversation
import java.time.Instant

data class MessageSearchResult(
    val nodeId: String,
    val messageId: String,
    val conversationId: String,
    val title: String,
    val updateAt: Instant,
    val snippet: String,
    val snippetHasFtsMarkers: Boolean = true,
)

enum class MessageSearchSort(val orderBy: String) {
    RELEVANCE("rank, update_at DESC"),
    NEWEST_FIRST("update_at DESC, rank"),
    OLDEST_FIRST("update_at ASC, rank"),
}

class MessageFtsManager(private val database: AppDatabase) {

    private val db get() = database.openHelper.writableDatabase

    suspend fun indexConversation(conversation: Conversation) = database.withTransaction {
        val conversationId = conversation.id.toString()
        db.execSQL("DELETE FROM message_fts WHERE conversation_id = ?", arrayOf(conversationId))
        conversation.messageNodes.forEach { node ->
            node.messages.forEach { message ->
                val text = message.extractFtsText()
                if (text.isNotBlank()) {
                    db.execSQL(
                        "INSERT INTO message_fts(text, node_id, message_id, conversation_id, title, update_at) VALUES (?, ?, ?, ?, ?, ?)",
                        arrayOf(
                            text,
                            node.id.toString(),
                            message.id.toString(),
                            conversationId,
                            conversation.title,
                            conversation.updateAt.toEpochMilli().toString(),
                        )
                    )
                }
            }
        }
    }

    suspend fun deleteConversation(conversationId: String) = withContext(Dispatchers.IO) {
        db.execSQL("DELETE FROM message_fts WHERE conversation_id = ?", arrayOf(conversationId))
    }

    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        db.execSQL("DELETE FROM message_fts")
    }

    /**
     * 索引操作抛出 SQLITE_CORRUPT 后调用。FTS5 的倒排索引和内容对不上时也会报这个错（SQLITE_CORRUPT_VTAB），
     * 此时主库本身是好的，丢掉索引表重建即可。先跑 quick_check：只有它报的问题全都出在 message_fts 上
     * （FTS5 会在 quick_check 里报 "malformed inverted index for FTS5 table main.message_fts"）才动手删表，返回 true。
     * 报了别的问题或检查本身出错，说明是真正的库文件损坏，返回 false，不做任何写入，交给调用方抛出。
     * 删表后索引是空的，调用方需要重新索引全部会话。
     */
    suspend fun resetIfOnlyIndexCorrupt(): Boolean = withContext(Dispatchers.IO) {
        val problems = runCatching {
            db.query("PRAGMA quick_check").use { cursor ->
                buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
        }.onFailure {
            Log.e("MessageFtsManager", "resetIfOnlyIndexCorrupt: quick_check failed", it)
        }.getOrNull() ?: return@withContext false
        val onlyIndexBroken = problems.isNotEmpty() &&
            problems.all { it == "ok" || it.endsWith("FTS5 table main.message_fts") }
        if (!onlyIndexBroken) {
            Log.e("MessageFtsManager", "resetIfOnlyIndexCorrupt: database itself is corrupt, quick_check = $problems")
            return@withContext false
        }
        database.withTransaction {
            db.execSQL("DROP TABLE IF EXISTS message_fts")
            createMessageFtsTable(db)
        }
        Log.w("MessageFtsManager", "resetIfOnlyIndexCorrupt: message index dropped and recreated")
        true
    }

    suspend fun search(
        keyword: String,
        sort: MessageSearchSort = MessageSearchSort.RELEVANCE,
        assistantId: String? = null,
        mode: MessageSearchMode = MessageSearchMode.KEYWORDS,
    ): List<MessageSearchResult> = withContext(Dispatchers.IO) {
        if (mode != MessageSearchMode.KEYWORDS) {
            val query = MessageTextQuery.compile(keyword, mode) ?: return@withContext emptyList()
            val matches = mutableListOf<MessageSearchResult>()
            val filter = if (assistantId == null) "" else "WHERE c.assistant_id = ?"
            val args = if (assistantId == null) emptyArray<String>() else arrayOf(assistantId)
            val direction = if (sort == MessageSearchSort.OLDEST_FIRST) "ASC" else "DESC"
            db.query(
                """
                    SELECT f.node_id, f.message_id, f.conversation_id, c.title, f.update_at, f.text
                    FROM message_fts AS f JOIN conversationentity AS c ON c.id = f.conversation_id
                    $filter ORDER BY f.update_at $direction, f.rowid $direction
                """.trimIndent(), args,
            ).use { cursor ->
                while (matches.size < 50 && cursor.moveToNext()) {
                    ensureActive()
                    val text = cursor.getString(5)
                    val match = query.find(text) ?: continue
                    matches.add(MessageSearchResult(
                        cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getString(3),
                        Instant.ofEpochMilli(cursor.getLong(4)), messageTextSnippet(text, match), snippetHasFtsMarkers = false,
                    ))
                }
            }
            return@withContext matches
        }
        val results = mutableListOf<MessageSearchResult>()
        val matchQuery = buildFtsMatchQuery(keyword, ::simpleQuery) ?: return@withContext results
        val assistantFilter = if (assistantId != null) {
            """
            AND EXISTS (
                SELECT 1 FROM conversationentity AS conversation
                WHERE conversation.id = message_fts.conversation_id
                  AND conversation.assistant_id = ?
            )
            """.trimIndent()
        } else {
            ""
        }
        val cursor = db.query(
            """
            SELECT node_id, message_id, conversation_id, title, update_at,
                   simple_snippet(message_fts, 0, '[', ']', '...', 30) AS snippet
            FROM message_fts
            WHERE text MATCH ?
            $assistantFilter
            ORDER BY ${sort.orderBy}
            LIMIT 50
            """.trimIndent(),
            if (assistantId != null) arrayOf(matchQuery, assistantId) else arrayOf(matchQuery)
        )
        cursor.use {
            while (it.moveToNext()) {
                results.add(
                    MessageSearchResult(
                        nodeId = it.getString(0),
                        messageId = it.getString(1),
                        conversationId = it.getString(2),
                        title = it.getString(3),
                        updateAt = Instant.ofEpochMilli(it.getLong(4)),
                        snippet = it.getString(5),
                    )
                )
            }
        }
        results
    }

    // simple 扩展生成的查询，带拼音展开和前缀匹配
    private fun simpleQuery(text: String): String =
        db.query(
            "SELECT simple_query(?)",
            arrayOf(text)
        ).use { if (it.moveToFirst()) it.getString(0).orEmpty() else "" }
}

private val QUERY_RUN = Regex("[A-Za-z0-9]+|[^\\sA-Za-z0-9]+")

// 中文片段各字之间最多允许夹几个额外的字（如标点、"的"），再大容易误命中
private const val CJK_NEAR_SLACK = 2

/**
 * 把搜索词拼成 FTS5 查询，各段之间用 AND 连接：
 * 英文和数字交给 [asciiQuery]（simple_query，支持拼音和前缀匹配）；
 * 索引按单字切分中文，所以中文等其他字符的连续片段拆成单字，用 NEAR 要求它们挨得足够近，
 * 效果接近按词匹配，又不需要 jieba 词典。
 * 没有可搜索的内容时返回 null。
 */
internal fun buildFtsMatchQuery(keyword: String, asciiQuery: (String) -> String): String? {
    val terms = QUERY_RUN.findAll(keyword).mapNotNull { match ->
        val text = match.value
        val term = if (text.first().isAsciiLetterOrDigit()) asciiQuery(text) else nearQuery(text)
        term.takeIf { it.isNotBlank() }
    }.toList()
    return terms.takeIf { it.isNotEmpty() }?.joinToString(" AND ")
}

private fun nearQuery(text: String): String {
    val quote = 34.toChar()
    val chars = text.codePoints().toArray().map { cp ->
        val raw = String(Character.toChars(cp))
        val escaped = raw.replace(quote.toString(), quote.toString() + quote)
        quote + escaped + quote
    }
    if (chars.size == 1) return chars.single()
    val near = "NEAR(" + chars.joinToString(" ") + ", " + (chars.size - 2 + CJK_NEAR_SLACK) + ")"
    return near
}

private fun Char.isAsciiLetterOrDigit(): Boolean = this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'

private fun UIMessage.extractFtsText(): String =
    parts.filterIsInstance<UIMessagePart.Text>()
        .joinToString("\n") { it.text }
        .take(10_000)
        .replaceLoneSurrogates()
