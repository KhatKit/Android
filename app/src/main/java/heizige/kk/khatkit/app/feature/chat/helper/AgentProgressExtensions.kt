package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.app.core.data.ai.tools.isProjectTool
import heizige.kk.khatkit.app.feature.chat.data.AgentTask
import heizige.kk.khatkit.app.feature.chat.data.CodingRun
import heizige.kk.khatkit.app.feature.chat.data.CodingRunStatus

internal data class AgentStep(val title: String, val done: Boolean)

// Keep the existing string format on disk and tolerate Markdown checklists from older models.
private val checkbox = Regex("""^(?:[-*]\s+)?\[([xX ])]\s*""")

internal fun String.agentStep(): AgentStep {
    val text = trim()
    val marker = checkbox.find(text) ?: return AgentStep(text, false)
    return AgentStep(text.substring(marker.value.length).trim(), marker.groupValues[1] != " ")
}

internal val AgentTask.incomplete: Boolean
    get() = planNeedsReview || delivered < amendments.size || plan.any { !it.agentStep().done }

internal val AgentTask.canResume: Boolean
    get() = codingRun == null && remaining > 0 && calls.none { it.result == null } &&
        (state in setOf("paused", "failed", "running", "waiting") ||
            (state == "finished" && incomplete)) // Older journals ended with unfinished steps.

internal enum class AgentStatus {
    RUNNING, APPROVAL, ANSWER, PAUSED, FAILED, INTERRUPTED, UNKNOWN, LIMIT, FINISHED, COMPLETED,
}

internal fun AgentTask.status(generating: Boolean, pendingTools: List<String>): AgentStatus = when {
    state == "unknown" || (!generating && calls.any { it.result == null }) -> AgentStatus.UNKNOWN
    pendingTools.any { it.contains("ask_user") || it.contains("question") } -> AgentStatus.ANSWER
    pendingTools.isNotEmpty() -> AgentStatus.APPROVAL
    state == "finished" && !incomplete ->
        if (plan.isEmpty()) AgentStatus.FINISHED else AgentStatus.COMPLETED
    generating -> AgentStatus.RUNNING
    remaining <= 0 -> AgentStatus.LIMIT
    state == "failed" -> AgentStatus.FAILED
    state == "running" -> AgentStatus.INTERRUPTED
    else -> AgentStatus.PAUSED
}

// Tool lookup, memory retrieval, web search and their retries are not themselves user tasks.
// Approval/answer prompts already have controls on the message. Keep recovery controls for
// interrupted work and uncertain results even if the model never wrote a plan.
internal fun AgentTask.showProgress(status: AgentStatus): Boolean =
    plan.size >= 2 || amendments.isNotEmpty() || setup() != null ||
        calls.any { it.evidence?.category in setOf("root_check", "private_tool", "runtime") ||
            it.cardRuns.isNotEmpty() || it.evidence?.category in setOf("device", "files") && it.evidence?.approval == "approved" } ||
        status == AgentStatus.UNKNOWN || status == AgentStatus.LIMIT ||
        (calls.isNotEmpty() && (status == AgentStatus.PAUSED || status == AgentStatus.INTERRUPTED ||
            status == AgentStatus.FAILED))

// Older versions created a run for every message sent to a workspace-bound assistant.
internal val CodingRun.hasProjectProgress: Boolean
    get() = status.isInFlight || plan.isNotEmpty() || tools.any { it.name.isProjectTool() } ||
        hasUncertainExecution || (status != CodingRunStatus.COMPLETED && tools.isNotEmpty())
