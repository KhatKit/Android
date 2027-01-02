package heizige.kk.khatkit.workspace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkspaceShellLaunchTest {
    @get:Rule val temp = TemporaryFolder()

    private fun launch(legacy: Boolean = false, command: String? = null, agent: String? = null, args: List<String> = emptyList()): WorkspaceShellLaunch {
        val base = temp.root
        return workspaceShellLaunch(
            base, base.resolve("linux"), base.resolve("files with spaces"), base.resolve("temp"),
            listOf(WorkspaceBindMount(base, "/skills")), legacy,
            cwd = "/workspace/a b", command = command, agent = agent, agentArgs = args,
        )
    }

    @Test fun uprootUsesOneArgvForTerminalsAndCommands() {
        val binary = temp.newFile("libuproot.so")
        val shell = launch()
        assertEquals(binary.absolutePath, shell.argv.first())
        assertEquals("--root-id", shell.argv[1])
        assertEquals("/bin/bash", shell.argv.last())
        assertTrue("${temp.root}/files with spaces:/workspace" in shell.argv)
        assertTrue("${temp.root}:/skills" in shell.argv)
        assertFalse("--link2symlink" in shell.argv)
        assertTrue(shell.environment.keys.none { it.startsWith("PROOT_") })
        assertEquals("/usr/bin/env", shell.argv[shell.argv.indexOf("--") + 1])
        val text = "printf 'space and \$HOME'"
        assertEquals(listOf("/workspace/a b", text), launch(command = text).argv.takeLast(2))
        assertEquals(listOf("/workspace/a b", "codex"), launch(agent = "codex").argv.takeLast(2))
    }

    @Test fun managedToolsAreVisibleInNormalTerminalsAndAgentLaunches() {
        temp.newFile("libuproot.so")
        val prefix = "/root/.local/share/khatkit/cli/bin"
        assertTrue(launch().argv.any { it.startsWith("PATH=$prefix:") })
        assertTrue(launch(agent = "claude").argv.any { it.startsWith(agentShellPath) && prefix in it })
        assertFalse(launch(command = "true").argv.any { prefix in it })
    }

    @Test fun managedMoonBitSelectionIsScopedAndMissingOrDisabledBundlesDoNotAlterPath() {
        temp.newFile("libuproot.so")
        val id = java.util.UUID.randomUUID().toString()
        val home = "/.khatkit-moonbit-$id"
        val dir = temp.newFolder("linux", home.drop(1))
        val selection = temp.newFile("managed-moonbit")
        selection.writeText("enabled:$id")
        assertFalse(launch().argv.any { home in it })
        dir.resolve("bin/moon").apply { parentFile!!.mkdirs(); createNewFile() }
        dir.resolve("lib/core").mkdirs()
        for (args in listOf(launch(), launch(command = "moon version"), launch(agent = "codex"))) {
            assertTrue("MOON_HOME=$home" in args.argv)
            assertTrue(args.argv.any { it.startsWith("PATH=$home/bin:") })
        }
        assertTrue(launch(command = "moon version").argv.any { it.startsWith("export MOON_HOME=$home ") })
        for (invalid in listOf("disabled:$id", "enabled:../../elsewhere", "enabled:${"-".repeat(36)}")) {
            selection.writeText(invalid)
            assertFalse(launch().argv.any { home in it })
        }
    }

    @Test(expected = IllegalArgumentException::class) fun agentMustBeASingleExecutable() {
        temp.newFile("libuproot.so")
        launch(agent = "codex; exit")
    }

    @Test fun sessionArgumentsRemainSeparateFromTheShellProgram() {
        temp.newFile("libuproot.so")
        val args = listOf("resume", "one argument; still data")
        val argv = launch(agent = "codex", args = args).argv
        assertEquals(listOf("/workspace/a b", "codex") + args, argv.takeLast(4))
        assertTrue(argv.any { "shift && exec -- \"\$@\"" in it && args.last() !in it })
    }

    @Test fun compatibilityModeRetainsOldLoader() {
        val binary = temp.newFile("libproot_exec.so")
        val loader = temp.newFile("libproot_loader.so")
        assertEquals(binary.absolutePath, launch().argv.first())
        temp.newFile("libuproot.so")
        val launch = launch(legacy = true)
        assertEquals(binary.absolutePath, launch.argv.first())
        assertTrue("--link2symlink" in launch.argv)
        assertEquals(loader.absolutePath, launch.environment["PROOT_LOADER"])
        assertEquals("1", launch.environment["PROOT_NO_SECCOMP"])
    }
}
