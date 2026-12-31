package heizige.kk.khatkit.app.core.data.ai

import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.ui.UIMessagePart
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AgentToolRegistryTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun lateCardAndMcpAreDiscoveredWithOriginalSchemaAndImplementation() = runBlocking {
        val cards = (1..40).map { "khatkit__card_$it" }
        val registry = AgentToolRegistry((cards + listOf("mcp__git__status", "workspace_read_file", "khatkit__vibe_file_read"))
            .map { name -> Tool(name, "description", parameters = { InputSchema.Obj(buildJsonObject {}, listOf(name)) },
                execute = { listOf(UIMessagePart.Text(name)) }) })
        assertEquals(listOf("tool_search", "workspace_read_file"), registry.visible().map { it.name })
        assertFalse(registry.all.any { it.name == "khatkit__vibe_file_read" })
        for (name in listOf(cards.last(), "mcp__git__status")) {
            registry.visible().first().execute(buildJsonObject { put("query", name) })
            val found = registry.visible().single { it.name == name }
            assertEquals(listOf(name), (found.parameters() as InputSchema.Obj).required)
            assertEquals(name, (found.execute(buildJsonObject {}).single() as UIMessagePart.Text).text)
        }
    }

    @Test fun privatePagesRoundTripWithoutAShell() = runBlocking {
        val first = AgentContextManager(temporary.newFolder())
        val second = AgentContextManager(temporary.newFolder())
        val text = "文".repeat(4095) + "😀" + "字".repeat(34000)
        fun parse(parts: List<UIMessagePart>) = Json.parseToJsonElement((parts.single() as UIMessagePart.Text).text).jsonObject
        val ref = parse(first.bound(listOf(UIMessagePart.Text(text)))).getValue("full_output_path")
        val restored = StringBuilder()
        while (true) {
            val input = buildJsonObject { put("ref", ref); put("offset", restored.length) }
            assertTrue(runCatching { second.reader.execute(input) }.isFailure)
            val page = parse(first.reader.execute(input))
            restored.append(page.getValue("text").jsonPrimitive.content)
            if ("next_offset" !in page) break
            assertEquals(restored.length, page.getValue("next_offset").jsonPrimitive.int)
        }
        assertEquals(text, restored.toString())
    }

    @Test fun boundedReads() = runBlocking {
        val batches = mutableListOf<Int>()
        executeToolsInOrder((1..10).toList(), { true }, { it }, { batches += it.size })
        assertEquals(listOf(4, 4, 2), batches)
    }
}
