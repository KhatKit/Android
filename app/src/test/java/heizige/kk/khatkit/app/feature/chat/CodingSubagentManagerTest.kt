package heizige.kk.khatkit.app.feature.chat

import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.feature.chat.helper.parseCodingReadAssignments
import heizige.kk.khatkit.app.feature.chat.helper.restrictCodingReadTools
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodingSubagentManagerTest {
    @Test
    fun `delegation is bounded and normalizes scope relative to the parent`() {
        val tasks = parseCodingReadAssignments(
            Json.parseToJsonElement("""{"tasks":[{"task":" Read API "},{"task":"Check helpers","scope":"helpers/../api"}]}"""),
            "/workspace/project", "/workspace/project/src",
        )
        assertEquals("Read API", tasks.first().task)
        assertEquals("/workspace/project/src", tasks.first().scope)
        assertEquals("/workspace/project/src/api", tasks.last().scope)
        for (input in listOf(
            """{"tasks":[]}""",
            """{"tasks":[{"task":""}]}""",
            """{"tasks":[{"task":"read","scope":"/workspace/other"}]}""",
            """{"tasks":[{"task":"read","scope":"/etc"}]}""",
            """{"tasks":[{"task":"a"},{"task":"b"},{"task":"c"},{"task":"d"}]}""",
        )) {
            assertTrue(runCatching {
                parseCodingReadAssignments(Json.parseToJsonElement(input), "/workspace/project", "/workspace/project")
            }.isFailure)
        }
    }

    @Test
    fun `tool wrapper excludes effects and recursive delegation`() = runBlocking {
        val definitions = listOf("workspace_read_file", "workspace_list_files", "workspace_search",
            "workspace_shell", "workspace_write_file", "coding_delegate_readonly").map { name ->
            Tool(name, name, execute = { emptyList() })
        }
        val wrapped = restrictCodingReadTools(definitions, "/workspace/src") {}
        assertEquals(listOf("workspace_read_file", "workspace_list_files", "workspace_search"), wrapped.map { it.name })
        assertTrue(wrapped.all { it.parallelSafe })
        assertFalse(wrapped.first().needsApproval(Json.parseToJsonElement("{}")))
    }

    @Test
    fun `scope enforcement runs before reading and cannot prefix match a sibling`() = runBlocking {
        var readPath: String? = null
        val definition = Tool("workspace_read_file", "read", execute = {
            readPath = it.jsonObject["path"]?.jsonPrimitive?.content
            listOf(UIMessagePart.Text("read"))
        })
        val wrapped = restrictCodingReadTools(listOf(definition), "/workspace/src") {}
        for (path in listOf("/workspace/src-other/file", "/workspace/secret", "/etc/passwd", "../secret")) {
            assertTrue(runCatching {
                wrapped.single().execute(Json.parseToJsonElement("""{"path":"$path"}"""))
            }.isFailure)
            assertEquals(null, readPath)
        }
        assertTrue(runCatching {
            wrapped.single().execute(Json.parseToJsonElement("""{"path":"/workspace/src/..\\secret"}"""))
        }.isFailure)
        assertEquals(null, readPath)
        wrapped.single().execute(Json.parseToJsonElement("""{"path":"folder/../file.kt"}"""))
        assertEquals("/workspace/src/file.kt", readPath)
    }

    @Test
    fun `repository path rejection prevents reads through symbolic aliases`() = runBlocking {
        var executed = false
        val wrapped = restrictCodingReadTools(
            listOf(Tool("workspace_read_file", "read", execute = { executed = true; emptyList() })),
            "/workspace/src",
        ) { error("Symbolic project paths are unsupported") }
        assertTrue(runCatching {
            wrapped.single().execute(Json.parseToJsonElement("""{"path":"/workspace/src/alias/file"}"""))
        }.isFailure)
        assertFalse(executed)
    }

    @Test
    fun `list defaults to its delegated directory and cancellation propagates`() = runBlocking {
        var actual: String? = null
        val wrapped = restrictCodingReadTools(listOf(Tool("workspace_list_files", "list", execute = {
            actual = it.jsonObject["path"]?.jsonPrimitive?.content
            emptyList()
        })), "/workspace/src") {}
        wrapped.single().execute(Json.parseToJsonElement("{}"))
        assertEquals("/workspace/src", actual)
        val cancelled = restrictCodingReadTools(listOf(Tool("workspace_search", "search", execute = {
            throw CancellationException("stop")
        })), "/workspace/src") {}
        try {
            cancelled.single().execute(Json.parseToJsonElement("{}"))
            error("Expected cancellation")
        } catch (_: CancellationException) {
            assertTrue(true)
        }
    }
}
