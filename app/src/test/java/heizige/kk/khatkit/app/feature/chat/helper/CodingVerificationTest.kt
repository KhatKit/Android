package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.ai.ui.ToolApprovalState
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.model.MessageNode
import heizige.kk.khatkit.app.core.data.model.toMessageNode
import heizige.kk.khatkit.app.feature.chat.data.*
import heizige.kk.khatkit.workspace.WorkspaceCommandRead
import heizige.kk.khatkit.workspace.WorkspaceCommandSession
import heizige.kk.khatkit.workspace.WorkspaceCommandState
import kotlin.uuid.Uuid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.Assert.assertNotEquals

class CodingVerificationTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun runnerEvidence() {
        val target = VerificationTarget("ws", "/workspace", "rev", "inputs", "tools")
        fun status(command: String, output: String): CodingVerificationStatus {
            val session = WorkspaceCommandSession("id", "root", "run", command, "", WorkspaceCommandState.EXITED, 0, 1, 2)
            return CodingVerification(listOf(VerificationCheck(command, VerificationKind.TEST, "project")))
                .started("run", session, target)
                .observed(WorkspaceCommandRead(session, output, "", output.length.toLong(), 0, false, true), target).status
        }
        listOf("Tests:  3 passed, 3 total", "Tests  4 passed (4)", "2 passing (20ms)",
            "# tests 2\n# pass 2\n# fail 0\n# cancelled 0\n# skipped 0\n# todo 0").forEach {
            assertEquals(CodingVerificationStatus.PASSED, status("npm test", it))
        }
        listOf("Tests: 0 passed, 0 total", "Tests: 1 passed, 2 total", "Tests: 1 passed, 1 total\nFAIL suite",
            "Tests: 1 passed, 1 total\nTests: 2 passed, 2 total").forEach {
            assertEquals(CodingVerificationStatus.BLOCKED, status("npm test", it))
        }
        val command = "./gradlew :app:testDebugUnitTest"
        assertEquals(CodingVerificationStatus.PASSED, status(command, "2 tests completed"))
        assertEquals(CodingVerificationStatus.BLOCKED, status(command, "BUILD SUCCESSFUL"))
        val root = temporary.newFolder()
        val xml = root.resolve("app/build/test-results/testDebugUnitTest/TEST-a.xml")
        xml.parentFile.mkdirs()
        xml.writeText("""<testsuite tests="1" skipped="0" failures="0" errors="0"><testcase/></testsuite>""")
        val time = xml.lastModified()
        val session = WorkspaceCommandSession("id", "root", "run", command, "", WorkspaceCommandState.EXITED, 0, time, time + 1000)
        assertEquals(1, gradleTestCount(root, session))
        assertNull(gradleTestCount(root, session.copy(startedAt = time + 1)))
        xml.writeText(xml.readText().replace("<testcase/>", "<testcase><failure/></testcase>"))
        assertNull(gradleTestCount(root, session))
    }

    @Test
    fun `additional Gradle tasks and option values must not disappear from the checklist`() {
        val root = temporary.newFolder()
        for (command in listOf("./gradlew :app:compileDebugKotlin :app:check",
            "./gradlew :app:compileDebugKotlin -Pflavor=\"demo\" :app:check",
            "./gradlew :app:compileDebugKotlin -Pvariants=debug,release :app:check",
            "./gradlew :app:compileDebugKotlin -Pname='demo && beta' :app:check",
            "./gradlew :app:compileDebugKotlin :app:check --max-workers 2", "moon check --target wasm-gc --package demo")) {
            for (text in listOf("执行 `$command`", "运行 $command。")) {
                assertEquals(command, verificationPlan(root, "fix", text).checks.single().command)
            }
        }
    }

    @Test
    fun `runner output and instruction arguments are not interchangeable`() {
        val root = temporary.newFolder()
        val plan = verificationPlan(root, "fix", "运行 `moon test --release` 和 `moon check --deny-warn`，验证页面交互")
        assertEquals(listOf("moon test --release", "moon check --deny-warn", "interaction"), plan.checks.map { it.command })
        val gradle = "./gradlew :app:compileDebugKotlin :app:testDebugUnitTest"
        assertEquals(VerificationKind.TEST, verificationPlan(root, "fix", "`$gradle`").checks.single { it.command == gradle }.kind)
        val target = VerificationTarget("ws", "/workspace", "rev", "files", "moon 1")
        for (command in listOf("npm test", gradle)) {
            val session = WorkspaceCommandSession("id", "root", "run", command, "", WorkspaceCommandState.EXITED, 0, 1, 2)
            val read = WorkspaceCommandRead(session, "Total tests: 1, passed: 1, failed: 0.", "", 36, 0, false, true)
            val report = CodingVerification(listOf(VerificationCheck(command, VerificationKind.TEST, "user")))
            assertEquals(CodingVerificationStatus.BLOCKED, report.started("run", session, target).observed(read, target).status)
        }
    }

    @Test
    fun `a lost launch or snapshot cannot revive previous evidence after reopening`() {
        val target = VerificationTarget("ws", "/workspace", "rev", "files", "moon 1")
        val session = WorkspaceCommandSession("id", "root", "run", "moon check", "",
            WorkspaceCommandState.EXITED, 0, 1, 2)
        val read = WorkspaceCommandRead(session, "", "", 0, 0, false, true)
        val check = VerificationCheck(session.command, VerificationKind.COMPILE, "user")
        val passed = CodingVerification(listOf(check)).started("run", session, target).observed(read, target)
        assertEquals(CodingVerificationStatus.PASSED, passed.status)
        val optional = VerificationCheck("moon build", VerificationKind.COMPILE, "project", required = false)
        val building = passed.copy(checks = listOf(check, optional))
            .started("run", session.copy(id = "build", command = optional.command), target)
        assertEquals(CodingVerificationStatus.RUNNING, building.status)
        val retry = passed.launching(session.command)
        val json = kotlinx.serialization.json.Json
        val restored = json.decodeFromString<CodingVerification>(json.encodeToString(retry))
        assertEquals(CodingVerificationStatus.BLOCKED, restored.observed(read, target).status)
        val missing = restored.started("run", session.copy(id = "new"), null)
        assertEquals(CodingVerificationStatus.BLOCKED, missing.status)
        assertEquals(CodingVerificationStatus.BLOCKED, missing.copy(current = target).status)
        for (checks in listOf(emptyList(), listOf(check, check))) {
            assertEquals(CodingVerificationStatus.BLOCKED, passed.copy(checks = checks).observed(read, target).status)
        }
        for (marker in listOf("SKIPPED", "NO-SOURCE")) {
            assertEquals(CodingVerificationStatus.BLOCKED, passed.observed(read.copy(stdout = "> Task :compile $marker"), target).status)
        }
        val plan = verificationPlan(temporary.newFolder(), "修复", "执行 `moon test --target wasm`，人工验收")
        assertEquals(listOf("moon test --target wasm", "manual"), plan.checks.map { it.command })
    }

    @Test
    fun `a cached run is ineligible immediately while the next branch is still loading`() {
        val first = UIMessage.user("first")
        val other = UIMessage.user("other")
        val node = MessageNode(messages = listOf(first, other))
        val chat = Conversation(assistantId = Uuid.random(), messageNodes = listOf(node))
        val cached = CodingRunBinding(chat.id.toString(), first.id.toString(), chat.assistantId.toString(), "ws")
        assertEquals(true, chat.selectsCodingTask(cached))
        val switched = chat.copy(messageNodes = listOf(node.copy(selectIndex = 1)))
        assertEquals(false, switched.selectsCodingTask(cached))
        assertEquals(true, switched.selectsCodingTask(cached.copy(branchId = other.id.toString())))
        assertEquals(false, chat.copy(id = Uuid.random()).selectsCodingTask(cached))
        assertEquals(false, chat.copy(assistantId = Uuid.random()).selectsCodingTask(cached))
        assertEquals(false, chat.copy(messageNodes = emptyList()).selectsCodingTask(cached))
    }

    @Test
    fun `switching user variants never transfers assistant approvals or execution results`() {
        val first = UIMessage.user("first")
        val second = UIMessage.user("edited")
        val pending = UIMessagePart.Tool("approve", "command", "{}", approvalState = ToolApprovalState.Pending)
        val done = UIMessagePart.Tool("done", "command", "{}", output = listOf(UIMessagePart.Text("result")))
        val assistant = UIMessage.assistant("").copy(parts = listOf(pending, done))
        val userNode = MessageNode(messages = listOf(first, second))
        val chat = Conversation(assistantId = Uuid.random(), messageNodes = listOf(userNode))
            .updateCurrentMessages(listOf(first, assistant))
        val json = kotlinx.serialization.json.Json
        val restored = json.decodeFromString<Conversation>(json.encodeToString(chat))
        val original = requireNotNull(restored.pendingApproval("approve", assistant.id, first.id))
        val switched = restored.copy(messageNodes = listOf(userNode.copy(selectIndex = 1), restored.messageNodes.last()))
        assertNull(switched.pendingApproval("approve", assistant.id, second.id))
        assertNull(switched.resolveApproval(original, ToolApprovalState.Approved))
        assertEquals(false, switched.hasActivePendingTools())
        val cancel = { part: UIMessagePart.Tool -> part.copy(output = listOf(UIMessagePart.Text("cancelled"))) }
        assertEquals(switched, switched.finishActiveTools(cancel))
        assertEquals(false, restored.finishActiveTools(cancel).hasActivePendingTools())
        assertEquals(done, restored.finishActiveTools(cancel).currentMessages.last().getTools().last())
        assertEquals(emptyList<Any>(), switched.currentMessages.savedToolsForBranch(second.id.toString()))
        assertEquals(listOf(done), restored.currentMessages.savedToolsForBranch(first.id.toString()))
        val regenerated = switched.updateCurrentMessages(listOf(second, assistant.copy(id = Uuid.random())))
        assertEquals(true, regenerated.hasActivePendingTools())
        assertEquals(listOf(done), regenerated.currentMessages.savedToolsForBranch(second.id.toString()))
    }

    @Test
    fun `historical pending messages neither block the queue nor authorize a reused ID`() {
        val tool = UIMessagePart.Tool("shared", "workspace_start_command", "{}", approvalState = ToolApprovalState.Pending)
        val old = UIMessage.assistant("").copy(parts = listOf(tool))
        val user = UIMessage.user("next")
        val chat = Conversation(assistantId = Uuid.random(), messageNodes = listOf(old.toMessageNode(), user.toMessageNode()))
        assertEquals(false, chat.hasActivePendingTools())
        val latest = old.copy(id = Uuid.random())
        val active = chat.copy(messageNodes = chat.messageNodes + latest.toMessageNode())
        assertEquals(true, active.hasActivePendingTools())
        assertNull(active.pendingApproval("shared"))
        assertNull(active.pendingApproval("shared", old.id, null))
        assertNull(active.pendingApproval("shared", latest.id, Uuid.random()))
        val target = requireNotNull(active.pendingApproval("shared", latest.id, user.id))
        val resolved = requireNotNull(active.resolveApproval(target, ToolApprovalState.Approved))
        assertEquals(false, resolved.hasActivePendingTools())
        assertEquals(old, resolved.currentMessages.first())
    }

    @Test
    fun `project rules and scripts supplement a change request but explanations need no build`() {
        val root = temporary.newFolder()
        root.resolve("moon.mod").writeText("name = \"demo\"")
        val rules = "Run `moon build --target wasm`"
        val report = verificationPlan(root, "修复页面按钮，人工验收", rules)
        assertEquals(setOf("moon check", "moon test", "moon build --target wasm"),
            report.checks.filter { it.required && it.command.startsWith("moon") }.map { it.command }.toSet())
        assertEquals(setOf(VerificationKind.INTERACTION, VerificationKind.MANUAL),
            report.checks.filterNot { it.command.startsWith("moon") }.map { it.kind }.toSet())
        assertEquals(emptyList<Any>(), verificationPlan(root, "解释代码", rules).checks)
        val file = root.resolve("main.mbt").apply { writeText("abc") }
        val modified = file.lastModified()
        val before = verificationInputs(root)
        file.writeText("xyz")
        file.setLastModified(modified)
        assertNotEquals(before, verificationInputs(root))
    }

    @Test
    fun `only the latest complete test session on matching inputs counts`() {
        val target = VerificationTarget("ws", "/workspace", "rev", "files", "moon 1")
        val session = WorkspaceCommandSession("id", "root", "run", "moon test", "",
            WorkspaceCommandState.EXITED, 0, 1, 2)
        val result = WorkspaceCommandRead(session, "Total tests: 2, passed: 2, failed: 0.", "", 36, 0, false, true)
        val report = CodingVerification(listOf(VerificationCheck("moon test", VerificationKind.TEST, "project")))
        fun evaluate(read: WorkspaceCommandRead) = report.started("run", session, target).observed(read, target)
        val passed = evaluate(result)
        assertEquals(CodingVerificationStatus.PASSED, passed.status)
        assertEquals(CodingVerificationStatus.PASSED, passed.statusFor("moon test"))
        assertEquals(CodingVerificationStatus.NOT_RUN, report.statusFor("moon test"))
        assertEquals(CodingVerificationStatus.PARTIAL, passed.copy(current = target.copy(inputs = "dirty")).statusFor("moon test"))
        for (bad in listOf(passed.attempts.single().copy(logPath = null),
            passed.attempts.single().copy(exitCode = null), passed.attempts.single().copy(assertions = 0))) {
            val invalid = passed.copy(attempts = listOf(bad))
            assertEquals(CodingVerificationStatus.BLOCKED, invalid.statusFor("moon test"))
            assertEquals(CodingVerificationStatus.BLOCKED, invalid.status)
        }
        assertEquals(CodingVerificationStatus.NOT_RUN, CodingVerification().status)
        assertEquals(CodingVerificationStatus.FAILED, evaluate(result.copy(session = session.copy(exitCode = 1))).status)
        assertEquals(CodingVerificationStatus.RUNNING, evaluate(result.copy(session = session.copy(
            state = WorkspaceCommandState.RUNNING, exitCode = null, finishedAt = null))).status)
        for (invalid in listOf(
            result.copy(logsAvailable = false), result.copy(hasMore = true),
            result.copy(stdout = "Total tests: 0, passed: 0, failed: 0."),
            result.copy(stdout = result.stdout + "\n" + result.stdout),
            result.copy(session = session.copy(exitCode = null)), result.copy(session = session.copy(truncated = true)),
            result.copy(session = session.copy(ownerId = "other")), result.copy(session = session.copy(cwd = "other")),
            result.copy(session = session.copy(command = "true")), result.copy(session = session.copy(finishedAt = null)),
        )) {
            assertEquals(CodingVerificationStatus.BLOCKED, evaluate(invalid).status)
        }
        assertEquals(CodingVerificationStatus.PARTIAL, passed.copy(current = target.copy(inputs = "changed")).status)
        assertEquals(CodingVerificationStatus.PARTIAL, passed.copy(current = target.copy(toolchain = "moon 2")).status)
        assertEquals(CodingVerificationStatus.PARTIAL, passed.copy(checks = report.checks +
            VerificationCheck("moon check", VerificationKind.COMPILE, "user")).status)
        assertEquals(CodingVerificationStatus.NOT_RUN, passed.copy(checks = report.checks.map { it.copy(required = false) }).status)
    }

    @Test
    fun `saved execution cannot come from another turn or an ambiguous ID`() {
        val result = UIMessagePart.Tool("shared", "command", "{}", output = listOf(UIMessagePart.Text("old")))
        val old = UIMessage.assistant("").copy(parts = listOf(result))
        val branch = UIMessage.user("fix")
        val now = old.copy(id = Uuid.random(), parts = listOf(result.copy(output = listOf(UIMessagePart.Text("new")))))
        val messages = listOf(old, branch)
        val id = branch.id.toString()
        assertEquals(emptyList<Any>(), messages.savedToolsForBranch(id))
        assertEquals(now.getTools(), (messages + now).savedToolsForBranch(id))
        assertEquals(emptyList<Any>(), (messages + now + old).savedToolsForBranch(id))
        assertEquals(emptyList<Any>(), (messages + now).savedToolsForBranch("different"))
    }

    @Test
    fun `approval stays with the selected pending message even when call IDs repeat`() {
        val tool = UIMessagePart.Tool("shared", "workspace_start_command", "{}", approvalState = ToolApprovalState.Pending)
        fun message(part: UIMessagePart.Tool) = UIMessage.assistant("").copy(parts = listOf(part))
        val history = message(tool.copy(approvalState = ToolApprovalState.Denied("old")))
        val inactive = message(tool)
        val selected = message(tool)
        val node = MessageNode(messages = listOf(inactive, selected), selectIndex = 1)
        val chat = Conversation(assistantId = Uuid.random(), messageNodes = listOf(
            history.toMessageNode(), UIMessage.user("fix").toMessageNode(), node,
        ))
        val target = requireNotNull(chat.pendingApproval("shared"))
        val updated = requireNotNull(chat.resolveApproval(target, ToolApprovalState.Approved))
        assertEquals(history, updated.currentMessages.first())
        assertEquals(inactive, updated.messageNodes.last().messages.first())
        assertEquals(ToolApprovalState.Approved, updated.currentMessages.last().getTools().single().approvalState)
        assertNull(updated.resolveApproval(target, ToolApprovalState.Approved))
        val switched = chat.copy(messageNodes = chat.messageNodes.dropLast(1) + node.copy(selectIndex = 0))
        assertNull(switched.resolveApproval(target, ToolApprovalState.Approved))
    }
}
