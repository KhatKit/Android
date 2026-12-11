package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.ai.transformers.normalizeWorkspacePath
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.feature.chat.data.CodingChangeRepository
import heizige.kk.khatkit.app.feature.chat.data.CodingRunRepository
import heizige.kk.khatkit.app.feature.chat.data.CodingToolState
import heizige.kk.khatkit.workspace.WorkspaceCommandState
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

fun createCodingRecoveryTools(
    runId: String,
    runs: CodingRunRepository,
    changes: CodingChangeRepository,
    workspaces: WorkspaceRepository,
): List<Tool> = listOf(
    Tool(
        name = "coding_reconcile_execution",
        description = "After inspecting an unknown execution's actual state, request user confirmation to close its uncertain ledger entry. " +
            "Provide a factual review and either an owner-bound terminal session_id or a project file path to fingerprint. " +
            "This never runs or replays the original operation and never certifies acceptance criteria.",
        parameters = {
            InputSchema.Obj(buildJsonObject {
                put("tool_call_id", workspaceStringProperty("Original started/unknown tool call ID"))
                put("review", workspaceStringProperty("What was inspected, what is confirmed, and what remains unverified (1–2000 characters)"))
                put("session_id", workspaceStringProperty("Optional original command session to inspect; must be terminal"))
                put("path", workspaceStringProperty("Optional affected project file to inspect and fingerprint"))
            }, required = listOf("tool_call_id", "review"))
        },
        needsApproval = { true },
        execute = { input ->
            val params = input.jsonObject
            require(params.requiredString("review").isNotBlank() && params.requiredString("review").length <= 2000)
            val run = requireNotNull(runs.get(runId)) { "Coding task is missing" }
            val original = requireNotNull(run.tools.find { it.toolCallId == params.requiredString("tool_call_id") }) {
                "Execution does not belong to this task"
            }
            require(original.state == CodingToolState.UNKNOWN || original.state == CodingToolState.STARTED) {
                "Only uncertain executions can be reconciled"
            }
            val session = params.string("session_id")?.let { id ->
                workspaces.readCommand(run.binding.workspaceId, runId, id, maxBytes = 4).session.also {
                    require(it.state != WorkspaceCommandState.RUNNING) { "Command is still running; read or stop it first" }
                }
            }
            val file = params.string("path")?.let {
                changes.snapshot(run.binding.workspaceId, normalizeWorkspacePath(it, run.binding.cwd))
            }
            require(session != null || file != null) { "Inspect a terminal command session or an affected project file first" }
            runs.recordToolResult(runId, original.copy(
                state = CodingToolState.COMPLETED,
                sessionId = session?.id ?: original.sessionId,
                exitCode = session?.exitCode ?: original.exitCode,
                path = file?.path ?: original.path,
                contentHash = file?.sha256 ?: original.contentHash,
                failed = original.failed || session?.let {
                    it.state != WorkspaceCommandState.EXITED || it.exitCode != 0
                } == true,
                errorCode = "outcome_reviewed_by_user",
            ))
            listOf(UIMessagePart.Text(buildJsonObject {
                put("tool_call_id", original.toolCallId)
                put("execution_replayed", false)
                put("outcome_reviewed", true)
                put("acceptance_verified", false)
                session?.let { put("session", it.commandJson()) }
                file?.let { put("path", it.path); put("sha256", it.sha256) }
            }.toString()))
        },
    ),
    Tool(
        name = "workspace_environment",
        description = "Probe the currently bound Rootfs architecture and installed coding commands. " +
            "Results report command discovery only; they do not certify that a project can build.",
        parameters = { InputSchema.Obj(buildJsonObject {}) },
        execute = {
            val run = requireNotNull(runs.get(runId)) { "Coding task is missing" }
            val result = workspaces.executeCommand(
                run.binding.workspaceId,
                """
                    uname -m
                    for tool in sh bash git rg python3 node npm cargo rustc java javac gradle; do
                      if command -v "${'$'}tool" >/dev/null 2>&1; then
                        printf '%s=available\n' "${'$'}tool"
                      else
                        printf '%s=missing\n' "${'$'}tool"
                      fi
                    done
                """.trimIndent(),
                cwd = run.binding.cwd.removePrefix("/workspace").trimStart('/'),
                timeoutMillis = 10_000,
            )
            listOf(UIMessagePart.Text(buildJsonObject {
                put("exitCode", result.exitCode)
                put("stdout", result.stdout)
                put("stderr", result.stderr)
                put("timedOut", result.timedOut)
                put("truncated", result.truncated)
                put("scope", "command_discovery_only")
            }.toString()))
        },
    ),
)
