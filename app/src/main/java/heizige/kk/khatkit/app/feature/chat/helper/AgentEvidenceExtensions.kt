package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.ai.ui.ToolApprovalState
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.ai.isAgentOperation
import heizige.kk.khatkit.app.core.data.ai.tools.AgentSetup
import heizige.kk.khatkit.app.core.data.ai.tools.DEVICE_FILE_BATCH
import heizige.kk.khatkit.app.core.data.ai.tools.agentSetup
import heizige.kk.khatkit.app.core.data.ai.tools.mustStopCardTask
import heizige.kk.khatkit.app.feature.chat.data.AgentCall
import heizige.kk.khatkit.app.feature.chat.data.AgentEvidence
import heizige.kk.khatkit.app.feature.chat.data.AgentTask
import kotlinx.serialization.json.*

private val safeCode = Regex("[A-Z][A-Z0-9_]{0,63}")
private val artifactId = Regex("[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}")
private val digest = Regex("[a-f0-9]{64}")
private fun JsonObject?.value(key: String) = (this?.get(key) as? JsonPrimitive)?.contentOrNull

private val manualRecovery = setOf(
    "CAPABILITY_DISABLED", "USER_DENIED", "POLICY_DENIED", "PERMISSION_REVOKED", "PERMISSION_REQUIRED",
    "WORKSPACE_REQUIRED", "TOOLCHAIN_MISSING", "RUNTIME_MISSING", "EXECUTION_TIMEOUT",
    "ACCESSIBILITY_DISCONNECTED", "RESTORE_REQUIRED", "COPIED_SOURCE_RETAINED", "APP_TARGET_CHANGED",
    "FOLDER_REQUIRED", "FOLDER_REVOKED", "SHARED_STORAGE_UNAVAILABLE",
    "DEVICE_ACTION_REJECTED", "DEVICE_ACTION_MISMATCH", "APPROVAL_EXPIRED",
)

private fun navigationTarget(name: String, args: JsonObject?) = when (name) {
    "device_action" -> args.value("action")
    "run_script", "wasm_run" -> args.value("device_action")
    else -> null
}?.takeIf { it in heizige.kk.khatkit.app.core.data.ai.tools.scriptActions }

/** A stopped batch may continue with independent work, never with its committed or uncertain edits. */
private fun fileMutations(name: String, args: JsonObject?): List<JsonObject> {
    if (args == null) return emptyList()
    if (name == DEVICE_FILE_BATCH) return (args["operations"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    val action = when (name) {
        "device_file_write" -> "write"
        "device_file_move" -> if (args["copy"] == JsonPrimitive(true)) "copy" else "move"
        "device_file_delete" -> "delete"
        else -> return emptyList()
    }
    return listOf(JsonObject(args + ("action" to JsonPrimitive(action))))
}

private fun JsonObject.sameEdit(next: JsonObject): Boolean {
    if (this["action"] != next["action"] || this["path"] != next["path"] ||
        this["expected_sha256"] != next["expected_sha256"]) return false
    return when (value("action")) {
        "move", "copy" -> this["destination"] == next["destination"]
        "write" -> this["text"] == next["text"]
        else -> true
    }
}

/** A call with a new ID is still a retry. A new user request gets its own branch/journal. */
internal fun List<AgentCall>.blocksAgentRetry(next: UIMessagePart.Tool): Boolean {
    if (!next.toolName.isAgentOperation() || any { it.id == next.toolCallId }) return false
    // A returned denial, timeout or successful observation must not start a second su prompt.
    if (next.toolName == "verify_root_access" && any { it.name == next.toolName }) return true
    val edits = fileMutations(next.toolName, next.inputAsJson() as? JsonObject)
    if (edits.isNotEmpty()) {
        for (call in this) {
            val index = call.evidence?.fileBatchStoppedAt ?: continue
            val original = runCatching { Json.parseToJsonElement(call.input).jsonObject }.getOrNull() ?: continue
            if (fileMutations(call.name, original).take(index + 1).any { prior -> edits.any(prior::sameEdit) }) return true
        }
    }
    val navigation = navigationTarget(next.toolName, next.inputAsJson() as? JsonObject)
    if (navigation != null && any { previous ->
            val stopped = previous.evidence?.let { it.outcome == "denied" || it.code in manualRecovery } == true
            stopped && navigationTarget(previous.name, runCatching {
                Json.parseToJsonElement(previous.input) as? JsonObject
            }.getOrNull()) == navigation
        }) return true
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

/** tool_search appends at most one host hint after its matches. The search itself succeeded. */
private fun UIMessagePart.Tool.searchHint(): String? {
    if (toolName != "tool_search" || !isExecuted) return null
    val text = (output.singleOrNull() as? UIMessagePart.Text)?.text ?: return null
    if (text.length > 64 * 1024) return null
    val hint = runCatching { Json.parseToJsonElement(text).jsonArray.lastOrNull() as? JsonObject }.getOrNull() ?: return null
    val code = hint.value("code") ?: return null
    val setup = agentSetup(code) ?: return null
    return code.takeIf { hint["ok"] == JsonPrimitive(false) && hint.value("next_action") == setup.wire }
}

/** A later successful operation, denial or unknown outcome supersedes a setup suggestion. */
internal fun AgentTask.setup(): AgentSetup? {
    val call = calls.lastOrNull { it.name != "agent_update_plan" && it.name != "coding_update_plan" } ?: return null
    val evidence = call.evidence ?: return null
    if (call.result == null || evidence.approval == "denied") return null
    if (call.name == "tool_search" && evidence.outcome == "returned_unverified") return agentSetup(evidence.code)
    if (evidence.outcome == "not_started" && evidence.code == "MODEL_TOOL_UNSUPPORTED") return AgentSetup.MODEL
    if (evidence.outcome != "failed" || !call.name.isAgentOperation()) return null
    // Guest code may return arbitrary top-level JSON, even a plausible host error.
    if (call.name == "run_script" || call.name.startsWith("local__") || call.name.startsWith("khatkit__")) return null
    return agentSetup(evidence.code)
}

internal fun UIMessagePart.Tool.evidence(payload: JsonObject? = null, failed: Boolean = false): AgentEvidence {
    val approval = when (approvalState) {
        ToolApprovalState.Approved -> "approved"
        ToolApprovalState.Auto -> "automatic"
        ToolApprovalState.Pending -> "pending"
        is ToolApprovalState.Answered -> "answered"
        is ToolApprovalState.Denied -> "denied"
    }
    val args = inputAsJson() as? JsonObject
    val navigation = navigationTarget(toolName, args)
    val category = when {
        navigation != null -> "device"
        toolName.startsWith("device_file_") -> "files"
        toolName == "verify_root_access" -> "root_check"
        toolName.startsWith("device_") -> "device"
        toolName.startsWith("moonbit_") || toolName.startsWith("workspace_") -> "project"
        toolName == "run_script" || toolName.startsWith("wasm_") -> "runtime"
        toolName.startsWith("local__") || toolName in setOf("save_as_tool", "manage_local_tool") -> "private_tool"
        toolName.startsWith("khatkit__") -> "card"
        else -> "tool"
    }
    val code = if (failed) payload.value("code")?.takeIf(safeCode::matches) else searchHint()
    val outcome = when {
        approval == "denied" -> "denied"
        payload?.get("not_started") == JsonPrimitive(true) && startedAt == null -> "not_started"
        !isExecuted -> "unknown"
        failed -> "failed"
        toolName == "verify_root_access" -> when ((payload?.get("root") as? JsonObject).value("verification")) {
            "ready" -> "root_verified"
            "not_granted" -> "root_not_granted"
            else -> "root_unverified"
        }
        toolName == "wasm_run" && payload.value("status") == "assertion_passed" -> "assertion_passed"
        toolName == "wasm_validate" && payload.value("status") == "abi_validated_not_run" -> "abi_validated"
        toolName == "moonbit_test" && (payload.value("tests_passed")?.toIntOrNull() ?: 0) > 0 -> "tests_passed"
        else -> "returned_unverified"
    }
    val backend = when {
        startedAt == null || outcome == "failed" -> null
        navigation != null -> "accessibility"
        toolName == "run_script" -> args.value("language")?.takeIf { it == "javascript" || it == "lua" }
        toolName == "verify_root_access" && outcome in setOf("root_verified", "root_not_granted") -> "su"
        toolName == "wasm_run" || toolName == "wasm_validate" -> "wasmi"
        toolName == "moonbit_project_create" -> "project_files"
        toolName.startsWith("moonbit_") || toolName == "workspace_shell" || toolName == "workspace_start_command" -> "proot"
        category == "files" -> if (args.value("path")?.startsWith("folder:") == true) "saf" else "android_files"
        toolName == "device_action" && args.value("action") != "screen_state" -> "accessibility"
        category == "device" -> "android"
        else -> null
    }
    val snapshot = if (toolName == "moonbit_build" || toolName.startsWith("wasm_")) payload.value("snapshot") else null
    val stoppedAt = if (toolName == DEVICE_FILE_BATCH && failed) {
        payload.value("stopped_at")?.toIntOrNull()?.takeIf {
            it in 0..11 && it < fileMutations(toolName, args).size && (payload?.get("completed") as? JsonArray)?.size == it
        }
    } else null
    return AgentEvidence(approval, category, backend, startedAt?.toEpochMilliseconds(), finishedAt?.toEpochMilliseconds(),
        outcome, code, snapshot?.takeIf(artifactId::matches),
        if (toolName.startsWith("moonbit_")) payload.value("source_sha256")?.takeIf(digest::matches) else null,
        fileBatchStoppedAt = stoppedAt)
}

internal enum class AgentReceipt {
    UNKNOWN, RUNNING, RECORDED, NOT_STARTED, DENIED, CANCELLED, MISSING, FAILED,
    RETURNED, ASSERTION, TESTS, ABI, ROOT_VERIFIED, ROOT_NOT_GRANTED, ROOT_UNVERIFIED,
}

internal fun AgentCall.receipt(running: Boolean): AgentReceipt {
    if (result == null) return if (running) AgentReceipt.RUNNING else AgentReceipt.UNKNOWN
    if (evidence == null) return if (failed) AgentReceipt.FAILED else AgentReceipt.RECORDED
    if (evidence.outcome == "denied" || evidence.code?.endsWith("_DENIED") == true) return AgentReceipt.DENIED
    if (evidence.outcome == "not_started") return AgentReceipt.NOT_STARTED
    if (evidence.code?.endsWith("_CANCELLED") == true) return AgentReceipt.CANCELLED
    if (evidence.code in setOf("RUNTIME_MISSING", "TOOLCHAIN_MISSING", "WORKSPACE_REQUIRED", "LUA_NOT_INSTALLED",
            "ROOT_CHECK_REQUIRED", "ACCESSIBILITY_DISCONNECTED", "SHIZUKU_UNAVAILABLE")) return AgentReceipt.MISSING
    if (failed || evidence.outcome == "failed") return AgentReceipt.FAILED
    return when (evidence.outcome) {
        "assertion_passed" -> AgentReceipt.ASSERTION
        "tests_passed" -> AgentReceipt.TESTS
        "abi_validated" -> AgentReceipt.ABI
        "root_verified" -> AgentReceipt.ROOT_VERIFIED
        "root_not_granted" -> AgentReceipt.ROOT_NOT_GRANTED
        "root_unverified" -> AgentReceipt.ROOT_UNVERIFIED
        "returned_unverified" -> AgentReceipt.RETURNED
        else -> AgentReceipt.UNKNOWN
    }
}
