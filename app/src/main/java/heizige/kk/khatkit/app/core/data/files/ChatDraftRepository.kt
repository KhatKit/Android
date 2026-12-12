package heizige.kk.khatkit.app.core.data.files

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import heizige.kk.khatkit.app.core.data.model.ChatDraft
import heizige.kk.khatkit.app.core.data.repository.ConversationRepository
import heizige.kk.khatkit.app.core.util.JsonInstant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.uuid.Uuid

/** Draft files are independent of message history and written atomically. */
@Singleton
class ChatDraftRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val filesManager: FilesManager,
    private val conversations: dagger.Lazy<ConversationRepository>,
) {
    private val directory = context.filesDir.resolve("chat_drafts")
    private val mutex = Mutex()
    private val sessions = mutableMapOf<Uuid, Uuid>()
    private val pendingDrafts = mutableMapOf<Uuid, ChatDraft>()
    private val deleted = MutableSharedFlow<Uuid>(extraBufferCapacity = 16)
    val deletedConversations = deleted.asSharedFlow()

    private fun fileOf(id: Uuid) = AtomicFile(directory.resolve("$id.json"))

    data class Session(val token: Uuid, val draft: ChatDraft?)

    suspend fun open(id: Uuid): Session = withContext(Dispatchers.IO) {
        mutex.withLock {
            val token = Uuid.random()
            val persisted = read(fileOf(id))
            synchronized(sessions) {
                val draft = pendingDrafts[id] ?: persisted
                sessions[id] = token
                Session(token, draft)
            }
        }
    }

    /** Publish before dispatching disk IO so an immediately reopened page sees the final input. */
    fun cache(id: Uuid, token: Uuid, draft: ChatDraft) = synchronized(sessions) {
        if (sessions[id] == token) pendingDrafts[id] = draft
    }

    suspend fun save(id: Uuid, token: Uuid, draft: ChatDraft, close: Boolean = false) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val currentDraft = synchronized(sessions) {
                // An old page's queued flush must not overwrite a new page or recreate a deleted draft.
                if (sessions[id] != token) return@withLock
                pendingDrafts[id] ?: draft
            }
            val file = fileOf(id)
            if (currentDraft.isEmpty()) {
                file.delete()
            } else {
                check(directory.isDirectory || directory.mkdirs())
                val stream = file.startWrite()
                try {
                    stream.write(JsonInstant.encodeToString(currentDraft).toByteArray())
                    file.finishWrite(stream)
                } catch (error: Throwable) {
                    file.failWrite(stream)
                    throw error
                }
            }
            if (close) {
                synchronized(sessions) {
                    sessions.remove(id)
                    pendingDrafts.remove(id)
                }
            }
        }
    }

    suspend fun discard(id: Uuid) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val file = fileOf(id)
            val persisted = read(file)
            val draft = synchronized(sessions) {
                val current = pendingDrafts[id] ?: persisted
                sessions.remove(id)
                pendingDrafts.remove(id)
                current
            }
            deleteOwnedFiles(draft)
            file.delete()
        }
        deleted.emit(id)
    }

    suspend fun pruneUnsaved(isPersisted: suspend (Uuid) -> Boolean) = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        directory.listFiles { file -> file.extension == "json" }.orEmpty().forEach { candidate ->
            val id = Uuid.parseOrNull(candidate.nameWithoutExtension) ?: return@forEach
            mutex.withLock {
                val active = synchronized(sessions) { id in sessions }
                if (!active && candidate.lastModified() < cutoff && !isPersisted(id)) {
                    val file = fileOf(id)
                    deleteOwnedFiles(read(file))
                    file.delete()
                }
            }
        }
    }

    private suspend fun deleteOwnedFiles(draft: ChatDraft?) {
        val unused = draft?.ownedFileUrls().orEmpty().filterNot {
            conversations.get().hasFileReference(it)
        }
        filesManager.deleteChatFiles(unused.map(String::toUri))
    }

    private fun read(file: AtomicFile): ChatDraft? = runCatching {
        file.openRead().bufferedReader().use { JsonInstant.decodeFromString<ChatDraft>(it.readText()) }
    }.onFailure {
        if (it !is java.io.FileNotFoundException) Log.w("ChatDraftRepository", "Cannot read ${file.baseFile.name}", it)
    }.getOrNull()
}
