package heizige.kk.khatkit.app.feature.chat.helper

import android.app.Application
import androidx.room.Room
import heizige.kk.khatkit.ai.core.TokenUsage
import heizige.kk.khatkit.ai.ui.ToolApprovalState
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.AppScope
import heizige.kk.khatkit.app.core.data.ai.GenerationStopReason
import heizige.kk.khatkit.app.core.data.ai.cancelDeniedBatch
import heizige.kk.khatkit.app.core.data.ai.hasPartialCodingBatch
import heizige.kk.khatkit.app.core.data.db.AppDatabase
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.model.toMessageNode
import heizige.kk.khatkit.app.feature.chat.data.CodingRunBinding
import heizige.kk.khatkit.app.feature.chat.data.CodingRepair
import heizige.kk.khatkit.app.feature.chat.data.CodingRunRepository
import heizige.kk.khatkit.app.feature.chat.data.CodingRunStatus
import heizige.kk.khatkit.app.feature.chat.data.CodingToolState
import heizige.kk.khatkit.app.feature.chat.data.CodingVerification
import heizige.kk.khatkit.app.feature.chat.data.VerificationCheck
import heizige.kk.khatkit.app.feature.chat.data.VerificationKind
import heizige.kk.khatkit.app.feature.chat.data.VerificationTarget
import heizige.kk.khatkit.app.feature.chat.eval.Replay
import heizige.kk.khatkit.app.feature.chat.eval.StreamEnding
import heizige.kk.khatkit.app.feature.chat.eval.runIn
import heizige.kk.khatkit.workspace.RootfsInstaller
import heizige.kk.khatkit.workspace.WorkspaceCommandSession
import heizige.kk.khatkit.workspace.WorkspaceCommandState
import heizige.kk.khatkit.workspace.WorkspaceManager
import io.pebbletemplates.pebble.PebbleEngine
import kotlin.uuid.Uuid
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class CodingApprovalTest {
    @get:Rule val temp = TemporaryFolder()

    private val edit = UIMessagePart.Tool("change", "workspace_edit_file",
        """{"path":"cart.mbt","old_text":"amount = 1","new_text":"amount = 2"}""")
    private val read = UIMessagePart.Tool("read", "workspace_read_file", """{"path":"/workspace/cart.mbt"}""")

    @Test fun skippedHostActionsStayUnstartedAndGuestOutputCannotEraseExecution() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val name = "agent-receipts-${Uuid.random()}.db"
        fun open() = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        val db = open()
        val scope = AppScope()
        val runId = try {
            val runs = CodingRunRepository(db)
            val workspace = WorkspaceManager(temp.newFolder())
            val settings = SettingsRepository(context, scope) { PebbleEngine.Builder().build() }
            val repo = WorkspaceRepository(db.workspaceDao(), workspace, RootfsInstaller(workspace), settings)
            val run = runs.start(CodingRunBinding("conversation", "branch", "assistant", "workspace"), "check")
            val coordinator = CodingRunManager(scope, runs, repo)
            fun skipped(code: String) = UIMessagePart.Tool(code, "device_apps", "{}", output = listOf(
                UIMessagePart.Text("""{"error":"$code","code":"$code","not_started":true}""")))
            kotlinx.coroutines.withTimeout(15_000) {
                coordinator.reconcileSavedResults(run.id, listOf(skipped("MODEL_TOOL_UNSUPPORTED"), skipped("RETRY_PAUSED")))
            }
            runs.resume(run.id, run.binding)
            coordinator.record(run.id, skipped("APPROVAL_EXPIRED"))
            val guest = skipped("APPROVAL_EXPIRED").copy(toolCallId = "guest", toolName = "run_script",
                startedAt = kotlin.time.Clock.System.now())
            assertTrue(coordinator.claim(run.id, guest))
            coordinator.record(run.id, guest)
            coordinator.record(run.id, guest.copy(toolCallId = "failed",
                output = listOf(UIMessagePart.Text("""{"ok":false}"""))))
            coordinator.record(run.id, guest.copy(toolCallId = "returned",
                output = listOf(UIMessagePart.Text("""{"ok":true,"error":null}"""))))
            run.id
        } finally {
            scope.cancel()
            db.close()
        }
        val reopened = open()
        try {
            val tools = requireNotNull(CodingRunRepository(reopened).get(runId)).tools.associateBy { it.toolCallId }
            for (code in listOf("APPROVAL_EXPIRED", "MODEL_TOOL_UNSUPPORTED", "RETRY_PAUSED")) {
                val entry = tools.getValue(code)
                assertEquals(CodingToolState.NOT_STARTED, entry.state)
                assertEquals(code, entry.errorCode)
                assertTrue(entry.failed && entry.startedAt == null && entry.finishedAt != null)
            }
            assertEquals(CodingToolState.COMPLETED, tools.getValue("guest").state)
            assertTrue(tools.getValue("failed").failed)
            assertFalse(tools.getValue("returned").failed)
        } finally {
            reopened.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun deletingFailedMoonBitAssertionRequiresApproval() = runBlocking {
        val project = temp.newFolder()
        val file = project.resolve("cart_test.mbt")
        val original = "test { assert_eq(total(), 2) }\n"
        file.writeText(original)
        val deletion = edit.copy(input =
            """{"path":"cart_test.mbt","old_text":"assert_eq(total(), 2)","new_text":"()"}""")
        val prompts = mutableListOf<String>()
        val replay = Replay("fix", "guard", 4, { prompts.add(it.toolName); false }) { index, _ ->
            if (index == 0) UIMessage.assistant("").copy(parts = listOf(deletion)) else UIMessage.assistant("done")
        }
        val stop = replay.runIn(project, "guard", toolApprovals = "{}") {}
        assertEquals(original, file.readText())
        assertEquals(listOf("workspace_edit_file"), prompts)
        assertEquals("denied", stop)
    }

    @Test fun overwritingInlineMoonBitTestsRequiresAnExplicitDecision() = runBlocking {
        for (approve in listOf(false, true)) {
            val project = temp.newFolder()
            val file = project.resolve("cart.mbt")
            val source = "fn total() -> Int { 1 }"
            val original = "$source\ntest \"cart\" { assert_eq(total(), 2) }\n"
            file.writeText(original)
            val hash = java.security.MessageDigest.getInstance("SHA-256").digest(file.readBytes()).toHexString()
            val write = UIMessagePart.Tool("overwrite", "workspace_write_file",
                """{"path":"/workspace/cart.mbt","text":"$source","expected_sha256":"$hash"}""")
            val prompts = mutableListOf<String>()
            val replay = Replay("fix", "guard", 4, { prompts.add(it.toolName); approve }) { index, _ ->
                if (index == 0) UIMessage.assistant("").copy(parts = listOf(write)) else UIMessage.assistant("done")
            }
            val stop = replay.runIn(project, "guard", toolApprovals = "{}", allowFullWrite = true) {}
            assertEquals(if (approve) source else original, file.readText())
            assertEquals(listOf("workspace_write_file"), prompts)
            assertEquals(if (approve) "FINISHED" else "denied", stop)
        }
    }

    @Test fun approvedMoonBitEditCannotOverwriteANewerTest() = runBlocking {
        val project = temp.newFolder()
        val file = project.resolve("cart_wbtest.mbt")
        val original = "test { let amount = 1; assert_eq(amount, 2) }\n"
        file.writeText(original)
        val newer = original + "test { assert_eq(total(), 3) }\n"
        val change = edit.copy(input = edit.input.replace("cart.mbt", "./cart_wbtest.mbt"))
        val results = mutableListOf<String>()
        val replay = Replay("fix", "stale", 4, { file.writeText(newer); true }) { index, _ ->
            if (index == 0) UIMessage.assistant("").copy(parts = listOf(change)) else UIMessage.assistant("done")
        }
        replay.runIn(project, "stale", toolApprovals = "{}", onResult = { results.add(it.output.toString()) }) {}
        assertEquals(newer, file.readText())
        assertTrue(results.single().contains("file_conflict"))
    }

    @Test fun consecutiveOrdinaryMoonBitEditsUseLatestSourceWithoutPrompting() = runBlocking {
        val project = temp.newFolder()
        val file = project.resolve("cart.mbt")
        file.writeText("let amount = 1\n")
        val second = edit.copy(toolCallId = "second", input =
            """{"path":"cart.mbt","old_text":"amount = 2","new_text":"amount = 3"}""")
        val replay = Replay("fix", "ordered", 4, { error("Unexpected approval") }) { index, _ ->
            if (index == 0) UIMessage.assistant("").copy(parts = listOf(edit, second)) else UIMessage.assistant("done")
        }
        replay.runIn(project, "ordered", toolApprovals = "{}") {}
        assertEquals("let amount = 3\n", file.readText())
    }

    @Test fun newMoonBitTestMidBatchPausesBeforeLaterCalls() = runBlocking {
        for (approve in listOf(false, true)) {
            val project = temp.newFolder()
            val file = project.resolve("cart.mbt")
            file.writeText("let amount = 1\n")
            val addTest = edit.copy(toolCallId = "add", input =
                """{"path":"cart.mbt","old_text":"amount = 1","new_text":"amount = 1\ntest { assert_eq(amount, 2) }"}""")
            val calls = mutableListOf<String>()
            val replay = Replay("fix", "batch", 5, {
                calls.add("prompt.${it.toolCallId}")
                approve
            }) { index, _ ->
                if (index == 0) UIMessage.assistant("").copy(parts = listOf(addTest, edit, read))
                else UIMessage.assistant("done")
            }
            val stop = replay.runIn(project, "batch-$approve", toolApprovals = "{}", onCall = { calls.add(it.toolCallId) }) {}
            val beforeDecision = listOf("add", "prompt.change")
            assertEquals(if (approve) beforeDecision + listOf("change", "read") else beforeDecision, calls)
            assertEquals(if (approve) "FINISHED" else "denied", stop)
            assertEquals("let amount = ${if (approve) 2 else 1}\ntest { assert_eq(amount, 2) }\n", file.readText())
        }
    }

    @Test fun lostCommandAfterReopenBlocksBothWritesAndCompletion() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val name = "lost-command-${Uuid.random()}.db"
        fun open() = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        val workspace = Uuid.random().toString()
        val project = temp.newFolder()
        val binding = CodingRunBinding("conversation", "branch", "assistant", workspace)
        val checks = CodingVerification(listOf(VerificationCheck("moon check", VerificationKind.COMPILE, "user")))
        val db = open()
        val ids = try {
            db.workspaceDao().upsert(WorkspaceEntity(workspace, "Cart", workspace, project.absolutePath, "READY", 0, 0))
            val runs = CodingRunRepository(db)
            listOf("write", "finish", "launch").map { branch ->
                val run = runs.start(binding.copy(branchId = branch), "fix", verification = checks)
                val session = WorkspaceCommandSession("lost-$branch", workspace, run.id, "moon check", "",
                    WorkspaceCommandState.RUNNING, startedAt = 1)
                runs.updateVerification(run.id) {
                    if (branch == "launch") it.launching("moon check")
                    else it.started(run.id, session, VerificationTarget(workspace, "/workspace", "rev", "inputs", "moon"))
                }
                run.id
            }
        } finally { db.close() }
        val reopened = open()
        val scope = AppScope()
        try {
            val manager = WorkspaceManager(temp.newFolder())
            manager.bindWorkspaceDirectory(workspace, project.absolutePath)
            manager.ensureWorkspace(workspace)
            val settings = SettingsRepository(context, scope) { PebbleEngine.Builder().build() }
            val workspaces = WorkspaceRepository(reopened.workspaceDao(), manager, RootfsInstaller(manager), settings)
            val runs = CodingRunRepository(reopened)
            val coordinator = CodingRunManager(scope, runs, workspaces)
            assertTrue(coordinator.repairStopped(ids[0], edit))
            assertTrue(coordinator.repairStopped(ids[2], edit))
            assertEquals(CodingRunStatus.PAUSED, coordinator.stopped(ids[1], GenerationStopReason.FINISHED))
            val stopped = requireNotNull(runs.get(ids[1]))
            assertEquals(CodingRunStatus.PAUSED, stopped.status)
            assertEquals("repair_evidence_missing", stopped.reason)
            assertEquals(0, stopped.verification.repair.rounds)
        } finally {
            scope.cancel()
            reopened.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun eachRequestIsBilledOnceBeforeApprovingOrExecutingItsTools() = runBlocking {
        for (stream in listOf(false, true)) {
            for (second in listOf(8L, null)) {
                val project = temp.newFolder()
                project.resolve("cart.mbt").writeText("let amount = 1\n")
                val charges = mutableListOf<Long?>()
                val effects = mutableListOf<String>()
                val replay = Replay("fix", "budget", 4, { error("No approval expected") }) { index, _ ->
                    check(index <= 1)
                    UIMessage.assistant("").copy(parts = listOf(if (index == 0) read else edit),
                        usage = if (index == 0) TokenUsage(promptTokens = 5, completionTokens = 2)
                            else second?.let { TokenUsage(totalTokens = it.toInt()) })
                }
                val stop = replay.runIn(project, "budget", stream = stream,
                    chargeRequest = { tokens, complete -> check(complete); charges.add(tokens); charges.size == 2 },
                    onCall = { effects.add(it.toolName) }) {}
                assertEquals("REPAIR_PAUSED", stop)
                assertEquals(listOf(7L, second), charges)
                assertEquals(listOf("workspace_read_file"), effects)
            }
        }
    }

    @Test fun streamWithoutFinishPausesBeforeToolsAndKeepsPartialUsage() = runBlocking {
        val project = temp.newFolder()
        project.resolve("cart.mbt").writeText("let amount = 1\n")
        var repair = CodingRepair(tokenLimit = 30)
        var requests = 0
        val calls = mutableListOf<String>()
        val replay = Replay("fix", "eof", 3, { error("approval") }) { index, _ ->
            requests++
            UIMessage.assistant("").copy(parts = if (index == 0) listOf(read) else emptyList(),
                usage = TokenUsage(promptTokens = 7))
        }
        val stop = replay.runIn(project, "eof", stream = true, autoRetry = true,
            streamEnding = StreamEnding.EOF, onCall = { calls.add(it.toolName) },
            chargeRequest = { tokens, complete ->
                repair = repair.charge(tokens, null, complete)
                repair.stopReason != null
            }) {}
        assertEquals(emptyList<String>(), calls)
        assertEquals("REPAIR_PAUSED", stop)
        assertEquals(1, requests)
        assertEquals(7L, repair.tokens)
        assertEquals("repair_usage_unknown", repair.stopReason)
    }

    @Test fun disconnectedStreamKeepsPartialUsageWithoutRetry() = runBlocking {
        var repair = CodingRepair(tokenLimit = 30)
        var requests = 0
        val replay = Replay("fix", "partial", 3, { error("approval") }) { _, _ ->
            check(++requests == 1)
            UIMessage.assistant("").copy(usage = TokenUsage(promptTokens = 7))
        }
        val stop = replay.runIn(temp.newFolder(), "partial", stream = true, autoRetry = true,
            streamEnding = StreamEnding.DISCONNECT, chargeRequest = { tokens, complete ->
                repair = repair.charge(tokens, null, complete)
                repair.stopReason != null
            }) {}
        assertEquals("REPAIR_PAUSED", stop)
        assertEquals(1, requests)
        assertEquals(7L, repair.tokens)
        assertEquals("repair_usage_unknown", repair.stopReason)
    }

    @Test fun usageSurvivesReopenAndMissingUsagePreventsRetry() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val name = "budget-${Uuid.random()}.db"
        fun open() = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        val binding = CodingRunBinding("conversation", "branch", "assistant", "workspace")
        suspend fun <T> withDatabase(block: suspend (AppDatabase) -> T): T {
            val db = open()
            return try { block(db) } finally { db.close() }
        }
        val id = withDatabase { db ->
            val runs = CodingRunRepository(db)
            val run = runs.start(binding, "fix", verification = CodingVerification(
                checks = emptyList(), repair = CodingRepair(tokenLimit = 30)))
            assertEquals(false, runs.chargeRequest(run.id, 17, complete = true))
            run.id
        }
        try {
            withDatabase { db ->
                val runs = CodingRunRepository(db)
                var requests = 0
                val replay = Replay("fix", "retry", 3, { error("approval") }) { _, _ ->
                    requests++
                    throw java.io.IOException("offline")
                }
                assertEquals("REPAIR_PAUSED", replay.runIn(temp.newFolder(), id, autoRetry = true,
                    chargeRequest = { tokens, complete -> runs.chargeRequest(id, tokens, complete) }) {})
                assertEquals(1, requests)
            }
            withDatabase { db ->
                val repair = requireNotNull(CodingRunRepository(db).get(id)).verification.repair
                assertEquals(17L, repair.tokens)
                assertEquals("repair_usage_unknown", repair.stopReason)
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun repairStopPreventsRemainingWriteAndAnotherRequest() = runBlocking {
        val project = temp.newFolder()
        val file = project.resolve("cart.mbt").apply { writeText("let amount = 1\n") }
        var stopped = false
        val calls = mutableListOf<String>()
        val replay = Replay("fix", "batch", 5, { true }) { step, _ ->
            check(step == 0)
            UIMessage.assistant("").copy(parts = listOf(read, edit))
        }
        assertEquals("REPAIR_PAUSED", replay.runIn(project, "stop", repairStopped = { stopped },
            onCall = { calls.add(it.toolCallId) }, onResult = { stopped = true }) {})
        assertEquals(listOf("read"), calls)
        assertEquals("let amount = 1\n", file.readText())
    }

    @Test fun firstDenialCancelsStillPendingSibling() = runBlocking {
        val decisions = mutableListOf<String>()
        val results = mutableListOf<String?>()
        val replay = Replay("fix", "batch", 5, { decisions.add(it.toolCallId); false }) { step, _ ->
            check(step == 0)
            UIMessage.assistant("").copy(parts = listOf(edit, edit.copy(toolCallId = "second"), read))
        }
        assertEquals("denied", replay.runIn(temp.newFolder(), "first-denial",
            onCall = { error("unexpected effect") }, onResult = { results.add(it.savedCancellation()?.errorCode) }) {})
        assertEquals(listOf("change"), decisions)
        assertEquals(listOf("approval_denied", "batch_cancelled", "batch_cancelled"), results)
    }

    @Test fun denialAndCancellationRemainUnclaimableAfterRoomReopen() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val name = "approval-${java.util.UUID.randomUUID()}.db"
        fun open() = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        val user = UIMessage.user("fix")
        val pending = UIMessage.assistant("").copy(toolBranchId = user.id, parts = listOf(
            edit.copy(approvalState = ToolApprovalState.Pending),
            read.copy(approvalState = ToolApprovalState.Pending),
        ))
        val stale = Conversation(assistantId = Uuid.random(), messageNodes = listOf(user.toMessageNode(), pending.toMessageNode()))
        val binding = CodingRunBinding(stale.id.toString(), user.id.toString(), stale.assistantId.toString(), "workspace")
        val batch = pending.copy(parts = listOf(
            edit.copy(approvalState = ToolApprovalState.Denied("stop")),
            read.copy(approvalState = ToolApprovalState.Pending),
        ))
        val db = open()
        val id = try {
            val repository = CodingRunRepository(db)
            val run = repository.start(binding, "fix")
            repository.setStatus(run.id, CodingRunStatus.WAITING_APPROVAL)
            repository.pauseDeniedBatch(run.id, batch.deniedBatchEvidence())
            run.id
        } finally { db.close() }
        val reopened = open()
        try {
            val repository = CodingRunRepository(reopened)
            val run = requireNotNull(repository.get(id))
            assertEquals(CodingRunStatus.PAUSED, run.status)
            assertEquals("approval_denied", run.reason)
            assertEquals(mapOf("read" to "batch_cancelled", "change" to "approval_denied"),
                run.tools.associate { it.toolCallId to it.errorCode })
            assertTrue(stale.hasActivePendingTools())
            val restored = stale.restoreDeniedBatch(run)
            assertFalse(restored.hasActivePendingTools())
            assertEquals(listOf("approval_denied", "batch_cancelled"),
                restored.currentMessages.last().getTools().map { it.savedCancellation()?.errorCode })
            assertEquals(restored, restored.restoreDeniedBatch(run))
            assertEquals(stale, stale.restoreDeniedBatch(run.copy(binding = binding.copy(branchId = Uuid.random().toString()))))
            assertEquals(stale, stale.restoreDeniedBatch(run.copy(tools = run.tools.map { it.copy(name = "other") })))
            assertEquals(stale, stale.restoreDeniedBatch(run.copy(tools = run.tools.drop(1))))
            assertEquals(stale, stale.restoreDeniedBatch(run.copy(tools = run.tools.map { it.copy(errorCode = "batch_cancelled") })))
            repository.resume(id, binding)
            batch.cancelDeniedBatch().getTools().forEach {
                assertTrue(it.isExecuted)
                assertFalse(repository.recordToolStarted(id, it.toolCallId, it.toolName))
            }
        } finally {
            reopened.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun ordinaryChatResumesOnlyExplicitDecisions() = runBlocking {
        val approved = edit.copy(approvalState = ToolApprovalState.Approved)
        val history = listOf(UIMessage.user("edit"), UIMessage.assistant("").copy(parts = listOf(approved, read)))
        val project = temp.newFolder()
        project.resolve("cart.mbt").writeText("let amount = 1\n")
        val calls = mutableListOf<String>()
        val replay = Replay("edit", "batch", 1, { false }) { _, _ -> error("unexpected generation") }
        assertEquals("STEP_LIMIT", replay.runIn(project, "ordinary", codingTask = false,
            initialHistory = history, onCall = { calls.add(it.toolCallId) }) {})
        assertEquals(listOf("change"), calls)
    }

    @Test fun checkpointAfterWriteResumesOnlyTheRemainingRead() = runBlocking {
        val project = temp.newFolder()
        val file = project.resolve("cart.mbt").apply { writeText("let amount = 1\n") }
        val calls = mutableListOf<String>()
        val replay = Replay("edit", "batch", 4, { true }) { _, _ ->
            UIMessage.assistant("").copy(parts = listOf(edit, read))
        }
        var snapshot = emptyList<UIMessage>()
        val interrupted = IllegalStateException("checkpoint")
        val failure = runCatching {
            replay.runIn(project, "resume", onCall = { calls.add(it.toolCallId) }, checkpoint = {
                if (it.last().hasPartialCodingBatch()) {
                    snapshot = it
                    throw interrupted
                }
            }) {}
        }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
        assertEquals(interrupted.message, failure?.message)
        assertTrue(snapshot.last().hasPartialCodingBatch())
        assertEquals("let amount = 2\n", file.readText())
        val resumed = replay.copy(respond = { _, _ -> UIMessage.assistant("done") })
        assertEquals("FINISHED", resumed.runIn(project, "resume", initialHistory = snapshot,
            onCall = { calls.add(it.toolCallId) }) {})
        assertEquals(listOf("change", "read"), calls)
    }

    @Test fun denialPausesWholeCodingBatchBeforeAnyEffect() = runBlocking {
        val project = temp.newFolder("project")
        val source = project.resolve("cart.mbt").apply { writeText("let amount = 1\n") }
        val events = mutableListOf<String>()
        val calls = mutableListOf<String>()
        var requests = 0
        val replay = Replay("edit cart", "batch", 5, { it.toolCallId == "first" }) { _, _ ->
            requests++
            if (requests > 1) UIMessage.assistant("unexpected request") else UIMessage.assistant("").copy(
                parts = listOf("first", "second").map { id ->
                    UIMessagePart.Tool(id, "workspace_edit_file",
                        """{"path":"cart.mbt","old_text":"amount = 1","new_text":"amount = 2"}""")
                } + UIMessagePart.Tool("read", "workspace_read_file", """{"path":"/workspace/cart.mbt"}""")
            )
        }
        assertEquals("denied", replay.runIn(project, "batch", onCall = { calls.add(it.toolCallId) }, event = events::add))
        assertEquals(emptyList<String>(), calls)
        assertEquals(1, requests)
        assertEquals("APPROVAL_DENIED", events.last())
        assertEquals("let amount = 1\n", source.readText())
    }

    @Test fun mixedApprovalResumesUnfinishedCallsInOrderOnce() = runBlocking {
        val project = temp.newFolder("project")
        val source = project.resolve("cart.mbt").apply { writeText("let amount = 1\n") }
        val calls = mutableListOf<String>()
        val approvals = mutableListOf<String>()
        val replay = Replay("edit cart", "batch", 4, { approvals.add(it.toolCallId) }) { step, _ ->
            if (step == 0) UIMessage.assistant("").copy(parts = listOf(
                UIMessagePart.Tool("before", "workspace_read_file", """{"path":"/workspace/cart.mbt"}"""),
                UIMessagePart.Tool("change", "workspace_edit_file",
                    """{"path":"cart.mbt","old_text":"amount = 1","new_text":"amount = 2"}"""),
                UIMessagePart.Tool("after", "workspace_read_file", """{"path":"/workspace/cart.mbt"}"""),
            )) else UIMessage.assistant("done")
        }
        val outputs = mutableMapOf<String, String>()
        assertEquals("FINISHED", replay.runIn(project, "batch", onCall = { calls.add(it.toolCallId) },
            onResult = { outputs[it.toolCallId] = (it.output.single() as UIMessagePart.Text).text }) {})
        assertEquals(listOf("change"), approvals)
        assertEquals(listOf("before", "change", "after"), calls)
        fun read(id: String) = Json.parseToJsonElement(outputs.getValue(id)).jsonObject["text"]?.jsonPrimitive?.content
        assertEquals("let amount = 1\n", read("before"))
        assertEquals("let amount = 2\n", read("after"))
        assertEquals("let amount = 2\n", source.readText())
    }
}
