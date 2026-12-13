package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.core.util.generateUnifiedDiff
import heizige.kk.khatkit.app.feature.chat.data.*
import heizige.kk.khatkit.workspace.WorkspaceCommandRead
import kotlinx.coroutines.CancellationException

/** Read retained evidence only. Never run environment probes or launch/resume a command. */
internal suspend fun resumeProject(
    run: CodingRun,
    journal: CodingChangeRepository,
    repository: WorkspaceRepository,
): ProjectResult {
    val workspace = run.binding.workspaceId
    val records = journal.recorded(run)
    val hashes = records.map { it.path }.distinct().associateWith { path ->
        evidence { journal.batches.read(run, path, repository.resolveProjectPath(workspace, path)).sha256 }
    }
    val changes = records.takeLast(32).map { change ->
        val review = journal.review(workspace, run.id, change.id)
        val before = review.beforeText.orEmpty()
        val after = review.afterText.orEmpty()
        val diff = if (review.inline && before.length + after.length < 8192 &&
            before.count { it == '\n' } + after.count { it == '\n' } < 1500) {
            generateUnifiedDiff(before, after, change.path)
        } else null
        mapOf("change_id" to change.id, "path" to change.path, "state" to change.state.name.lowercase(),
            "diff" to diff, "before_sha256" to change.beforeSha256, "after_sha256" to change.afterSha256,
            "current_sha256" to hashes[change.path])
    }
    val ids = (run.verification.attempts.map { it.sessionId } + run.tools.mapNotNull { it.sessionId } +
        evidence { repository.listCommands(workspace, run.id) }.orEmpty().map { it.id }).distinct()
    val commands = ids.takeLast(32).map { id ->
        val read = evidence { repository.readCommand(workspace, run.id, id, maxBytes = 65536) }
        commandEvidence(run, id, read)
    }
    return taskSummary(run, journal.projectMemory.list(run.binding), changes, journal.batches.history(run, hashes::get),
        commands) + ("changes_truncated" to (records.size > 32))
}

private suspend fun <T> evidence(block: suspend () -> T): T? = try {
    block()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

internal fun commandEvidence(run: CodingRun, id: String, read: WorkspaceCommandRead?): ProjectResult {
    val session = read?.session?.takeIf { it.id == id && it.ownerId == run.id }
    val complete = session != null && read.logsAvailable && !session.truncated && !read.hasMore &&
        session.finishedAt != null && session.exitCode != null && session.failure == null
    val attempt = run.verification.attempts.singleOrNull { it.runId == run.id && it.sessionId == id }
    return mapOf("session_id" to id, "state" to (session?.state?.name?.lowercase() ?: "unknown"),
        "exit_code" to session?.exitCode, "log_complete" to complete,
        "recorded_status" to attempt?.status?.name?.lowercase(), "log_path" to attempt?.logPath)
}

internal fun taskSummary(
    run: CodingRun, memories: List<ProjectResult>, changes: List<ProjectResult>,
    batches: List<ProjectResult>, commands: List<ProjectResult>,
): ProjectResult {
    val pending = run.plan.filter { it.status !in setOf(CodingStepStatus.COMPLETED, CodingStepStatus.SKIPPED) }
    val status = when {
        commands.any { it["state"] == "running" } -> "running"
        commands.isEmpty() -> "unverified"
        commands.any { it["log_complete"] != true || it["state"] != "exited" } -> "incomplete"
        commands.any { it["exit_code"] != 0 } -> "failed"
        else -> "recorded"
    }
    return mapOf("ok" to true, "task_id" to run.id, "goal" to run.goal, "status" to run.status.wireName,
        "completed" to run.plan.filter { it.status == CodingStepStatus.COMPLETED }.map { it.title },
        "pending" to pending.map { it.title }, "next_step" to pending.firstOrNull()?.title,
        "memories" to memories, "changes" to changes, "batches" to batches,
        "verification" to mapOf("status" to status, "commands" to commands,
            "recorded_status" to run.verification.status.name.lowercase(),
            "checks" to run.verification.checks.map { it.kind.name.lowercase() }))
}
