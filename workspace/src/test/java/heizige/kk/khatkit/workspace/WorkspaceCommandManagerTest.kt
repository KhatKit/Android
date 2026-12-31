package heizige.kk.khatkit.workspace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Properties
import java.util.UUID

class WorkspaceCommandManagerTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun backgroundFlagIsOptInAndRetainedWithTheOwner() {
        val storage = temporary.newFolder()
        val id = WorkspaceCommandManager("project", storage, HostShellRunner()).use { manager ->
            val command = manager.start("task", context("printf finished"), background = true)
            await { manager.read("task", command.id).session.state == WorkspaceCommandState.EXITED }
            command.id
        }
        WorkspaceCommandManager("project", storage, HostShellRunner()).use { manager ->
            assertTrue(manager.read("task", id).session.background)
            assertEquals("finished", manager.read("task", id).stdout)
            assertTrue(runCatching { manager.stop("another", id) }.isFailure)
            assertFalse(manager.start("task", context("true")).background)
        }
    }

    @Test
    fun emptyStreamsAreAvailableUntilEitherLogIsLost() {
        val root = temporary.newFolder()
        WorkspaceCommandManager("project", root, HostShellRunner()).use { manager ->
            for (file in listOf("stdout.log", "stderr.log")) {
                val id = manager.start("run", context("true")).id
                await { manager.read("run", id).session.state == WorkspaceCommandState.EXITED }
                val result = manager.read("run", id)
                assertEquals("", result.stdout)
                assertEquals("", result.stderr)
                assertTrue(result.logsAvailable)
                assertTrue(root.resolve(id).resolve(file).delete())
                assertFalse(manager.read("run", id).logsAvailable)
            }
        }
    }

    @Test
    fun logsAreReadableBeforeExitAndCursorsDoNotRepeatUnicode() {
        val rootDir = temporary.newFolder()
        WorkspaceCommandManager("project", rootDir, HostShellRunner()).use { manager ->
            val session = manager.start("run-one", context("printf '开始\\n'; sleep 1; printf '结束\\n'; printf '错误\\n' >&2"))
            var first = manager.read("run-one", session.id, maxBytes = 4)
            await { first = manager.read("run-one", session.id, maxBytes = 4); first.stdout.isNotEmpty() }
            assertEquals(WorkspaceCommandState.RUNNING, first.session.state)
            val text = StringBuilder(first.stdout)
            var stdoutOffset = first.nextStdoutOffset
            var stderrOffset = first.nextStderrOffset
            val errorText = StringBuilder(first.stderr)
            await { manager.list("run-one").single().state != WorkspaceCommandState.RUNNING }
            do {
                val chunk = manager.read("run-one", session.id, stdoutOffset, stderrOffset, 4)
                text.append(chunk.stdout)
                errorText.append(chunk.stderr)
                stdoutOffset = chunk.nextStdoutOffset
                stderrOffset = chunk.nextStderrOffset
                if (!chunk.hasMore) break
            } while (true)
            assertEquals("开始\n结束\n", text.toString())
            assertEquals("错误\n", errorText.toString())
            assertEquals(0, manager.list("run-one").single().exitCode)
            assertFalse(text.contains('\uFFFD'))
        }
    }

    @Test
    fun excessiveStdoutAndStderrAreDrainedAfterDiskBudget() {
        WorkspaceCommandManager(
            "project", temporary.newFolder(), HostShellRunner(),
            maxSessionLogBytes = 2048,
            maxWorkspaceLogBytes = 4096,
        ).use { manager ->
            val command = "i=0; while [ \"\$i\" -lt 12000 ]; do printf 'output-data\\n'; printf 'error-data\\n' >&2; i=\$((i+1)); done"
            val session = manager.start("run", context(command))
            await { manager.list("run").single().state != WorkspaceCommandState.RUNNING }
            val read = manager.read("run", session.id)
            assertEquals(WorkspaceCommandState.EXITED, read.session.state)
            assertEquals(0, read.session.exitCode)
            assertTrue(read.session.truncated)
            assertTrue(read.nextStdoutOffset + read.nextStderrOffset <= 2048)
        }
    }

    @Test
    fun ownerMismatchCannotReadStopOrRemoveAnotherTasksCommand() {
        WorkspaceCommandManager("project", temporary.newFolder(), HostShellRunner()).use { manager ->
            val session = manager.start("owner", context("sleep 10"))
            expectIllegalArgument { manager.read("other", session.id) }
            expectIllegalArgument { manager.stop("other", session.id) }
            expectIllegalArgument { manager.remove("other", session.id) }
            assertTrue(manager.list("other").isEmpty())
            assertEquals(WorkspaceCommandState.CANCELLED, manager.stop("owner", session.id).state)
            assertEquals(WorkspaceCommandState.CANCELLED, manager.stop("owner", session.id).state)
        }
    }

    @Test
    fun timeoutHasNoInventedSuccessfulExitCode() {
        WorkspaceCommandManager("project", temporary.newFolder(), HostShellRunner()).use { manager ->
            val session = manager.start("owner", context("sleep 20").copy(timeoutMillis = 100))
            await { manager.list("owner").single().state != WorkspaceCommandState.RUNNING }
            val stopped = manager.read("owner", session.id).session
            assertEquals(WorkspaceCommandState.TIMED_OUT, stopped.state)
            assertNull(stopped.exitCode)
        }
    }

    @Test
    fun stopTerminatesTheBackgroundChildAndRetainsOutput() {
        assumeTrue(File("/proc/self/stat").exists())
        WorkspaceCommandManager("project", temporary.newFolder(), HostShellRunner()).use { manager ->
            val session = manager.start("owner", context("sleep 30 & child=\$!; printf '%s\\n' \"\$child\"; wait"))
            var pid: Long? = null
            await {
                pid = manager.read("owner", session.id).stdout.trim().toLongOrNull()
                pid != null
            }
            val stopped = manager.stop("owner", session.id)
            assertEquals(WorkspaceCommandState.CANCELLED, stopped.state)
            assertNull(stopped.exitCode)
            await {
                val childStat = File("/proc/$pid/stat")
                !childStat.exists() || runCatching {
                    childStat.readText().substringAfterLast(") ").startsWith("Z")
                }.getOrDefault(true)
            }
            assertEquals(pid.toString(), manager.read("owner", session.id).stdout.trim())
            assertFalse(manager.hasRunningCommands())
        }
    }

    @Test
    fun normalShellExitStopsOrdinaryBackgroundChildrenBeforePublishingExit() {
        assumeTrue(File("/proc/self/stat").exists())
        WorkspaceCommandManager("project", temporary.newFolder(), HostShellRunner()).use { manager ->
            // The child outlives the original shell, ignores TERM and retains no output pipe.
            val session = manager.start("owner", context(
                "trap '' TERM; sleep 30 >/dev/null 2>&1 & child=\$!; printf '%s\\n' \"\$child\"; " +
                    "printf 'retained stderr\\n' >&2; exit 7",
            ))
            await { manager.list("owner").single().state != WorkspaceCommandState.RUNNING }
            val result = manager.read("owner", session.id)
            val pid = result.stdout.trim().toLong()
            assertEquals(WorkspaceCommandState.EXITED, result.session.state)
            assertEquals(7, result.session.exitCode)
            assertEquals("retained stderr\n", result.stderr)
            await {
                val childStat = File("/proc/$pid/stat")
                !childStat.exists() || runCatching {
                    childStat.readText().substringAfterLast(") ").startsWith("Z")
                }.getOrDefault(true)
            }
            assertFalse(manager.hasRunningCommands())
            assertEquals(7, manager.stop("owner", session.id).exitCode)
        }
    }

    @Test
    fun commandCompletionPreservesExecAndSyntaxErrorExitCodes() {
        WorkspaceCommandManager("project", temporary.newFolder(), HostShellRunner()).use { manager ->
            val exec = manager.start("owner", context("exec /bin/sh -c 'printf exec-result; exit 23'"))
            await { manager.list("owner").single { it.id == exec.id }.state != WorkspaceCommandState.RUNNING }
            assertEquals(23, manager.read("owner", exec.id).session.exitCode)
            assertEquals("exec-result", manager.read("owner", exec.id).stdout)
            val invalid = manager.start("owner", context("if"))
            await { manager.list("owner").single { it.id == invalid.id }.state != WorkspaceCommandState.RUNNING }
            assertEquals(2, manager.read("owner", invalid.id).session.exitCode)
        }
    }

    @Test
    fun interruptedMetadataIsRecoveredWithoutRerunningCommand() {
        val storage = temporary.newFolder()
        val id = UUID.randomUUID().toString()
        val directory = File(storage, id).apply { mkdir() }
        val marker = File(temporary.newFolder(), "must-not-exist")
        Properties().apply {
            setProperty("id", id)
            setProperty("root", "project")
            setProperty("ownerId", "owner")
            setProperty("command", "touch '${marker.absolutePath}'")
            setProperty("cwd", "")
            setProperty("state", "RUNNING")
            setProperty("startedAt", "1")
            setProperty("truncated", "false")
            File(directory, "session.properties").outputStream().use { store(it, null) }
        }
        WorkspaceCommandManager("project", storage, HostShellRunner()).use { manager ->
            val restored = manager.read("owner", id)
            assertEquals(WorkspaceCommandState.INTERRUPTED, restored.session.state)
            assertNull(restored.session.exitCode)
            assertFalse(marker.exists())
        }
    }

    @Test
    fun workspaceManagerResolvesAbsoluteWorkspaceCwdAndRejectsEscape() {
        val manager = WorkspaceManager(temporary.newFolder())
        manager.ensureWorkspace("project")
        val subdir = File(manager.filesDir("project"), "代码").apply { mkdir() }
        val started = manager.startCommand("project", "run", "pwd", "/workspace/代码")
        await {
            manager.listCommands("project", "run").single().state != WorkspaceCommandState.RUNNING
        }
        assertEquals("代码", started.cwd)
        assertEquals(subdir.canonicalPath, manager.readCommand("project", "run", started.id).stdout.trim())
        expectIllegalArgument { manager.startCommand("project", "run", "pwd", "/root") }
        expectIllegalArgument { manager.startCommand("project", "run", "pwd", "../") }
    }

    @Test
    fun startFailureIsExplicitAndDoesNotFabricateAnExitCode() {
        val runner = object : WorkspaceShellRunner {
            override fun execute(context: WorkspaceShellContext): WorkspaceCommandResult = error("unused")
            override fun startProcess(context: WorkspaceShellContext): Process =
                throw WorkspaceProcessStartException(WorkspaceCommandFailure.ROOTFS_MISSING, "Rootfs is not installed")
        }
        WorkspaceCommandManager("project", temporary.newFolder(), runner).use { manager ->
            val session = manager.start("owner", context("echo ignored"))
            await { manager.list("owner").single().state != WorkspaceCommandState.RUNNING }
            val result = manager.read("owner", session.id).session
            assertEquals(WorkspaceCommandState.INTERRUPTED, result.state)
            assertNull(result.exitCode)
            assertTrue(result.failure.orEmpty().contains("Rootfs"))
        }
    }

    private fun context(command: String): WorkspaceShellContext {
        val files = temporary.newFolder()
        return WorkspaceShellContext(
            root = "project", command = command, cwd = "", filesDir = files,
            linuxDir = temporary.newFolder(), tempDir = temporary.newFolder(),
            workingDir = files, timeoutMillis = 10_000,
        )
    }

    private fun await(condition: () -> Boolean) {
        val deadline = System.nanoTime() + 10_000_000_000L
        while (!condition()) {
            if (System.nanoTime() > deadline) fail("Condition was not reached before timeout")
            Thread.sleep(10)
        }
    }

    private fun expectIllegalArgument(block: () -> Unit) {
        try {
            block()
            fail("Expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }
}
