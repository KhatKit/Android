package heizige.kk.khatkit.app.core.data.repository

import android.app.Application
import androidx.room.Room
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.AppScope
import heizige.kk.khatkit.app.core.data.ai.tools.withProjectAutonomy
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.data.db.AppDatabase
import heizige.kk.khatkit.workspace.RootfsInstaller
import heizige.kk.khatkit.workspace.WorkspaceCommandFailure
import heizige.kk.khatkit.workspace.WorkspaceCommandResult
import heizige.kk.khatkit.workspace.WorkspaceManager
import heizige.kk.khatkit.workspace.WorkspaceShellContext
import heizige.kk.khatkit.workspace.WorkspaceShellRunner
import io.pebbletemplates.pebble.PebbleEngine
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class LinuxSetupTest {
    @get:Rule val temp = TemporaryFolder()
    private val good = WorkspaceCommandResult(0, "KHATKIT_LINUX_READY\n", "")

    @Test fun onlyPinnedImagesAndAnUnambiguousProbeCanEnableShell() {
        assertNull(LinuxImage.forAbi("armeabi-v7a"))
        assertNull(LinuxImage.forAbi(null))
        for ((abi, arch) in mapOf("arm64-v8a" to "arm64", "x86_64" to "amd64")) {
            val image = checkNotNull(LinuxImage.forAbi(abi))
            assertTrue(image.url.endsWith("24.04.3-base-$arch.tar.gz"))
            assertTrue(image.sha256.matches(Regex("[a-f0-9]{64}")))
        }
        assertTrue(good.passedLinuxProbe())
        for (bad in listOf(good.copy(exitCode = 1), good.copy(stdout = ""), good.copy(timedOut = true),
            good.copy(truncated = true), good.copy(failure = WorkspaceCommandFailure.PROOT_MISSING))) {
            assertFalse(bad.passedLinuxProbe())
        }
    }

    @Test fun regrantCannotReleaseOldCommandsAfterLockWaitOrVerification() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val scope = AppScope()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val runner = object : WorkspaceShellRunner {
                override fun execute(context: WorkspaceShellContext): WorkspaceCommandResult =
                    error("stale command reached runner")
            }
            val manager = WorkspaceManager(temp.newFolder(), shellRunner = runner)
            val settings = SettingsRepository(context, scope) { PebbleEngine.Builder().build() }
            val repo = WorkspaceRepository(db.workspaceDao(), manager, RootfsInstaller(manager), settings)
            val project = repo.create("Test").copy(shellStatus = "READY")
            db.workspaceDao().upsert(project)
            val args = JsonObject(emptyMap())
            var revision = 0
            var preparations = 0
            for (name in listOf("workspace_shell", "workspace_start_command")) {
                fun create() = Tool(name, "test", execute = {
                    if (name == "workspace_shell") repo.executeCommand(project.id, "true")
                    else repo.startCommand(project.id, "task", "true", beforeStart = {
                        preparations++
                        revision++
                    })
                    error("stale command was launched")
                }).withProjectAutonomy(project, { true }, { revision.toString() }) { project }
                val tool = create()
                val queued = repo.withProjectMutation(project.id) {
                    assertFalse(tool.needsApproval(args))
                    async(start = CoroutineStart.UNDISPATCHED) { tool.execute(args) }.also {
                        assertFalse(it.isCompleted)
                        revision++
                    }
                }
                assertTrue(tool.needsApproval(args))
                assertTrue((queued.await().single() as UIMessagePart.Text).text.contains("PROJECT_AUTHORIZATION_CHANGED"))
                assertEquals(0, preparations)
                if (name == "workspace_start_command") {
                    val result = create().execute(args).single() as UIMessagePart.Text
                    assertEquals(1, preparations)
                    assertTrue(result.text.contains("PROJECT_AUTHORIZATION_CHANGED"))
                }
            }
            assertNull(coroutineContext[WorkspaceCommandGuard])
        } finally {
            scope.cancel()
            db.close()
        }
    }

    @Test fun interruptedInstallRequiresSuccessfulExplicitRecheckAndPreservesFiles() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val scope = AppScope()
        val calls = mutableListOf<WorkspaceShellContext>()
        var result = good.copy(timedOut = true)
        val runner = object : WorkspaceShellRunner {
            override fun execute(context: WorkspaceShellContext): WorkspaceCommandResult {
                calls += context
                return result
            }
        }
        try {
            val manager = WorkspaceManager(temp.newFolder(), shellRunner = runner)
            val dao = db.workspaceDao()
            val settings = SettingsRepository(context, scope) { PebbleEngine.Builder().build() }
            val repo = WorkspaceRepository(dao, manager, RootfsInstaller(manager), settings)
            val original = repo.create("Linux")
            val shell = manager.linuxDir(original.root).resolve("bin/sh")
            shell.parentFile!!.mkdirs()
            shell.writeText("kept")
            dao.upsert(original.copy(shellStatus = "INSTALLING"))
            repo.checkIntegrity()
            val interrupted = checkNotNull(repo.getById(original.id))
            assertEquals("BROKEN", interrupted.shellStatus)
            assertTrue(calls.isEmpty())
            assertTrue(runCatching { repo.initializeLinux(interrupted) }.isFailure)
            assertEquals("kept", shell.readText())
            assertTrue(runCatching { repo.recheckLinux(interrupted) }.isFailure)
            assertEquals("BROKEN", repo.getById(original.id)?.shellStatus)
            repo.setShellCompatibilityMode(original.id, true)
            result = good
            assertTrue(runCatching { repo.recheckLinux(interrupted) }.isFailure)
            repo.recheckLinux(checkNotNull(repo.getById(original.id)))
            assertEquals(2, calls.size)
            assertTrue(calls.last().shellCompatibilityMode)
            assertEquals(LINUX_SETUP_PROBE, calls.last().command)
            assertEquals("READY", repo.getById(original.id)?.shellStatus)
            assertEquals("kept", shell.readText())
        } finally {
            scope.cancel()
            db.close()
        }
    }
}
