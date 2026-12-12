package heizige.kk.khatkit.app.feature.chat

import heizige.kk.khatkit.app.core.data.db.dao.CodingRunDAO
import heizige.kk.khatkit.app.core.data.db.dao.CodingRunWithTools
import heizige.kk.khatkit.app.core.data.db.entity.CodingRunEntity
import heizige.kk.khatkit.app.core.data.db.entity.CodingRunToolEntity
import heizige.kk.khatkit.app.feature.chat.data.CodingPlanStep
import heizige.kk.khatkit.app.feature.chat.data.CodingRunBinding
import heizige.kk.khatkit.app.feature.chat.data.CodingRunRepository
import heizige.kk.khatkit.app.feature.chat.data.CodingRunStatus
import heizige.kk.khatkit.app.feature.chat.data.CodingStepStatus
import heizige.kk.khatkit.app.feature.chat.data.CodingToolEvidence
import heizige.kk.khatkit.app.feature.chat.data.CodingToolState
import heizige.kk.khatkit.app.feature.chat.data.CodingVerification
import heizige.kk.khatkit.app.feature.chat.data.CodingVerificationStatus
import heizige.kk.khatkit.app.feature.chat.data.VerificationTarget
import heizige.kk.khatkit.app.feature.chat.data.VerificationAttempt
import heizige.kk.khatkit.app.feature.chat.helper.latestForVerification
import heizige.kk.khatkit.app.feature.chat.data.VerificationCheck
import heizige.kk.khatkit.app.feature.chat.data.VerificationKind
import heizige.kk.khatkit.app.feature.chat.data.codingRunContinuationPrompt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Repository contract tests use a DAO double. SQL migration/transaction behaviour is deliberately
 * not claimed here: those require the existing Room instrumentation environment.
 */
class CodingRunRepositoryTest {
    private val binding = CodingRunBinding("conversation", "user-message", "assistant", "workspace")

    @Test
    fun `queued snapshot uses the failed retry even when the inputs did not change`() = runBlocking {
        val runs = CodingRunRepository(FakeCodingRunDAO())
        val check = VerificationCheck("moon check", VerificationKind.COMPILE, "user")
        val target = VerificationTarget(binding.workspaceId, binding.cwd, "rev", "files", "moon")
        val id = runs.start(binding, "fix", verification = CodingVerification(listOf(check))).id
        val first = VerificationAttempt(id, "first", check.command, target, 1, CodingVerificationStatus.PASSED, 0,
            finishedAt = 2, logPath = "command_sessions/first")
        runs.updateVerification(id) { it.copy(current = target, attempts = listOf(first)) }
        val queued = requireNotNull(runs.get(id))
        assertEquals(CodingVerificationStatus.PASSED, queued.verification.status)
        val failed = first.copy(sessionId = "retry", startedAt = 3, finishedAt = 4, exitCode = 1,
            status = CodingVerificationStatus.FAILED, logPath = "command_sessions/retry")
        runs.updateVerification(id) { it.copy(attempts = it.attempts + failed) }
        assertEquals(CodingVerificationStatus.FAILED, runs.latestForVerification(queued).verification.status)
    }

    @Test
    fun `verification survives reopen and refuses checklist loss or unreadable data`() = runBlocking {
        val dao = FakeCodingRunDAO()
        val runs = CodingRunRepository(dao)
        val report = CodingVerification(listOf(VerificationCheck("moon test", VerificationKind.TEST, "user")))
        val run = runs.start(binding, "test", verification = report)
        assertEquals(listOf("moon test"), run.verificationCriteria)
        runs.updateVerification(run.id) { it.copy(blocked = true) }
        assertEquals(report.copy(blocked = true), CodingRunRepository(dao).get(run.id)!!.verification)
        expectFailure { runs.updateVerification(run.id) { CodingVerification() } }
        val saved = dao.get(run.id)!!.run.verificationReport
        assertEquals(1, dao.updateVerification(run.id, saved, "broken"))
        expectFailure { runs.updateVerification(run.id) { report } }
        val reopened = CodingRunRepository(dao)
        val other = binding.copy(branchId = "new")
        expectFailure { reopened.start(other, "next", verification = report) }
        assertEquals(null, dao.forBranch(other.conversationId, other.branchId))
        assertEquals("broken", dao.get(run.id)!!.run.verificationReport)
        assertEquals(1, dao.updateVerification(run.id, "broken", requireNotNull(saved)))
        assertEquals(other, CodingRunRepository(dao).start(other, "next", verification = report).binding)
    }

    @Test
    fun `regeneration keeps one branch ledger and preserves its original binding`() = runBlocking {
        val repository = repository()
        val first = repository.start(binding, "Fix the failing parser test")
        val repeated = repository.start(binding, "Retry generation")
        assertEquals(first.id, repeated.id)
        assertEquals(first.goal, repeated.goal)
        expectFailure { repository.start(binding.copy(workspaceId = "other"), "Switch project") }
        assertEquals(first.binding, repository.get(first.id)!!.binding)
    }

    @Test
    fun `interrupted started call cannot be replayed and completed facts survive recovery`() = runBlocking {
        val repository = repository()
        val run = repository.start(binding, "Modify and test")
        assertTrue(repository.recordToolStarted(run.id, "edit", "workspace_edit_file"))
        repository.recordToolResult(run.id, CodingToolEvidence("edit", "workspace_edit_file", path = "/workspace/main.py"))
        assertTrue(repository.recordToolStarted(run.id, "test", "workspace_shell"))
        repository.recoverInterrupted()
        val recovered = repository.get(run.id)!!
        assertEquals(CodingRunStatus.INTERRUPTED, recovered.status)
        assertEquals(CodingToolState.COMPLETED, recovered.toolState("edit"))
        assertEquals(CodingToolState.UNKNOWN, recovered.toolState("test"))
        repository.resume(run.id, binding)
        assertFalse(repository.recordToolStarted(run.id, "edit", "workspace_edit_file"))
        assertFalse(repository.recordToolStarted(run.id, "test", "workspace_shell"))
        expectFailure { repository.setStatus(run.id, CodingRunStatus.COMPLETED) }
        repository.recordToolResult(run.id, CodingToolEvidence("test", "workspace_shell", exitCode = 0))
        repository.setStatus(run.id, CodingRunStatus.COMPLETED)
        assertEquals(CodingRunStatus.COMPLETED, repository.get(run.id)!!.status)
    }

    @Test
    fun `approval denial remains not executed after resume`() = runBlocking {
        val repository = repository()
        val run = repository.start(binding, "Run a check")
        repository.setStatus(run.id, CodingRunStatus.WAITING_APPROVAL)
        repository.resume(run.id, binding)
        repository.recordToolResult(
            run.id,
            CodingToolEvidence("denied", "workspace_shell", state = CodingToolState.NOT_STARTED, errorCode = "denied"),
        )
        assertFalse(repository.recordToolStarted(run.id, "denied", "workspace_shell"))
        assertEquals(CodingToolState.NOT_STARTED, repository.get(run.id)!!.toolState("denied"))
    }

    @Test
    fun `completed outcome is immutable and cannot be replaced by a later duplicate`() = runBlocking {
        val repository = repository()
        val run = repository.start(binding, "Run tests")
        assertTrue(repository.recordToolStarted(run.id, "check", "workspace_shell"))
        repository.recordToolResult(run.id, CodingToolEvidence("check", "workspace_shell", exitCode = 2, failed = true))
        repository.recordToolResult(run.id, CodingToolEvidence("check", "workspace_shell", exitCode = 0))
        assertEquals(2, repository.get(run.id)!!.tools.single().exitCode)
        assertTrue(repository.get(run.id)!!.tools.single().failed)
    }

    @Test
    fun `unfinished plan cannot become completed through a model final reply`() = runBlocking {
        val repository = repository()
        val run = repository.start(binding, "Implement a new parameter")
        repository.updatePlan(run.id, listOf(CodingPlanStep("verify", "Run the parameter tests")))
        expectFailure { repository.setStatus(run.id, CodingRunStatus.COMPLETED) }
        repository.updatePlan(
            run.id,
            listOf(CodingPlanStep("verify", "Run the parameter tests", CodingStepStatus.COMPLETED)),
        )
        repository.setStatus(run.id, CodingRunStatus.COMPLETED)
        expectFailure { repository.resume(run.id, binding) }
        expectFailure { repository.updatePlan(run.id, emptyList()) }
    }

    @Test
    fun `continuation includes unknown outcomes and failed checks without tool result bodies`() = runBlocking {
        val repository = repository()
        val run = repository.start(binding, "Correct the parser")
        repository.recordToolStarted(run.id, "change", "workspace_edit_file")
        repository.recordToolResult(
            run.id,
            CodingToolEvidence("check", "workspace_shell", exitCode = 1, failed = true, logPath = "/logs/test.txt"),
        )
        repository.recoverInterrupted()
        val prompt = repository.continuationPrompt(run.id)
        assertTrue(prompt.contains("Never replay"))
        assertTrue(prompt.contains("\"state\":\"unknown\""))
        assertTrue(prompt.contains("\"exit_code\":1"))
        assertTrue(prompt.contains("/logs/test.txt"))
        assertFalse(prompt.contains("stdout"))
        assertFalse(prompt.contains("stderr"))
    }

    @Test
    fun `restored task reports missing edit history without treating failed writes as changes`() = runBlocking {
        val repository = repository()
        val run = repository.start(binding, "Edit a file")
        repository.recordToolResult(
            run.id,
            CodingToolEvidence("failed", "workspace_write_file", failed = true, contentHash = "a".repeat(64)),
        )
        assertFalse(repository.get(run.id)!!.hasMissingChanges(emptyList()))
        repository.recordToolResult(
            run.id,
            CodingToolEvidence("edit", "workspace_edit_file", path = "/workspace/main.py", contentHash = "b".repeat(64)),
        )
        assertTrue(repository.get(run.id)!!.hasMissingChanges(emptyList()))
    }

    @Test
    fun `large continuation stays valid JSON and marks omitted records`() = runBlocking {
        val repository = repository()
        val run = repository.start(binding, "a".repeat(30_000))
        repeat(100) { index ->
            repository.recordToolResult(run.id, CodingToolEvidence("tool-$index", "workspace_read_file"))
        }
        val prompt = codingRunContinuationPrompt(repository.get(run.id)!!)
        val jsonLine = prompt.lineSequence().first { it.startsWith("{") }
        val facts = Json.parseToJsonElement(jsonLine).jsonObject
        assertEquals("60", facts.getValue("tool_records_omitted").jsonPrimitive.content)
        assertTrue(facts.getValue("goal").jsonPrimitive.content.contains("truncated"))
        assertTrue(prompt.length < 30_000)
    }

    @Test
    fun `binding rejects nonnormalized directories and resume refuses another branch`() = runBlocking {
        expectFailure { CodingRunBinding("c", "b", "a", "w", cwd = "/workspace/../etc") }
        expectFailure { CodingRunBinding("c", "b", "a", "w", cwd = "/workspace//src") }
        expectFailure { CodingRunBinding("c", "b", "a", "w", projectRoot = "/workspace/project", cwd = "/workspace/other") }
        val repository = repository()
        val run = repository.start(binding, "Continue project work")
        repository.setStatus(run.id, CodingRunStatus.PAUSED, "step_limit")
        expectFailure { repository.resume(run.id, binding.copy(branchId = "other-branch")) }
        assertEquals(CodingRunStatus.PAUSED, repository.get(run.id)!!.status)
    }

    private fun repository(): CodingRunRepository {
        var time = 1000L
        var sequence = 0
        return CodingRunRepository(FakeCodingRunDAO(), clock = { time++ }, newId = { "run-${sequence++}" })
    }

    private suspend fun expectFailure(block: suspend () -> Unit) {
        try {
            block()
            throw AssertionError("Expected failure")
        } catch (_: IllegalArgumentException) {
            // Expected.
        } catch (_: IllegalStateException) {
            // Expected.
        }
    }
}

private class FakeCodingRunDAO : CodingRunDAO {
    override suspend fun verificationPage(after: String) = runs.values
        .filter { it.id > after && it.verificationReport != null }.sortedBy { it.id }.take(32)

    private val runs = linkedMapOf<String, CodingRunEntity>()
    private val tools = linkedMapOf<Pair<String, String>, CodingRunToolEntity>()

    override suspend fun insertRun(run: CodingRunEntity): Long {
        if (run.id in runs || runs.values.any { it.conversationId == run.conversationId && it.branchId == run.branchId }) return -1
        runs[run.id] = run
        return runs.size.toLong()
    }

    override suspend fun get(id: String): CodingRunWithTools? = runs[id]?.let {
        CodingRunWithTools(it, tools.values.filter { tool -> tool.runId == id })
    }

    override suspend fun forBranch(conversationId: String, branchId: String): CodingRunWithTools? =
        runs.values.firstOrNull { it.conversationId == conversationId && it.branchId == branchId }?.let { get(it.id) }

    override fun observe(id: String): Flow<CodingRunWithTools?> = MutableStateFlow(null)
    override fun observeConversation(conversationId: String, limit: Int): Flow<List<CodingRunWithTools>> = MutableStateFlow(emptyList())

    override fun observeForBranch(conversationId: String, branchId: String): Flow<CodingRunWithTools?> =
        MutableStateFlow(null)

    override suspend fun forConversation(conversationId: String): List<CodingRunWithTools> =
        runs.values.filter { it.conversationId == conversationId }.mapNotNull { get(it.id) }

    override suspend fun updatePlan(id: String, plan: String, now: Long): Int {
        val run = runs[id]?.takeUnless { it.status == "completed" } ?: return 0
        runs[id] = run.copy(planJson = plan, updatedAt = maxOf(run.updatedAt + 1, now))
        return 1
    }

    override suspend fun updateVerification(id: String, previous: String?, report: String): Int {
        val row = runs[id]?.takeIf { it.verificationReport == previous } ?: return 0
        runs[id] = row.copy(verificationReport = report)
        return 1
    }

    override suspend fun changeStatus(
        id: String, status: String, reason: String?, now: Long, endedAt: Long?,
        previousStatus: String, previousUpdatedAt: Long,
    ): Int {
        val run = runs[id] ?: return 0
        if (run.status != previousStatus || run.updatedAt != previousUpdatedAt) return 0
        if (status == "completed" && tools.values.any { it.runId == id && it.state in setOf("started", "unknown") }) return 0
        runs[id] = run.copy(status = status, reason = reason, updatedAt = now, endedAt = endedAt)
        return 1
    }

    override suspend fun insertTool(tool: CodingRunToolEntity): Long {
        val key = tool.runId to tool.toolCallId
        if (key in tools) return -1
        tools[key] = tool
        return tools.size.toLong()
    }

    override suspend fun tool(runId: String, toolCallId: String): CodingRunToolEntity? = tools[runId to toolCallId]

    override suspend fun claimTool(runId: String, toolCallId: String, name: String, now: Long): Int {
        val key = runId to toolCallId
        val tool = tools[key] ?: return 0
        if (runs[runId]?.status != "running" || tool.state != "not_started" || tool.finishedAt != null || tool.name != name) return 0
        tools[key] = tool.copy(state = "started", startedAt = now)
        return 1
    }

    override suspend fun recordToolResult(
        runId: String, toolCallId: String, state: String, sessionId: String?, exitCode: Int?,
        path: String?, contentHash: String?, logPath: String?, failed: Boolean, errorCode: String?, finishedAt: Long,
    ): Int {
        val key = runId to toolCallId
        val tool = tools[key] ?: return 0
        if (tool.state == "completed" || (tool.finishedAt != null && tool.state != "unknown")) return 0
        tools[key] = tool.copy(
            state = state, sessionId = sessionId, exitCode = exitCode, path = path, contentHash = contentHash,
            logPath = logPath, failed = failed, errorCode = errorCode, finishedAt = finishedAt,
        )
        return 1
    }

    override suspend fun touch(runId: String, now: Long) {
        runs[runId]?.let { runs[runId] = it.copy(updatedAt = maxOf(it.updatedAt + 1, now)) }
    }

    override suspend fun interruptRuns(now: Long): Int {
        val inFlight = runs.values.filter { it.status in setOf("running", "waiting_approval", "waiting_user") }
        inFlight.forEach { runs[it.id] = it.copy(status = "interrupted", reason = "process_restarted", endedAt = now, updatedAt = now) }
        return inFlight.size
    }

    override suspend fun interruptTools(): Int {
        val inFlight = tools.values.filter { it.state == "started" }
        inFlight.forEach { tools[it.runId to it.toolCallId] = it.copy(state = "unknown", errorCode = "process_restarted") }
        return inFlight.size
    }

    override suspend fun deleteForConversation(conversationId: String) {
        val ids = runs.values.filter { it.conversationId == conversationId }.map { it.id }
        ids.forEach { runs.remove(it) }
        tools.entries.removeAll { it.value.runId in ids }
    }
}
