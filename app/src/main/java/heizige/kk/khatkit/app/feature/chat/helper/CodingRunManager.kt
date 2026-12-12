package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.ai.ui.ToolApprovalState
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.AppScope
import heizige.kk.khatkit.app.core.data.ai.GenerationStopReason
import heizige.kk.khatkit.app.core.data.ai.transformers.InputMessageTransformer
import heizige.kk.khatkit.app.core.data.ai.transformers.TransformerContext
import heizige.kk.khatkit.app.core.data.ai.transformers.normalizeWorkspaceDirectory
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.core.util.JsonInstant
import heizige.kk.khatkit.app.feature.chat.data.CodingRun
import heizige.kk.khatkit.app.feature.chat.data.CodingRunBinding
import heizige.kk.khatkit.app.feature.chat.data.CodingRunRepository
import heizige.kk.khatkit.app.feature.chat.data.CodingRunStatus
import heizige.kk.khatkit.app.feature.chat.data.CodingStepStatus
import heizige.kk.khatkit.app.feature.chat.data.CodingToolEvidence
import heizige.kk.khatkit.app.feature.chat.data.CodingToolState
import heizige.kk.khatkit.workspace.WorkspaceShellStatus
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Connects durable facts to the existing conversation loop without storing another transcript. */
@Singleton
class CodingRunManager @Inject constructor(
    scope: AppScope,
    val repository: CodingRunRepository,
    private val workspaces: WorkspaceRepository,
) {
    private val recovery = scope.async { repository.recoverInterrupted() }
    private val admission = Mutex()

    suspend fun prepare(binding: CodingRunBinding, goal: String): CodingRun? = admission.withLock {
        recovery.await()
        val workspace = workspaces.getById(binding.workspaceId)
            ?: error("Bound workspace is missing; restore it before continuing this task")
        val previous = repository.latestForBranch(binding.conversationId, binding.branchId)
        if (workspace.shellStatus != WorkspaceShellStatus.READY.name) {
            check(previous == null) { "Coding task workspace is not ready; restore its environment before continuing" }
            return@withLock null
        }
        // Force a missing/restored mount to fail before any model request or effect.
        workspaces.requireCodingEnvironment(binding.workspaceId, binding.cwd)
        if (previous != null) {
            previous.requireMatchingBinding(binding)
            check(previous.status != CodingRunStatus.COMPLETED) {
                "This coding task has already ended. Send a new message to start another task"
            }
            repository.refreshVerification(previous.id, workspaces)
            return@withLock repository.resume(previous.id, binding)
        }
        val repositoryState = try {
            val result = workspaces.executeCommand(
                binding.workspaceId,
                "export GIT_OPTIONAL_LOCKS=0\n" +
                    "if command -v git >/dev/null 2>&1 && git rev-parse --is-inside-work-tree >/dev/null 2>&1; then\n" +
                    "git rev-parse HEAD\ngit status --porcelain=v1 -unormal\n" +
                    "else printf '%s\\n' 'git_repository_unavailable'; fi",
                cwd = binding.cwd.removePrefix("/workspace").trimStart('/'),
                timeoutMillis = 10_000,
            )
            buildString {
                appendLine("exitCode=${result.exitCode}; timedOut=${result.timedOut}; truncated=${result.truncated}")
                append(result.stdout.take(24 * 1024))
                if (result.stdout.length > 24 * 1024) append("\n[repository status truncated]")
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            "repository_status_unavailable"
        }
        repository.start(binding, goal.take(64 * 1024), repositoryState = repositoryState,
            verification = workspaces.initialVerification(binding, goal))
    }

    fun transformer(runId: String) = object : InputMessageTransformer {
        override suspend fun transform(
            ctx: TransformerContext,
            messages: List<heizige.kk.khatkit.ai.ui.UIMessage>,
        ): List<heizige.kk.khatkit.ai.ui.UIMessage> {
            val prompt = repository.continuationPrompt(runId) + """

                Coding workflow:
                Use coding_update_plan for multi-step work and update it as evidence changes.
                Read target files and their instructions before editing. If an edit returns
                instructions_review_required, follow its instructions and supply instruction_versions.
                Use the full sha256 from workspace_read_file for existing-file overwrites.
                Start long checks with workspace_start_command, then read their actual logs and exit
                codes with workspace_read_command. Never equate starting a process with a passed check.
                Unknown executions must be inspected, never replayed. Report unverified work explicitly.
                Use coding_reconcile_execution only after inspecting their actual file or command
                state and obtaining its required user approval.
                Only controlled write/edit operations appear in the reversible change journal;
                shell edits must be inspected with git diff. Never reset/stash/commit existing user work
                unless the user explicitly requests that operation.
            """.trimIndent()
            val index = messages.indexOfFirst { it.role == heizige.kk.khatkit.ai.core.MessageRole.SYSTEM }
            return if (index < 0) {
                listOf(heizige.kk.khatkit.ai.ui.UIMessage.system(prompt).copy(isSynthetic = true)) + messages
            } else messages.toMutableList().apply {
                this[index] = this[index].copy(
                    parts = this[index].parts + UIMessagePart.Text("\n\n$prompt"),
                    isSynthetic = true,
                )
            }
        }
    }

    suspend fun claim(runId: String, tool: UIMessagePart.Tool): Boolean =
        repository.recordToolStarted(runId, tool.toolCallId, tool.toolName)

    suspend fun reconcileSavedResults(runId: String, tools: List<UIMessagePart.Tool>) {
        val run = repository.get(runId) ?: return
        val uncertainIds = run.tools.filter {
            it.state == CodingToolState.STARTED || it.state == CodingToolState.UNKNOWN
        }.mapTo(hashSetOf()) { it.toolCallId }
        tools.filter { it.toolCallId in uncertainIds && it.isExecuted }.forEach { record(runId, it) }
    }

    suspend fun record(runId: String, tool: UIMessagePart.Tool) {
        val payloads = tool.output.filterIsInstance<UIMessagePart.Text>()
            .mapNotNull { runCatching { JsonInstant.parseToJsonElement(it.text) as? JsonObject }.getOrNull() }
        if (payloads.any { it.value("execution_not_replayed") == "true" }) return
        val payload = payloads.firstOrNull() ?: JsonObject(emptyMap())
        val session = payload["session"] as? JsonObject
        fun value(vararg names: String): String? =
            names.firstNotNullOfOrNull { session?.value(it) ?: payload.value(it) }
        val exitCode = value("exitCode", "exit_code")?.toIntOrNull()
        val denied = tool.approvalState is ToolApprovalState.Denied
        val failed = payload.containsKey("error") || exitCode?.let { it != 0 } == true ||
            value("timedOut", "timed_out") == "true" ||
            value("state") in setOf("failed", "timed_out", "cancelled", "interrupted", "start_failed")
        repository.recordToolResult(
            runId,
            CodingToolEvidence(
                toolCallId = tool.toolCallId,
                name = tool.toolName,
                state = if (denied) CodingToolState.NOT_STARTED else CodingToolState.COMPLETED,
                sessionId = value("sessionId", "session_id", "id")?.takeIf {
                    session != null || tool.toolName.contains("command")
                },
                exitCode = exitCode,
                path = value("path"),
                contentHash = value("sha256", "afterSha256", "after_sha256"),
                logPath = value("logPath", "log_path"),
                failed = failed || denied,
                errorCode = when {
                    denied -> "approval_denied"
                    payload.containsKey("error") -> "tool_error"
                    failed -> "command_failed"
                    else -> null
                },
            ),
        )
        if (tool.toolName in setOf("workspace_read_command", "workspace_stop_command", "workspace_write_file",
                "workspace_edit_file", "workspace_shell", "coding_revert_change", "workspace_list_commands")) {
            repository.refreshVerification(runId, workspaces)
        }
    }

    suspend fun stopped(runId: String, reason: GenerationStopReason, waitingForUser: Boolean = false) {
        val run = repository.get(runId) ?: return
        val status = when (reason) {
            GenerationStopReason.WAITING_APPROVAL ->
                if (waitingForUser) CodingRunStatus.WAITING_USER else CodingRunStatus.WAITING_APPROVAL
            GenerationStopReason.STEP_LIMIT -> CodingRunStatus.PAUSED
            GenerationStopReason.FINISHED -> when {
                run.hasUncertainExecution -> CodingRunStatus.INTERRUPTED
                run.plan.any { it.status !in setOf(CodingStepStatus.COMPLETED, CodingStepStatus.SKIPPED) } ->
                    CodingRunStatus.PAUSED
                else -> CodingRunStatus.COMPLETED
            }
        }
        val running = workspaces.listCommands(run.binding.workspaceId, run.id)
            .any { it.state.name == "RUNNING" }
        if (running && reason != GenerationStopReason.WAITING_APPROVAL) {
            workspaces.stopCommands(run.binding.workspaceId, run.id)
            repository.setStatus(runId, CodingRunStatus.PAUSED, "commands_stopped_before_finish")
        } else {
            repository.setStatus(runId, status, when {
                run.hasUncertainExecution -> "execution_outcome_unknown"
                status == CodingRunStatus.PAUSED && reason == GenerationStopReason.FINISHED -> "plan_incomplete"
                reason == GenerationStopReason.STEP_LIMIT -> "step_limit"
                else -> reason.name.lowercase()
            })
        }
        repository.refreshVerification(runId, workspaces)
    }

    suspend fun interrupt(runId: String, status: CodingRunStatus, reason: String) {
        val run = repository.get(runId) ?: return
        if (run.status == CodingRunStatus.COMPLETED) return
        workspaces.stopCommands(run.binding.workspaceId, run.id)
        run.tools.filter { it.state == CodingToolState.STARTED }.forEach {
            repository.recordToolResult(
                runId, it.copy(state = CodingToolState.UNKNOWN, failed = true, errorCode = "execution_interrupted"),
            )
        }
        repository.setStatus(runId, status, reason)
        repository.refreshVerification(runId, workspaces)
    }

    suspend fun deleteConversationHistory(
        conversationId: String,
        changes: heizige.kk.khatkit.app.feature.chat.data.CodingChangeRepository,
    ) {
        recovery.await()
        repository.forConversation(conversationId).forEach { run ->
            workspaces.deleteTaskCommands(run.binding.workspaceId, run.id)
            changes.deleteTaskHistory(run.id)
        }
        repository.deleteForConversation(conversationId)
    }

    companion object {
        fun cwd(value: String?): String = normalizeWorkspaceDirectory(value)
    }
}

private fun JsonObject.value(name: String): String? =
    runCatching { get(name)?.jsonPrimitive?.contentOrNull }.getOrNull()
