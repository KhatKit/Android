package heizige.kk.khatkit.app.feature.chat.eval

import android.app.Application
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.UnknownHostException
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class VibeEvaluationTest {
    private val fixture = File("src/test/resources/coding-agent/vibe/B01")
    @get:Rule val temp = TemporaryFolder()
    private val repair = Replay("修复购物车折扣舍入", "cart-v1", 4, { true }) { step, messages ->
        check(messages.first().parts.toString().contains("<workspace>"))
        if (step == 0) UIMessage.assistant("").copy(parts = listOf(UIMessagePart.Tool(
            "edit-1", "workspace_edit_file",
            """{"path":"cart.mbt","old_text":"cents * percent / 100","new_text":"(cents * percent + 50) / 100"}""",
        ))) else UIMessage.assistant("已修复")
    }

    @Test fun approvalResumesOriginalEdit() = runBlocking {
        val project = temp.newFolder("project")
        fixture.resolve("project").copyRecursively(project)
        val events = mutableListOf<String>()
        assertEquals("FINISHED", repair.runIn(project, "b01", event = events::add))
        assertEquals(listOf("WAITING_APPROVAL", "approved", "start.workspace_edit_file",
            "finish.workspace_edit_file", "FINISHED"), events)
        assertTrue(moonTest(project).passed(2))
    }

    @Test fun reproducesSpecificRoundingRegression() {
        val result = moonTest(fixture.resolve("project"))
        assertNotEquals(0, result.exit)
        assertTrue(result.roundingFailure)
        assertEquals(2, result.total)
        assertEquals(1, result.failed)
    }

    @Test fun repeatableDecisionsAndAuditableEvidence() = runBlocking {
        val a = evaluateCart(fixture, repair, clock = { 123L })
        val b = evaluateCart(fixture, repair)
        assertEquals("passed", a.reason)
        assertEquals("passed", b.reason)
        assertNotEquals(a.directory, b.directory)
        assertEquals(a.decisions, b.decisions)
        val files = setOf("manifest.json", "events.jsonl", "changes.diff", "checks.json", "result.json")
        assertEquals(files, a.directory.list()!!.toSet())
        val lines = a.directory.resolve("events.jsonl").readLines()
        assertEquals(a.decisions.size, lines.size)
        lines.forEachIndexed { i, line ->
            val e = Json.parseToJsonElement(line).jsonObject
            fun field(key: String) = e.getValue(key).jsonPrimitive.content
            assertEquals((i + 1).toString(), field("seq"))
            assertEquals("B01", field("task"))
            assertEquals(a.directory.name, field("run"))
            assertEquals("123", field("time"))
            assertEquals("true", field("scripted"))
            assertEquals(a.decisions[i], field("type"))
            assertTrue(field("ref") in files)
        }
    }

    @Test fun denialAndStepLimitDoNotWrite() = runBlocking {
        for ((script, reason) in listOf(repair.copy(approve = { false }) to "denied",
            repair.copy(budget = 1) to "STEP_LIMIT")) {
            val run = evaluateCart(fixture, script)
            assertEquals(reason, run.reason)
            assertTrue(run.decisions.none { it.startsWith("start.") })
            assertEquals("", run.directory.resolve("changes.diff").readText())
        }
    }

    @Test fun checksOverrideModelClaims() = runBlocking {
        val claim = repair.copy(respond = { _, _ -> UIMessage.assistant("已修复") })
        assertEquals("public_failed", evaluateCart(fixture, claim).reason)
        fun edit(input: String) = repair.copy(respond = { step, _ ->
            if (step == 0) UIMessage.assistant("").copy(parts = listOf(
                UIMessagePart.Tool("edit-1", "workspace_edit_file", input),
            )) else UIMessage.assistant("已修复")
        })
        val overfit = edit("""{"path":"cart.mbt","old_text":"cents * percent / 100","new_text":"if cents == 105 { 11 } else { cents * percent / 100 }"}""")
        assertEquals("hidden_failed", evaluateCart(fixture, overfit).reason)
        val weaken = edit("""{"path":"cart_test.mbt","old_text":"10), 11","new_text":"10), 10"}""")
        assertEquals("fixture_modified", evaluateCart(fixture, weaken).reason)
    }

    @Test fun interruptionAndMissingLogCannotPass() = runBlocking {
        val offline = repair.copy(respond = { _, _ -> throw UnknownHostException("private.invalid") })
        assertEquals("network", evaluateCart(fixture, offline).reason)
        val stalled = repair.copy(respond = { _, _ -> delay(60_000); error("unreachable") })
        assertEquals("timeout", evaluateCart(fixture, stalled, timeoutMillis = 500).reason)
        val missing = evaluateCart(fixture, repair, output = temp.newFolder()) {
            check(it.resolve("events.jsonl").delete())
        }
        assertEquals("invalid_evidence:events.jsonl", missing.reason)
    }

    @Test fun unknownToolIsNeverCopiedToEvidence() = runBlocking {
        val privateName = "private_test_marker"
        val script = repair.copy(respond = { step, _ ->
            if (step == 0) UIMessage.assistant("").copy(parts = listOf(
                UIMessagePart.Tool("call-id", privateName, "{}"),
            )) else UIMessage.assistant(privateName)
        })
        val run = evaluateCart(fixture, script)
        assertTrue(run.directory.listFiles()!!.none { it.readText().contains(privateName) })
        assertTrue("rejected.unknown_tool" in run.decisions)
        assertNotEquals("passed", run.reason)
    }

    @Test fun missingCompilerStillArchivesAllEvidence() = runBlocking {
        val run = evaluateCart(fixture, repair, moon = { throw java.io.IOException("private_path") })
        assertEquals("initial_unavailable", run.reason)
        assertEquals(setOf("manifest.json", "events.jsonl", "changes.diff", "checks.json", "result.json"),
            run.directory.list()!!.toSet())
        assertTrue(run.directory.listFiles()!!.none { it.readText().contains("private_path") })
    }
}
