package heizige.kk.khatkit.app.feature.assistant.detail

import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.permission.descriptionResource
import heizige.kk.khatkit.bridge.impl.RootBridgeImpl
import heizige.kk.khatkit.bridge.impl.RootStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class AssistantDeviceStatusTest {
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
