package heizige.kk.khatkit.workspace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

class TerminalProcessTreeTest {
    private val owner = ProcessHandle.current().pid().toInt()
    // Unit tests run on JDK 21, but compile against Android's java.lang.Process stubs.
    private fun Process.hostPid() = Process::class.java.getMethod("pid").invoke(this) as Long

    @Test fun neverSignalAnUnstartedFinishedOrUnownedSession() {
        for (pid in listOf(-1, 0, 1, owner)) {
            assertTrue(stopTerminalTree(pid, owner, { true }) { _, _ -> error("invalid target $pid") })
        }
        assumeTrue(File("/proc/self/stat").isFile)
        val other = ProcessBuilder("sleep", "10").start()
        try {
            val pid = other.hostPid().toInt()
            assertTrue(stopTerminalTree(pid, owner, { false }) { _, _ -> error("no longer owned") })
            assertTrue(stopTerminalTree(pid, owner + 1, { true }) { _, _ -> error("not our child") })
            assertTrue(other.isAlive)
        } finally {
            other.destroyForcibly().waitFor()
        }
    }

    @Test fun stopOnlyTheSelectedTabIncludingDetachedAndTermResistantJobs() {
        assumeTrue(File("/usr/bin/setsid").canExecute() && File("/proc/self/stat").isFile)
        val sibling = ProcessBuilder("/usr/bin/setsid", "sleep", "20").start()
        val tab = ProcessBuilder("/usr/bin/setsid", "sh", "-c", """
            sleep 20 &
            echo $!
            setsid sh -c 'trap "" TERM HUP; echo $$; exec sleep 20' &
            wait
        """.trimIndent()).start()
        val pid = tab.hostPid().toInt()
        val children = mutableListOf<Long>()
        try {
            val reader = tab.inputStream.bufferedReader()
            repeat(2) { children += reader.readLine().toLong() }
            assertEquals(pid.toLong(), processIdentity(tab.hostPid())?.session)
            assertEquals(children[1], processIdentity(children[1])?.session)
            val signals = mutableListOf<Pair<Int, Boolean>>()
            val stopped = stopTerminalTree(pid, owner, { tab.isAlive }) { target, force ->
                assertTrue(target.toLong() in children || target == pid || target == -pid)
                signals += target to force
                ProcessBuilder("/bin/kill", if (force) "-KILL" else "-TERM", "--", target.toString()).start().waitFor()
            }
            assertTrue(stopped)
            assertTrue(tab.waitFor(1, TimeUnit.SECONDS))
            assertFalse(tab.isAlive)
            assertTrue(children.all { processIdentity(it) == null })
            assertTrue(children[1].toInt() to false in signals)
            assertTrue(children[1].toInt() to true in signals)
            assertTrue(sibling.isAlive)
        } finally {
            ProcessHandle.of(pid.toLong()).ifPresent { handle -> handle.descendants().forEach { it.destroyForcibly() } }
            tab.destroyForcibly().waitFor()
            sibling.destroyForcibly().waitFor()
        }
    }
}
