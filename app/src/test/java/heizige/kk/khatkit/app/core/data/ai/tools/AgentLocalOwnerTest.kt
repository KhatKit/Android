package heizige.kk.khatkit.app.core.data.ai.tools

import android.app.Application
import android.content.Context
import kotlin.uuid.Uuid
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class AgentLocalOwnerTest {
    private val app get() = RuntimeEnvironment.getApplication()

    @Test fun deletingAndReusingAnIdDoesNotExposeOldPrograms() = runBlocking {
        val id = Uuid.random()
        val policy = AgentDevicePolicy(app, id)
        policy.initialize(AgentOrigin.PERSONAL)
        assertEquals(AgentDevicePolicy.PERSONAL_DEFAULTS, policy.read())
        val owner = policy.localOwner()
        assertEquals(id.toString(), owner)
        val root = app.noBackupFilesDir.resolve("agent-local")
        val before = GeneratedCardRepository(root.resolve(owner))
        val js = LocalProgram("javascript", "return {value: args.x + 1};")
        val version = LocalVersion("increment", "1.0.0", "Increment x", js.language, js.digest)
        before.install(version, null, js)
        policy.save(setOf(DeviceGrant.APPS))
        policy.allowLaunch("test.app:1:2:test.app.Main")
        assertEquals(owner, policy.localOwner())
        val approved = policy.revision()
        policy.revoke()
        val reused = AgentDevicePolicy(app, id)
        reused.initialize(AgentOrigin.RESTRICTED)
        assertEquals(AgentOrigin.RETIRED, reused.origin())
        assertNotEquals(approved, reused.revision())
        assertNotEquals(owner, reused.localOwner())
        assertTrue(reused.read().isEmpty())
        assertNull(reused.launchException())
        assertTrue(GeneratedCardRepository(root.resolve(reused.localOwner())).list().isEmpty())
        assertEquals(js, before.resolve(version))
    }

    @Test fun restoreAlsoRevokesLocalRolesNotPresentInBackup() = runBlocking {
        val old = Uuid.random()
        val restored = Uuid.random()
        val incoming = Uuid.random()
        for (id in listOf(old, restored)) AgentDevicePolicy(app, id).save(setOf(DeviceGrant.INFO, DeviceGrant.LUA))
        AgentDevicePolicy.resetForRestore(app, setOf(restored, incoming))
        for (id in listOf(old, restored, incoming)) {
            val policy = AgentDevicePolicy(app, id)
            assertEquals(if (id == old) AgentOrigin.RETIRED else AgentOrigin.RESTORED, policy.origin())
            policy.decideLegacyAwareness(true)
            policy.initialize(AgentOrigin.BUILTIN)
            assertTrue(policy.configured)
            assertTrue(policy.read().isEmpty())
            assertNotEquals(id.toString(), policy.localOwner())
        }
    }

    @Test fun withdrawingFolderAlsoInvalidatesOutstandingApprovals() {
        val id = Uuid.random()
        val policy = AgentDevicePolicy(app, id)
        policy.initialize(AgentOrigin.RESTRICTED)
        val previous = policy.revision()
        app.getSharedPreferences("agent_device_policy", Context.MODE_PRIVATE).edit()
            .putString("tree:$id", "content://com.android.externalstorage.documents/tree/primary%3ATest")
            .putString("tree:$id:token", "test").apply()
        AgentFolder(app, id).revoke()
        assertNotEquals(previous, policy.revision())
        assertNull(AgentFolder(app, id).grant())
    }

    @Test fun onlyNewLocalAndBuiltinRolesStartWithMinimalGrants() {
        for (source in listOf(AgentOrigin.PERSONAL, AgentOrigin.BUILTIN, AgentOrigin.RESTRICTED)) {
            val id = Uuid.random()
            val policy = AgentDevicePolicy(app, id)
            policy.initialize(source)
            val reopened = AgentDevicePolicy(app, id)
            reopened.initialize(AgentOrigin.RESTRICTED)
            assertEquals(source, reopened.origin())
            assertEquals(if (source == AgentOrigin.RESTRICTED) emptySet() else
                setOf(DeviceGrant.INFO, DeviceGrant.AWARENESS), reopened.read())
            reopened.save(emptySet())
            policy.initialize(AgentOrigin.PERSONAL)
            policy.decideLegacyAwareness(true)
            assertTrue(policy.read().isEmpty())
            assertEquals(source, policy.origin())
        }
    }

    @Test fun legacyDecisionIsOnceOnlyAndDoesNotInventProvenance() {
        for (allow in listOf(false, true)) {
            val id = Uuid.random()
            val policy = AgentDevicePolicy(app, id)
            assertFalse(policy.configured)
            assertTrue(policy.read().isEmpty())
            policy.decideLegacyAwareness(allow)
            val reopened = AgentDevicePolicy(app, id)
            assertTrue(reopened.configured)
            reopened.decideLegacyAwareness(!allow)
            assertEquals(AgentOrigin.UNKNOWN, reopened.origin())
            assertEquals(if (allow) AgentDevicePolicy.PERSONAL_DEFAULTS else emptySet(), reopened.read())
        }
        val prior = AgentDevicePolicy(app, Uuid.random())
        prior.save(setOf(DeviceGrant.LUA))
        prior.decideLegacyAwareness(true)
        assertEquals(setOf(DeviceGrant.LUA), prior.read())
        assertEquals(AgentOrigin.UNKNOWN, prior.origin())
    }
}
