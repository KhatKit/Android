package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.ai.transformers.normalizeWorkspacePath
import heizige.kk.khatkit.app.feature.chat.data.*
import java.io.File
import java.util.UUID
import kotlinx.serialization.json.*

/** Child IDs and paths are host-generated. Draft paths are labels, never filesystem destinations. */
internal class AgentChildTask(
    directory: File, val id: String, parent: String, goal: String, scope: String,
) {
    private val journal = AgentExecutionJournal(directory)
    private var record = AgentTask(id = id, branch = id, goal = goal, project = scope,
        parent = parent, codingRun = null, remaining = 24)
    init { journal.save(null, record) }

    private fun update(next: AgentTask) {
        journal.save(record, next)
        record = next
    }

    @Synchronized fun claim(tool: UIMessagePart.Tool): Boolean {
        require(record.state == "running" && record.remaining > 0 && tool.toolCallId.isNotBlank())
        if (record.calls.any { it.id == tool.toolCallId }) return false
        update(record.copy(remaining = record.remaining - 1,
            calls = record.calls + AgentCall(tool.toolCallId, tool.toolName, tool.input)))
        return true
    }

    @Synchronized fun result(tool: UIMessagePart.Tool) {
        val call = record.calls.single { it.id == tool.toolCallId && it.input == tool.input && it.name == tool.toolName }
        require(call.result == null)
        val ref = journal.record(tool)
        update(record.copy(calls = record.calls.map { if (it == call) it.copy(result = ref) else it }))
    }

    @Synchronized fun finish(state: String, text: String?) {
        update(record.copy(state = if (record.calls.any { it.result == null }) "interrupted" else state,
            report = text?.take(8000)))
    }
}

internal class ChildDrafts(private val scope: String, private val directory: File) {
    private val files = linkedMapOf<String, File>()

    private fun pathOf(value: String): String {
        require(value.isNotBlank() && '\\' !in value && '\u0000' !in value)
        return normalizeWorkspacePath(value, scope).also {
            require(it.startsWith(scope.trimEnd('/') + "/") && it.length <= 512)
        }
    }

    @Synchronized fun write(path: String, content: String): JsonObject {
        val key = pathOf(path)
        require(key in files || files.size < 4)
        require(content.toByteArray().size <= 32768)
        directory.mkdirs()
        val file = directory.resolve(UUID.randomUUID().toString())
        file.writeText(content)
        files.put(key, file)?.delete()
        return buildJsonObject { put("draft", key); put("project_changed", false) }
    }

    @Synchronized fun snapshot() = buildJsonObject { files.forEach { (path, file) -> put(path, file.readText()) } }

    val tool = Tool(
        name = "draft_file",
        description = "Write or replace an isolated proposal for one scoped path (32 KiB). Does not modify the project. " +
            "Workspace reads always see original files. Proposals go back to the parent for review.",
        parameters = { InputSchema.Obj(buildJsonObject {
            putJsonObject("path") { put("type", "string") }
            putJsonObject("content") { put("type", "string") }
        }, listOf("path", "content")) },
        execute = { args ->
            val input = args.jsonObject
            val output = write(input.getValue("path").jsonPrimitive.content, input.getValue("content").jsonPrimitive.content)
            listOf(UIMessagePart.Text(output.toString()))
        },
    )
}
