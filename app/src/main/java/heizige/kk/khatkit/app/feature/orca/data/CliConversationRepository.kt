package heizige.kk.khatkit.app.feature.orca.data

import android.content.Context
import androidx.room.*
import dagger.hilt.android.qualifiers.ApplicationContext
import heizige.kk.khatkit.app.core.data.model.MessageNode
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

@Entity(indices = [Index("workspace", "agent", "nativeId", unique = true)])
internal data class CliThread(
    @PrimaryKey(autoGenerate = true) val thread: Long = 0,
    val workspace: String, val agent: String, val nativeId: String,
    val title: String, val updatedAt: Long,
    val interrupted: Boolean = false,
)

// SQLite CursorWindow may not fit a single long response. Keep UTF-16 pairs together.
@Entity(indices = [Index("thread", "position", "part", unique = true)])
internal data class CliPiece(
    @PrimaryKey(autoGenerate = true) val rowid: Long = 0,
    val thread: Long, val position: Int, val node: String, val part: Int,
    val payload: String, val body: String,
)

@Fts4(contentEntity = CliPiece::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity
internal data class CliText(val body: String)

internal data class CliMatch(val thread: Long, val node: String, val excerpt: String)

@Dao
internal interface CliArchiveDao {
    @Insert suspend fun create(header: CliThread): Long
    @Update suspend fun update(header: CliThread)
    @Insert suspend fun append(rows: List<CliPiece>)
    @Query("SELECT * FROM CliThread WHERE workspace=:workspace AND agent=:agent AND nativeId=:native")
    suspend fun find(workspace: String, agent: String, native: String): CliThread?
    @Query("SELECT * FROM CliThread WHERE workspace=:workspace ORDER BY updatedAt DESC")
    suspend fun list(workspace: String): List<CliThread>
    @Query("SELECT * FROM CliPiece WHERE thread=:thread ORDER BY position, part")
    suspend fun read(thread: Long): List<CliPiece>
    @Query("DELETE FROM CliPiece WHERE thread=:thread AND position>=:position")
    suspend fun trim(thread: Long, position: Int)
    @Query("""SELECT p.thread, p.node, substr(p.body,max(1,instr(lower(p.body),lower(:term))-30),120) AS excerpt
        FROM CliPiece p JOIN CliThread t ON t.thread=p.thread WHERE t.workspace=:workspace AND
        (p.rowid IN (SELECT rowid FROM CliText WHERE CliText MATCH :phrase)
        OR instr(lower(p.body),lower(:term))>0) ORDER BY t.updatedAt DESC,p.position,p.part""")
    suspend fun search(workspace: String, term: String, phrase: String): List<CliMatch>
}

@Database(entities = [CliThread::class, CliPiece::class, CliText::class], version = 1)
internal abstract class CliArchiveDatabase : RoomDatabase() {
    abstract fun archive(): CliArchiveDao
}

internal object CliArchiveCodec {
    private val json = Json { ignoreUnknownKeys = true }
    private fun chunks(text: String): List<String> = buildList {
        var start = 0
        while (start < text.length) {
            var end = minOf(text.length, start + 65536)
            if (end < text.length && text[end - 1].isHighSurrogate()) end--
            add(text.substring(start, end))
            start = end
        }
    }

    fun encode(thread: Long, index: Int, message: MessageNode): List<CliPiece> {
        val data = chunks(json.encodeToString(message))
        val text = chunks(message.currentMessage.toText())
        return List(maxOf(data.size, text.size)) { i ->
            // Search overlap includes matches that straddle two adjacent chunks.
            val body = text.getOrNull(i)?.let { (text.getOrNull(i - 1)?.takeLast(256) ?: "") + it }.orEmpty()
            CliPiece(thread = thread, position = index, node = message.id.toString(), part = i,
                payload = data.getOrNull(i).orEmpty(), body = body)
        }
    }

    fun decode(rows: List<CliPiece>) = rows.groupBy { it.position }.values.map { parts ->
        json.decodeFromString<MessageNode>(parts.joinToString("") { it.payload }).also { message ->
            require(parts.all { it.node == message.id.toString() })
        }
    }
}

/** Local CLI-only history. Reading a transcript never opens stdin or recreates pending requests. */
@Singleton
class CliConversationRepository @Inject constructor(@ApplicationContext context: Context) {
    private val database by lazy {
        Room.databaseBuilder(context, CliArchiveDatabase::class.java, "cli-history.db").build()
    }
    private val dao get() = database.archive()
    internal suspend fun list(workspace: String) = dao.list(workspace)
    internal suspend fun search(workspace: String, input: String): List<CliMatch> {
        val term = input.trim().take(128).replace("\u0000", "")
        if (term.isEmpty()) return emptyList()
        val phrase = term.filter { it.isLetterOrDigit() || it.isWhitespace() }.trim()
        return dao.search(workspace, term, "\"${phrase.ifBlank { "0" }}\"")
            .filter { phrase.isNotBlank() || it.excerpt.contains(term, true) }
            .distinctBy { it.thread to it.node }
    }

    internal suspend fun load(workspace: String, agent: String, native: String) = withContext(Dispatchers.IO) {
        val header = dao.find(workspace, agent, native) ?: return@withContext null
        header to CliArchiveCodec.decode(dao.read(header.thread))
    }

    internal suspend fun save(workspace: String, agent: String, native: String, nodes: List<MessageNode>,
                              from: Int, interrupted: Boolean) = withContext(Dispatchers.IO) {
        database.withTransaction {
            val header = CliThread(workspace = workspace, agent = agent, nativeId = native,
                title = nodes.firstOrNull()?.currentMessage?.toText().orEmpty().take(96),
                updatedAt = System.currentTimeMillis(), interrupted = interrupted)
            val old = dao.find(workspace, agent, native)
            val key = if (old == null) dao.create(header) else {
                dao.update(header.copy(thread = old.thread))
                old.thread
            }
            val start = if (old == null) 0 else from
            dao.trim(key, start)
            for (i in start until nodes.size) dao.append(CliArchiveCodec.encode(key, i, nodes[i]))
        }
    }
}
