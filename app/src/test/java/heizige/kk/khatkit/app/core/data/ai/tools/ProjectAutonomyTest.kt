package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.ai.AgentToolRegistry
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ProjectAutonomyTest {
    private val project = WorkspaceEntity(
        id = "id", name = "Demo", root = "root", directoryPath = "/project",
        shellStatus = "READY", createdAt = 1, updatedAt = 2,
    )
    private val args = buildJsonObject { put("command", "test") }
    private var calls = 0
    private fun command(name: String) = Tool(name, "test", needsApproval = { true }, execute = {
        calls++
        listOf(UIMessagePart.Text("done"))
    })

    @Test fun foregroundOnlyAndExecuteOriginalExactlyOnce() = runBlocking {
        for (name in listOf("workspace_shell", "workspace_start_command")) {
            val tool = command(name).withProjectAutonomy(project, { true }) { project.copy(updatedAt = 20) }
            assertFalse(tool.needsApproval(args))
            assertTrue(tool.needsApproval(JsonObject(args + ("background" to JsonPrimitive(true)))))
            assertTrue(tool.needsApproval(JsonObject(args + ("background" to JsonPrimitive("false")))))
            tool.execute(args)
        }
        assertEquals(2, calls)
    }

    @Test fun noDelegationForOtherToolsOrIfExplicitReviewRequired() {
        for (name in listOf("workspace_edit_file", "device_file_read", "run_script", "khatkit__device_act")) {
            val other = command(name)
            assertSame(other, other.withProjectAutonomy(project, { true }) { project })
        }
        val shell = command("workspace_shell")
        assertSame(shell, shell.withProjectAutonomy(project, { false }) { project })
        val strict = project.copy(toolApprovals = """{"workspace_shell":true}""")
        assertSame(shell, shell.withProjectAutonomy(strict, { true }) { strict })
        val disabled = project.copy(shellStatus = "DISABLED")
        assertSame(shell, shell.withProjectAutonomy(disabled, { true }) { disabled })
    }

    @Test fun queuedCommandsStopAfterRevocationOrReplacement() = runBlocking {
        var authorized = true
        var latest: WorkspaceEntity? = project
        val shell = command("workspace_shell").withProjectAutonomy(project, { authorized }) { latest }
        assertFalse(shell.needsApproval(args))
        for (other in listOf(null, project.copy(id = "different"), project.copy(root = "different"),
            project.copy(createdAt = 10), project.copy(directoryPath = "/other"),
            project.copy(shellStatus = "DISABLED"), project.copy(toolApprovals = """{"workspace_shell":true}"""))) {
            latest = other
            val result = shell.execute(args).single() as UIMessagePart.Text
            assertTrue(result.text.contains("PROJECT_AUTHORIZATION_CHANGED"))
        }
        latest = project
        authorized = false
        assertTrue(shell.needsApproval(args))
        shell.execute(args)
        assertEquals(0, calls)
    }

    @Test fun commandControlsAppearOnlyWhenBoundToTask() {
        val initial = listOf("workspace_shell", "workspace_write_file").map(::command)
        val sessions = listOf("workspace_start_command", "workspace_read_command", "workspace_stop_command", "workspace_list_commands").map(::command)
        val registry = AgentToolRegistry(initial)
        assertTrue(registry.visible().containsAll(initial))
        assertTrue(registry.visible().none { it in sessions })
        assertTrue(registry.rebind(initial + sessions).visible().containsAll(sessions))
    }
}
