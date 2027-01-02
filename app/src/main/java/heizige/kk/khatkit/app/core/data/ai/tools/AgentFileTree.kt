package heizige.kk.khatkit.app.core.data.ai.tools

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.IOException
import java.util.UUID
import kotlin.uuid.Uuid

internal data class TreeEntry(val id: String, val name: String, val directory: Boolean, val size: Long?)

/** Document IDs are internal. The model can only address children returned by a parent query. */
internal interface AgentFileTree {
    val root: TreeEntry
    fun children(parent: TreeEntry, limit: Int): List<TreeEntry>
    fun read(file: TreeEntry): ByteArray
    fun stage(parent: TreeEntry, name: String, bytes: ByteArray): TreeEntry
    fun rename(file: TreeEntry, name: String): TreeEntry
    fun discardStage(file: TreeEntry)
}

internal const val TREE_FILE_LIMIT = 8 * 1024 * 1024

internal data class FolderGrant(val token: String, val label: String)

/** One local, revocable directory per assistant. Never turn a tree URI into a raw storage path. */
internal class AgentFolder(context: Context, id: Uuid) {
    private val resolver = context.contentResolver
    private val store = context.getSharedPreferences("agent_device_policy", Context.MODE_PRIVATE)
    private val key = "tree:$id"
    private val revisionKey = "revision:$id"
    private val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    private val uri get() = store.getString(key, null)?.let(Uri::parse)

    fun grant(): FolderGrant? {
        val selected = uri ?: return null
        val token = store.getString("$key:token", null) ?: return null
        return FolderGrant(token, DocumentsContract.getTreeDocumentId(selected))
    }

    fun persisted(): FolderGrant? = grant()?.takeIf {
        val selected = uri
        resolver.persistedUriPermissions.any { permission ->
            permission.uri == selected && permission.isReadPermission && permission.isWritePermission
        }
    }

    fun select(selected: Uri) {
        require(selected.scheme == ContentResolver.SCHEME_CONTENT &&
            selected.authority == "com.android.externalstorage.documents" && DocumentsContract.isTreeUri(selected))
        require(validTreeRoot(DocumentsContract.getTreeDocumentId(selected)))
        val old = uri
        resolver.takePersistableUriPermission(selected, flags)
        store.edit().putString(key, selected.toString()).putString("$key:token", UUID.randomUUID().toString())
            .putString(revisionKey, UUID.randomUUID().toString()).apply()
        if (old != null && old != selected) releaseUnused(old)
    }

    fun revoke() {
        val old = uri ?: return
        store.edit().remove(key).remove("$key:token").putString(revisionKey, UUID.randomUUID().toString()).apply()
        releaseUnused(old)
    }

    private fun releaseUnused(old: Uri) {
        if (store.all.values.none { it == old.toString() }) {
            runCatching { resolver.releasePersistableUriPermission(old, flags) }
        }
    }

    fun open(expected: FolderGrant): AgentFileTree {
        val selected = uri ?: throw SecurityException()
        fun verify() {
            if (grant() != expected || resolver.persistedUriPermissions.none {
                    it.uri == selected && it.isReadPermission && it.isWritePermission
                }) throw SecurityException()
        }
        verify()
        return StorageDocumentTree(resolver, selected, ::verify)
    }
}

internal fun validTreeName(name: String) = name.isNotBlank() && name != "." && name != ".." &&
    name.none { it == '/' || it == '\\' || it.isISOControl() }

internal fun validTreeRoot(id: String): Boolean {
    val volume = id.substringBefore(':', "")
    val parts = id.substringAfter(':', "").split('/')
    return validTreeName(volume) && parts.all(::validTreeName) && !parts.first().equals("android", true)
}

private class StorageDocumentTree(
    private val resolver: ContentResolver,
    private val tree: Uri,
    private val verify: () -> Unit,
) : AgentFileTree {
    override val root = TreeEntry(DocumentsContract.getTreeDocumentId(tree), "", true, null)
    private fun uri(entry: TreeEntry): Uri {
        verify()
        require(entry == root || entry.id.startsWith("${root.id}/"))
        return DocumentsContract.buildDocumentUriUsingTree(tree, entry.id)
    }

    override fun children(parent: TreeEntry, limit: Int): List<TreeEntry> {
        require(parent.directory)
        uri(parent)
        val listing = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent.id)
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE)
        return resolver.query(listing, columns, null, null, null)?.use { cursor ->
            if (cursor.extras.getBoolean(DocumentsContract.EXTRA_LOADING)) throw IOException("loading")
            buildList {
                var count = 0
                while (cursor.moveToNext()) {
                    if (++count > limit) break
                    val name = cursor.getString(1) ?: continue
                    val id = cursor.getString(0)
                    if (!validTreeName(name) || id != "${parent.id}/$name") throw TreeFailure("INVALID_DOCUMENT")
                    add(TreeEntry(id, name, cursor.getString(2) == Document.MIME_TYPE_DIR,
                        if (cursor.isNull(3)) null else cursor.getLong(3)))
                }
            }
        } ?: throw IOException("listing unavailable")
    }

    override fun read(file: TreeEntry): ByteArray {
        require(!file.directory)
        if ((file.size ?: 0L) > TREE_FILE_LIMIT) throw TreeFailure("FILE_TOO_LARGE")
        return resolver.openInputStream(uri(file))?.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16384)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (output.size() + count > TREE_FILE_LIMIT) throw TreeFailure("FILE_TOO_LARGE")
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        } ?: throw IOException("read unavailable")
    }

    override fun stage(parent: TreeEntry, name: String, bytes: ByteArray): TreeEntry {
        val created = DocumentsContract.createDocument(resolver, uri(parent), "application/octet-stream", name)
            ?: throw IOException("create failed")
        val id = DocumentsContract.getDocumentId(created)
        if (id != "${parent.id}/$name") throw TreeFailure("UNEXPECTED_DOCUMENT")
        val stage = TreeEntry(id, name, false, bytes.size.toLong())
        try {
            resolver.openOutputStream(uri(stage), "wt")?.use { it.write(bytes) } ?: throw IOException("write failed")
            return stage
        } catch (error: Exception) {
            runCatching { discardStage(stage) }
            throw error
        }
    }

    override fun rename(file: TreeEntry, name: String): TreeEntry {
        require(!file.directory && validTreeName(name))
        val result = DocumentsContract.renameDocument(resolver, uri(file), name) ?: throw IOException("rename failed")
        val id = DocumentsContract.getDocumentId(result)
        if (id != "${file.id.substringBeforeLast('/')}/$name") throw TreeFailure("UNEXPECTED_DOCUMENT")
        return file.copy(id = id, name = name)
    }

    override fun discardStage(file: TreeEntry) {
        require(file.name.startsWith("KhatKit-stage-"))
        DocumentsContract.deleteDocument(resolver, uri(file))
    }
}
