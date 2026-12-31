package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.feature.chat.data.AgentExecutionJournal
import java.util.UUID
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AgentChildTaskTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun isolatedDraftsDoNotChangeProjectFilesOrEscapeScope() {
        val source = temp.newFile("App.kt").apply { writeText("original") }
        val a = ChildDrafts("/workspace/src", temp.newFolder())
        val b = ChildDrafts("/workspace/src", temp.newFolder())
        a.write("App.kt", "one")
        b.write("/workspace/src/App.kt", "two")
        assertEquals("original", source.readText())
        assertEquals(JsonPrimitive("one"), a.snapshot()["/workspace/src/App.kt"])
        assertEquals(JsonPrimitive("two"), b.snapshot()["/workspace/src/App.kt"])
        assertTrue(runCatching { a.write("../App.kt", "bad") }.isFailure)
        assertTrue(runCatching { a.write("/workspace/src2/App.kt", "bad") }.isFailure)
        assertTrue(runCatching { a.write("bad", "中".repeat(12000)) }.isFailure)
        repeat(3) { a.write("file$it", "text") }
        assertTrue(runCatching { a.write("fifth", "text") }.isFailure)
    }

    @Test fun independentLogsRetainParentAndInterruptedCalls() {
        val index = AgentExecutionJournal(temp.root)
        val id = UUID.randomUUID().toString()
        val first = AgentChildTask(temp.root, id, "parent", "investigate", "/workspace")
        val call = UIMessagePart.Tool("read1", "workspace_read_file", "{}")
        assertTrue(first.claim(call))
        assertFalse(first.claim(call))
        first.result(call.copy(output = listOf(UIMessagePart.Text("value"))))
        first.finish("finished", "findings")
        val saved = index.read(id)!!
        assertEquals("findings", saved.report)
        assertEquals("parent", saved.parent)
        assertEquals(23, saved.remaining)
        assertTrue(index.result(saved.calls.single())!!.isExecuted)
        val second = AgentChildTask(temp.root, UUID.randomUUID().toString(), "parent", "other", "/workspace")
        assertTrue(second.claim(call))
        second.finish("finished", null)
        assertEquals("interrupted", index.read(second.id)?.state)
    }
}
