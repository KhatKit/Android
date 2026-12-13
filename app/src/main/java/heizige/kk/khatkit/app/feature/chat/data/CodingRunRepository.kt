package heizige.kk.khatkit.app.feature.chat.data

import androidx.room.withTransaction
import heizige.kk.khatkit.app.core.data.db.AppDatabase
import heizige.kk.khatkit.app.core.data.db.dao.CodingRunDAO
import heizige.kk.khatkit.app.core.data.db.dao.CodingRunWithTools
import heizige.kk.khatkit.app.core.data.db.entity.CodingRunEntity
import heizige.kk.khatkit.app.core.data.db.entity.CodingRunToolEntity
import heizige.kk.khatkit.app.core.util.JsonInstant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Sole persistence entry point for coding tasks, independent of a UI page's lifetime. */
@Singleton
class CodingRunRepository internal constructor(
    private val dao: CodingRunDAO,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val database: AppDatabase? = null,
) {
    @Inject
    constructor(database: AppDatabase) : this(database.codingRunDao(), database = database)

    internal suspend fun pauseDeniedBatch(id: String, calls: List<CodingToolEvidence>) {
        require(calls.any { it.errorCode == "approval_denied" })
        require(calls.distinctBy { it.toolCallId }.size == calls.size)
        requireNotNull(database).withTransaction {
            for (call in calls) {
                require(call.state == CodingToolState.NOT_STARTED && call.failed)
                val old = dao.tool(id, call.toolCallId)
                check(old == null || old.state == CodingToolState.NOT_STARTED.wireName &&
                    (old.finishedAt == null || old.errorCode == call.errorCode))
                recordToolResult(id, call)
            }
            setStatus(id, CodingRunStatus.PAUSED, "approval_denied")
        }
    }

    private val verificationGate = Mutex()
    private var checkedReports = false
    @Volatile private var unreadableReport = false

    private fun CodingRunEntity.decodeReport(): CodingVerification {
        val report = try {
            Json.decodeFromString<CodingVerification>(requireNotNull(verificationReport))
        } catch (failure: IllegalArgumentException) {
            unreadableReport = true
            throw failure
        }
        if (!report.consistent || report.attempts.any { it.runId != id } ||
            (report.attempts.mapNotNull { it.target } + listOfNotNull(report.current)).any {
                it.workspace != workspaceId || it.cwd != cwd
            }) {
            unreadableReport = true
            throw IllegalArgumentException("Invalid verification report")
        }
        return report
    }

    // Validate restored rows before the first new-format write, even on a different branch.
    private suspend fun requireWritableReports() = verificationGate.withLock {
        check(!unreadableReport) { "Unreadable verification report" }
        if (!checkedReports) {
            var after = ""
            while (true) {
                val page = dao.verificationPage(after)
                if (page.isEmpty()) break
                page.forEach { it.decodeReport() }
                after = page.last().id
            }
            checkedReports = true
        }
    }

    suspend fun start(
        binding: CodingRunBinding,
        goal: String,
        constraints: List<String> = emptyList(),
        verificationCriteria: List<String> = emptyList(),
        repositoryState: String? = null,
        verification: CodingVerification = CodingVerification(),
    ): CodingRun {
        require(goal.isNotBlank() && goal.length <= MAX_GOAL_CHARS) { "Coding task goal is empty or too large" }
        validateNotes(constraints)
        val criteria = verificationCriteria.ifEmpty { verification.checks.map { it.command } }
        validateNotes(criteria)
        require((repositoryState?.length ?: 0) <= MAX_REPOSITORY_STATE_CHARS) { "Repository state is too large" }
        val now = clock()
        val run = CodingRunEntity(
            id = newId(),
            conversationId = binding.conversationId,
            branchId = binding.branchId,
            assistantId = binding.assistantId,
            workspaceId = binding.workspaceId,
            projectRoot = binding.projectRoot,
            cwd = binding.cwd,
            goal = goal,
            status = CodingRunStatus.RUNNING.wireName,
            constraintsJson = JsonInstant.encodeToString(constraints),
            verificationJson = JsonInstant.encodeToString(criteria),
            verificationReport = Json.encodeToString(verification),
            repositoryState = repositoryState,
            createdAt = now,
            updatedAt = now,
        )
        // The unique branch index prevents regeneration/retries from silently creating a new ledger.
        requireWritableReports()
        run.decodeReport()
        dao.insertRun(run)
        return requireNotNull(latestForBranch(binding.conversationId, binding.branchId)).also {
            it.requireMatchingBinding(binding)
        }
    }

    suspend fun get(id: String): CodingRun? = dao.get(id)?.toModel()

    internal suspend fun chargeRequest(id: String, tokens: Long?, complete: Boolean): Boolean {
        // Providers report tokens but no authoritative price for this request.
        updateVerification(id) { report ->
            report.copy(repair = report.repair.charge(tokens, micros = null, complete = complete))
        }
        return requireRun(id).verification.repairBlock != null
    }

    internal suspend fun updateVerification(id: String, transform: (CodingVerification) -> CodingVerification) {
        requireWritableReports()
        repeat(3) {
            val row = requireNotNull(dao.get(id))
            val previous = row.run.verificationReport ?: return // Legacy tasks have no frozen checklist.
            val report = row.run.decodeReport()
            val next = transform(report)
            check(next.consistent) { "Invalid verification update" }
            require(next.checks == report.checks) { "Verification criteria are immutable" }
            if (next == report) return
            val encoded = Json.encodeToString(next)
            row.run.copy(verificationReport = encoded).decodeReport()
            if (dao.updateVerification(id, previous, encoded) == 1) return
        }
        error("Verification changed concurrently")
    }

    suspend fun latestForBranch(conversationId: String, branchId: String): CodingRun? =
        dao.forBranch(conversationId, branchId)?.toModel()

    suspend fun forConversation(conversationId: String): List<CodingRun> =
        dao.forConversation(conversationId).map { it.toModel() }

    fun observe(id: String): Flow<CodingRun?> = dao.observe(id).map { it?.toModel() }

    fun observeForBranch(conversationId: String, branchId: String): Flow<CodingRun?> =
        dao.observeForBranch(conversationId, branchId).map { it?.toModel() }

    fun observeConversation(conversationId: String, limit: Int = 100): Flow<List<CodingRun>> =
        dao.observeConversation(conversationId, limit.coerceIn(1, 500)).map { runs -> runs.map { it.toModel() } }

    suspend fun resume(id: String, binding: CodingRunBinding): CodingRun {
        val run = requireRun(id)
        run.requireMatchingBinding(binding)
        require(run.status.canResume || run.status == CodingRunStatus.RUNNING) { "Completed coding task cannot resume" }
        if (run.status == CodingRunStatus.RUNNING) return run
        changeStatus(run, CodingRunStatus.RUNNING, null)
        return requireRun(id)
    }

    suspend fun updatePlan(id: String, steps: List<CodingPlanStep>) {
        require(steps.size <= MAX_PLAN_STEPS) { "Too many plan steps" }
        require(steps.map { it.id }.distinct().size == steps.size) { "Plan step IDs must be unique" }
        steps.forEach {
            require(it.id.isNotBlank() && it.id.length <= 128) { "Plan step ID is invalid" }
            require(it.title.isNotBlank() && it.title.length <= MAX_NOTE_CHARS) { "Plan step title is invalid" }
            require((it.note?.length ?: 0) <= MAX_NOTE_CHARS) { "Plan step note is too large" }
        }
        check(dao.updatePlan(id, JsonInstant.encodeToString(steps), clock()) == 1) {
            "Coding task is missing or already completed"
        }
    }

    /**
     * Persist BEFORE performing the effect. False means a prior attempt already owns this call ID;
     * callers must inspect its original conversation result or reconcile UNKNOWN rather than retry.
     */
    suspend fun recordToolStarted(id: String, toolCallId: String, name: String): Boolean {
        validateToolIdentity(toolCallId, name)
        val run = requireRun(id)
        check(run.status == CodingRunStatus.RUNNING) { "Coding task is not running" }
        val now = clock()
        return dao.recordToolStarted(
            CodingRunToolEntity(
                runId = id,
                toolCallId = toolCallId,
                name = name,
                state = CodingToolState.NOT_STARTED.wireName,
                createdAt = now,
            )
        ).also { claimed -> if (claimed) dao.touch(id, now) }
    }

    /**
     * A completed result is immutable. A duplicate completion can never overwrite the first outcome.
     * Only evidence and references are persisted; never pass tool arguments or stderr as errorCode.
     */
    suspend fun recordToolResult(id: String, evidence: CodingToolEvidence) {
        validateToolIdentity(evidence.toolCallId, evidence.name)
        require(evidence.state == CodingToolState.COMPLETED || evidence.state == CodingToolState.UNKNOWN ||
            evidence.state == CodingToolState.NOT_STARTED) { "Use recordToolStarted before execution" }
        validateEvidence(evidence)
        val run = requireRun(id)
        val now = clock()
        val existing = dao.tool(id, evidence.toolCallId)
        require(existing == null || existing.name == evidence.name) { "Tool call ID was already used by another tool" }
        check(run.status != CodingRunStatus.COMPLETED || existing?.state == CodingToolState.COMPLETED.wireName) {
            "Completed coding task cannot receive new tool executions"
        }
        // Denied/not-started operations also get a ledger entry, without pretending execution occurred.
        dao.insertTool(
            CodingRunToolEntity(
                runId = id,
                toolCallId = evidence.toolCallId,
                name = evidence.name,
                state = CodingToolState.NOT_STARTED.wireName,
                createdAt = now,
                startedAt = evidence.startedAt,
            )
        )
        dao.recordToolResult(
            runId = id,
            toolCallId = evidence.toolCallId,
            state = evidence.state.wireName,
            sessionId = evidence.sessionId,
            exitCode = evidence.exitCode,
            path = evidence.path,
            contentHash = evidence.contentHash,
            logPath = evidence.logPath,
            failed = evidence.failed,
            errorCode = evidence.errorCode,
            finishedAt = evidence.finishedAt ?: now,
        )
        dao.touch(id, now)
    }

    suspend fun setStatus(id: String, status: CodingRunStatus, reason: String? = null) {
        require((reason?.length ?: 0) <= MAX_NOTE_CHARS) { "Coding task reason is too large" }
        val run = requireRun(id)
        if (run.status == status && run.reason == reason) return
        check(run.status != CodingRunStatus.COMPLETED) { "Completed coding task is immutable" }
        if (status == CodingRunStatus.COMPLETED) {
            check(!run.hasUncertainExecution) { "Cannot complete a task with an unknown tool outcome" }
            check(run.plan.all { it.status == CodingStepStatus.COMPLETED || it.status == CodingStepStatus.SKIPPED }) {
                "Cannot complete a task with unfinished plan steps"
            }
        }
        changeStatus(run, status, reason)
    }

    /** Call once during process initialization, before starting/resuming any coding task. */
    suspend fun recoverInterrupted(): Int = dao.recoverInterrupted(clock())

    suspend fun continuationPrompt(id: String): String =
        get(id)?.let(::codingRunContinuationPrompt).orEmpty()

    suspend fun deleteForConversation(conversationId: String) = dao.deleteForConversation(conversationId)

    private suspend fun requireRun(id: String): CodingRun =
        requireNotNull(get(id)) { "Coding task not found: $id" }

    private suspend fun changeStatus(run: CodingRun, status: CodingRunStatus, reason: String?) {
        val now = maxOf(clock(), run.updatedAt + 1)
        val endedAt = when (status) {
            CodingRunStatus.COMPLETED, CodingRunStatus.CANCELLED, CodingRunStatus.FAILED,
            CodingRunStatus.INTERRUPTED -> now
            else -> null
        }
        check(
            dao.changeStatus(
                run.id, status.wireName, reason, now, endedAt, run.status.wireName, run.updatedAt,
            ) == 1
        ) { "Coding task changed concurrently; reload its state before continuing" }
    }

    private fun CodingRunWithTools.toModel() = CodingRun(
        id = run.id,
        binding = CodingRunBinding(
            run.conversationId, run.branchId, run.assistantId, run.workspaceId, run.projectRoot, run.cwd,
        ),
        goal = run.goal,
        status = CodingRunStatus.fromWire(run.status),
        plan = JsonInstant.decodeFromString<List<CodingPlanStep>>(run.planJson),
        constraints = JsonInstant.decodeFromString<List<String>>(run.constraintsJson),
        verificationCriteria = JsonInstant.decodeFromString<List<String>>(run.verificationJson),
        verification = run.verificationReport?.let {
            try {
                run.decodeReport()
            } catch (_: IllegalArgumentException) {
                CodingVerification(blocked = true)
            }
        } ?: CodingVerification(),
        repositoryState = run.repositoryState,
        tools = tools.sortedWith(compareBy<CodingRunToolEntity> { it.createdAt }.thenBy { it.toolCallId }).map {
            CodingToolEvidence(
                toolCallId = it.toolCallId,
                name = it.name,
                state = CodingToolState.fromWire(it.state),
                sessionId = it.sessionId,
                exitCode = it.exitCode,
                path = it.path,
                contentHash = it.contentHash,
                logPath = it.logPath,
                failed = it.failed,
                errorCode = it.errorCode,
                startedAt = it.startedAt,
                finishedAt = it.finishedAt,
            )
        },
        createdAt = run.createdAt,
        updatedAt = run.updatedAt,
        endedAt = run.endedAt,
        reason = run.reason,
    )

    private fun validateNotes(notes: List<String>) {
        require(notes.size <= MAX_PLAN_STEPS && notes.all { it.length <= MAX_NOTE_CHARS }) {
            "Coding task notes are too large"
        }
    }

    private fun validateToolIdentity(toolCallId: String, name: String) {
        require(toolCallId.isNotBlank() && toolCallId.length <= 256) { "Invalid tool call ID" }
        require(name.isNotBlank() && name.length <= 256) { "Invalid tool name" }
    }

    private fun validateEvidence(evidence: CodingToolEvidence) {
        for (reference in listOf(evidence.sessionId, evidence.path, evidence.contentHash, evidence.logPath)) {
            require((reference?.length ?: 0) <= 4096 && reference?.contains('\u0000') != true) {
                "Invalid tool evidence reference"
            }
        }
        require(evidence.errorCode == null || evidence.errorCode.matches(Regex("[A-Za-z0-9_.:-]{1,128}"))) {
            "Error code must be a stable identifier, not tool output"
        }
    }

    companion object {
        private const val MAX_GOAL_CHARS = 64 * 1024
        private const val MAX_REPOSITORY_STATE_CHARS = 32 * 1024
        private const val MAX_PLAN_STEPS = 64
        private const val MAX_NOTE_CHARS = 2000
    }
}
