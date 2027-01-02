package heizige.kk.khatkit.app.core.data.repository

import heizige.kk.khatkit.workspace.MoonBitPackage
import heizige.kk.khatkit.workspace.MoonBitStage
import heizige.kk.khatkit.workspace.RootfsInstaller
import heizige.kk.khatkit.workspace.WorkspaceCommandResult
import heizige.kk.khatkit.workspace.WorkspaceManager
import heizige.kk.khatkit.workspace.WorkspaceMoonBit
import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MoonBitSetupTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun interruptedInstallCanOnlyBeCleanedUpAndDoesNotFollowLinks() {
        val linux = temp.newFolder("original", "linux")
        val restored = temp.newFolder("reopened", "linux")
        val manager = WorkspaceMoonBit(linux)
        val extractor = RootfsInstaller(WorkspaceManager(temp.newFolder()))
        // Snapshot the on-disk state before cancellation runs the usual finally block.
        assertThrows(InterruptedException::class.java) {
            manager.install(MoonBitPackage.AMD64, List(2) { { error("not opened") } }, extractor, {
                assertEquals(MoonBitStage.CHECKSUM, it)
                linux.parentFile!!.copyRecursively(restored.parentFile!!, overwrite = true)
                throw InterruptedException()
            }) { error("not verified") }
        }
        assertNull(manager.installation())
        assertTrue(linux.list()!!.isEmpty())
        val fresh = WorkspaceMoonBit(restored)
        val pending = requireNotNull(fresh.installation())
        assertTrue(pending.incomplete)
        assertFalse(pending.enabled)
        val partial = restored.resolve(".khatkit-moonbit-${pending.id}")
        assertTrue(partial.isDirectory)
        partial.resolve("bin/moon").apply { parentFile!!.mkdirs(); writeText("unverified") }
        partial.resolve("lib/core").mkdirs()
        val other = restored.resolve(".khatkit-moonbit-${java.util.UUID.randomUUID()}").apply { mkdir() }
        val user = other.resolve("keep").apply { writeText("kept") }
        Files.createSymbolicLink(partial.resolve("link").toPath(), other.toPath())
        assertEquals(pending, fresh.installation())
        var ran = false
        for (enabled in listOf(true, false)) {
            assertThrows(IllegalStateException::class.java) { fresh.setEnabled(pending, enabled) { ran = true } }
        }
        assertFalse(ran)
        assertThrows(IllegalStateException::class.java) { fresh.uninstall(pending.copy(incomplete = false)) }
        fresh.uninstall(pending)
        assertFalse(partial.exists())
        assertEquals("kept", user.readText())
        assertNull(fresh.installation())
    }

    @Test fun mismatchedPackagesCannotActivateOrTouchAnExistingUserToolchain() {
        val linux = temp.newFolder("linux")
        val user = linux.resolve("root/.moon/bin/moon").apply { parentFile!!.mkdirs(); writeText("existing") }
        val manager = WorkspaceMoonBit(linux)
        val stages = mutableListOf<MoonBitStage>()
        assertThrows(IllegalStateException::class.java) {
            manager.install(MoonBitPackage.AMD64, List(2) { { "wrong".byteInputStream() } },
                RootfsInstaller(WorkspaceManager(temp.root)), stages::add) { error("should not run") }
        }
        assertNull(manager.installation())
        assertEquals(listOf(MoonBitStage.CHECKSUM), stages)
        assertEquals("existing", user.readText())
        assertEquals(listOf("root"), linux.list()!!.toList())
    }

    @Test fun realOfflineInstallationRebuildsRunsAndRemovesOnlyManagedFiles() {
        val packages = System.getenv("KHATKIT_MOON_PACKAGES")
        val lib = System.getenv("KHATKIT_NATIVE_LIB")
        assumeNotNull(packages, lib)
        System.load(requireNotNull(lib))
        val linux = temp.newFolder("linux")
        val manager = WorkspaceMoonBit(linux)
        val stages = mutableListOf<MoonBitStage>()
        val release = MoonBitPackage.AMD64
        val inputs = listOf("core.tar.gz", "x86.tar.gz").map { { File(packages, it).inputStream() } }
        manager.install(release, inputs, RootfsInstaller(WorkspaceManager(temp.root)), stages::add) { home ->
            verifyMoonInstallation(home, release, stages::add) { command ->
                val process = ProcessBuilder("/bin/bash", "-c", command.replace("/${home.name}", home.absolutePath))
                    .directory(linux).redirectErrorStream(true).start()
                val output = process.inputStream.bufferedReader().readText()
                assertEquals(output, 0, process.waitFor())
                WorkspaceCommandResult(0, output, "")
            }
        }
        assertEquals(MoonBitStage.entries.toList(), stages)
        val current = requireNotNull(manager.installation())
        assertTrue(current.enabled)
        manager.setEnabled(current, false) { error("disable must not execute binaries") }
        val disabled = current.copy(enabled = false)
        assertEquals(disabled, manager.installation())
        assertThrows(IllegalStateException::class.java) { manager.setEnabled(disabled, true) { error("probe failed") } }
        assertEquals(disabled, manager.installation())
        assertThrows(IllegalStateException::class.java) { manager.uninstall(current) }
        manager.uninstall(disabled)
        assertNull(manager.installation())
        assertTrue(linux.list()!!.isEmpty())
    }
}
