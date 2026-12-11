package heizige.kk.khatkit.app.core.data.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolOutputExtensionsTest {
    @Test
    fun `large output keeps real exit code cursors hash and a readable reference`() {
        val original = buildJsonObject {
            put("exitCode", 1)
            put("session_id", "command-1")
            put("next_stdout_offset", 100_000)
            put("has_more", false)
            put("sha256", "a".repeat(64))
            put("stdout", "failure\n".repeat(20_000))
        }.toString()
        val bounded = requireNotNull(boundedToolOutputJson(original, "/tool_outputs/log.txt", original.length))
        val value = Json.parseToJsonElement(bounded).jsonObject
        assertEquals("1", value["exitCode"]?.jsonPrimitive?.content)
        assertEquals("100000", value["next_stdout_offset"]?.jsonPrimitive?.content)
        assertEquals("a".repeat(64), value["sha256"]?.jsonPrimitive?.content)
        assertEquals("/tool_outputs/log.txt", value["full_output_path"]?.jsonPrimitive?.content)
        assertTrue(bounded.length < 8192)
    }
}
