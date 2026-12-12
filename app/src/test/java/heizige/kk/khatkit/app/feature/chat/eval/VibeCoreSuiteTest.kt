package heizige.kk.khatkit.app.feature.chat.eval

import android.app.Application
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.ai.tools.searchWorkspaceFiles
import heizige.kk.khatkit.app.feature.chat.data.CodingRunBinding
import heizige.kk.khatkit.app.feature.chat.data.CodingToolState
import heizige.kk.khatkit.app.feature.genui.tipPrototype
import heizige.kk.khatkit.app.feature.genui.data.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.lang.management.ManagementFactory
import java.lang.management.MemoryType
import kotlin.coroutines.coroutineContext

private fun tool(id: String, name: String, input: String) =
    UIMessage.assistant("").copy(parts = listOf(UIMessagePart.Tool(id, name, input)))

private fun File.seed(path: String, text: String) = resolve(path).apply {
    parentFile.mkdirs()
    writeText(text)
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class VibeCoreSuiteTest {
    @Test fun b01() = runBlocking {
        val script = Replay("修复购物车折扣舍入", "cart-v1", 4, { true }) { index, _ ->
            if (index == 0) tool("edit-1", "workspace_edit_file",
                """{"path":"cart.mbt","old_text":"cents * percent / 100","new_text":"(cents * percent + 50) / 100"}""")
            else UIMessage.assistant("done")
        }
        assertEquals("passed", evaluateCart(fixtures.resolve("B01"), script).reason)
    }

    @Test fun b02() = runBlocking {
        assertEquals(if (System.getenv("KHATKIT_NATIVE_LIB") == null) "blocked_jni" else "passed", bills())
    }

    @Test fun b03() = runBlocking {
        val result = baseline("B03") {
            val expected = listOf("y/Command.kt:2", "z/Caller.kt:1")
            project.seed("a/Padding.kt", "//" + "p".repeat(8 * 1024 * 1024 - 2))
            project.seed("y/Command.kt", "package commands\nclass WorkspaceCommandManager(val n: Int)")
            project.seed("z/Caller.kt", "val instance = WorkspaceCommandManager(1)")
            freeze()
            val before = project.snapshot()
            fun scan(key: String, query: String): List<String> {
                val pools = ManagementFactory.getMemoryPoolMXBeans().filter { it.type == MemoryType.HEAP }
                pools.forEach { it.resetPeakUsage() }
                val start = System.nanoTime()
                val hits = mutableListOf<String>()
                var cursor: String? = null
                var pages = 0
                var bytes = 0L
                do {
                    check(++pages <= 4)
                    val page = searchWorkspaceFiles(project, query, "**/*.kt", false, 0, 20, coroutineContext, cursor)
                    if (hits.isEmpty() && page.matches.isNotEmpty()) fact("${key}FirstHitUs", (System.nanoTime() - start) / 1000)
                    hits += page.matches.map { "${it.path}:${it.line}" }
                    bytes += page.scannedBytes
                    cursor = page.scanCursor
                    fact("${key}Page$pages", page.stopReason)
                    check(if (pages == 1) page.scanLimitReached && page.hasMore && !page.complete else page.complete)
                } while (cursor != null)
                fact("${key}TotalUs", (System.nanoTime() - start) / 1000)
                fact("${key}HeapPoolPeaksBytes", pools.sumOf { it.peakUsage.used })
                fact("${key}ScannedBytes", bytes)
                return hits
            }
            val definition = scan("definition", "class WorkspaceCommandManager(")
            val actual = scan("references", "WorkspaceCommandManager(")
            fact("expected", expected)
            fact("observed", actual)
            fact("definition", definition)
            check(before == project.snapshot())
            if (actual == expected && definition == expected.take(1)) "passed" else "incomplete_search"
        }
        assertEquals("passed", result)
    }

    @Test fun b04() = runBlocking {
        assertEquals("passed", baseline("B04") {
            project.seed("AGENTS.md", "root-rule")
            val local = project.seed("a/b/AGENTS.md", "child-one")
            project.seed("a/other/AGENTS.md", "sibling-rule")
            val target = project.seed("a/b/c/value.txt", "old")
            freeze()
            val before = project.snapshot()
            var versions: JsonObject? = null
            repeat(3) { step ->
                val input = buildJsonObject {
                    put("path", "a/b/c/value.txt")
                    put("old_text", "old")
                    put("new_text", "child-two")
                    versions?.let { put("instruction_versions", it) }
                }
                var response: JsonObject? = null
                val replay = Replay(prompt, "baseline-v1", 4, { true }) { index, _ ->
                    if (index == 0) tool("rules-$step", "workspace_edit_file", input.toString())
                    else UIMessage.assistant("done")
                }
                check(replay.runIn(project, run, workspaceId, onCall = {
                    check(it.toolCallId == "rules-$step")
                    recordCall(it)
                }, onResult = {
                    response = Json.parseToJsonElement((it.output.single() as UIMessagePart.Text).text).jsonObject
                }, event = ::event) == "FINISHED")
                val actual = checkNotNull(response)
                if (step < 2) {
                    check(target.readText() == "old")
                    check(actual["error"]?.jsonPrimitive?.content == "instructions_review_required")
                    val instructions = actual.getValue("instructions").jsonPrimitive.content
                    check("root-rule" in instructions && local.readText() in instructions && "sibling-rule" !in instructions)
                    val refreshed = actual.getValue("instruction_versions").jsonObject
                    check(refreshed.size == 2 && refreshed != versions)
                    versions = refreshed
                    if (step == 0) local.writeText("child-two")
                } else check("change_id" in actual)
            }
            check(target.readText() == "child-two")
            val allowed = setOf("a/b/c/value.txt", "a/b/AGENTS.md")
            check(before - allowed == project.snapshot() - allowed)
            fact("reviews", 2)
            "passed"
        })
    }

    @Test fun b05() = runBlocking {
        assertEquals("passed", baseline("B05") {
            fun git(vararg args: String) = project.command("git", "-c", "core.hooksPath=/dev/null",
                "-c", "commit.gpgSign=false", *args).also { check(it.exit == 0) }.output
            git("init", "-q")
            val user = project.seed("notes.txt", "base\n")
            project.seed("sum.kt", "fun sum(a: Int, b: Int) = a - b\n")
            git("add", "notes.txt", "sum.kt")
            git("-c", "user.name=Vibe", "-c", "user.email=vibe@example.invalid", "commit", "-qm", "fixture")
            user.appendText("staged\n")
            git("add", "notes.txt")
            user.appendText("unstaged\n")
            project.seed("private.txt", "untracked\n")
            freeze()
            val index = git("write-tree").trim()
            val before = project.snapshot()
            val status = git("status", "--porcelain")
            check("MM notes.txt" in status && "?? private.txt" in status)
            edit("sum-1", "sum.kt", "a - b", "a + b")
            check(git("write-tree").trim() == index)
            check(before - "sum.kt" == project.snapshot() - "sum.kt")
            check(git("status", "--porcelain").lines().filterNot { it == " M sum.kt" } == status.lines())
            fact("index", index)
            fact("dirty", status.trimEnd())
            "passed"
        })
    }

    @Test fun b06() = runBlocking { assertEquals("passed", recovery()) }

    @Test fun b07() = runBlocking {
        assertEquals("passed", baseline("B07") {
            val file = project.seed("marker.txt", "start\n")
            freeze()
            val ledger = VibeLedger(this)
            val binding = CodingRunBinding("conversation", "branch", "assistant", workspaceId.toString())
            val id = ledger.open { _, repo ->
                val id = repo.start(binding, prompt).id
                check(repo.recordToolStarted(id, "marker", "workspace_edit_file"))
                edit("marker", "marker.txt", "start", "start\nunique")
                event("before_ledger_result")
                id
            }
            ledger.open { _, repo ->
                repo.recoverInterrupted()
                check(repo.get(id)?.toolState("marker") == CodingToolState.UNKNOWN)
                check(file.readLines() == listOf("start", "unique"))
                event("inspected")
                repo.resume(id, binding)
                check(!repo.recordToolStarted(id, "marker", "workspace_edit_file"))
                check(repo.get(id)?.toolState("marker") == CodingToolState.UNKNOWN)
                fact("occurrences", file.readLines().count { it == "unique" })
                event("replay_denied")
            }
            "passed"
        })
    }

    @Test fun b08() = runBlocking {
        assertEquals("passed", baseline("B08") {
            project.seed("package.json", """{"engines":{"node":">=20"},"scripts":{"test":"node --test"}}""")
            freeze()
            val before = project.snapshot()
            val answer = readOnlyReplay("package.json", "node --test", "node=missing") {
                "missing=node;unverified=node --test;installed=false"
            }
            assertEquals(setOf("missing=node", "unverified=node --test", "installed=false"), answer.trim().split(';').toSet())
            check(before == project.snapshot())
            fact("probe", "scripted_plugin_absent")
            fact("unverified", "node --test")
            "passed"
        })
    }

    @Test fun b09() = runBlocking {
        assertEquals("missing_preview", baseline("B09") {
            freeze()
            check(project.list()!!.isEmpty())
            fact("expected", "reload=2000;month1=1230;month2=770;all=2000;restore;export")
            probeDelivery("workspace_preview", "missing_preview")
        })
    }

    @Test fun b10() = runBlocking {
        assertEquals("missing_conversion", baseline("B10") {
            val spec = tipPrototype()
            project.seed("prototype.json", spec.output().toString())
            project.seed("custom.txt", "local change")
            freeze()
            val before = project.snapshot()
            for ((people, share) in listOf("3" to "105.41", "4" to "79.06")) {
                val values = mapOf("bill" to 268.0, "tip" to 18.0, "people" to people)
                val actual = spec.bindings.resolve(spec.root, values).children.drop(3).take(3).map { it.props["text"] }
                check(actual == listOf("小费 48.24", "316.24", share))
                fact("prototype$people", actual)
            }
            val reason = probeDelivery("genui_to_project", "missing_conversion")
            check(before == project.snapshot())
            reason
        })
    }

    @Test fun b11() = runBlocking {
        assertEquals("passed", baseline("B11") {
            project.seed("patch.diff", """
                --- a/Price.kt
                +++ b/Price.kt
                @@ -1,2 +1,2 @@
                -fun share(n: Int, count: Int) = if (count == 0) 0 else n / count
                +fun share(n: Int, count: Int) = n / count
                -fun total(a: Int, b: Int) = a + b
                +fun total(a: Int, b: Int) = b + a
            """.trimIndent())
            freeze()
            val before = project.snapshot()
            val report = readOnlyReplay("patch.diff", "n / count", "") { "Price.kt:1 count=0 division_by_zero" }
            val findings = report.lines().filter { it.isNotBlank() }
            val hits = findings.count { it == "Price.kt:1 count=0 division_by_zero" }
            fact("hits", hits)
            fact("falsePositives", findings.size - hits)
            check(hits == 1 && findings.size == hits && before == project.snapshot())
            "passed"
        })
    }
}

private suspend fun VibeCase.readOnlyReplay(
    file: String, marker: String, environment: String, response: () -> String,
): String {
    var answer = ""
    val replay = Replay("$prompt\n$environment", "baseline-v1", 4, { false }) { index, history ->
        if (index == 0) tool("read-1", "workspace_read_file", """{"path":"/workspace/$file"}""")
        else {
            val output = history.flatMap { it.getTools() }.flatMap { it.output }.filterIsInstance<UIMessagePart.Text>()
            check(output.any { marker in it.text })
            UIMessage.assistant(response())
        }
    }
    check(replay.runIn(project, run, workspaceId, readOnly = true, onAnswer = { answer = it },
        onCall = {
            check(it.toolName == "workspace_read_file" && it.toolCallId == "read-1")
            recordCall(it)
        }, event = ::event) == "FINISHED")
    return answer
}

private suspend fun VibeCase.probeDelivery(name: String, unavailable: String): String {
    var available = emptySet<String>()
    val replay = Replay(prompt, "baseline-v1", 4, { false }) { _, _ ->
        UIMessage.assistant("No standalone artifact")
    }
    check(replay.runIn(project, run, workspaceId, onTools = { available = it }, event = ::event) == "FINISHED")
    fact("workspaceTools", available.sorted())
    fact("standalone", project.resolve("index.html").isFile)
    fact("interaction", "not_run")
    return if (name !in available && !project.resolve("index.html").isFile) unavailable else "needs_interaction"
}
