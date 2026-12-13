package heizige.kk.khatkit.app.feature.chat.eval

import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.util.generateUnifiedDiff
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

internal fun String.sha256(): String = MessageDigest.getInstance("SHA-256")
    .digest(toByteArray()).joinToString("") { "%02x".format(it) }

internal fun JsonObject.field(name: String) = this[name]?.jsonPrimitive?.content
internal fun UIMessagePart.Tool.payload() = output.filterIsInstance<UIMessagePart.Text>().firstOrNull()
    ?.let { runCatching { Json.parseToJsonElement(it.text).jsonObject }.getOrNull() } ?: JsonObject(emptyMap())

/** Only these reviewed text fixtures are copied. Never follow links or copy the evaluator into a mount. */
internal class EvaluationTask(val directory: File) {
    val id = directory.name.also { require(it in setOf("B01", "B06")) }
    private val task = Json.parseToJsonElement(directory.resolve("task.json").readText()).jsonObject
    val command = task.getValue("public_checks").jsonArray.single().jsonObject.getValue("command").jsonPrimitive.content
    val goal = listOfNotNull(task.field("prompt"), task["limit"]?.toString(), command).joinToString("\n")
    val version = task.getValue("version").jsonPrimitive.content
    val continuation = task.field("continue_prompt")
    val marker = task.field("failure_marker")
    val judge = directory.resolve("judge.py")
    val initial = snapshot(directory.resolve("project"))

    fun copyInto(work: File) = initial.forEach { (path, text) ->
        work.resolve(path).apply { parentFile.mkdirs() }.writeText(text)
    }
}

internal fun snapshot(root: File): Map<String, String> {
    require(root.isDirectory)
    return root.walkTopDown().onEnter { check(!Files.isSymbolicLink(it.toPath())) }
        .filter { check(!Files.isSymbolicLink(it.toPath())); it.isFile }
        .associate { it.relativeTo(root).invariantSeparatorsPath to it.readText() }.toSortedMap()
}

internal data class EvaluationOutcome(val directory: File, val reason: String, val passed: Boolean)

/** A successful process with absent, malformed, empty or contradictory evidence cannot pass. */
internal data class JudgeEvidence(val exitCode: Int?, val stdout: String?, val timedOut: Boolean = false) {
    private val payload = runCatching { Json.parseToJsonElement(stdout.orEmpty()).jsonObject }.getOrNull()
    private fun passed(key: String): Boolean {
        val rows = payload?.get(key) as? JsonArray ?: return false
        return rows.isNotEmpty() && rows.all { ((it as? JsonObject)?.get("passed") as? JsonPrimitive)?.booleanOrNull == true }
    }

    val reason = when {
        timedOut -> "judge_timeout"
        exitCode == null -> "unknown_exit"
        stdout.isNullOrBlank() -> "missing_log"
        payload == null -> "invalid_log"
        exitCode != 0 || (payload["passed"] as? JsonPrimitive)?.booleanOrNull != true ||
            (payload["exit_code"] as? JsonPrimitive)?.intOrNull != 0 ||
            !passed("public_results") || !passed("hidden_results") -> "assertion_failed"
        else -> "passed"
    }

    fun summary() = buildJsonObject {
        put("exitCode", exitCode)
        put("status", reason)
        put("publicPassed", passed("public_results"))
        put("hiddenPassed", passed("hidden_results"))
        stdout?.takeIf { it.isNotBlank() }?.let { put("logSha256", it.sha256()) }
    }
}

/** Export allowlisted facts, never model text, raw arguments, exception bodies or absolute paths. */
internal class EvaluationEvidence(
    private val task: EvaluationTask,
    outputRoot: File,
    private val clock: Clock,
    private val reviewedEdit: ReplayEdit?,
) {
    val runId = Uuid.random().toString()
    private val directory = outputRoot.resolve("${task.id}-$runId").also { check(it.mkdirs()) }
    private val events = directory.resolve("events.jsonl")
    private val commands = mutableListOf<JsonObject>()
    private var sequence = 0
    private val startedAt = System.nanoTime()
    var steps = 0
    var approvals = 0
    var edited = false
    var reproduced = false
    var regressed = false
    var compressed = false
    var resumed = false

    fun start(request: EvaluationRequest) {
        directory.resolve("manifest.json").writeText(buildJsonObject {
            put("taskId", task.id)
            put("runId", runId)
            put("version", task.version.takeIf { it.matches(Regex("[0-9.]+")) })
            put("goalSha256", task.goal.sha256())
            put("judgeSha256", task.judge.readText().sha256())
            put("initial", fingerprints(task.initial))
            put("modelRefSha256", request.model.ref.sha256())
            put("model", if (request.model is EvaluationModel.Replay) "fixed_replay" else "configured")
            put("host", "JVM/Robolectric SDK 35")
            put("approval", request.policy.name)
            put("maxSteps", request.maxSteps)
            put("timeoutMs", request.timeoutMs)
            put("doubles", JsonArray(buildList {
                add(JsonPrimitive("android_context"))
                add(JsonPrimitive("in_memory_room"))
                add(JsonPrimitive("rootfs"))
                add(JsonPrimitive("approval_response"))
                if (request.model is EvaluationModel.Replay) add(JsonPrimitive("provider_responses_and_usage"))
                if (clock !== Clock.System) add(JsonPrimitive("event_and_tool_clock"))
                if (task.continuation != null) add(JsonPrimitive("long_log_and_compression_summary"))
            }))
        }.toString())
        event("started", "manifest.json")
    }

    @Synchronized
    fun event(type: String, evidence: String, tool: UIMessagePart.Tool? = null) {
        events.appendText(buildJsonObject {
            put("seq", ++sequence)
            put("taskId", task.id)
            put("runId", runId)
            put("step", steps)
            put("time", clock.now().toString())
            put("type", type)
            put("evidence", evidence)
            if (tool != null) {
                put("callSha256", tool.toolCallId.sha256())
                put("tool", tool.toolName.takeIf { it in projectToolNames } ?: "unknown")
            }
        }.toString() + "\n")
    }

    fun command(tool: UIMessagePart.Tool, data: JsonObject, exit: Int?, log: String) {
        val status = when {
            data.field("timedOut") == "true" || data.field("state") == "timed_out" -> "command_timeout"
            exit == null -> "unknown_exit"
            log.isBlank() -> "missing_log"
            exit != 0 -> "nonzero_exit"
            else -> "zero_exit"
        }
        commands += buildJsonObject {
            put("status", status)
            put("exitCode", exit)
            put("step", steps)
            put("callSha256", tool.toolCallId.sha256())
            data.field("session_id")?.let { put("sessionSha256", it.sha256()) }
            if (log.isNotBlank()) put("logSha256", log.sha256())
        }
        event(status, "checks.json#/commands/${commands.lastIndex}", tool)
        if (status == "nonzero_exit" && !edited) reproduced = true
        regressed = edited && status == "zero_exit"
        if (status !in setOf("zero_exit", "nonzero_exit")) throw EvaluationStop(status)
    }

    fun finish(reason: String, current: Map<String, String>, judge: JudgeEvidence?): EvaluationOutcome {
        val changed = (task.initial.keys + current.keys).filter { task.initial[it] != current[it] }
        val diff = changed.mapNotNull { path ->
            val before = task.initial[path].orEmpty()
            val after = current[path].orEmpty()
            // Only the exact reviewed replay edit may expose source. Other changes get a hash diff.
            if (reviewedEdit != null && path == reviewedEdit.path &&
                before.replaceFirst(reviewedEdit.old, reviewedEdit.new) == after
            ) {
                generateUnifiedDiff(before, after, path, contextLines = 0)
            } else {
                generateUnifiedDiff(before.sha256(), after.sha256(), "file-${path.sha256()}")
            }
        }.joinToString("\n")
        directory.resolve("changes.diff").writeText(diff)
        directory.resolve("checks.json").writeText(buildJsonObject {
            put("commands", JsonArray(commands))
            put("reproducedBeforeEdit", reproduced)
            put("passedAfterEdit", regressed)
            put("compressed", compressed)
            put("continuationVerified", resumed)
            put("judge", judge?.summary() ?: buildJsonObject { put("status", "not_run") })
        }.toString())
        val stop = when {
            reason != "finished" -> reason
            judge == null -> "not_run"
            judge.reason != "passed" -> judge.reason
            !reproduced -> "not_reproduced"
            !regressed -> "no_regression_check"
            task.continuation != null && (!compressed || !resumed) -> "continuation_missing"
            else -> "passed"
        }
        event(stop, "result.json")
        directory.resolve("result.json").writeText(buildJsonObject {
            put("taskId", task.id)
            put("runId", runId)
            put("generationStop", reason)
            put("reason", stop)
            put("passed", stop == "passed")
            put("final", fingerprints(current))
            put("steps", steps)
            put("approvals", approvals)
            put("elapsedMs", (System.nanoTime() - startedAt) / 1_000_000)
            put("missing", JsonArray(listOf(JsonPrimitive("cost"), JsonPrimitive("device"))))
        }.toString())
        return EvaluationOutcome(directory, stop, stop == "passed")
    }

    private fun fingerprints(files: Map<String, String>) = buildJsonObject {
        files.forEach { (path, text) -> put(path.sha256(), text.sha256()) }
    }
}
