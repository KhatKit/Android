package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.app.core.data.ai.transformers.WorkspaceInstruction
import heizige.kk.khatkit.app.core.data.ai.transformers.WorkspaceInstructionIssue
import heizige.kk.khatkit.app.core.data.ai.transformers.WorkspaceInstructionIssueKind
import heizige.kk.khatkit.app.core.data.ai.transformers.WorkspaceInstructionSource
import heizige.kk.khatkit.app.core.data.ai.transformers.WorkspaceInstructions
import heizige.kk.khatkit.app.feature.chat.data.CodingStepStatus
import heizige.kk.khatkit.workspace.WorkspaceCommandSession
import heizige.kk.khatkit.workspace.WorkspaceCommandState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CodingTaskToolsTest {
    @Test
    fun `rules must be reviewed again after their content changes`() {
        val original = instructions("original-hash")
        val first = requireNotNull(instructionsReviewResponse(original, buildJsonObject {}))
        val review = Json.parseToJsonElement(first.text).jsonObject
        assertEquals("instructions_review_required", review["error"]?.jsonPrimitive?.content)
        assertTrue(review["instructions"]!!.jsonPrimitive.content.contains("/workspace/src/AGENTS.md"))
        val acknowledgement = buildJsonObject { put("instruction_versions", review.getValue("instruction_versions")) }
        assertNull(instructionsReviewResponse(original, acknowledgement))
        assertNotNull(instructionsReviewResponse(instructions("changed-hash"), acknowledgement))
    }

    @Test
    fun `an unreadable instruction is never treated as no instructions`() {
        val report = WorkspaceInstructions(
            "/workspace", emptyList(), emptyList(),
            listOf(WorkspaceInstructionIssue("/workspace/AGENTS.md", WorkspaceInstructionIssueKind.UNREADABLE)),
        )
        val response = requireNotNull(instructionsReviewResponse(report, buildJsonObject {}))
        val json = Json.parseToJsonElement(response.text).jsonObject
        assertEquals("instructions_unavailable", json["error"]?.jsonPrimitive?.content)
        assertEquals("false", json["instructions_complete"]?.jsonPrimitive?.content)
        assertNull(instructionsReviewResponse(WorkspaceInstructions("/workspace", emptyList(), emptyList(), emptyList()), buildJsonObject {}))
    }

    @Test
    fun `unknown command result never fabricates a successful exit code`() {
        val session = WorkspaceCommandSession(
            "session", "workspace", "run", "make test", "src",
            WorkspaceCommandState.INTERRUPTED, startedAt = 123,
        )
        val result = session.commandJson()
        assertEquals("interrupted", result["state"]?.jsonPrimitive?.content)
        assertFalse(result.containsKey("exitCode"))
        assertEquals("/workspace/src", result["cwd"]?.jsonPrimitive?.content)
        assertEquals("command_sessions/session", result["log_path"]?.jsonPrimitive?.content)
        assertEquals("0", session.copy(state = WorkspaceCommandState.EXITED, exitCode = 0)
            .commandJson()["exitCode"]?.jsonPrimitive?.content)
    }

    @Test
    fun `plan updates preserve stable ids and known states`() {
        val steps = parseCodingPlan(Json.parseToJsonElement(
            """{"steps":[{"id":"read","title":"Inspect files","status":"completed"},{"id":"test","title":"Run checks"}]}"""
        ).jsonObject)
        assertEquals(listOf("read", "test"), steps.map { it.id })
        assertEquals(CodingStepStatus.COMPLETED, steps.first().status)
        assertEquals(CodingStepStatus.PENDING, steps.last().status)
    }

    @Test
    fun `plan rejects duplicate ids invalid states and an unbounded number of steps`() {
        listOf(
            """{"steps":[{"id":"same","title":"one"},{"id":"same","title":"two"}]}""",
            """{"steps":[{"id":"test","title":"test","status":"looks_ok"}]}""",
            """{"steps":[{"id":"","title":"test"}]}""",
            """{"steps":[${(0..20).joinToString(",") { """{"id":"$it","title":"step"}""" }}]}""",
        ).forEach { input ->
            try {
                parseCodingPlan(Json.parseToJsonElement(input).jsonObject)
                fail("Invalid plan was accepted")
            } catch (_: IllegalArgumentException) {
                // Expected: reject before updating durable task state.
            }
        }
    }

    @Test
    fun `new command names retain explicit shell approval by default`() {
        assertTrue(resolveWorkspaceToolApproval("workspace_shell", emptyMap()))
        assertTrue(resolveWorkspaceToolApproval("workspace_start_command", emptyMap()))
        assertFalse(resolveWorkspaceToolApproval("workspace_read_command", emptyMap()))
        assertFalse(resolveWorkspaceToolApproval("workspace_start_command", mapOf("workspace_start_command" to false)))
    }

    private fun instructions(hash: String) = WorkspaceInstructions(
        "/workspace/src",
        listOf(WorkspaceInstruction(
            WorkspaceInstructionSource("/workspace/src/AGENTS.md", "/workspace/src"),
            "Use the existing API.", hash, 21,
        )),
        emptyList(),
        emptyList(),
    )
}
