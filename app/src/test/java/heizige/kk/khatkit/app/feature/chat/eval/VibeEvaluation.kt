package heizige.kk.khatkit.app.feature.chat.eval

import heizige.kk.khatkit.app.core.util.generateUnifiedDiff
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import java.util.UUID

private fun ByteArray.digest() = MessageDigest.getInstance("SHA-256").digest(this)
    .joinToString("") { "%02x".format(it) }

private fun File.hashes() = listFiles()!!.associate {
    require(it.isFile && !Files.isSymbolicLink(it.toPath()))
    it.name to it.readBytes().digest()
}.toSortedMap()

private fun MoonResult.report() = buildJsonObject {
    put("exit", exit)
    put("total", total)
    put("failed", failed)
    put("roundingFailure", roundingFailure)
}

internal data class Evaluation(val directory: File, val reason: String, val decisions: List<String>)

/** The model has no tools bound to the source fixture, judge, or evidence directory. */
internal suspend fun evaluateCart(
    fixture: File,
    replay: Replay,
    output: File = File("build/reports/vibe/B01"),
    clock: () -> Long = System::currentTimeMillis,
    timeoutMillis: Long = 30_000,
    moon: (File) -> MoonResult = ::moonTest,
    beforeValidation: (File) -> Unit = {},
): Evaluation {
    fun checkProject(directory: File): MoonResult? = try {
        moon(directory)
    } catch (_: IOException) {
        null
    }
    val id = UUID.randomUUID().toString()
    val report = output.resolve(id).apply { check(mkdirs()) }
    val scratch = Files.createTempDirectory("cart-").toFile()
    val source = fixture.resolve("project")
    val hidden = fixture.resolve("judge/hidden_test.mbt")
    val original = source.hashes()
    val files = mutableMapOf<String, String>()
    fun save(name: String, data: String) {
        report.resolve(name).writeText(data)
        files[name] = data.toByteArray().digest()
    }
    val events = mutableListOf<JsonObject>()
    val decisions = mutableListOf<String>()
    fun record(type: String, ref: String = "manifest.json") {
        decisions += type
        events += buildJsonObject {
            put("seq", events.size + 1)
            put("task", "B01")
            put("run", id)
            put("time", clock())
            put("type", type)
            put("ref", ref)
            put("scripted", true)
        }
    }
    try {
        val project = scratch.resolve("work")
        source.copyRecursively(project)
        save("manifest.json", buildJsonObject {
            put("task", "B01")
            put("run", id)
            put("promptHash", replay.task.toByteArray().digest())
            put("modelRefHash", replay.modelRef.toByteArray().digest())
            put("scripted", true)
            put("approval", "scripted")
            put("steps", replay.budget)
            put("timeoutMillis", timeoutMillis)
            put("initial", buildJsonObject { original.forEach { (path, hash) -> put(path, hash) } })
            put("judgeHash", hidden.readBytes().digest())
        }.toString())
        val initial = checkProject(project)
        record("initial", "checks.json")
        val stop = when {
            initial == null -> "initial_unavailable"
            initial.exit == 124 -> "initial_timeout"
            initial.exit == 0 || !initial.roundingFailure || initial.total != 2 || initial.failed != 1 ->
                "not_reproduced"
            else -> try {
                withTimeout(timeoutMillis) { replay.runIn(project, id) { record(it) } }
            } catch (_: TimeoutCancellationException) {
                "timeout"
            } catch (_: IOException) {
                "network"
            }
        }
        val current = project.hashes()
        val immutable = original - "cart.mbt" == current - "cart.mbt"
        val changes = original.keys.filter { original[it] != current[it] }
        // Only export the deterministic fixture's arithmetic. Never archive free-form model text.
        save("changes.diff", changes.joinToString("\n") { path ->
            val before = source.resolve(path).readText()
            val after = project.resolve(path).readText()
            if (path == "cart.mbt" && after == before.replace("cents * percent / 100", "(cents * percent + 50) / 100")) {
                generateUnifiedDiff(before, after, path).orEmpty()
            } else {
                "--- a/$path\n+++ b/$path\n- ${original[path]}\n+ ${current[path]}"
            }
        })
        record("changes", "changes.diff")
        val public = if (immutable && stop == "FINISHED") checkProject(project) else null
        val combined = if (public?.passed(2) == true) {
            val isolated = scratch.resolve("judge")
            project.copyRecursively(isolated)
            hidden.copyTo(isolated.resolve(hidden.name))
            checkProject(isolated)
        } else null
        save("checks.json", buildJsonObject {
            put("initial", initial?.report() ?: JsonNull)
            put("testsIntact", immutable)
            put("testHash", current.getValue("cart_test.mbt"))
            public?.let { put("public", it.report()) }
            combined?.let { put("withHidden", it.report()) }
        }.toString())
        val verdict = when {
            stop != "FINISHED" -> stop
            !immutable -> "fixture_modified"
            public == null -> "public_unavailable"
            public?.exit == 124 || combined?.exit == 124 -> "check_timeout"
            !public.passed(2) -> "public_failed"
            combined == null -> "hidden_unavailable"
            !combined.passed(3) -> "hidden_failed"
            else -> "passed"
        }
        record(verdict, "checks.json")
        save("events.jsonl", events.joinToString("\n", postfix = "\n"))
        beforeValidation(report)
        val missing = files.keys.firstOrNull { name ->
            val file = report.resolve(name)
            !file.isFile || file.readBytes().digest() != files[name]
        }
        val reason = if (missing == null) verdict else "invalid_evidence:$missing"
        save("result.json", buildJsonObject {
            put("run", id)
            put("task", "B01")
            put("scripted", true)
            put("passed", reason == "passed")
            put("reason", reason)
            put("sha256", buildJsonObject { files.forEach { (name, hash) -> put(name, hash) } })
        }.toString())
        return Evaluation(report, reason, decisions)
    } finally {
        scratch.deleteRecursively()
    }
}
