package heizige.kk.khatkit.app.feature.chat.data

import heizige.kk.khatkit.workspace.deleteRecursivelyNoFollow
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import heizige.kk.khatkit.app.core.data.ai.transformers.normalizeWorkspacePath
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

const val CODING_FILE_ABSENT_SHA256 = "absent"

data class CodingFileSnapshot(
    val path: String,
    val text: String,
    val sha256: String,
    val exists: Boolean,
)

data class CodingFileReview(
    val beforeText: String?,
    val afterText: String?,
    val inline: Boolean,
    val reason: String? = null,
)

@Serializable
enum class CodingChangeState {
    PREPARED,
    APPLIED,
    REVERTED,
    CONFLICT,
    UNKNOWN,
}

/** Metadata only. File bodies stay in the application's private change journal. */
@Serializable
data class CodingFileChange(
    val id: String,
    val runId: String,
    val workspaceId: String,
    val path: String,
    val beforeSha256: String,
    val afterSha256: String,
    val beforeExists: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val state: CodingChangeState,
    val beforeSize: Long,
    val afterSize: Long,
    val appliedAt: Long? = null,
    val revertedAt: Long? = null,
    val reason: String? = null,
)

class CodingChangeConflictException(
    val code: String,
    val path: String? = null,
    val expectedSha256: String? = null,
    val actualSha256: String? = null,
) : IllegalStateException(code)

/**
 * The workspace owns the mutation lock and path boundary. This repository owns task attribution,
 * bounded private snapshots, and optimistic content checks. No Git operation is involved.
 */
@Singleton
class CodingChangeRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val workspaces: WorkspaceRepository,
) {
    private val journalRoot = File(context.filesDir, "coding_changes")
    private val store = CodingChangeFileRepository(journalRoot)
    internal val batches = CodingBatchRepository(store)
    internal val projectMemory = ProjectMemoryRepository(File(context.filesDir, "coding_project_memory"))
    internal fun recorded(run: CodingRun) = store.recorded(run.binding.workspaceId, run.id)

    /** Part of explicitly deleting its owning conversation; project files remain intact. */
    suspend fun deleteTaskHistory(runId: String) = withContext(Dispatchers.IO) {
        require(runId.matches(Regex("[A-Za-z0-9_-]{1,128}"))) { "Invalid coding task ID" }
        // The caller resolves this ID from its conversation's database records. A damaged
        // journal must not prevent explicit deletion of that conversation's private history.
        val directory = File(journalRoot, runId)
        require(directory.canonicalFile.parentFile == journalRoot.canonicalFile) { "Invalid task history path" }
        if (directory.exists()) check(directory.deleteRecursivelyNoFollow()) { "Could not delete task snapshots" }
    }

    suspend fun snapshot(workspaceId: String, path: String): CodingFileSnapshot {
        val logicalPath = normalizeWorkspacePath(path, "/workspace")
        val target = workspaces.resolveProjectPath(workspaceId, logicalPath)
        return withContext(Dispatchers.IO) { store.snapshot(logicalPath, target) }
    }

    /** Reserve a new folder and journal its entries without interleaving workspace commands. */
    internal suspend fun createTemplate(
        workspaceId: String, runId: String, path: String, files: Map<String, String>,
    ): List<String>? = workspaces.withProjectMutation(workspaceId) {
        val directory = workspaces.resolveProjectPath(workspaceId, path)
        if (!directory.mkdir()) return@withProjectMutation null
        files.map { (relative, text) ->
            val logical = normalizeWorkspacePath("$path/$relative", "/workspace")
            require(logical.startsWith("$path/"))
            val target = workspaces.resolveProjectPath(workspaceId, logical)
            store.write(workspaceId, runId, logical, target, text, "absent", overwrite = false).id
        }
    }

    suspend fun write(
        workspaceId: String,
        runId: String,
        path: String,
        text: String,
        expectedSha256: String,
        overwrite: Boolean = true,
    ): CodingFileChange {
        val logicalPath = normalizeWorkspacePath(path, "/workspace")
        return workspaces.withProjectMutation(workspaceId) {
            val target = workspaces.resolveProjectPath(workspaceId, logicalPath)
            withContext(Dispatchers.IO) {
                store.write(workspaceId, runId, logicalPath, target, text, expectedSha256, overwrite)
            }
        }
    }

    suspend fun list(workspaceId: String, runId: String): List<CodingFileChange> {
        val recorded = withContext(Dispatchers.IO) { store.recorded(workspaceId, runId) }
        val targets = mutableMapOf<String, File?>()
        for (path in recorded.map { it.path }.distinct()) {
            targets[path] = try {
                workspaces.resolveProjectPath(workspaceId, path)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
        return withContext(Dispatchers.IO) {
            store.reconcile(workspaceId, runId, recorded.map { it.id }, targets)
        }
    }

    suspend fun review(workspaceId: String, runId: String, changeId: String): CodingFileReview =
        withContext(Dispatchers.IO) { store.review(workspaceId, runId, changeId) }

    suspend fun revert(workspaceId: String, runId: String, changeId: String): CodingFileChange =
        workspaces.withProjectMutation(workspaceId) {
            val change = withContext(Dispatchers.IO) {
                store.recorded(workspaceId, runId).find { it.id == changeId }
                    ?: throw CodingChangeConflictException("change_not_found")
            }
            val target = workspaces.resolveProjectPath(workspaceId, change.path)
            withContext(Dispatchers.IO) {
                store.revert(workspaceId, runId, changeId, target)
            }
        }
}
