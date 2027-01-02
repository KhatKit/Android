package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.ai.ui.ToolApprovalState
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.ai.isAgentOperation
import heizige.kk.khatkit.app.core.data.ai.tools.mustStopCardTask
import heizige.kk.khatkit.app.feature.chat.data.AgentCall
import heizige.kk.khatkit.app.feature.chat.data.AgentEvidence
import kotlinx.serialization.json.*

private val safeCode = Regex("[A-Z][A-Z0-9_]{0,63}")
private val artifactId = Regex("[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}")
private val digest = Regex("[a-f0-9]{64}")
private fun JsonObject?.value(key: String) = (this?.get(key) as? JsonPrimitive)?.contentOrNull

private val manualRecovery = setOf(
    "CAPABILITY_DISABLED", "USER_DENIED", "POLICY_DENIED", "PERMISSION_REVOKED", "PERMISSION_REQUIRED",
    "WORKSPACE_REQUIRED", "TOOLCHAIN_MISSING", "RUNTIME_MISSING", "EXECUTION_TIMEOUT",
    "ACCESSIBILITY_DISCONNECTED", "RESTORE_REQUIRED", "COPIED_SOURCE_RETAINED",
)

/** A call with a new ID is still a retry. A new user request gets its own branch/journal. */
internal fun List<AgentCall>.blocksAgentRetry(next: UIMessagePart.Tool): Boolean {
    if (!next.toolName.isAgentOperation() || any { it.id == next.toolCallId }) return false
    // A rejected flow cannot be retried through a direct card or a different flow in the same task.
    if (next.toolName.startsWith("khatkit__") && any {
            it.evidence?.category == "card" &&
                (it.evidence.outcome == "denied" || it.evidence.code?.let(::mustStopCardTask) == true)
        }) return true
    val targetKey = when {
        next.toolName == "device_apps" -> "target"
        next.toolName == "device_info" -> "field"
        next.toolName.startsWith("device_file_") -> "path"
        next.toolName == "device_action" -> "action"
        else -> "project"
    }
    val target = (next.inputAsJson() as? JsonObject).value(targetKey)
    val relevant = asReversed().asSequence().filter { previous ->
        previous.name == next.toolName && previous.evidence?.outcome != "not_started" && (target == null || runCatching {
            Json.parseToJsonElement(previous.input).jsonObject.value(targetKey)
        }.getOrNull() == target)
    }.takeWhile { it.evidence?.outcome in setOf("failed", "denied") }.take(4).toList()
    val last = relevant.firstOrNull() ?: return false
    if (last.evidence?.code in manualRecovery || last.evidence?.outcome == "denied") return true
    if (relevant.size == 4) return true
    val prior = relevant.getOrNull(1) ?: return false
    if (next.toolName.startsWith("moonbit_") && asReversed().takeWhile { it.id != last.id }.any {
            it.name in setOf("workspace_write_file", "workspace_edit_file") && it.evidence?.outcome == "returned_unverified"
        }) return false
    return prior.evidence?.code == last.evidence?.code && prior.evidence?.sourceDigest == last.evidence?.sourceDigest &&
        prior.input == last.input && last.input == next.input
}

internal fun UIMessagePart.Tool.evidence(payload: JsonObject? = null, failed: Boolean = false): AgentEvidence {
    val approval = when (approvalState) {
        ToolApprovalState.Approved -> "approved"
        ToolApprovalState.Auto -> "automatic"
        ToolApprovalState.Pending -> "pending"
        is ToolApprovalState.Answered -> "answered"
        is ToolApprovalState.Denied -> "denied"
    }
    val category = when {
        toolName.startsWith("device_file_") -> "files"
        toolName == "verify_root_access" -> "root_check"
        toolName.startsWith("device_") -> "device"
        toolName.startsWith("moonbit_") || toolName.startsWith("workspace_") -> "project"
        toolName == "run_script" || toolName.startsWith("wasm_") -> "runtime"
        toolName.startsWith("khatkit__") -> "card"
        else -> "tool"
    }
    val args = inputAsJson() as? JsonObject
    val code = if (failed) payload.value("code")?.takeIf(safeCode::matches) else null
    val outcome = when {
        approval == "denied" -> "denied"
        payload?.get("not_started") == JsonPrimitive(true) && startedAt == null -> "not_started"
        !isExecuted -> "unknown"
        failed -> "failed"
        toolName == "wasm_run" && payload.value("status") == "assertion_passed" -> "assertion_passed"
        toolName == "wasm_validate" && payload.value("status") == "abi_validated_not_run" -> "abi_validated"
        toolName == "moonbit_test" && (payload.value("tests_passed")?.toIntOrNull() ?: 0) > 0 -> "tests_passed"
        else -> "returned_unverified"
    }
    val backend = when {
        startedAt == null || outcome == "failed" -> null
        toolName == "run_script" -> args.value("language")?.takeIf { it == "javascript" || it == "lua" }
        toolName == "wasm_run" || toolName == "wasm_validate" -> "wasmi"
        toolName == "moonbit_project_create" -> "project_files"
        toolName.startsWith("moonbit_") || toolName == "workspace_shell" || toolName == "workspace_start_command" -> "proot"
        category == "files" -> if (args.value("path")?.startsWith("folder:") == true) "saf" else "android_files"
        toolName == "device_action" && args.value("action") != "screen_state" -> "accessibility"
        category == "device" -> "android"
        else -> null
    }
    val snapshot = if (toolName == "moonbit_build" || toolName.startsWith("wasm_")) payload.value("snapshot") else null
    return AgentEvidence(approval, category, backend, startedAt?.toEpochMilliseconds(), finishedAt?.toEpochMilliseconds(),
        outcome, code, snapshot?.takeIf(artifactId::matches),
        if (toolName.startsWith("moonbit_")) payload.value("source_sha256")?.takeIf(digest::matches) else null)
}
