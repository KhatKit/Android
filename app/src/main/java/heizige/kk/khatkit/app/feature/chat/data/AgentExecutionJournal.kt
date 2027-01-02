package heizige.kk.khatkit.app.feature.chat.data

import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.ai.hasBoundReview
import heizige.kk.khatkit.workspace.deleteRecursivelyNoFollow
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class AgentTask(
    val id: String = UUID.randomUUID().toString(),
    val branch: String,
    val goal: String,
    val project: String,
    val codingRun: String?,
    val plan: List<String> = emptyList(),
    val state: String = "running",
    val calls: List<AgentCall> = emptyList(),
    val remaining: Int = 256,
    val amendments: List<String> = emptyList(),
    val delivered: Int = 0,
    val parent: String? = null,
    val report: String? = null,
    val planNeedsReview: Boolean = false,
)

@Serializable
internal data class AgentCall(
    val id: String, val name: String, val input: String,
    val result: String? = null,
    val failed: Boolean = false,
    val evidence: AgentEvidence? = null,
    val cardRuns: List<String> = emptyList(),
)

/** The directory owns assistant and conversation; AgentTask owns branch and task ID. */
@Serializable
internal data class AgentEvidence(
    val approval: String,
    val category: String,
    val backend: String? = null,
    val startedMs: Long? = null,
    val finishedMs: Long? = null,
    val outcome: String = "unknown",
    val code: String? = null,
    val artifact: String? = null,
    val sourceDigest: String? = null,
    val fileBatchStoppedAt: Int? = null,
)

/** A null result after restart means unknown, never a retry ticket. Persist blobs before their index. */
internal class AgentExecutionJournal(private val directory: File) {
    private val codec = Json { ignoreUnknownKeys = true }

    private fun file(id: String): File {
        require(UUID.fromString(id).toString() == id)
        return directory.resolve("$id.json")
    }

    private fun write(target: File, text: String) {
        directory.mkdirs()
        val temp = File.createTempFile("record", ".tmp", directory)
        try {
            temp.outputStream().use { it.write(text.toByteArray()); it.fd.sync() }
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }

    fun read(branch: String): AgentTask? = file(branch).takeIf(File::exists)?.let {
        codec.decodeFromString<AgentTask>(it.readText()).also { task -> require(task.branch == branch) }
    }

    fun save(previous: AgentTask?, task: AgentTask) = synchronized(lock) {
        check(read(task.branch) == previous) { "stale_agent_task" }
        write(file(task.branch), codec.encodeToString(task))
    }

    companion object {
        private val lock = Any()

        /** A group chat can have result pages from more than one assistant. Never follow a link. */
        fun discard(files: File, conversation: kotlin.uuid.Uuid) = synchronized(lock) {
            val tasks = files.resolve("agent-tasks")
            val outputs = files.resolve("agent-results")
            val id = conversation.toString()
            if (Files.isDirectory(tasks.toPath(), NOFOLLOW_LINKS)) {
                check(tasks.resolve(id).deleteRecursivelyNoFollow()) { "agent_task_cleanup_failed" }
            }
            if (Files.isDirectory(outputs.toPath(), NOFOLLOW_LINKS)) {
                for (assistant in checkNotNull(outputs.listFiles())) {
                    if (!Files.isDirectory(assistant.toPath(), NOFOLLOW_LINKS)) continue
                    check(assistant.resolve(id).deleteRecursivelyNoFollow()) { "agent_result_cleanup_failed" }
                }
            }
        }
    }

    fun restore(branch: String, parts: List<UIMessagePart>): List<UIMessagePart>? {
        val task = read(branch) ?: return null
        if (task.codingRun != null) return null
        val unknown = task.calls.any { it.result == null }
        // The whole batch was checkpointed before any call ran. GenerationLoop verifies the
        // in-memory approval and ordered arguments before releasing any unclaimed sibling.
        val waitingBatch = task.state == "waiting" && parts.filterIsInstance<UIMessagePart.Tool>().hasBoundReview()
        return parts.map { part ->
            if (part !is UIMessagePart.Tool || part.isExecuted) return@map part
            val call = task.calls.singleOrNull { it.id == part.toolCallId }
            if (call != null && call.name == part.toolName && call.input == part.input) {
                result(call)?.let { return@map it }
            }
            val message = when {
                call != null -> """{"error":"execution_outcome_unknown","execution_not_replayed":true}"""
                !unknown && (waitingBatch || part.isPending || part.canResumeExecution) -> return@map part
                else -> """{"not_started":true}"""
            }
            part.copy(output = listOf(UIMessagePart.Text(message)))
        }
    }

    fun record(tool: UIMessagePart.Tool): String = synchronized(lock) {
        UUID.randomUUID().toString().also { write(file(it), codec.encodeToString(tool)) }
    }

    fun result(call: AgentCall): UIMessagePart.Tool? = call.result?.let {
        codec.decodeFromString<UIMessagePart.Tool>(file(it).readText()).also { result ->
            require(result.toolCallId == call.id && result.toolName == call.name && result.input == call.input)
        }
    }
}
