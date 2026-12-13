package heizige.kk.khatkit.app.feature.chat.data

import heizige.kk.khatkit.app.core.data.ai.transformers.normalizeWorkspacePath
import heizige.kk.khatkit.app.core.util.generateUnifiedDiff
import java.io.File
import java.nio.file.Files
import java.util.UUID
import kotlinx.serialization.Serializable

@Serializable
internal data class CodingBatch(
    val taskId: String,
    val binding: CodingRunBinding,
    val id: String = UUID.randomUUID().toString(),
    val label: String? = null,
    val snapshot: List<SavedFile>? = null,
    val entries: List<CodingFileChange> = emptyList(),
    val state: String = "prepared",
    val source: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val pairedMove: Boolean = false,
)

@Serializable
internal data class SavedFile(val path: String, val text: String?, val sha256: String)

internal typealias ProjectResult = Map<String, Any?>
internal fun projectError(code: String): ProjectResult = mapOf("ok" to false, "code" to code, "error" to code)
internal class ProjectFailure(val result: ProjectResult) : Exception(result["code"].toString())
internal fun failProject(code: String, vararg details: Pair<String, Any?>): Nothing =
    throw ProjectFailure(projectError(code) + details)

internal data class ProjectEdit(val before: CodingFileSnapshot, val after: String?) {
    val path get() = before.path
    // Preserve CR, final newline and the distinction between an empty and a missing file.
    fun diff(): String {
        fun visible(text: String?) = text?.replace("\\", "\\\\")?.replace("\r", "\\r")
        val from = visible(before.text.takeIf { before.exists })
        val to = visible(after)
        if (from != null && to != null && from.count { it == '\n' } + to.count { it == '\n' } < 1500) {
            generateUnifiedDiff(from, to, path)?.let { return it }
        }
        return buildString {
            appendLine("--- ${if (from == null) "/dev/null" else path}")
            appendLine("+++ ${if (to == null) "/dev/null" else path}")
            from?.lineSequence()?.forEach { appendLine("-$it") }
            to?.lineSequence()?.forEach { appendLine("+$it") }
        }
    }
}

internal data class ProjectPreview(
    val task: String,
    val binding: CodingRunBinding,
    val card: String,
    val edits: List<ProjectEdit>,
    val rules: Map<String, String>,
    val source: String? = null,
    val sourceTask: String? = null,
    val independent: Boolean = false,
    val conflicts: List<String> = emptyList(),
    val id: String = UUID.randomUUID().toString(),
    val created: Long = System.nanoTime(),
    val pairedMove: Boolean = false,
)

/** Caller holds the workspace mutation lock for commit. Previews are ephemeral, receipts are not. */
internal class CodingBatchRepository(
    private val store: CodingChangeFileRepository,
    private val beforeWrite: (Int) -> Unit = {},
) {
    private val previews = linkedMapOf<String, ProjectPreview>()

    @Synchronized
    fun preview(plan: ProjectPreview): ProjectResult {
        if (plan.edits.isEmpty()) failProject("CONFLICT", "conflicts" to plan.conflicts)
        if (plan.edits.size > 16 || plan.edits.sumOf { it.before.text.toByteArray().size } > MAX_TOTAL ||
            plan.edits.sumOf { it.after.orEmpty().toByteArray().size } > MAX_TOTAL) failProject("LIMIT_EXCEEDED")
        require(plan.edits.distinctBy { it.path }.size == plan.edits.size)
        var truncated = false
        val files = plan.edits.map {
            val diff = it.diff()
            if (diff.length > 8192) truncated = true
            mapOf("path" to it.path, "diff" to diff.take(8192), "truncated" to (diff.length > 8192))
        }
        while (previews.size >= 8) previews.remove(previews.keys.first())
        previews[plan.id] = plan
        return mapOf("ok" to true, "preview_id" to plan.id, "files" to files, "change_count" to files.size,
            "truncated" to truncated, "conflicts" to plan.conflicts)
    }

    @Synchronized
    fun consume(id: String, run: CodingRun, card: String): ProjectPreview {
        val plan = previews[id] ?: failProject("EXPIRED")
        if (plan.task != run.id || plan.binding != run.binding || plan.card != card) failProject("PERMISSION_DENIED")
        previews.remove(id)
        if (System.nanoTime() - plan.created > 600_000_000_000L) failProject("EXPIRED")
        return plan
    }

    fun read(run: CodingRun, path: String, file: File): CodingFileSnapshot {
        require(path.startsWith("${run.binding.projectRoot}/") && path == normalizeWorkspacePath(path))
        require(file.absoluteFile == file.canonicalFile && !Files.isSymbolicLink(file.toPath()))
        if (file.length() > MAX_FILE) failProject("LIMIT_EXCEEDED")
        return store.snapshot(path, file).also {
            if (it.text.toByteArray().size > MAX_FILE) failProject("LIMIT_EXCEEDED")
        }
    }

    fun snapshot(run: CodingRun, files: List<CodingFileSnapshot>, label: String?,
                 paths: List<String> = files.map { it.path }): ProjectResult {
        val size = files.sumOf { it.text.toByteArray().size }
        if (files.size > 16 || size > MAX_TOTAL || label.orEmpty().length > 128) failProject("LIMIT_EXCEEDED")
        require(files.isNotEmpty() && files.distinctBy { it.path }.size == files.size)
        val batch = CodingBatch(run.id, run.binding, label = label, state = "snapshot", snapshot = files.map {
            SavedFile(it.path, it.text.takeIf { _ -> it.exists }, it.sha256)
        })
        store.putBatch(batch)
        return mapOf("ok" to true, "snapshot_id" to batch.id, "file_count" to files.size, "bytes" to size,
            "files" to files.mapIndexed { i, file ->
                mapOf("path" to paths[i], "sha256" to file.sha256.takeIf { file.exists },
                    "exists" to file.exists, "bytes" to file.text.toByteArray().size)
            })
    }

    fun batch(run: CodingRun, id: String): CodingBatch =
        store.batches(run, id).singleOrNull() ?: failProject("NOT_FOUND")

    fun projectBatch(run: CodingRun, id: String): CodingBatch =
        store.projectBatches(run.binding, id).singleOrNull() ?: failProject("NOT_FOUND")

    fun rollback(run: CodingRun, batch: CodingBatch, current: Map<String, CodingFileSnapshot>,
                 rules: Map<String, String>): ProjectPreview {
        require(batch.binding.workspaceId == run.binding.workspaceId &&
            batch.binding.assistantId == run.binding.assistantId &&
            batch.binding.projectRoot == run.binding.projectRoot)
        val latest = store.recorded(batch.binding.workspaceId, batch.taskId).associateBy { it.id }
        val conflicts = mutableListOf<String>()
        val edits = batch.snapshot?.mapNotNull {
            val now = current.getValue(it.path)
            if (now.sha256 == it.sha256) null else ProjectEdit(now, it.text)
        } ?: batch.entries.map { latest[it.id] ?: it }.mapNotNull {
            val now = current[it.path]
            if (it.state == CodingChangeState.CONFLICT) {
                conflicts += it.path
                return@mapNotNull null
            }
            when (now?.sha256) {
                it.beforeSha256 -> null
                it.afterSha256 -> ProjectEdit(requireNotNull(now), store.baseline(it))
                else -> { conflicts += it.path; null }
            }
        }
        // Restore the source before removing the destination. A later edit
        // to either side blocks both operations, including after confirmation.
        if (batch.pairedMove && conflicts.isNotEmpty()) failProject("CONFLICT", "conflicts" to conflicts)
        return ProjectPreview(run.id, run.binding, "vibe_rollback", if (batch.pairedMove) edits.reversed() else edits,
            rules, batch.id, batch.taskId, batch.snapshot != null, conflicts, pairedMove = batch.pairedMove)
    }

    fun commit(plan: ProjectPreview, targets: Map<String, File>): ProjectResult {
        // Reserve every before/after body before renaming even one project file.
        val entries = plan.edits.map {
            store.prepare(plan.binding.workspaceId, plan.task, it.path, targets.getValue(it.path),
                it.after, it.before.sha256)
        }
        val batch = CodingBatch(plan.task, plan.binding, entries = entries, source = plan.source, pairedMove = plan.pairedMove)
        store.putBatch(batch)
        var started = 0
        try {
            entries.forEachIndexed { index, change ->
                beforeWrite(index)
                started++
                store.commitPrepared(change, targets.getValue(change.path))
            }
            store.putBatch(batch.copy(state = "applied"))
        } catch (failure: Exception) {
            val latest = store.recorded(plan.binding.workspaceId, plan.task).associateBy { it.id }
            val attempted = entries.take(started).asReversed()
            val conflicts = attempted.filter { latest[it.id]?.state == CodingChangeState.CONFLICT }
                .map { it.path }
            val unresolved = attempted.filter { change ->
                val target = targets.getValue(change.path)
                when (latest[change.id]?.state) {
                    // Only a durable APPLIED receipt proves this process owns the after state.
                    // In particular, a concurrent edit can coincidentally equal our planned bytes.
                    CodingChangeState.APPLIED -> runCatching {
                        when (store.snapshot(change.path, target).sha256) {
                            change.beforeSha256 -> true
                            change.afterSha256 -> store.revert(change.workspaceId, change.runId, change.id, target)
                                .state == CodingChangeState.REVERTED
                            else -> false
                        }
                    }.getOrDefault(false).not()
                    CodingChangeState.PREPARED -> runCatching {
                        store.snapshot(change.path, target).sha256 == change.beforeSha256
                    }.getOrDefault(false).not()
                    CodingChangeState.CONFLICT, CodingChangeState.REVERTED -> false
                    null -> true
                    else -> false
                }
            }.map { it.path }
            runCatching {
                store.putBatch(batch.copy(state = if (unresolved.isEmpty()) "aborted" else "recovery_required"))
            }
            failProject(when {
                unresolved.isNotEmpty() -> "RECOVERY_REQUIRED"
                failure is CodingChangeConflictException || conflicts.isNotEmpty() -> "CONFLICT"
                else -> "IO_ERROR"
            }, "batch_id" to batch.id, "unrecovered" to unresolved, "conflicts" to conflicts)
        }
        val result = mapOf("batch_id" to batch.id, "snapshot_id" to batch.id,
            "files" to entries.map { mapOf("path" to it.path, "status" to "applied", "change_id" to it.id) },
            "conflicts" to plan.conflicts)
        plan.source?.let {
            val sourceState = if (plan.conflicts.isEmpty()) "restored" else "partially_restored"
            store.updateBatchState(plan.binding, plan.sourceTask ?: plan.task, it, sourceState)
        }
        return result + if (plan.conflicts.isEmpty()) mapOf("ok" to true) else projectError("CONFLICT")
    }

    fun history(run: CodingRun, current: (String) -> String?): List<ProjectResult> =
        store.batches(run).sortedByDescending { it.createdAt }.map { batch ->
            val latest = store.recorded(run.binding.workspaceId, batch.taskId).associateBy { it.id }
            val files = batch.entries.map { latest[it.id] ?: it }.map {
                val status = if (it.state == CodingChangeState.CONFLICT) "conflict" else when (current(it.path)) {
                    it.beforeSha256 -> "before"
                    it.afterSha256 -> "after"
                    else -> "conflict"
                }
                mapOf("path" to it.path, "status" to status, "change_id" to it.id)
            }
            mapOf("snapshot_id" to batch.id, "batch_id" to batch.id.takeIf { batch.snapshot == null },
                "label" to batch.label, "source" to batch.source, "files" to files,
                "state" to if (batch.state == "prepared") "recovery_required" else batch.state)
        }

    companion object {
        const val MAX_FILE = 256 * 1024
        const val MAX_TOTAL = 1024 * 1024
    }
}
