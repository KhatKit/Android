package heizige.kk.khatkit.app.feature.agents

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import kotlin.uuid.Uuid

class AgentPlanTest {
    private val ids = List(3) { Uuid.random() }

    @Test fun `parallel starts all participants with the same prompt`() = runBlocking {
        val started = mutableSetOf<Uuid>()
        val gate = CompletableDeferred<Unit>()
        withTimeout(2000) {
            runAgentPlan(Collaboration.Parallel, ids, "prompt", "next", "review") { id, prompt ->
                assertEquals("prompt", prompt)
                if (started.add(id) && started.size == ids.size) gate.complete(Unit)
                gate.await()
                "answer"
            }
        }
        assertEquals(ids.toSet(), started)
    }

    @Test fun `serial hands off only completed replies and stops on failure`() = runBlocking {
        val calls = mutableListOf<Pair<Uuid, String>>()
        runAgentPlan(Collaboration.Serial, ids, "prompt", "next", "review") { id, prompt ->
            calls += id to prompt
            if (id == ids.first()) "answer" else null
        }
        assertEquals(listOf(ids.first() to "prompt", ids[1] to "prompt\n\nnext\nanswer"), calls)
    }

    @Test fun `debate sends other drafts only after all replies arrive`() = runBlocking {
        val prompts = mutableMapOf<Uuid, String>()
        runAgentPlan(Collaboration.Debate, ids, "prompt", "next", "review") { id, prompt ->
            prompts[id] = prompt
            id.toString()
        }
        ids.forEach { id ->
            val text = prompts.getValue(id)
            assertTrue(text.startsWith("prompt\n\nreview"))
            ids.forEach { assertEquals(it != id, text.contains(it.toString())) }
        }
    }
}
