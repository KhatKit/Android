package heizige.kk.khatkit.app.feature.chat.data

import heizige.kk.khatkit.app.core.data.ai.transformers.normalizeWorkspacePath
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID

/**
 * Synchronous file engine so that one prepared edit can finish recording without coroutine
 * cancellation between its rename and its receipt. Project writes must also hold the workspace
 * mutation lock. External editors do not share that lock; their content is checked again just
 * before replacement. Filesystems without atomic replacement are refused.
 */
internal class CodingChangeFileRepository(
    storageDirectory: File,
    private val maxFileBytes: Int = 2 * 1024 * 1024,
    private val maxRunBytes: Long = 32L * 1024 * 1024,
    private val maxEntries: Int = 128,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    private val root = storageDirectory.canonicalFile
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val identifier = Regex("[A-Za-z0-9_-]{1,128}")
    private val hash = Regex("[a-f0-9]{64}")

    @Serializable
    private data class RunBinding(val version: Int = 1, val runId: String, val workspaceId: String)

    init {
        require(maxFileBytes > 0 && maxRunBytes > 0 && maxEntries > 0)
    }

    @Synchronized
    fun snapshot(path: String, target: File): CodingFileSnapshot {
        validatePath(path)
        val content = readContent(target)
        return CodingFileSnapshot(path, content.text, content.sha256, content.exists)
    }

    @Synchronized
    fun write(
        workspaceId: String,
        runId: String,
        path: String,
        target: File,
        text: String,
        expectedSha256: String,
        overwrite: Boolean = true,
    ): CodingFileChange {
        validatePath(path)
        validateExpectedHash(expectedSha256)
        require(text.indexOf('\u0000') < 0) { "binary_file_not_supported" }
        require(text.length <= maxFileBytes) { "file_size_limit" }
        val encodedText = StandardCharsets.UTF_8.newEncoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .encode(CharBuffer.wrap(text))
        val afterBytes = ByteArray(encodedText.remaining()).also { encodedText.get(it) }
        require(afterBytes.size <= maxFileBytes) { "file_size_limit" }
        val directory = runDirectory(workspaceId, runId, create = false)
        val before = readContent(target)
        checkExpected(path, expectedSha256, before.sha256)
        if (before.exists && !overwrite) throw CodingChangeConflictException("file_exists", path)
        val existing = if (directory.exists()) loadAll(directory, workspaceId, runId) else emptyList()
        val createdAt = maxOf(clock(), (existing.maxOfOrNull { it.createdAt } ?: -1) + 1)
        val id = newId().also(::validateIdentifier)
        val change = CodingFileChange(
            id = id,
            runId = runId,
            workspaceId = workspaceId,
            path = path,
            beforeSha256 = before.sha256,
            afterSha256 = sha256(afterBytes),
            beforeExists = before.exists,
            createdAt = createdAt,
            updatedAt = createdAt,
            state = CodingChangeState.PREPARED,
            beforeSize = before.bytes.size.toLong(),
            afterSize = afterBytes.size.toLong(),
        )
        val run = runDirectory(workspaceId, runId, create = true)
        check(run.listFiles().orEmpty().count { it.isDirectory } < maxEntries) { "change_entry_limit" }
        // Reserve a little metadata growth for recovery/conflict/revert receipts.
        val requiredBytes = before.bytes.size.toLong() + afterBytes.size + encode(change).size +
            (run.listFiles().orEmpty().count { it.isDirectory } + 1L) * 1024
        check(directoryBytes(run) + requiredBytes <= maxRunBytes) { "change_storage_limit" }
        val entry = entryDirectory(run, id)
        check(!entry.exists()) { "change_id_exists" }
        check(entry.mkdir()) { "change_storage_unavailable" }
        atomicReplace(File(entry, BEFORE), before.bytes)
        atomicReplace(File(entry, AFTER), afterBytes)
        save(run, change)
        try {
            replaceProjectFile(target, afterBytes, before.sha256, path)
        } catch (e: CodingChangeConflictException) {
            save(run, change.updated(CodingChangeState.CONFLICT, e.code))
            throw e
        } catch (e: Exception) {
            // PREPARED remains recoverable if replacement happened but its receipt did not.
            saveBestEffort(run, change.updated(CodingChangeState.PREPARED, "write_unconfirmed"))
            throw e
        }
        val applied = change.updated(CodingChangeState.APPLIED).let { it.copy(appliedAt = it.updatedAt) }
        save(run, applied)
        return applied
    }

    @Synchronized
    fun recorded(workspaceId: String, runId: String): List<CodingFileChange> {
        val run = runDirectory(workspaceId, runId, create = false)
        return if (run.exists()) loadAll(run, workspaceId, runId) else emptyList()
    }

    @Synchronized
    fun review(workspaceId: String, runId: String, changeId: String): CodingFileReview {
        validateIdentifier(changeId)
        val run = runDirectory(workspaceId, runId, create = false)
        val change = if (run.exists()) loadAll(run, workspaceId, runId).find { it.id == changeId } else null
        if (change == null) throw CodingChangeConflictException("change_not_found")
        if (change.beforeSize + change.afterSize > MAX_REVIEW_BYTES) {
            return CodingFileReview(null, null, inline = false, reason = "review_size_limit")
        }
        return try {
            CodingFileReview(
                beforeText = decodeText(loadSnapshot(run, change, before = true)),
                afterText = decodeText(loadSnapshot(run, change, before = false)),
                inline = true,
            )
        } catch (_: Exception) {
            CodingFileReview(null, null, inline = false, reason = "snapshot_unavailable")
        }
    }

    /** Only reconcile the list captured by the caller, never replay the stored mutation. */
    @Synchronized
    fun reconcile(
        workspaceId: String,
        runId: String,
        changeIds: List<String>,
        targets: Map<String, File?>,
    ): List<CodingFileChange> {
        val run = runDirectory(workspaceId, runId, create = false)
        if (!run.exists()) return emptyList()
        val changes = loadAll(run, workspaceId, runId)
        val latest = changes.filter { it.state != CodingChangeState.REVERTED }
            .groupBy { it.path }.mapValues { (_, entries) -> entries.last().id }
        return changes.filter { it.id in changeIds }.map { change ->
            if (latest[change.path] != change.id || change.state == CodingChangeState.REVERTED) {
                change
            } else {
                reconcileOne(run, change, targets[change.path])
            }
        }
    }

    @Synchronized
    fun revert(
        workspaceId: String,
        runId: String,
        changeId: String,
        target: File,
    ): CodingFileChange {
        validateIdentifier(changeId)
        val run = runDirectory(workspaceId, runId, create = false)
        if (!run.exists()) throw CodingChangeConflictException("change_not_found")
        val changes = loadAll(run, workspaceId, runId)
        var change = changes.find { it.id == changeId }
            ?: throw CodingChangeConflictException("change_not_found")
        if (change.state == CodingChangeState.REVERTED) return change
        val latest = changes.lastOrNull {
            it.path == change.path && it.state != CodingChangeState.REVERTED
        }
        if (latest?.id != changeId) {
            throw CodingChangeConflictException("newer_change_exists", change.path)
        }
        change = reconcileOne(run, change, target)
        if (change.state == CodingChangeState.REVERTED) return change
        if (change.state != CodingChangeState.APPLIED &&
            !(change.state == CodingChangeState.CONFLICT && change.appliedAt != null)
        ) {
            throw CodingChangeConflictException("change_not_confirmed_applied", change.path)
        }
        val before = loadSnapshot(run, change, before = true)
        val current = readContent(target)
        if (current.sha256 != change.afterSha256) {
            save(run, change.updated(CodingChangeState.CONFLICT, "content_changed"))
            throw CodingChangeConflictException(
                "content_changed", change.path, change.afterSha256, current.sha256,
            )
        }
        // A crash during undo is distinguishable from a crash during the original write.
        val prepared = change.updated(CodingChangeState.PREPARED, "revert_prepared")
        save(run, prepared)
        try {
            if (change.beforeExists) {
                replaceProjectFile(target, before, change.afterSha256, change.path)
            } else {
                checkExpected(change.path, change.afterSha256, readContent(target).sha256)
                checkSafeTarget(target)
                if (!target.delete()) throw IllegalStateException("file_delete_failed")
            }
        } catch (e: CodingChangeConflictException) {
            save(run, prepared.updated(CodingChangeState.CONFLICT, e.code))
            throw e
        } catch (e: Exception) {
            // Preserve revert_prepared so hash reconciliation can identify a finished undo.
            saveBestEffort(run, prepared)
            throw e
        }
        val reverted = prepared.updated(CodingChangeState.REVERTED).let {
            it.copy(revertedAt = it.updatedAt)
        }
        save(run, reverted)
        return reverted
    }

    private fun reconcileOne(run: File, change: CodingFileChange, target: File?): CodingFileChange {
        if (change.state == CodingChangeState.REVERTED) return change
        val uncertain = change.state == CodingChangeState.PREPARED || change.state == CodingChangeState.UNKNOWN
        val reverting = change.reason == "revert_prepared" || change.reason == "revert_unknown"
        val current = target?.let { runCatching { readContent(it) }.getOrNull() }
        if (current == null) {
            if (!uncertain) return change
            return persistIfChanged(
                run, change, CodingChangeState.UNKNOWN,
                if (reverting) "revert_unknown" else "current_file_unavailable",
            )
        }
        if (uncertain && !snapshotsIntact(run, change)) {
            return persistIfChanged(
                run, change, CodingChangeState.UNKNOWN,
                if (reverting) "revert_unknown" else "snapshot_unavailable",
            )
        }
        return when {
            reverting && current.sha256 == change.beforeSha256 -> {
                val reverted = change.updated(CodingChangeState.REVERTED, "recovered_matching_before")
                    .let { it.copy(revertedAt = it.updatedAt) }
                save(run, reverted)
                reverted
            }
            current.sha256 == change.afterSha256 -> {
                if (change.state == CodingChangeState.APPLIED) change else {
                    val applied = change.updated(CodingChangeState.APPLIED, "recovered_matching_after")
                        .let { it.copy(appliedAt = it.appliedAt ?: it.updatedAt) }
                    save(run, applied)
                    applied
                }
            }
            reverting -> persistIfChanged(run, change, CodingChangeState.UNKNOWN, "revert_unknown")
            uncertain && current.sha256 == change.beforeSha256 ->
                persistIfChanged(run, change, CodingChangeState.PREPARED, "write_not_observed")
            uncertain -> persistIfChanged(run, change, CodingChangeState.UNKNOWN, "content_unknown")
            else -> persistIfChanged(run, change, CodingChangeState.CONFLICT, "content_changed")
        }
    }

    private fun persistIfChanged(
        run: File,
        change: CodingFileChange,
        state: CodingChangeState,
        reason: String,
    ): CodingFileChange {
        if (change.state == state && change.reason == reason) return change
        return change.updated(state, reason).also { save(run, it) }
    }

    private fun snapshotsIntact(run: File, change: CodingFileChange): Boolean = runCatching {
        loadSnapshot(run, change, before = true)
        loadSnapshot(run, change, before = false)
    }.isSuccess

    private fun loadSnapshot(run: File, change: CodingFileChange, before: Boolean): ByteArray {
        val file = File(entryDirectory(run, change.id), if (before) BEFORE else AFTER)
        checkDirectFile(file)
        val bytes = readBounded(file, maxFileBytes)
        val expected = if (before) change.beforeSha256 else change.afterSha256
        val actual = if (before && !change.beforeExists) CODING_FILE_ABSENT_SHA256 else sha256(bytes)
        check(actual == expected) { "snapshot_hash_mismatch" }
        check(bytes.size.toLong() == if (before) change.beforeSize else change.afterSize) {
            "snapshot_size_mismatch"
        }
        return bytes
    }

    private fun replaceProjectFile(target: File, bytes: ByteArray, expected: String, path: String) {
        checkSafeTarget(target)
        val parent = target.parentFile ?: error("invalid_file_parent")
        check(parent.isDirectory || parent.mkdirs()) { "file_parent_unavailable" }
        checkSafeTarget(target)
        val permissions = if (target.exists()) {
            runCatching { Files.getPosixFilePermissions(target.toPath(), LinkOption.NOFOLLOW_LINKS) }.getOrNull()
        } else null
        val temporary = File.createTempFile(".khatkit-edit-", ".tmp", parent)
        try {
            FileOutputStream(temporary).use { stream ->
                stream.write(bytes)
                stream.fd.sync()
            }
            permissions?.let {
                runCatching { Files.setPosixFilePermissions(temporary.toPath(), it) }
            }
            // Re-read after preparing the replacement, not just before preparing its snapshot.
            checkExpected(path, expected, readContent(target).sha256)
            checkSafeTarget(target)
            moveAtomically(temporary, target)
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    private data class Content(val bytes: ByteArray, val text: String, val sha256: String, val exists: Boolean)

    private fun readContent(target: File): Content {
        checkSafeTarget(target)
        if (!target.exists()) return Content(byteArrayOf(), "", CODING_FILE_ABSENT_SHA256, false)
        require(target.isFile) { "not_a_regular_file" }
        val bytes = readBounded(target, maxFileBytes)
        val text = decodeText(bytes)
        require(text.indexOf('\u0000') < 0) { "binary_file_not_supported" }
        return Content(bytes, text, sha256(bytes), true)
    }

    private fun runDirectory(workspaceId: String, runId: String, create: Boolean): File {
        validateIdentifier(runId)
        require(workspaceId.isNotBlank() && workspaceId.length <= 256 &&
            workspaceId.none { it.code < 32 || it.code == 127 }) { "invalid_workspace_id" }
        val directory = File(root, runId)
        checkDirectFile(directory)
        if (!directory.exists()) {
            if (!create) return directory
            check(root.isDirectory || root.mkdirs()) { "change_storage_unavailable" }
            check(directory.mkdir()) { "change_storage_unavailable" }
            atomicReplace(
                File(directory, BINDING),
                json.encodeToString(RunBinding(runId = runId, workspaceId = workspaceId))
                    .toByteArray(StandardCharsets.UTF_8),
            )
        }
        require(directory.isDirectory) { "invalid_change_directory" }
        val bindingFile = File(directory, BINDING)
        checkDirectFile(bindingFile)
        val binding = json.decodeFromString<RunBinding>(
            readBounded(bindingFile, MAX_METADATA_BYTES).toString(StandardCharsets.UTF_8),
        )
        check(binding.version == 1 && binding.runId == runId) { "invalid_change_binding" }
        if (binding.workspaceId != workspaceId) throw CodingChangeConflictException("workspace_mismatch")
        return directory
    }

    private fun loadAll(run: File, workspaceId: String, runId: String): List<CodingFileChange> =
        run.listFiles().orEmpty().filter { it.isDirectory }.mapNotNull { entry ->
            validateIdentifier(entry.name)
            checkDirectFile(entry)
            val manifest = File(entry, MANIFEST)
            if (!manifest.exists()) return@mapNotNull null // A failed snapshot remains private evidence.
            checkDirectFile(manifest)
            val change = json.decodeFromString<CodingFileChange>(
                readBounded(manifest, MAX_METADATA_BYTES).toString(StandardCharsets.UTF_8),
            )
            require(change.id == entry.name && change.runId == runId && change.workspaceId == workspaceId) {
                "invalid_change_identity"
            }
            validatePath(change.path)
            validateExpectedHash(change.beforeSha256)
            require(hash.matches(change.afterSha256) &&
                change.beforeSize in 0..maxFileBytes.toLong() &&
                change.afterSize in 0..maxFileBytes.toLong()) { "invalid_change_metadata" }
            require(change.beforeExists == (change.beforeSha256 != CODING_FILE_ABSENT_SHA256)) {
                "invalid_change_before_state"
            }
            change
        }.sortedWith(compareBy<CodingFileChange> { it.createdAt }.thenBy { it.id })

    private fun save(run: File, change: CodingFileChange) {
        val entry = entryDirectory(run, change.id)
        check(entry.isDirectory) { "change_storage_unavailable" }
        atomicReplace(File(entry, MANIFEST), encode(change))
    }

    private fun saveBestEffort(run: File, change: CodingFileChange) {
        runCatching { save(run, change) }
    }

    private fun encode(change: CodingFileChange): ByteArray =
        json.encodeToString(change).toByteArray(StandardCharsets.UTF_8).also {
            check(it.size <= MAX_METADATA_BYTES) { "change_metadata_limit" }
        }

    private fun CodingFileChange.updated(state: CodingChangeState, reason: String? = null) =
        copy(state = state, reason = reason, updatedAt = maxOf(clock(), updatedAt + 1))

    private fun entryDirectory(run: File, id: String): File {
        validateIdentifier(id)
        return File(run, id).also(::checkDirectFile)
    }

    private fun validateIdentifier(id: String) {
        require(identifier.matches(id)) { "invalid_change_id" }
    }

    private fun validatePath(path: String) {
        require(path.length <= 4096 && path == normalizeWorkspacePath(path, "/workspace") &&
            path != "/workspace") { "invalid_change_path" }
    }

    private fun validateExpectedHash(value: String) {
        require(value == CODING_FILE_ABSENT_SHA256 || hash.matches(value)) { "invalid_expected_hash" }
    }

    private fun checkExpected(path: String, expected: String, actual: String) {
        if (expected != actual) {
            throw CodingChangeConflictException("content_changed", path, expected, actual)
        }
    }

    private fun checkSafeTarget(target: File) {
        val canonical = target.canonicalFile
        if (canonical != target.absoluteFile || canonical.toPath().startsWith(root.toPath())) {
            throw CodingChangeConflictException("unsafe_project_path")
        }
    }

    private fun checkDirectFile(file: File) {
        require(file.canonicalFile == file.absoluteFile && !Files.isSymbolicLink(file.toPath())) {
            "unsafe_change_storage"
        }
    }

    private fun readBounded(file: File, limit: Int): ByteArray {
        require(file.length() <= limit) { "file_size_limit" }
        return Files.newInputStream(file.toPath(), LinkOption.NOFOLLOW_LINKS).use { stream ->
            val output = ByteArrayOutputStream(minOf(file.length().toInt(), limit))
            val buffer = ByteArray(8192)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                require(output.size().toLong() + count <= limit) { "file_size_limit" }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
    }

    private fun decodeText(bytes: ByteArray): String =
        StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString()

    private fun atomicReplace(target: File, bytes: ByteArray) {
        checkDirectFile(target)
        val temporary = File.createTempFile(".khatkit-journal-", ".tmp", target.parentFile)
        try {
            FileOutputStream(temporary).use { stream -> stream.write(bytes); stream.fd.sync() }
            moveAtomically(temporary, target)
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    private fun moveAtomically(source: File, target: File) {
        try {
            Files.move(
                source.toPath(), target.toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (e: AtomicMoveNotSupportedException) {
            throw IllegalStateException("atomic_replace_unsupported", e)
        }
    }

    private fun directoryBytes(directory: File): Long =
        Files.walk(directory.toPath()).use { paths ->
            paths.mapToLong { path ->
                check(!Files.isSymbolicLink(path)) { "unsafe_change_storage" }
                if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) Files.size(path) else 0L
            }.sum()
        }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private companion object {
        const val BINDING = "run.json"
        const val MANIFEST = "change.json"
        const val BEFORE = "before.txt"
        const val AFTER = "after.txt"
        const val MAX_METADATA_BYTES = 32 * 1024
        const val MAX_REVIEW_BYTES = 128 * 1024
    }
}
