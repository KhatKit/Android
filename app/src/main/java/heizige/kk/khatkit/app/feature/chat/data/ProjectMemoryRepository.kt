package heizige.kk.khatkit.app.feature.chat.data

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.Normalizer
import java.security.MessageDigest
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Project conventions survive tasks, but never enter global memory, embeddings or card storage. */
internal class ProjectMemoryRepository(private val directory: File) {
    @Serializable
    private data class Note(val key: String, val value: String, val source: String?, val memory_id: String, val revision: Int)

    private fun file(binding: CodingRunBinding): File {
        val scope = Json.encodeToString(listOf(binding.workspaceId, binding.projectRoot, binding.assistantId))
        val digest = MessageDigest.getInstance("SHA-256").digest(scope.toByteArray()).toHexString()
        return File(directory, "$digest.json")
    }

    private fun load(file: File): List<Note> {
        require(file.absoluteFile == file.canonicalFile && !Files.isSymbolicLink(file.toPath()))
        return if (file.exists()) Json.decodeFromString(file.readText()) else emptyList()
    }

    @Synchronized
    fun list(binding: CodingRunBinding): List<ProjectResult> = load(file(binding)).map {
        mapOf("key" to it.key, "value" to it.value, "source" to it.source,
            "memory_id" to it.memory_id, "revision" to it.revision)
    }

    fun request(binding: CodingRunBinding, request: ProjectResult, confirm: (String) -> Boolean): ProjectResult {
        val action = request.getOrDefault("action", "save")
        if (action == "list") {
            require(request.keys == setOf("action"))
            return mapOf("ok" to true, "memories" to list(binding))
        }
        require(action == "save" || action == "delete")
        val delete = action == "delete"
        val limits = if (delete) mapOf("key" to 128) else mapOf("key" to 128, "value" to 1024, "source" to 256)
        request.filterKeys { it != "action" }.forEach { (key, text) ->
            require(key in limits && text is String && text.isNotBlank() &&
                text.none { it.isISOControl() || it in "\u2028\u2029" })
            if (text.length > limits.getValue(key)) failProject("LIMIT_EXCEEDED")
            val inspected = canonicalize(text)
            if (!delete && (sensitive.containsMatchIn(inspected) ||
                    key == "key" && inspected.trim().lowercase() in setOf("token", "secret"))) {
                failProject("SENSITIVE_DATA")
            }
        }
        val key = request["key"] as? String ?: failProject("INVALID_ARGUMENT")
        val value = request["value"] as? String
        require(delete || value != null)
        val file = file(binding)
        val old = synchronized(this) { load(file).singleOrNull { it.key == key } }
        if (delete && old == null) failProject("NOT_FOUND")
        val source = request["source"] as? String
        fun receipt(note: Note) = mapOf("ok" to true, "memory_id" to note.memory_id, "revision" to note.revision)
        if (old != null && value == old.value) return receipt(old)
        val message = listOfNotNull(key, old?.value, value, source).joinToString("\n")
        if (!confirm(message)) failProject("CANCELLED")
        synchronized(this) {
            val notes = load(file).toMutableList()
            if (notes.singleOrNull { it.key == key } != old) failProject("CONFLICT")
            if (old != null) notes.remove(old)
            val note = value?.let { Note(key, it, source, old?.memory_id ?: UUID.randomUUID().toString(),
                (old?.revision ?: 0) + 1) }
            if (note != null) notes.add(note)
            if (notes.size > 64) failProject("LIMIT_EXCEEDED")
            check(directory.isDirectory || directory.mkdirs())
            val temp = File.createTempFile("notes-", ".tmp", directory)
            try {
                FileOutputStream(temp).use {
                    it.write(Json.encodeToString(notes.toList()).toByteArray())
                    it.fd.sync()
                }
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } finally {
                temp.delete()
            }
            return note?.let(::receipt) ?: mapOf("ok" to true, "deleted" to true)
        }
    }

    private val sensitive = Regex(
        """(?i)-----begin |bearer\s|api[_-]?key|password|(?:token|secret)\s*[:=]|ghp_|github_pat_|sk-|密码|密钥|私钥|身份证|```|\S+@\S+\.\S+|\d{10}""",
    )

    private fun canonicalize(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFKC).map { char ->
            if (char.isWhitespace() || Character.isSpaceChar(char)) ' ' else char
        }.joinToString("")
}
