package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.app.core.data.ai.limitRootChecks
import heizige.kk.khatkit.app.core.data.ai.callsForExecution
import heizige.kk.khatkit.app.core.data.ai.hasBoundReview
import heizige.kk.khatkit.app.core.data.ai.tools.AgentSetup
import heizige.kk.khatkit.app.core.data.ai.tools.deviceError
import heizige.kk.khatkit.ai.ui.ToolApprovalState
import heizige.kk.khatkit.app.feature.chat.data.AgentExecutionJournal
import heizige.kk.khatkit.app.feature.chat.data.CodingRun
import heizige.kk.khatkit.app.feature.chat.data.CodingRunBinding
import heizige.kk.khatkit.app.feature.chat.data.CodingRunStatus
import heizige.kk.khatkit.app.feature.chat.data.CodingStepStatus
import heizige.kk.khatkit.app.feature.chat.data.CodingToolEvidence
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AgentTaskManagerTest {
    @get:Rule val temp = TemporaryFolder()
    private val branch = UUID.randomUUID().toString()
    private val journal get() = AgentExecutionJournal(temp.root)
    private fun manager(id: String = branch, project: String = "p") =
        AgentTaskManager(journal, id, "goal", project, null)
    private fun call(id: String) = UIMessagePart.Tool(id, "read", "{}")
    private fun done(id: String) = call(id).copy(output = listOf(UIMessagePart.Text("result $id")))

    @Test fun restoredBatchCannotRepeatCommittedOrUncertainOperationsEvenUsingSingleTools() {
        val write = """{"action":"write","path":"folder:/a","expected_sha256":"absent","text":"hello"}"""
        val delete = """{"action":"delete","path":"folder:/b","expected_sha256":"old"}"""
        val later = """{"action":"delete","path":"folder:/c","expected_sha256":"other"}"""
        val batch = UIMessagePart.Tool("batch", "device_file_batch", """{"operations":[$write,$delete,$later]}""")
        val result = batch.copy(output = listOf(UIMessagePart.Text(
            """{"ok":false,"code":"FILE_OPERATION_FAILED","completed":[{"path":"folder:/a"}],"stopped_at":1}""")))
        val task = manager()
        assertTrue(task.claim(batch))
        task.finish(result)
        task.stop("paused")
        val restored = manager()
        assertEquals(1, journal.read(branch)!!.calls.single().evidence?.fileBatchStoppedAt)
        assertTrue(restored.blocksRetry(batch.copy(toolCallId = "again")))
        assertTrue(restored.blocksRetry(UIMessagePart.Tool("write", "device_file_write", write)))
        assertTrue(restored.blocksRetry(UIMessagePart.Tool("delete", "device_file_delete", delete)))
        assertFalse(restored.blocksRetry(UIMessagePart.Tool("inspect", "device_file_read", """{"path":"folder:/b"}""")))
        assertFalse(restored.blocksRetry(batch.copy(toolCallId = "remaining", input = """{"operations":[$later]}""")))
        assertEquals(result, restored.result(batch))
    }

    @Test fun onlyWaitingBoundApprovalPreservesAutomaticSiblingsForPreflight() {
        val auto = call("before").copy(toolName = "device_info")
        val pending = call("review").copy(toolName = "verify_root_access", approvalState = ToolApprovalState.Pending)
        val approved = pending.copy(approvalState = ToolApprovalState.Approved)
        val task = manager()
        task.checkpoint(true)
        for (review in listOf(pending, approved)) {
            val parts = listOf(auto, review, auto.copy(toolCallId = "after"))
            val restored = UIMessage.assistant("").copy(parts = journal.restore(branch, parts)!!)
            assertTrue(restored.getTools().hasBoundReview())
            assertEquals(parts, restored.callsForExecution(resuming = true, ownsBatch = true))
            assertEquals(listOf(review), restored.callsForExecution(resuming = true, ownsBatch = false))
        }
        assertTrue((journal.restore(branch, listOf(auto))!!.first() as UIMessagePart.Tool).isExecuted)
        task.checkpoint(false)
        assertTrue((journal.restore(branch, listOf(auto, approved))!!.first() as UIMessagePart.Tool).isExecuted)
    }

    @Test fun refusingOnePermissionClosesTheWholeBatchWithoutStartingOrChargingAnySibling() {
        val denied = call("first").copy(toolName = "verify_root_access", approvalState = ToolApprovalState.Denied("no"))
        val pending = call("second").copy(toolName = "device_apps", approvalState = ToolApprovalState.Pending)
        val batch = UIMessage.assistant("").copy(parts = listOf(done("old"), denied, pending, call("auto")))
        manager().checkpoint(true)
        val stopped = journal.denyBatch(branch, batch, null)
        assertEquals(done("old"), stopped.getTools().first())
        assertTrue(stopped.getTools().all { it.isExecuted && !it.isPending })
        val saved = journal.read(branch)!!
        assertEquals("paused", saved.state)
        assertEquals(256, saved.remaining)
        assertEquals(listOf("denied", "not_started", "not_started"), saved.calls.map { it.evidence?.outcome })
        assertTrue(manager().blocksRetry(denied.copy(toolCallId = "again")))
        assertEquals(stopped.parts, journal.restore(branch, batch.parts))
        journal.denyBatch(branch, batch, null)
        assertEquals(saved, journal.read(branch))
    }

    @Test fun oneRootReviewPerBatchAndOneProbePerUserRequestEvenAfterRestart() {
        val first = call("first").copy(toolName = "verify_root_access")
        val next = first.copy(toolCallId = "second")
        val unrelated = call("info").copy(toolName = "device_info")
        val batch = UIMessage.assistant("").copy(parts = listOf(first, unrelated, next)).limitRootChecks()
        assertEquals(listOf(first, unrelated), batch.getTools().filterNot { it.isExecuted })
        assertTrue((batch.getTools().last().output.single() as UIMessagePart.Text).text.contains("ROOT_CHECK_DUPLICATE"))
        for (state in listOf("ready", "not_granted", "timeout", "error", "stale")) {
            val id = UUID.randomUUID().toString()
            val task = manager(id)
            task.claim(first)
            task.finish(first.copy(output = listOf(UIMessagePart.Text("""{"root":{"verification":"$state"}}"""))))
            assertTrue(manager(id).blocksRetry(next))
            assertFalse(manager(id).blocksRetry(unrelated))
            assertFalse(manager().blocksRetry(next))
        }
    }

    @Test fun rootReceiptsDescribeOnlyTheObservedCheckAndIgnoreScriptClaims() {
        val task = manager()
        fun check(id: String, verification: String, tool: String = "verify_root_access"): AgentReceipt {
            val request = call(id).copy(toolName = tool, approvalState = ToolApprovalState.Approved)
            task.claim(request)
            val result = """{"root":{"verification":"$verification"},"status":"assertion_passed"}"""
            task.finish(request.copy(startedAt = kotlin.time.Clock.System.now(), output = listOf(UIMessagePart.Text(result))))
            return journal.read(branch)!!.calls.last().receipt(false)
        }
        assertEquals(AgentReceipt.ROOT_VERIFIED, check("one", "ready"))
        assertTrue(journal.read(branch)!!.showProgress(AgentStatus.FINISHED))
        assertEquals(AgentReceipt.ROOT_NOT_GRANTED, check("two", "not_granted"))
        assertEquals(AgentReceipt.ROOT_UNVERIFIED, check("three", "stale"))
        assertEquals(AgentReceipt.RETURNED, check("four", "ready", "run_script"))
        val old = journal.read(branch)!!.calls.first().copy(evidence = null)
        assertEquals(AgentReceipt.RECORDED, old.receipt(false))
        assertEquals(AgentReceipt.UNKNOWN, old.copy(result = null).receipt(false))
    }

    @Test fun cardAncestryIsDurableBeforeAndAfterParentFinishes() {
        val task = manager()
        val request = call("flow").copy(toolName = "khatkit__run_flow")
        task.claim(request)
        val parent = UUID.randomUUID().toString()
        val child = UUID.randomUUID().toString()
        task.attachCardRun("flow", parent)
        task.attachCardRun("flow", child)
        task.attachCardRun("flow", child)
        assertEquals(listOf(parent, child), journal.read(branch)!!.calls.single().cardRuns)
        task.finish(request.copy(output = listOf(UIMessagePart.Text("done"))))
        assertEquals(listOf(parent, child), journal.read(branch)!!.calls.single().cardRuns)
        assertThrows(IllegalArgumentException::class.java) { task.attachCardRun("flow", UUID.randomUUID().toString()) }
    }

    @Test fun deniedFlowStopsCardRetryEvenUnderAnotherName() {
        val task = manager()
        val flow = call("flow").copy(toolName = "khatkit__run_flow")
        task.claim(flow)
        task.finish(flow.copy(output = listOf(UIMessagePart.Text("""{"ok":false,"code":"CARD_DENIED"}"""))))
        val record = journal.read(branch)!!.calls.single()
        assertTrue(record.failed)
        assertEquals("CARD_DENIED", record.evidence?.code)
        assertEquals(AgentReceipt.DENIED, record.receipt(false))
        assertTrue(manager().blocksRetry(call("direct").copy(toolName = "khatkit__child")))
        assertFalse(manager().blocksRetry(call("info").copy(toolName = "device_info")))
        assertFalse(manager(UUID.randomUUID().toString()).blocksRetry(flow.copy(toolCallId = "new")))
    }

    @Test fun onlyApprovedExecutedReceiptsSupplyPrivateTools() {
        val task = manager()
        fun trial(id: String, approval: ToolApprovalState, output: String) {
            val request = UIMessagePart.Tool(id, "run_script", """{"language":"javascript","code":"return args.x"}""",
                approvalState = approval)
            task.claim(request)
            task.finish(request.copy(startedAt = kotlin.time.Clock.System.now(), output = listOf(UIMessagePart.Text(output))))
        }
        assertNull(task.latestTrial(emptyList(), "missing"))
        trial("one", ToolApprovalState.Auto, "1")
        assertNull(task.latestTrial(emptyList(), null))
        trial("two", ToolApprovalState.Approved, "2")
        assertEquals("two", manager().latestTrial(emptyList(), null)?.tool?.toolCallId)
        trial("three", ToolApprovalState.Approved, """{"error":"FAILED"}""")
        assertNull(task.latestTrial(emptyList(), null))
        assertEquals("two", task.latestTrial(emptyList(), "two")?.tool?.toolCallId)
        assertNull(manager(UUID.randomUUID().toString()).latestTrial(emptyList(), "two"))
    }

    @Test fun refusalStopsFreshIdsAcrossRestartWithoutClaimingAnExecution() {
        val task = manager()
        val denied = UIMessagePart.Tool("one", "verify_root_access", "{}",
            approvalState = ToolApprovalState.Denied("no"),
            output = listOf(UIMessagePart.Text("""{"not_started":true,"error":"approval_denied","code":"USER_DENIED"}""")))
        task.finish(denied)
        val saved = journal.read(branch)!!
        assertEquals(256, saved.remaining)
        val evidence = saved.calls.single().evidence!!
        assertEquals("denied", evidence.outcome)
        assertNull(evidence.backend)
        assertNull(evidence.startedMs)
        val next = UIMessagePart.Tool("two", "verify_root_access", "{}")
        assertTrue(manager().blocksRetry(next))
        assertFalse(manager(UUID.randomUUID().toString()).blocksRetry(next))
    }

    @Test fun retryLimitsDistinguishChangesAndDoNotTrustScriptClaimsOfVerification() {
        val task = manager()
        fun script(id: String, value: Int) = UIMessagePart.Tool(id, "run_script",
            """{"language":"javascript","code":"return $value"}""")
        for (i in 1..4) {
            val call = script("$i", maxOf(2, i))
            assertFalse(task.blocksRetry(call))
            task.claim(call)
            task.finish(call.copy(output = listOf(UIMessagePart.Text("""{"error":"E","code":"E"}"""))))
            if (i == 2) assertTrue(task.blocksRetry(script("same", 2)))
        }
        assertTrue(manager().blocksRetry(script("fifth", 5)))
        val other = UUID.randomUUID().toString()
        val independent = manager(other)
        val ok = script("six", 6)
        independent.claim(ok)
        independent.finish(ok.copy(output = listOf(UIMessagePart.Text("""{"status":"assertion_passed"}"""))))
        assertEquals("returned_unverified", journal.read(other)!!.calls.single().evidence?.outcome)
    }

    @Test fun lightweightUntilFirstCheckpoint() {
        val task = manager()
        task.stop("finished")
        assertNull(journal.read(branch))
        task.checkpoint(true)
        assertEquals("waiting", journal.read(branch)?.state)
        task.stop("paused")
        assertEquals("paused", journal.read(branch)?.state)
    }

    @Test fun searchHintSurvivesReopeningWithoutTreatingDiscoveryAsAnExecutionFailure() {
        val task = manager()
        val search = call("find").copy(toolName = "tool_search")
        val hint = deviceError("FOLDER_REQUIRED")
        task.claim(search)
        task.finish(search.copy(output = listOf(UIMessagePart.Text("""[{"name":"device_info"},$hint]"""))))
        val snapshot = journal.read(branch)!!
        assertEquals(AgentSetup.FOLDER, snapshot.setup())
        assertFalse(snapshot.calls.single().failed)
        assertTrue(snapshot.showProgress(AgentStatus.FINISHED))
        task.claim(call("later"))
        assertNull(journal.read(branch)!!.setup())
        task.finish(done("later"))
        assertNull(journal.read(branch)!!.setup())
    }

    @Test fun navigationDoesNotComeFromGuestOutputOrUnrecognizedActions() {
        val task = manager()
        val hint = deviceError("ROOT_APP_DISABLED").toString()
        for ((name, output) in listOf(
            "run_script" to hint, "local__demo" to hint, "khatkit__demo" to hint,
            "tool_search" to """[{"ok":false,"code":"FOLDER_REQUIRED","next_action":"open_permissions"}]""",
            "device_apps" to deviceError("USER_DENIED").toString(),
            "verify_root_access" to deviceError("PERMISSION_REVOKED").toString(),
        )) {
            val request = call(name).copy(toolName = name)
            task.claim(request)
            task.finish(request.copy(output = listOf(UIMessagePart.Text(output))))
            assertNull(name, journal.read(branch)!!.setup())
        }
    }

    @Test fun failedDeviceAndProjectCallsLinkOnlyToExpectedSettings() {
        val task = manager()
        for ((name, code, expected) in listOf(
            Triple("device_info", "CAPABILITY_DISABLED", AgentSetup.CAPABILITIES),
            Triple("verify_root_access", "ROOT_APP_DISABLED", AgentSetup.PERMISSIONS),
            Triple("device_action", "ACCESSIBILITY_DISCONNECTED", AgentSetup.PERMISSIONS),
            Triple("device_file_write", "FOLDER_REVOKED", AgentSetup.FOLDER),
            Triple("moonbit_build", "TOOLCHAIN_MISSING", AgentSetup.WORKSPACE),
        )) {
            val request = call(name).copy(toolName = name)
            task.claim(request)
            task.finish(request.copy(output = listOf(UIMessagePart.Text(deviceError(code).toString()))))
            assertEquals(expected, journal.read(branch)!!.setup())
        }
        task.finish(call("unsupported").copy(output = listOf(UIMessagePart.Text(
            """{"ok":false,"code":"MODEL_TOOL_UNSUPPORTED","not_started":true}"""
        ))))
        assertEquals(AgentSetup.MODEL, journal.read(branch)!!.setup())
    }

    @Test fun routineLookupsAreNotProgressAndOldEmptyCodingRowsStayHidden() {
        val task = manager()
        for (name in listOf("tool_search", "web_search", "memory_search")) {
            task.claim(call(name).copy(toolName = name))
            task.finish(done(name).copy(toolName = name))
        }
        val snapshot = journal.read(branch)!!
        assertFalse(snapshot.showProgress(AgentStatus.RUNNING))
        assertFalse(snapshot.showProgress(AgentStatus.FINISHED))
        assertFalse(snapshot.copy(plan = listOf("[x] lookup")).showProgress(AgentStatus.COMPLETED))
        val old = CodingRun("id", CodingRunBinding("chat", branch, "assistant", "ws"), "hello",
            CodingRunStatus.COMPLETED, createdAt = 0, updatedAt = 0)
        assertFalse(old.hasProjectProgress)
        assertFalse(old.copy(tools = listOf(CodingToolEvidence("a", "web_search"))).hasProjectProgress)
        assertTrue(old.copy(tools = listOf(CodingToolEvidence("b", "workspace_edit_file"))).hasProjectProgress)
        assertTrue(old.copy(status = CodingRunStatus.WAITING_APPROVAL).hasProjectProgress)
    }

    @Test fun projectActivationKeepsChecklistReceiptsAndBranchOwnership() = runBlocking {
        val task = manager()
        task.claim(call("a"))
        task.finish(done("a"))
        task.planTool.execute(Json.parseToJsonElement("""{"steps":["[x] research","[ ] edit"]}"""))
        val first = journal.read(branch)!!
        task.bindCodingRun("run")
        assertEquals(first.copy(codingRun = "run"), journal.read(branch))
        val restored = AgentTaskManager(journal, branch, "goal", "p", "run")
        assertEquals(done("a"), restored.result(call("a")))
        assertEquals(listOf(CodingStepStatus.COMPLETED, CodingStepStatus.PENDING),
            restored.codingSteps().map { it.status })
        assertTrue(runCatching { restored.bindCodingRun("other") }.isFailure)
        assertTrue(runCatching { manager() }.isFailure)
    }

    @Test fun amendmentStaysOnItsBranchAndSurvivesAPauseWithoutLosingResults() {
        val task = manager()
        task.claim(call("1"))
        task.finish(done("1"))
        assertFalse(task.amend("wrong", "different"))
        assertTrue(task.amend(branch, "keep the current file intact"))
        assertTrue(task.hasNewGoal())
        task.stop("finished")
        assertEquals("paused", journal.read(branch)!!.state)
        val next = manager()
        assertTrue(next.hasNewGoal())
        assertEquals(listOf("keep the current file intact"), next.instructions())
        assertFalse(next.hasNewGoal())
        assertEquals(done("1"), next.result(call("1")))
        next.checkpoint(true)
        assertFalse(next.amend(branch, "cannot alter an approval"))
        next.stop("finished")
        val queued = UUID.randomUUID().toString()
        manager(queued).checkpoint(false)
        assertNotEquals(journal.read(branch)!!.id, journal.read(queued)!!.id)
        assertTrue(manager(queued).instructions().isEmpty())
    }

    @Test fun crashRestoresOnlyExactResultsAndBlocksTheRest() {
        val task = manager()
        val stale = manager()
        assertTrue(task.claim(call("a")))
        assertTrue(runCatching { stale.claim(call("a")) }.isFailure)
        task.finish(done("a"))
        task.claim(call("b"))
        val restored = journal.restore(branch, listOf(call("a"), call("b"), call("c")))!!
        assertEquals(done("a"), restored.first())
        assertTrue(restored[1].toString().contains("execution_outcome_unknown"))
        assertTrue(restored[2].toString().contains("not_started"))
        val resume = manager()
        assertFalse(resume.claim(call("a")))
        assertEquals(done("a"), resume.result(call("a")))
        assertNull(resume.result(call("a").copy(input = "other")))
        assertTrue(runCatching { resume.claim(call("b")) }.isFailure)
        assertTrue(runCatching { resume.claim(call("c")) }.isFailure)
        assertTrue(runCatching { manager(project = "other") }.isFailure)
    }

    @Test fun parallelReceiptsAndPlanStayOnTheOriginalUserMessage() = runBlocking {
        val task = manager()
        task.planTool.execute(Json.parseToJsonElement("""{"steps":["read","verify"]}"""))
        kotlinx.coroutines.coroutineScope {
            repeat(8) { launch(Dispatchers.IO) {
                task.claim(call("$it"))
                task.finish(done("$it"))
            } }
        }
        task.stop("finished")
        val first = journal.read(branch)!!
        assertEquals(248, first.remaining)
        assertEquals(8, first.calls.mapNotNull(journal::result).distinct().size)
        val next = UUID.randomUUID().toString()
        assertEquals("paused", first.state)
        manager(next).checkpoint(false)
        assertNotEquals(first.id, journal.read(next)?.id)
        assertTrue(journal.read(next)!!.plan.isEmpty())
        assertTrue(journal.read(next)!!.calls.isEmpty())
        val resumed = manager()
        resumed.begin(first)
        assertEquals(listOf("read", "verify"), journal.read(branch)?.plan)
        assertFalse(resumed.claim(call("1")))
        assertEquals(done("1"), resumed.result(call("1")))
    }

    @Test fun unfinishedPlanResumesAndCompletedPlanRemainsVisible() = runBlocking {
        val task = manager()
        task.planTool.execute(Json.parseToJsonElement("""{"steps":["- [X] read","[ ] verify"]}"""))
        assertEquals("paused", task.stop("finished"))
        val paused = journal.read(branch)!!
        assertTrue(paused.canResume)
        assertEquals(listOf(AgentStep("read", true), AgentStep("verify", false)), paused.plan.map { it.agentStep() })
        assertTrue(paused.copy(state = "finished").canResume)
        val resumed = manager()
        resumed.begin(paused)
        assertEquals("running", journal.read(branch)!!.state)
        assertTrue(runCatching { manager().begin(paused) }.isFailure)
        resumed.planTool.execute(Json.parseToJsonElement("""{"steps":["[x] read","[x] verify"]}"""))
        resumed.stop("finished")
        val finished = journal.read(branch)!!
        assertFalse(finished.canResume)
        val status = finished.status(false, emptyList())
        assertEquals(AgentStatus.COMPLETED, status)
        assertTrue(finished.showProgress(status))
        assertTrue(runCatching { manager().begin(finished) }.isFailure)
        val next = UUID.randomUUID().toString()
        manager(next).checkpoint(false)
        assertNotEquals(finished.id, journal.read(next)!!.id)
        assertTrue(journal.read(next)!!.plan.isEmpty())
    }

    @Test fun amendmentsKeepThePlanUntilTheAssistantRevisesIt() = runBlocking {
        val task = manager()
        val plan = Json.parseToJsonElement("""{"steps":["[x] read","[x] verify"]}""")
        task.planTool.execute(plan)
        assertTrue(task.amend(branch, "also summarize"))
        assertTrue(runCatching { task.planTool.execute(plan) }.isFailure)
        assertEquals(listOf("also summarize"), task.instructions())
        assertEquals("paused", task.stop("finished"))
        val paused = journal.read(branch)!!
        assertTrue(paused.planNeedsReview)
        assertEquals(2, paused.plan.size)
        val resumed = manager()
        resumed.begin(paused)
        resumed.planTool.execute(Json.parseToJsonElement("""{"steps":["[x] read","[x] verify","[x] summarize"]}"""))
        assertEquals("finished", resumed.stop("finished"))
        assertFalse(journal.read(branch)!!.planNeedsReview)
    }

    @Test fun waitingInterruptedUnknownAndBudgetStatesAreDistinct() {
        val task = manager()
        task.checkpoint(true)
        val waiting = journal.read(branch)!!
        assertEquals(AgentStatus.ANSWER, waiting.status(false, listOf("ask_user")))
        assertEquals(AgentStatus.APPROVAL, waiting.status(false, listOf("write")))
        task.checkpoint(false)
        val idle = journal.read(branch)!!
        assertEquals(AgentStatus.INTERRUPTED, idle.status(false, emptyList()))
        assertFalse(idle.showProgress(AgentStatus.RUNNING))
        assertTrue(idle.canResume)
        assertFalse(idle.copy(remaining = 0).canResume)
        assertEquals(AgentStatus.LIMIT, idle.copy(remaining = 0).status(false, emptyList()))
        task.claim(call("1"))
        val uncertain = journal.read(branch)!!
        assertEquals(AgentStatus.RUNNING, uncertain.status(true, emptyList()))
        assertEquals(AgentStatus.UNKNOWN, uncertain.status(false, emptyList()))
        assertFalse(uncertain.canResume)
        assertTrue(runCatching { manager().begin(uncertain) }.isFailure)
    }

    @Test fun toolErrorsAreRecordedSeparatelyFromGenerationFailure() {
        val task = manager()
        task.claim(call("1"))
        task.finish(call("1").copy(output = listOf(UIMessagePart.Text("""{"error":"offline"}"""))))
        task.stop("failed")
        val failed = journal.read(branch)!!
        assertTrue(failed.calls.single().failed)
        assertEquals(AgentStatus.FAILED, failed.status(false, emptyList()))
        assertTrue(failed.canResume)
        assertTrue(failed.showProgress(AgentStatus.FAILED))
        assertFalse(failed.showProgress(AgentStatus.FINISHED))
    }
}
