package heizige.kk.khatkit.app.feature.assistant.detail

import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.ai.tools.workspaceState
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.core.ui.components.permission.descriptionResource
import heizige.kk.khatkit.bridge.impl.RootBridgeImpl
import heizige.kk.khatkit.bridge.impl.RootStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class AssistantDeviceStatusTest {
    @Test fun shellRequiresExactReadyRecordAndBoundWorkspace() {
        val workspace = WorkspaceEntity("id", "test", "root", shellStatus = "READY", createdAt = 1, updatedAt = 1)
        assertEquals("unbound", workspaceState(false, null))
        assertEquals("missing", workspaceState(true, null))
        assertEquals("unknown", workspaceState(true, workspace.copy(shellStatus = "ready")))
        assertEquals("ready", workspaceState(true, workspace))
        assertEquals(R.string.workspace_detail_shell_ready, shellStatusResource(workspaceState(true, workspace)))
        val states = listOf("unbound", "missing", "disabled", "installing", "ready", "broken", "unknown")
        assertEquals(states.size, states.map(::shellStatusResource).distinct().size)
    }

    @Test fun luaCacheValidationAndLoadingAreDifferentStates() {
        val states = listOf("ready", "cached_verified", "cached_unverified", "not_installed",
            "abi_unsupported", "api_mismatch", "verification_failed", "unknown")
        assertEquals(states.size, states.map(::luaStatusResource).distinct().size)
        assertEquals(R.string.agent_runtime_loaded, luaStatusResource("ready"))
        assertEquals(R.string.agent_lua_verified, luaStatusResource("cached_verified"))
        assertEquals(R.string.setting_package_page_unknown, luaStatusResource("other"))
    }

    @Test fun rootSwitchOffAndUnverifiedHaveDistinctLabelsFromRejectedAndReady() {
        assertEquals(R.string.agent_root_app_off, RootBridgeImpl.passive(false).status.descriptionResource())
        assertEquals(R.string.agent_root_notice, RootStatus.UNKNOWN.descriptionResource())
        assertEquals(R.string.agent_root_denied, RootStatus.NOT_GRANTED.descriptionResource())
        assertEquals(R.string.agent_root_ready, RootStatus.READY.descriptionResource())
        assertEquals(R.string.agent_root_stale, RootStatus.STALE.descriptionResource())
        assertEquals(RootStatus.entries.size, RootStatus.entries.map { it.descriptionResource() }.distinct().size)
    }

    @Test fun offlineShizukuNeverDisplaysPreviousAuthorizationAsReady() {
        assertEquals(R.string.agent_service_offline, shizukuStatusResource(false, "granted"))
        assertEquals(R.string.agent_service_granted, shizukuStatusResource(true, "granted"))
        assertEquals(R.string.agent_service_not_granted, shizukuStatusResource(true, "not_granted"))
        assertEquals(R.string.agent_service_unknown, shizukuStatusResource(true, "unknown"))
    }
}
