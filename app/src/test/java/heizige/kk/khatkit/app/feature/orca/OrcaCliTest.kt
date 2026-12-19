package heizige.kk.khatkit.app.feature.orca

import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.feature.orca.data.CliFailure
import heizige.kk.khatkit.app.feature.orca.data.CliProgram
import heizige.kk.khatkit.app.feature.orca.data.OrcaCli
import heizige.kk.khatkit.app.feature.orca.data.selectedWorkspace
import heizige.kk.khatkit.app.feature.orca.helper.OrcaCliManager
import heizige.kk.khatkit.app.feature.orca.helper.installCommand
import heizige.kk.khatkit.app.feature.orca.helper.parseInventory
import heizige.kk.khatkit.app.feature.orca.helper.probeCommand
import heizige.kk.khatkit.workspace.WorkspaceCommandResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class OrcaCliTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun choosesLastReadyWorkspaceUnlessUserSelectedAnother() {
        val first = WorkspaceEntity("a", "A", "root-a", createdAt = 1, updatedAt = 1)
        val second = first.copy(id = "b", shellStatus = "READY", lastAccessAt = 3)
        val list = listOf(first, second, second.copy(id = "c", lastAccessAt = 2))
        assertEquals(second, selectedWorkspace(list, null))
        assertEquals(second, selectedWorkspace(list, "deleted"))
        assertEquals(first, selectedWorkspace(list, "a"))
        assertNull(selectedWorkspace(emptyList(), "b"))
    }

    private fun output(installed: OrcaCli? = null) = OrcaCli.entries.joinToString("\n") {
        "kh-cli\t${it.executable}\t" + if (it == installed) "found\t1.2.3" else "missing\t"
    }

    @Test fun scansAndInstallsAreIsolatedAndDeduplicated() = runBlocking {
        val finish = CompletableDeferred<Unit>()
        val calls = mutableListOf<Pair<String, String>>()
        val manager = OrcaCliManager(this) { id, command, _ ->
            calls += id to command
            if (command == installCommand(OrcaCli.Codex)) finish.await()
            val tool = if (id == "b") OrcaCli.Aider else if (finish.isCompleted) OrcaCli.Codex else null
            WorkspaceCommandResult(0, output(tool), "")
        }
        manager.refresh("a")
        manager.refresh("a")
        yield()
        assertEquals(1, calls.size)
        manager.refresh("a", OrcaCli.Codex)
        manager.refresh("a", OrcaCli.Claude)
        manager.refresh("a")
        manager.refresh("b")
        yield()
        assertEquals(OrcaCli.Codex, manager.inventories.value.getValue("a").installing)
        assertEquals(setOf(OrcaCli.Aider), manager.inventories.value.getValue("b").programs?.keys)
        finish.complete(Unit)
        yield()
        val result = manager.inventories.value.getValue("a")
        assertFalse(result.busy)
        assertNull(result.failure)
        assertEquals(CliProgram("1.2.3"), result.programs?.get(OrcaCli.Codex))
        assertEquals(1, calls.count { it.second == installCommand(OrcaCli.Codex) })
        assertEquals(0, calls.count { it.second == installCommand(OrcaCli.Claude) })
    }

    @Test fun failedProbeIsNotAnEmptyWorkspaceAndInstallNeedsVerification() = runBlocking {
        val install = installCommand(OrcaCli.Gemini)
        var probe = "login banner only"
        var exit = 0
        val manager = OrcaCliManager(this) { _, command, _ ->
            WorkspaceCommandResult(if (command == install) exit else 0, probe, "")
        }
        manager.refresh("a")
        yield()
        assertEquals(CliFailure.Probe, manager.inventories.value.getValue("a").failure)
        assertNull(manager.inventories.value.getValue("a").programs)
        probe = output()
        manager.refresh("a")
        yield()
        manager.refresh("a", OrcaCli.Gemini)
        yield()
        assertEquals(CliFailure.Verification, manager.inventories.value.getValue("a").failure)
        exit = 41
        manager.refresh("a", OrcaCli.Gemini)
        yield()
        assertEquals(CliFailure.Dependencies, manager.inventories.value.getValue("a").failure)
        exit = 1
        manager.refresh("a", OrcaCli.Gemini)
        yield()
        assertEquals(CliFailure.Download, manager.inventories.value.getValue("a").failure)
    }

    @Test fun bashProbeFindsLocalAndNvmToolsWithoutLaunchingProjectFiles() {
        assumeTrue(File("/usr/bin/timeout").canExecute() && File("/bin/bash").canExecute())
        val home = temp.newFolder("home")
        fun script(name: String, body: String) {
            val file = home.resolve(name)
            requireNotNull(file.parentFile).mkdirs()
            file.writeText("#!/bin/bash\n$body\n")
            check(file.setExecutable(true))
        }
        script(".local/bin/claude", "printf '2.1.0 (Claude Code)' >&2")
        script(".nvm/versions/node/v22/bin/codex", "printf 'codex-cli 0.81.0'")
        script(".opencode/bin/opencode", "exit 17")
        script("gemini", "exit 0")
        val tools = temp.newFolder("tools")
        for (name in listOf("timeout", "head")) script("../tools/$name", "exec /usr/bin/$name \"\$@\"")
        val command = probeCommand(true).replace("/root/", "$home/")
        val process = ProcessBuilder("/bin/bash", "-c", command).apply {
            environment().clear()
            environment()["PATH"] = ".:/workspace/bin:$tools"
            environment()["HOME"] = home.path
        }.start()
        val found = parseInventory(process.inputStream.bufferedReader().readText())
        assertEquals(0, process.waitFor())
        assertEquals(CliProgram("2.1.0"), found[OrcaCli.Claude])
        assertEquals(CliProgram("0.81.0"), found[OrcaCli.Codex])
        assertTrue(found.getValue(OrcaCli.OpenCode).versionFailed)
        assertFalse(found.containsKey(OrcaCli.Gemini))
    }

    @Test fun recipesUseOnlyCatalogPackagesAndParseAsBash() {
        assumeTrue(File("/bin/bash").canExecute())
        for (cli in OrcaCli.entries) {
            val command = installCommand(cli)
            assertEquals(0, ProcessBuilder("/bin/bash", "-n", "-c", command).start().waitFor())
            assertTrue(cli.packageName in command)
            if (cli == OrcaCli.Aider) {
                assertTrue("python3 -m venv" in command)
                assertFalse("npm install" in command)
            } else {
                assertTrue("sha256sum -c" in command)
                assertTrue(command.endsWith(" ${cli.packageName}"))
            }
        }
    }
}
