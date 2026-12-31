package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.feature.chat.data.AgentExecutionJournal
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AgentTaskManagerTest {
    @get:Rule val temp = TemporaryFolder()
    private val branch = UUID.randomUUID().toString()
    private val journal get() = AgentExecutionJournal(temp.root)
    private fun manager(id: String = branch, project: String = "p", parent: String? = null) =
        AgentTaskManager(journal, id, "goal", project, null, parent)
    private fun call(id: String) = UIMessagePart.Tool(id, "read", "{}")
    private fun done(id: String) = call(id).copy(output = listOf(UIMessagePart.Text("result $id")))

    @Test fun lightweightUntilFirstCheckpoint() {
        val task = manager()
        task.stop("finished")
        assertNull(journal.read(branch))
        task.checkpoint(true)
        assertEquals("waiting", journal.read(branch)?.state)
        task.stop("paused")
        assertEquals("paused", journal.read(branch)?.state)
    }

    @Test fun amendmentStaysOnItsBranchAndSurvivesAPauseWithoutLosingResults() {
        val task = manager()
        task.claim(call("1"))
        task.finish(done("1"))
        assertFalse(task.amend("wrong", "different"))
        assertTrue(task.amend(branch, "keep the current file intact"))
        assertTrue(task.hasNewGoal())
        task.stop("finished")
        assertEquals("paused", journal.read(branch)!!.state)
        val next = manager()
        assertTrue(next.hasNewGoal())
        assertEquals(listOf("keep the current file intact"), next.instructions())
        assertFalse(next.hasNewGoal())
        assertEquals(done("1"), next.result(call("1")))
        next.checkpoint(true)
        assertFalse(next.amend(branch, "cannot alter an approval"))
        next.stop("finished")
        val queued = UUID.randomUUID().toString()
        manager(queued).checkpoint(false)
        assertNotEquals(journal.read(branch)!!.id, journal.read(queued)!!.id)
        assertTrue(manager(queued).instructions().isEmpty())
    }

    @Test fun crashRestoresOnlyExactResultsAndBlocksTheRest() {
        val task = manager()
        val stale = manager()
        assertTrue(task.claim(call("a")))
        assertTrue(runCatching { stale.claim(call("a")) }.isFailure)
        task.finish(done("a"))
        task.claim(call("b"))
        val restored = journal.restore(branch, listOf(call("a"), call("b"), call("c")))!!
        assertEquals(done("a"), restored.first())
        assertTrue(restored[1].toString().contains("execution_outcome_unknown"))
        assertTrue(restored[2].toString().contains("not_started"))
        val resume = manager()
        assertFalse(resume.claim(call("a")))
        assertEquals(done("a"), resume.result(call("a")))
        assertNull(resume.result(call("a").copy(input = "other")))
        assertTrue(runCatching { resume.claim(call("b")) }.isFailure)
        assertTrue(runCatching { resume.claim(call("c")) }.isFailure)
        assertTrue(runCatching { manager(project = "other") }.isFailure)
    }

    @Test fun parallelReadersKeepSeparateReceiptsAndPlanOnlyCrossesProjectMatchedBranches() = runBlocking {
        val task = manager()
        task.planTool.execute(Json.parseToJsonElement("""{"steps":["read","verify"]}"""))
        kotlinx.coroutines.coroutineScope {
            repeat(8) { launch(Dispatchers.IO) {
                task.claim(call("$it"))
                task.finish(done("$it"))
            } }
        }
        task.stop("finished")
        val first = journal.read(branch)!!
        assertEquals(248, first.remaining)
        assertEquals(8, first.calls.mapNotNull(journal::result).distinct().size)
        val next = UUID.randomUUID().toString()
        manager(next, parent = branch).checkpoint(false)
        assertEquals(first.id, journal.read(next)?.id)
        assertEquals(listOf("read", "verify"), journal.read(next)?.plan)
        assertTrue(journal.read(next)!!.calls.isEmpty())
        val other = UUID.randomUUID().toString()
        manager(other, "other", branch).checkpoint(false)
        assertNotEquals(first.id, journal.read(other)?.id)
    }
}
