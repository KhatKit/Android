package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.ai.transformers.loadWorkspaceInstructions
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.core.util.generateUnifiedDiff
import heizige.kk.khatkit.app.feature.chat.data.CodingChangeRepository
import heizige.kk.khatkit.app.feature.chat.data.CodingFileChange
import heizige.kk.khatkit.app.feature.chat.data.CodingPlanStep
import heizige.kk.khatkit.app.feature.chat.data.CodingRunRepository
import heizige.kk.khatkit.app.feature.chat.data.CodingStepStatus
import heizige.kk.khatkit.app.feature.chat.data.codingRunContinuationPrompt
import heizige.kk.khatkit.app.feature.chat.helper.withVerificationSnapshot
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

fun createCodingTaskTools(
    runId: String,
    runs: CodingRunRepository,
    changes: CodingChangeRepository,
    workspaces: WorkspaceRepository,
): List<Tool> = listOf(
    Tool(
        name = "coding_update_plan",
        description = "Record or update this coding task's short plan. Keep stable step IDs and mark their actual progress. " +
            "A completed plan step is a planning claim, not proof that tests passed; task completion is decided by the execution loop.",
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("steps", buildJsonObject {
                        put("type", "array")
                        put("maxItems", 20)
                        put("items", buildJsonObject {
                            put("type", "object")
                            put("properties", buildJsonObject {
                                put("id", workspaceStringProperty("Stable step ID, up to 128 characters"))
                                put("title", workspaceStringProperty("Concrete step title, up to 2000 characters"))
                                put("status", buildJsonObject {
                                    put("type", "string")
                                    put("enum", buildJsonArray {
                                        CodingStepStatus.entries.forEach { add(kotlinx.serialization.json.JsonPrimitive(it.name.lowercase())) }
                                    })
                                })
                                put("note", workspaceStringProperty("Optional factual progress note"))
                            })
                            put("required", buildJsonArray {
                                add(kotlinx.serialization.json.JsonPrimitive("id"))
                                add(kotlinx.serialization.json.JsonPrimitive("title"))
                            })
                        })
                    })
                },
                required = listOf("steps"),
            )
        },
        execute = { input ->
            val steps = parseCodingPlan(input.jsonObject)
            runs.updatePlan(runId, steps)
            taskText(buildJsonObject {
                put("run_id", runId)
                put("steps_recorded", steps.size)
            })
        },
    ),
    Tool(
        name = "coding_task_status",
        description = "Read this task's durable goal, plan, tool evidence and owner-bound command states. " +
            "Started or unknown tool results must be inspected, never automatically replayed. Missing exit codes do not mean success.",
        parameters = { InputSchema.Obj(buildJsonObject {}) },
        parallelSafe = true,
        execute = {
            val queued = requireNotNull(runs.get(runId)) { "Coding task is missing" }
            val (run, sessions) = workspaces.withVerificationSnapshot(runs, queued) { latest ->
                latest to workspaces.listCommands(latest.binding.workspaceId, runId)
            }
            val verification = run.verification
            taskText(buildJsonObject {
                put("run_id", runId)
                put("verification_status", verification.status.name.lowercase())
                put("checks", buildJsonArray {
                    verification.checks.forEach { check ->
                        add(buildJsonObject {
                            put("command", check.command)
                            put("kind", check.kind.name.lowercase())
                            put("required", check.required)
                            put("origin", check.origin)
                        })
                    }
                })
                put("status", run.status.wireName)
                put("facts", codingRunContinuationPrompt(run))
                put("command_sessions", buildJsonArray {
                    sessions.takeLast(50).forEach { add(it.commandJson()) }
                })
                put("command_sessions_omitted", (sessions.size - 50).coerceAtLeast(0))
            })
        },
    ),
    Tool(
        name = "coding_changes",
        description = "Review controlled file writes recorded by this task. With change_id, read a bounded page of its saved diff. " +
            "This history covers workspace_write_file/workspace_edit_file, not arbitrary shell changes. " +
            "prepared, conflict and unknown entries must be inspected before proceeding.",
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("change_id", workspaceStringProperty("Optional change ID to review its diff"))
                    put("offset", workspaceIntegerProperty("Entry index when listing; character offset when reading a diff; default 0", 0, 2_097_152))
                    put("limit", workspaceIntegerProperty("Listing entries (default 25, max 50), or diff characters (default 8192, max 16384)", 1, 16_384))
                },
            )
        },
        parallelSafe = true,
        execute = { input ->
            val run = requireNotNull(runs.get(runId)) { "Coding task is missing" }
            val entries = changes.list(run.binding.workspaceId, runId)
            val params = input.jsonObject
            val changeId = params.string("change_id")
            if (changeId == null) {
                val offset = params.pageInt("offset", 0, 0, entries.size)
                val limit = params.pageInt("limit", 25, 1, 50)
                val end = (offset + limit).coerceAtMost(entries.size)
                taskText(buildJsonObject {
                    put("run_id", runId)
                    put("scope", "controlled_file_writes")
                    put("changes", buildJsonArray { entries.subList(offset, end).forEach { add(it.changeJson()) } })
                    put("offset_unit", "entries")
                    put("offset", offset)
                    put("next_offset", end)
                    put("has_more", end < entries.size)
                    put("total_changes", entries.size)
                    put("history_incomplete", run.hasMissingChanges(entries))
                    if (run.hasMissingChanges(entries)) {
                        put("history_warning", "Recorded writes are missing their private snapshots, possibly after restoring a backup. " +
                            "Inspect actual files; missing changes cannot be reviewed or reverted from this journal.")
                    }
                })
            } else {
                val entry = requireNotNull(entries.firstOrNull { it.id == changeId }) { "Change does not belong to this task" }
                val review = changes.review(run.binding.workspaceId, runId, changeId)
                val diff = if (review.inline) {
                    generateUnifiedDiff(review.beforeText.orEmpty(), review.afterText.orEmpty(), entry.path).orEmpty()
                } else null
                val offset = params.pageInt("offset", 0, 0, 2_097_152)
                val limit = params.pageInt("limit", 8_192, 1, 16_384)
                taskText(buildJsonObject {
                    put("change", entry.changeJson())
                    if (diff == null) {
                        put("diff_unavailable", true)
                        review.reason?.let { put("reason", it) }
                    } else {
                        require(offset <= diff.length) { "Diff offset is beyond the end" }
                        val end = (offset + limit).coerceAtMost(diff.length)
                        put("offset_unit", "characters")
                        put("offset", offset)
                        put("next_offset", end)
                        put("has_more", end < diff.length)
                        put("diff", diff.substring(offset, end))
                    }
                })
            }
        },
    ),
    Tool(
        name = "coding_revert_change",
        description = "Revert one controlled file change owned by this task after approval. " +
            "Revert is refused if the current file differs from that change's saved after-hash, preserving later user edits. " +
            "Only the latest applicable change to a path can be reverted; no git reset, stash or commit is performed. " +
            "If instructions_review_required is returned, inspect the target's current rules before repeating with instruction_versions.",
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("change_id", workspaceStringProperty("ID of this task's controlled file change to revert"))
                    put("instruction_versions", buildJsonObject {
                        put("type", "object")
                        put("description", "Applicable AGENTS.md source paths mapped to SHA-256 versions")
                        put("additionalProperties", buildJsonObject { put("type", "string") })
                    })
                },
                required = listOf("change_id"),
            )
        },
        needsApproval = { true },
        execute = revert@{ input ->
            val run = requireNotNull(runs.get(runId)) { "Coding task is missing" }
            val params = input.jsonObject
            val changeId = params.requiredString("change_id")
            val entry = requireNotNull(changes.list(run.binding.workspaceId, runId).firstOrNull { it.id == changeId }) {
                "Change does not belong to this task"
            }
            val instructions = workspaces.loadWorkspaceInstructions(run.binding.workspaceId, run.binding.cwd, entry.path)
            instructionsReviewResponse(instructions, params)?.let { return@revert listOf(it) }
            taskText(changes.revert(run.binding.workspaceId, runId, changeId).changeJson())
        },
    ),
)

internal fun parseCodingPlan(params: JsonObject): List<CodingPlanStep> {
    val values = params["steps"] as? JsonArray ?: error("steps must be an array")
    require(values.size <= 20) { "A plan may contain at most 20 steps" }
    val steps = values.map { value ->
        val step = value.jsonObject
        val status = step.string("status")?.let { name ->
            requireNotNull(CodingStepStatus.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }) {
                "Unknown plan step status: $name"
            }
        } ?: CodingStepStatus.PENDING
        CodingPlanStep(step.requiredString("id"), step.requiredString("title"), status, step.string("note")).also {
            require(it.id.isNotBlank() && it.id.length <= 128) { "Plan step ID is invalid" }
            require(it.title.isNotBlank() && it.title.length <= 2000) { "Plan step title is invalid" }
            require((it.note?.length ?: 0) <= 2000) { "Plan step note is too large" }
        }
    }
    require(steps.map { it.id }.distinct().size == steps.size) { "Plan step IDs must be unique" }
    return steps
}

private fun CodingFileChange.changeJson() = buildJsonObject {
    put("change_id", id)
    put("path", path)
    put("before_sha256", beforeSha256)
    put("after_sha256", afterSha256)
    put("before_exists", beforeExists)
    put("before_size", beforeSize)
    put("after_size", afterSize)
    put("state", state.name.lowercase())
    put("created_at", createdAt)
    put("updated_at", updatedAt)
    appliedAt?.let { put("applied_at", it) }
    revertedAt?.let { put("reverted_at", it) }
    reason?.let { put("reason", it) }
}

private fun taskText(result: JsonObject): List<UIMessagePart> = listOf(UIMessagePart.Text(result.toString()))

private fun JsonObject.pageInt(name: String, default: Int, min: Int, max: Int): Int {
    val raw = string(name) ?: return default
    return requireNotNull(raw.toIntOrNull()?.takeIf { it in min..max }) { "$name must be between $min and $max" }
}
