package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.ai.AgentToolRegistry
import heizige.kk.khatkit.app.core.data.ai.tools.REQUEST_PROJECT_SETUP
import heizige.kk.khatkit.app.core.data.ai.tools.isProjectTool
import heizige.kk.khatkit.app.core.data.ai.tools.projectSetupTool
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.core.data.model.toMessageNode
import heizige.kk.khatkit.app.feature.chat.data.AgentCall
import heizige.kk.khatkit.app.feature.chat.data.AgentExecutionJournal
import heizige.kk.khatkit.app.feature.chat.data.AgentTask
import kotlin.uuid.Uuid
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProjectSetupRecoveryTest {
    @get:Rule val temp = TemporaryFolder()
    private val user = UIMessage.user("build this project")
    private val branch = user.id.toString()
    private val request = UIMessagePart.Tool("setup", REQUEST_PROJECT_SETUP, "{}",
        output = runBlocking { projectSetupTool().execute(buildJsonObject {}) })
    private val response = UIMessage.assistant("").copy(parts = listOf(request), toolBranchId = user.id)
    private val chat = Conversation(assistantId = Uuid.random(),
        messageNodes = listOf(user.toMessageNode(), response.toMessageNode()))

    @Test fun setupIsDiscoverableWithoutActivatingAnUnboundCodingRun() {
        val tool = projectSetupTool()
        assertTrue(tool in AgentToolRegistry(listOf(tool)).visible())
        assertFalse(tool.name.isProjectTool())
        assertFalse(AgentToolRegistry(listOf(tool)).needsProject(listOf(request.copy(output = emptyList()))))
    }

    @Test fun quickSetupRequiresTheSameUnfinishedTaskAndDoesNotReplaceBindings() {
        val assistant = Assistant(id = chat.assistantId)
        val id = Uuid.random()
        val space = WorkspaceEntity(id.toString(), "project", id.toString(), createdAt = 1, updatedAt = 1, lastAccessAt = null)
        val bound = assistant.copy(workspaceId = id)
        val waiting = AgentTask(branch = branch, goal = "build", project = "null:null",
            codingRun = null, state = WAITING_WORKSPACE, calls = listOf(AgentCall("setup", REQUEST_PROJECT_SETUP, "{}", result = "record")))
        assertTrue(waiting.canInitializeLinux(chat, assistant, null))
        assertFalse(waiting.canInitializeLinux(chat, bound, null))
        assertFalse(waiting.canInitializeLinux(chat, assistant.copy(id = Uuid.random()), null))
        assertFalse(waiting.copy(branch = "other").canInitializeLinux(chat, assistant, null))
        assertFalse(waiting.copy(project = "null:/workspace/sub").canInitializeLinux(
            chat.copy(workspaceCwd = "/workspace/sub"), assistant, null))
        assertTrue(waiting.canInitializeLinux(chat, bound, space))
        assertFalse(waiting.canInitializeLinux(chat, bound, space.copy(shellStatus = "READY")))
        assertFalse(waiting.canInitializeLinux(chat, bound, space.copy(shellStatus = "INSTALLING")))
        assertFalse(waiting.copy(project = "another:null").canInitializeLinux(chat, bound, space))
    }

    @Test fun firstBindingPreservesTheJournalAndCannotReplayPriorEffects() {
        val journal = AgentExecutionJournal(temp.root)
        val manager = AgentTaskManager(journal, branch, "build", "null:null", null)
        val previous = UIMessagePart.Tool("first", "some_action", "{}", output = listOf(UIMessagePart.Text("done")))
        for (tool in listOf(previous, request)) {
            assertTrue(manager.claim(tool))
            manager.finish(tool)
        }
        manager.stop(WAITING_WORKSPACE)
        val waiting = requireNotNull(journal.read(branch))
        assertFalse(waiting.canResume)
        assertThrows(IllegalStateException::class.java) { manager.begin(null) }
        assertTrue(waiting.waitingForWorkspace(chat))
        val resumed = waiting.afterProjectSetup(chat, "workspace")
        assertEquals(waiting.copy(project = "workspace:null", state = "paused"), resumed)
        journal.save(waiting, resumed)
        val next = AgentTaskManager(journal, branch, "build", "workspace:null", null)
        next.begin(resumed)
        assertFalse(next.claim(previous))
        assertEquals(previous, next.result(previous))
        assertThrows(IllegalStateException::class.java) { journal.save(waiting, resumed) }
    }

    @Test fun rejectChangedWorkspaceDirectoryBranchAndUnknownEffects() {
        val call = AgentCall("setup", REQUEST_PROJECT_SETUP, "{}", result = "record")
        val waiting = AgentTask(branch = branch, goal = "build", project = "original:null",
            codingRun = null, state = WAITING_WORKSPACE, calls = listOf(call))
        assertTrue(waiting.afterProjectSetup(chat, "original").canResume)
        assertThrows(IllegalArgumentException::class.java) { waiting.afterProjectSetup(chat, "other") }
        assertThrows(IllegalArgumentException::class.java) {
            waiting.afterProjectSetup(chat.copy(workspaceCwd = "/workspace/sub"), "original")
        }
        for (invalid in listOf(waiting.copy(branch = "wrong"), waiting.copy(codingRun = "run"),
            waiting.copy(remaining = 0), waiting.copy(calls = listOf(call.copy(result = null))),
            waiting.copy(calls = listOf(call.copy(id = "stale"))), waiting.copy(state = "paused"))) {
            assertFalse(invalid.waitingForWorkspace(chat))
        }
        val changed = response.copy(toolBranchId = Uuid.random())
        assertFalse(waiting.waitingForWorkspace(chat.copy(messageNodes = listOf(user.toMessageNode(), changed.toMessageNode()))))
    }
}
