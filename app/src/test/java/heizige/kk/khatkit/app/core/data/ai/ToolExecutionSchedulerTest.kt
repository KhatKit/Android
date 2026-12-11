package heizige.kk.khatkit.app.core.data.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolExecutionSchedulerTest {
    @Test
    fun `writes are barriers and completion is persisted before the next effect`() = runBlocking {
        val events = mutableListOf<String>()
        executeToolsInOrder(
            items = listOf("read1", "write", "read2", "shell"),
            parallelSafe = { it.startsWith("read") },
            execute = { events += it; it },
            onCompleted = { events += "saved:${it.joinToString()}" },
        )
        assertEquals(
            listOf("read1", "saved:read1", "write", "saved:write",
                "read2", "saved:read2", "shell", "saved:shell"),
            events,
        )
    }

    @Test
    fun `adjacent reads overlap but results remain in model order`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val results = withTimeout(2_000) {
            executeToolsInOrder(
                items = listOf(1, 2, 3),
                parallelSafe = { it != 3 },
                execute = { item ->
                    when (item) {
                        1 -> started.await()
                        2 -> started.complete(Unit)
                        3 -> assertTrue(started.isCompleted)
                    }
                    item
                },
            )
        }
        assertEquals(listOf(1, 2, 3), results)
    }

    @Test
    fun `unknown tools run sequentially by default`() = runBlocking {
        var value = 0
        val results = executeToolsInOrder(
            items = listOf(1, 2, 3),
            parallelSafe = { false },
            execute = { value += it; value },
        )
        assertEquals(listOf(1, 3, 6), results)
    }

    @Test
    fun `cancellation never runs a later write`() = runBlocking {
        var laterWrite = false
        try {
            executeToolsInOrder(
                items = listOf("read", "write"),
                parallelSafe = { it == "read" },
                execute = {
                    if (it == "read") throw CancellationException("stop")
                    laterWrite = true
                },
            )
            error("Cancellation must propagate")
        } catch (_: CancellationException) {
            assertTrue(!laterWrite)
        }
    }

    @Test
    fun `persistence failure stops the next effect`() = runBlocking {
        val executed = mutableListOf<Int>()
        try {
            executeToolsInOrder(
                items = listOf(1, 2),
                parallelSafe = { false },
                execute = { executed += it; it },
                onCompleted = { throw IllegalStateException("disk full") },
            )
            error("Persistence error must propagate")
        } catch (_: IllegalStateException) {
            assertEquals(listOf(1), executed)
        }
    }
}
