package heizige.kk.khatkit.app.feature.chat.eval

import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.util.generateUnifiedDiff
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

internal val fixtures = File("src/test/resources/coding-agent/vibe")
internal fun File.fingerprint(): String = MessageDigest.getInstance("SHA-256")
    .digest(readBytes()).joinToString("") { "%02x".format(it) }

internal fun File.snapshot(): Map<String, String> = walkTopDown().onEnter { it.name != ".git" }
    .filter { it.isFile }.associate { it.relativeTo(this).invariantSeparatorsPath to it.fingerprint() }
    .toSortedMap()

internal data class CommandResult(val exit: Int, val output: String)

internal fun File.command(vararg args: String): CommandResult {
    val log = Files.createTempFile("vibe-command-", ".log").toFile()
    try {
        val process = ProcessBuilder(*args).directory(this).redirectErrorStream(true).redirectOutput(log).start()
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly().waitFor()
            return CommandResult(124, "")
        }
        return CommandResult(process.exitValue(), log.inputStream().use { it.readNBytes(65536).decodeToString() })
    } finally {
        log.delete()
    }
}

internal class VibeCase(val task: String) {
    val run = UUID.randomUUID().toString()
    val workspaceId = kotlin.uuid.Uuid.random()
    val assistantId = kotlin.uuid.Uuid.random()
    val scratch = Files.createTempDirectory("vibe-$task-").toFile()
    val project = scratch.resolve("work").apply { check(mkdir()) }
    val report = File("build/reports/vibe/$task/$run").apply { check(mkdirs()) }
    private val fixture = fixtures.resolve(task)
    private val events = mutableListOf<String>()
    private val checks = linkedMapOf<String, String>()
    private val before = scratch.resolve("before")
    private var initial = emptyMap<String, String>()
    private val started = System.nanoTime()
    val prompt = fixture.resolve("task.txt").readText().trim()
    private val calls = mutableListOf<String>()

    fun freeze() {
        initial = project.snapshot()
        initial.keys.forEach { project.resolve(it).copyTo(before.resolve(it)) }
        event("ready")
    }

    fun fact(key: String, value: Any) { checks[key] = value.toString() }
    fun event(type: String) { events += buildJsonObject {
        put("task", task)
        put("run", run)
        put("seq", events.size + 1)
        put("time", System.currentTimeMillis())
        put("scripted", true)
        put("type", type)
        put("ref", "checks.json")
    }.toString() }

    fun recordCall(tool: UIMessagePart.Tool) {
        val id = tool.toolCallId
        check(id.matches(Regex("[a-z0-9-]+")) && id !in calls)
        calls += id
        event("call.$id")
    }

    suspend fun edit(id: String, path: String, old: String, new: String, context: String = "") {
        val input = buildJsonObject { put("path", path); put("old_text", old); put("new_text", new) }
        val replay = Replay("$prompt\n$context", "baseline-v1", 4, { true }) { step, history ->
            check(context.isBlank() || history.any { it.toText().contains(context) })
            if (step == 0) UIMessage.assistant("").copy(parts = listOf(
                UIMessagePart.Tool(id, "workspace_edit_file", input.toString()),
            )) else UIMessage.assistant("done")
        }
        val original = project.resolve(path).readText()
        check(old in original)
        check(replay.runIn(project, run, workspaceId, assistantId = assistantId, onCall = {
            check(it.toolCallId == id)
            recordCall(it)
        }, event = ::event) == "FINISHED")
        check(id in calls)
        check(project.resolve(path).readText() == original.replaceFirst(old, new)) { "Edit $id did not land" }
    }

    fun finish(reason: String) {
        val current = project.snapshot()
        val changed = (initial.keys + current.keys).filter { initial[it] != current[it] }
        fun save(name: String, content: String) = report.resolve(name).writeText(content)
        save("manifest.json", buildJsonObject {
            put("task", task); put("run", run); put("scripted", true)
            put("model", "baseline-v1"); put("stepsPerReplay", 4)
            put("prompt", prompt); put("executor", "desktop-jvm")
            put("revision", File(".").command("git", "rev-parse", "HEAD").output.trim())
            put("fixture", Json.encodeToJsonElement(fixture.snapshot()))
            put("initial", Json.encodeToJsonElement(initial))
        }.toString())
        save("changes.diff", changed.joinToString("\n") { path ->
            val old = before.resolve(path).takeIf { it.exists() }?.readText().orEmpty()
            val new = project.resolve(path).takeIf { it.exists() }?.readText().orEmpty()
            generateUnifiedDiff(old, new, path).orEmpty()
        })
        fact("calls", calls.joinToString(","))
        fact("changed", changed.joinToString(","))
        save("checks.json", Json.encodeToString(checks))
        event(reason)
        save("events.jsonl", events.joinToString("\n", postfix = "\n"))
        save("result.json", buildJsonObject {
            put("task", task); put("run", run); put("scripted", true)
            put("reason", reason); put("passed", reason == "passed")
            put("elapsedMs", (System.nanoTime() - started) / 1_000_000)
            put("approvals", events.count { "\"type\":\"approved\"" in it })
            put("final", Json.encodeToJsonElement(current))
            put("sha256", Json.encodeToJsonElement(report.snapshot()))
        }.toString())
    }
}

internal suspend fun baseline(task: String, body: suspend VibeCase.() -> String): String {
    val sample = VibeCase(task)
    var reason = "judge_error"
    try {
        reason = sample.body()
        return reason
    } finally {
        try { sample.finish(reason) } finally { sample.scratch.deleteRecursively() }
    }
}
