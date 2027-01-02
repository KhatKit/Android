package heizige.kk.khatkit.app.core.data.ai

import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.ui.UIMessagePart
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

/** Private UTF-16 character cursors, never file paths supplied by the caller or mounted into a shell. */
internal class AgentContextManager(private val directory: File) {
    fun bound(output: List<UIMessagePart>): List<UIMessagePart> {
        val text = output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
        if (text.length <= 32768) return output
        val id = UUID.randomUUID().toString()
        directory.mkdirs()
        directory.resolve(id).writeText(text)
        val summary = boundedToolOutputJson(text, id, text.length) ?: buildJsonObject {
            put("full_output_path", id)
            put("total_characters", text.length)
            put("message", "Use read_tool_result(ref, offset) to page through the complete output.")
            put("preview", text.take(4096))
        }.toString()
        val safeSummary = if (summary.encodeToByteArray().size <= 256 * 1024) summary else buildJsonObject {
            put("output_truncated", true)
            put("full_output_path", id)
            put("total_characters", text.length)
            put("message", "Use read_tool_result(ref, offset) to page through the complete output.")
        }.toString()
        return listOf(UIMessagePart.Text(safeSummary)) + output.filterNot { it is UIMessagePart.Text }
    }

    val reader = Tool(
        name = "read_tool_result", parallelSafe = true,
        description = "Read a private tool output by ref (full_output_path). Start at offset 0, then use next_offset.",
        parameters = { InputSchema.Obj(buildJsonObject {
            putJsonObject("ref") { put("type", "string") }
            putJsonObject("offset") { put("type", "integer"); put("minimum", 0) }
        }, listOf("ref")) },
        execute = { input -> withContext(Dispatchers.IO) {
            val ref = input.jsonObject.getValue("ref").jsonPrimitive.content
            require(UUID.fromString(ref).toString() == ref)
            val offset = input.jsonObject["offset"]?.jsonPrimitive?.int ?: 0
            require(offset >= 0)
            val page = directory.resolve(ref).bufferedReader().use { reader ->
                var remaining = offset.toLong()
                while (remaining > 0) remaining -= reader.skip(remaining).also { require(it > 0) }
                val buffer = CharArray(4097)
                var size = 0
                while (size < buffer.size) {
                    val n = reader.read(buffer, size, buffer.size - size)
                    if (n <= 0) break
                    size += n
                }
                var count = minOf(4096, size)
                if (count > 0 && buffer[count - 1].isHighSurrogate()) count--
                buildJsonObject {
                    put("text", String(buffer, 0, count))
                    if (size > count) put("next_offset", offset + count)
                }
            }
            listOf(UIMessagePart.Text(page.toString()))
        } },
    )
}
