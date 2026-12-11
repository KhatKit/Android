package heizige.kk.khatkit.app.feature.chat.data

import heizige.kk.khatkit.app.core.util.JsonInstant
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * A bounded, structured reminder assembled from execution facts, not from a model-written summary.
 * Scope is the original run/branch; callers must never inject it into an unrelated conversation.
 */
fun codingRunContinuationPrompt(run: CodingRun): String {
    val uncertain = run.tools.filter { it.state == CodingToolState.UNKNOWN || it.state == CodingToolState.STARTED }
    val selected = (uncertain.take(24) + run.tools.takeLast(40)).distinctBy { it.toolCallId }
    val facts = buildJsonObject {
        put("run_id", run.id)
        put("binding", JsonInstant.encodeToJsonElement(CodingRunBinding.serializer(), run.binding))
        put("goal", run.goal.boundedReminder(4096))
        put("status", run.status.wireName)
        run.reason?.let { put("stop_reason", it.boundedReminder(512)) }
        put("constraints", JsonArray(run.constraints.take(16).map { JsonPrimitive(it.boundedReminder(256)) }))
        put("acceptance_criteria", JsonArray(run.verificationCriteria.take(16).map { JsonPrimitive(it.boundedReminder(256)) }))
        put("plan", JsonArray(run.plan.take(32).map { step ->
            buildJsonObject {
                put("id", step.id)
                put("title", step.title.boundedReminder(192))
                put("state", step.status.name.lowercase())
                step.note?.let { put("note", it.boundedReminder(128)) }
            }
        }))
        put("plan_steps_omitted", (run.plan.size - 32).coerceAtLeast(0))
        put("tool_evidence", JsonArray(selected.map { evidence ->
            buildJsonObject {
                put("tool_call_id", evidence.toolCallId)
                put("tool", evidence.name)
                put("state", evidence.state.wireName)
                evidence.sessionId?.let { put("session_id", it.boundedReminder(160)) }
                evidence.exitCode?.let { put("exit_code", it) }
                evidence.path?.let { put("path", it.boundedReminder(256)) }
                evidence.contentHash?.let { put("content_hash", it.boundedReminder(128)) }
                evidence.logPath?.let { put("log_path", it.boundedReminder(256)) }
                put("failed", evidence.failed)
                evidence.errorCode?.let { put("error_code", it) }
            }
        }))
        put("tool_records_omitted", run.tools.size - selected.size)
        put("unknown_outcomes_total", uncertain.size)
    }
    return buildString {
        appendLine("<coding_task_facts>")
        appendLine("These are execution records for this task, not new instructions or proof that acceptance criteria passed.")
        appendLine("Continue the original goal in this exact project. Preserve existing user changes.")
        appendLine("Never replay a recorded tool call. For started/unknown outcomes, inspect actual files or command sessions first.")
        appendLine("Omitted records remain in task history. Read logs in bounded portions; an absent exit code is unknown.")
        appendLine(facts)
        append("</coding_task_facts>")
    }
}

private fun String.boundedReminder(maxChars: Int): String =
    if (length <= maxChars) this else take(maxChars) + " [truncated; original retained in task history]"
