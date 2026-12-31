package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.ai.transformers.normalizeWorkspacePath
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.feature.chat.data.CodingRunRepository
import heizige.kk.khatkit.app.feature.chat.data.VerificationTarget
import heizige.kk.khatkit.app.feature.chat.helper.verificationTarget
import heizige.kk.khatkit.workspace.WorkspaceCommandSession
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

fun createWorkspaceCommandTools(
    workspaceId: String,
    runId: String,
    repository: WorkspaceRepository,
    cwd: String = "/workspace",
    needsApproval: (String) -> Boolean = { WorkspaceToolDefaultApprovals[it] ?: false },
    runs: CodingRunRepository? = null,
): List<Tool> = listOf(
    Tool(
        name = "workspace_start_command",
        description = "Start a long-running command in the bound project and immediately return a persistent session_id. " +
            "Use workspace_read_command with byte cursors to collect stdout and stderr and check the actual exitCode. " +
            "RUNNING is not success. The session is owned by this task; other tasks cannot read or stop it. " +
            "While a command runs, controlled edits and other commands in this workspace are blocked. " +
            "For an explicitly requested preview server or background check, background=true requires approval " +
            "and allows it to continue after generation ends, within its original timeout. " +
            "Shell changes are not individually reversible by coding_revert_change.",
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("command", workspaceStringProperty("Shell command to run"))
                    put("cwd", workspaceStringProperty("Absolute project directory or path relative to $cwd"))
                    put("timeout", workspaceIntegerProperty("Wall-clock timeout in seconds; default 600", 1, 600))
                    put("background", buildJsonObject { put("type", "boolean") })
                },
                required = listOf("command"),
            )
        },
        needsApproval = { it.jsonObject["background"] == JsonPrimitive(true) || needsApproval("workspace_start_command") },
        execute = { input ->
            val params = input.jsonObject
            val directory = normalizeWorkspacePath(params.string("cwd") ?: cwd, cwd)
                .removePrefix("/workspace").trimStart('/')
            val command = params.requiredString("command")
            val run = runs?.get(runId)?.takeIf { task ->
                task.binding.workspaceId == workspaceId && task.binding.cwd == normalizeWorkspacePath(params.string("cwd") ?: cwd, cwd) &&
                    task.verification.checks.any { it.command == command }
            }
            var target: VerificationTarget? = null
            val session = repository.startCommand(
                workspaceId, runId, command, directory,
                params.commandLong("timeout", 600, 1, 600) * 1_000,
                background = params["background"] == JsonPrimitive(true),
                afterStart = { started ->
                    if (run != null) runs?.updateVerification(runId) { it.started(runId, started, target) }
                },
            ) {
                if (run != null) {
                    runs?.updateVerification(runId) { it.launching(command) }
                    target = repository.verificationTarget(run)
                }
            }
            commandResult(session.commandJson())
        },
    ),
    Tool(
        name = "workspace_read_command",
        description = "Read retained stdout/stderr and current status for a session owned by this task. " +
            "Offsets are UTF-8 byte positions. Reuse next_stdout_offset and next_stderr_offset until has_more=false. " +
            "Only state=exited with exitCode=0 indicates success. interrupted, timed_out, cancelled and a missing exitCode are not success. " +
            "truncated means output exceeded the disk budget; omitted output is unavailable.",
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("session_id", workspaceStringProperty("Command session ID returned by start"))
                    put("stdout_offset", workspaceIntegerProperty("UTF-8 stdout byte cursor; default 0", 0, Long.MAX_VALUE))
                    put("stderr_offset", workspaceIntegerProperty("UTF-8 stderr byte cursor; default 0", 0, Long.MAX_VALUE))
                    put("max_bytes", workspaceIntegerProperty("Maximum bytes from each stream; default 8192", 4, 16_384))
                },
                required = listOf("session_id"),
            )
        },
        parallelSafe = true,
        needsApproval = { needsApproval("workspace_read_command") },
        execute = { input ->
            val params = input.jsonObject
            val result = repository.readCommand(
                workspaceId, runId, params.requiredString("session_id"),
                params.commandLong("stdout_offset", 0, 0, Long.MAX_VALUE),
                params.commandLong("stderr_offset", 0, 0, Long.MAX_VALUE),
                params.commandLong("max_bytes", 8_192, 4, 16_384).toInt(),
            )
            commandResult(buildJsonObject {
                result.session.commandJson().forEach { (key, value) -> put(key, value) }
                put("stdout", result.stdout)
                put("stderr", result.stderr)
                put("offset_unit", "utf8_bytes")
                put("next_stdout_offset", result.nextStdoutOffset)
                put("next_stderr_offset", result.nextStderrOffset)
                put("has_more", result.hasMore)
                put("logs_available", result.logsAvailable)
            })
        },
    ),
    Tool(
        name = "workspace_stop_command",
        description = "Cancel a running command owned by this task and return its actual terminal status. " +
            "Calling stop on an already finished session preserves its original result. " +
            "Read the retained output afterward if needed.",
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject { put("session_id", workspaceStringProperty("Session ID owned by this task")) },
                required = listOf("session_id"),
            )
        },
        needsApproval = { needsApproval("workspace_stop_command") },
        execute = { input ->
            commandResult(repository.stopCommand(workspaceId, runId, input.jsonObject.requiredString("session_id")).commandJson())
        },
    ),
    Tool(
        name = "workspace_list_commands",
        description = "List this task's command sessions and their actual states. " +
            "Use their session_id with workspace_read_command; this never starts or replays commands.",
        parameters = { InputSchema.Obj(buildJsonObject {}) },
        parallelSafe = true,
        needsApproval = { needsApproval("workspace_list_commands") },
        execute = {
            commandResult(buildJsonObject {
                put("sessions", buildJsonArray {
                    repository.listCommands(workspaceId, runId).forEach { add(it.commandJson()) }
                })
            })
        },
    ),
)

internal fun WorkspaceCommandSession.commandJson() = buildJsonObject {
    put("session_id", id)
    put("state", state.name.lowercase())
    put("background", background)
    exitCode?.let { put("exitCode", it) }
    put("cwd", if (cwd.isBlank()) "/workspace" else "/workspace/${cwd.trimStart('/')}")
    put("started_at", startedAt)
    finishedAt?.let { put("finished_at", it) }
    put("truncated", truncated)
    // These are references to private storage, read through the owner-bound command tool.
    put("log_path", "command_sessions/$id")
    failure?.let { put("error", it) }
}

private fun commandResult(result: JsonObject): List<UIMessagePart> = listOf(UIMessagePart.Text(result.toString()))

private fun JsonObject.commandLong(name: String, default: Long, min: Long, max: Long): Long {
    val raw = string(name) ?: return default
    return requireNotNull(raw.toLongOrNull()?.takeIf { it in min..max }) { "$name must be between $min and $max" }
}
