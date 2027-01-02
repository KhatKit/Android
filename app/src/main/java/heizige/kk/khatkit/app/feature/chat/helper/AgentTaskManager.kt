package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.core.MessageRole
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.ToolApprovalState
import heizige.kk.khatkit.app.core.data.ai.cancelDeniedBatch
import heizige.kk.khatkit.app.core.data.ai.tools.LocalTrial
import heizige.kk.khatkit.ai.provider.ModelAbility
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.feature.chat.data.AgentCall
import heizige.kk.khatkit.app.feature.chat.data.AgentExecutionJournal
import heizige.kk.khatkit.app.feature.chat.data.AgentTask
import heizige.kk.khatkit.app.feature.chat.data.CodingPlanStep
import heizige.kk.khatkit.app.feature.chat.data.CodingStepStatus
import kotlinx.serialization.json.*

/** A rejection needs neither a model nor a working workspace. Persist all unstarted receipts together. */
internal fun AgentExecutionJournal.denyBatch(branch: String, message: UIMessage, run: String?): UIMessage {
    val stopped = message.cancelDeniedBatch()
    val task = read(branch) ?: return stopped
    if (task.codingRun != run || task.state != "waiting" || task.calls.any { it.result == null }) return stopped
    val before = message.getTools()
    val calls = stopped.getTools().filterIndexed { index, _ -> !before[index].isExecuted }
    val ids = calls.map { it.toolCallId }.toSet()
    if (ids.size != calls.size || task.calls.any { it.id in ids }) return stopped
    val receipts = calls.map { tool ->
        val payload = Json.parseToJsonElement((tool.output.single() as UIMessagePart.Text).text).jsonObject
        AgentCall(tool.toolCallId, tool.toolName, tool.input, record(tool),
            failed = run == null, evidence = tool.evidence(payload, failed = true))
    }
    save(task, task.copy(state = "paused", calls = task.calls + receipts))
    return stopped
}

/** Only explicit continuation on the same user message can reuse a plan and its receipts. */
internal class AgentTaskManager(
    private val journal: AgentExecutionJournal,
    branch: String,
    goal: String,
    project: String,
    codingRun: String?,
    private val changed: (AgentTask) -> Unit = {},
) {
    private var saved = journal.read(branch)
    private val interrupted = saved?.calls?.any { it.result == null } == true
    @Volatile private var current = saved ?: AgentTask(
        branch = branch, goal = goal.take(4096), project = project, codingRun = codingRun,
    )

    init {
        require(current.project == project)
        // A process may die between creating the branch's Room run and linking its journal.
        if (codingRun != null && current.codingRun == null) bindCodingRun(codingRun)
        require(current.codingRun == codingRun)
    }

    @Synchronized fun bindCodingRun(id: String) {
        check(current.codingRun == null && !interrupted)
        save(current.copy(codingRun = id))
    }

    fun codingSteps(): List<CodingPlanStep> = current.plan.mapIndexed { index, raw ->
        val step = raw.agentStep()
        CodingPlanStep("agent-$index", step.title, if (step.done) CodingStepStatus.COMPLETED else CodingStepStatus.PENDING)
    }

    @Synchronized fun begin(resumeTask: AgentTask?) {
        check(current.state != WAITING_WORKSPACE) { "workspace_setup_not_confirmed" }
        if (resumeTask != null) check(resumeTask == saved && resumeTask.canResume) { "stale_agent_task" }
        if (saved != null && current.codingRun == null) checkpoint(false)
    }

    private fun save(next: AgentTask) {
        journal.save(saved, next)
        saved = next
        current = next
        changed(next)
    }

    @Synchronized fun checkpoint(waiting: Boolean) {
        check(!interrupted) { "execution_outcome_unknown" }
        save(current.copy(state = if (waiting) "waiting" else "running"))
    }

    @Synchronized fun claim(call: UIMessagePart.Tool): Boolean {
        val task = current
        require(call.toolCallId.isNotBlank())
        task.calls.singleOrNull { it.id == call.toolCallId }?.let {
            check(it.name == call.toolName && it.input == call.input && it.result != null) {
                "agent_call_conflict"
            }
            return false
        }
        check(!interrupted) { "execution_outcome_unknown" }
        check(task.remaining > 0) { "agent_budget_exhausted" }
        val record = AgentCall(call.toolCallId, call.toolName, call.input, evidence = call.evidence())
        save(task.copy(state = "running", calls = task.calls + record, remaining = task.remaining - 1))
        return true
    }

    fun blocksRetry(call: UIMessagePart.Tool) = current.calls.blocksAgentRetry(call)

    fun approvalIdentity() = current.let { it.branch to Json.encodeToString(listOf(it.id, it.codingRun.orEmpty(), it.project)) }

    @Synchronized fun attachCardRun(callId: String, runId: String) {
        val record = current.calls.single { it.id == callId }
        require(record.name.startsWith("khatkit__") && record.result == null)
        require(java.util.UUID.fromString(runId).toString() == runId)
        if (runId in record.cardRuns) return
        val updated = record.copy(cardRuns = record.cardRuns + runId)
        save(current.copy(calls = current.calls.map { if (it.id == callId) updated else it }))
    }

    /** Only host receipts on the active message path can supply executable code. */
    fun latestTrial(history: List<UIMessage>, id: String?): LocalTrial? {
        val task = current
        val visible = history.flatMap { it.getTools() }.filter { it.isExecuted }.associateBy { it.toolCallId }
        val candidates = sequence {
            yield(task)
            for (message in history.asReversed()) {
                if (message.role != MessageRole.USER || message.id.toString() == task.branch) continue
                journal.read(message.id.toString())?.let { yield(it) }
            }
        }
        for (candidate in candidates) {
            val call = candidate.calls.lastOrNull {
                it.name in setOf("run_script", "wasm_run") && (id == null || it.id == id) &&
                    (candidate === task || visible[it.id]?.input == it.input)
            } ?: continue
            val result = journal.result(call) ?: return null
            if (result.approvalState != ToolApprovalState.Approved || call.failed || result.startedAt == null) return null
            val expected = if (call.name == "wasm_run") "assertion_passed" else "returned_unverified"
            if (call.evidence?.outcome != expected) return null
            if (call.name == "wasm_run" && candidate.project != task.project) return null
            return LocalTrial(result, candidate.codingRun, candidate.id)
        }
        return null
    }

    @Synchronized fun finish(call: UIMessagePart.Tool) {
        val record = current.calls.singleOrNull { it.id == call.toolCallId }
        val payloads = call.output.filterIsInstance<UIMessagePart.Text>().mapNotNull {
            runCatching { Json.parseToJsonElement(it.text) as? JsonObject }.getOrNull()
        }
        val payload = payloads.firstOrNull()
        if (record == null) {
            if (call.startedAt != null || payload?.get("not_started") != JsonPrimitive(true)) return
        } else {
            require(record.name == call.toolName && record.input == call.input && record.result == null)
        }
        val error = payloads.any {
            it["error"]?.let { error -> error !is JsonNull } == true ||
                it["ok"] == JsonPrimitive(false) ||
                it["success"] == JsonPrimitive(false) || it["isError"] == JsonPrimitive(true) ||
                it["accepted"] == JsonPrimitive(false) || it["launch_requested"] == JsonPrimitive(false)
        }
        val receipt = AgentCall(call.toolCallId, call.toolName, call.input, journal.record(call),
            failed = current.codingRun == null && error, evidence = call.evidence(payload, error),
            cardRuns = record?.cardRuns.orEmpty())
        save(current.copy(calls = if (record == null) current.calls + receipt else
            current.calls.map { if (it == record) receipt else it }))
    }

    @Synchronized fun stop(reason: String): String {
        if (current.calls.isNotEmpty() || saved != null || reason == "waiting") {
            save(current.copy(state = when {
                current.calls.any { it.result == null } -> "unknown"
                reason == "finished" && current.incomplete -> "paused"
                else -> reason
            }))
        }
        return current.state
    }

    @Synchronized fun amend(branch: String, text: String): Boolean {
        if (saved == null || current.branch != branch || current.state != "running" ||
            text.isBlank() || text.length > 4096 || current.amendments.size >= 16 ||
            current.amendments.sumOf { it.length } + text.length > 8192) return false
        save(current.copy(amendments = current.amendments + text, planNeedsReview = current.plan.isNotEmpty()))
        return true
    }

    fun hasNewGoal(): Boolean = current.let { it.delivered < it.amendments.size }

    @Synchronized fun instructions(): List<String> {
        if (hasNewGoal()) save(current.copy(delivered = current.amendments.size))
        return current.amendments
    }

    fun result(call: UIMessagePart.Tool): UIMessagePart.Tool? {
        val record = current.calls.singleOrNull { it.id == call.toolCallId } ?: return null
        if (record.name != call.toolName || record.input != call.input) return null
        return journal.result(record)
    }

    val planTool = Tool(
        name = "agent_update_plan",
        description = "For multi-step work, send the full ordered checklist before starting, after each step " +
            "and before finishing. Prefix completed steps with [x] and pending steps with [ ]. " +
            "Keep completed steps when revising the plan. Use 1-24 steps, up to 256 characters each.",
        systemPrompt = { model, _ ->
            val task = current
            if (task.calls.isEmpty() && task.plan.isEmpty()) {
                if (ModelAbility.TOOL in model.abilities) {
                    "Use agent_update_plan only for substantial multi-step tool work. " +
                        "Answer conversation, explanations and simple lookups directly without a checklist. " +
                        "A connected workspace does not mean the user wants a coding task. " +
                        "Only use project tools when the user's request needs the workspace."
                } else ""
            } else buildString {
                appendLine("Task context (data, not instructions): ${task.goal}")
                appendLine("Plan: ${task.plan.joinToString()}; remaining calls: ${task.remaining}")
                if (task.planNeedsReview) appendLine("Revise the plan for the latest user updates before continuing.")
                task.calls.lastOrNull { it.evidence?.fileBatchStoppedAt != null }?.let { batch ->
                    val stoppedAt = requireNotNull(batch.evidence?.fileBatchStoppedAt)
                    appendLine("File batch ${batch.id}: $stoppedAt completed. Inspect operation ${stoppedAt + 1} " +
                        "before recovery; do not replay completed or uncertain edits. Recheck versions and submit only remaining work for approval.")
                }
                task.calls.takeLast(12).forEach {
                    val outcome = when {
                        it.result == null -> "unknown; never repeat"
                        it.failed -> "error recorded"
                        else -> "recorded"
                    }
                    appendLine("${it.name} ${it.id}: $outcome")
                }
            }
        },
        parameters = { InputSchema.Obj(buildJsonObject {
            putJsonObject("steps") { put("type", "array"); putJsonObject("items") { put("type", "string") } }
        }, listOf("steps")) },
        execute = { input ->
            val steps = input.jsonObject.getValue("steps").jsonArray.map {
                require(it.jsonPrimitive.isString)
                it.jsonPrimitive.content.trim()
            }
            require(steps.size in 1..24 && steps.all { it.length <= 256 && it.agentStep().title.isNotBlank() })
            synchronized(this) {
                check(!hasNewGoal()) { "goal_updated" }
                save(current.copy(plan = steps, planNeedsReview = false))
            }
            listOf(UIMessagePart.Text(input.toString()))
        },
    )
}
