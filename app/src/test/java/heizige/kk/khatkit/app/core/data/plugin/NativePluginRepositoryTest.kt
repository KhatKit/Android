package heizige.kk.khatkit.app.core.data.plugin

import heizige.kk.khatkit.hub.HubItemSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NativePluginRepositoryTest {
    private val terminal = HubItemSummary(id = "4", name = "terminal", kind = "dependency", status = "approved", apiVersion = "2.0.0")

    @Test fun skipPreferredMarkerOnlyPlugin() {
        val old = terminal.copy(id = "3", apiVersion = null, preferred = true)
        assertEquals(listOf(terminal), nativePluginCatalog(listOf(old, terminal), emptyList()))
    }
    private val ssh = terminal.copy(
        id = "3", name = "remote-ssh", minAppVersion = "2.5.5",
        sha256 = "156ad1027e4ecdac5468bc25fb0646366e2df4d4a0dcda713a902488a183a9c5",
    )
    private val ocr = ssh.copy(
        id = "1", name = "ocr-mlkit",
        sha256 = "3e729a6cf1ba8925515c0a2a1bb1f6676da25d0800d4c1410a36e96a5e208321",
    )

    @Test fun betaCatalogRestoresOnlyKnownPlugins() {
        val catalog = nativePluginCatalog(listOf(terminal), listOf(terminal, ssh, ocr))
        assertEquals(listOf(NativePlugin.Terminal, NativePlugin.Ssh, NativePlugin.Ocr), catalog.map { NativePlugin.named(it.name) })
    }

    @Test fun rejectsUnrelatedRevokedOrChangedDependencies() {
        assertTrue(nativePluginCatalog(
            listOf(terminal.copy(name = "lua-runtime"), terminal.copy(kind = "card")),
            listOf(ssh.copy(sha256 = "changed"), ocr.copy(status = "revoked"), ssh.copy(minAppVersion = "3.0.0")),
        ).isEmpty())
    }

    @Test fun prefersCurrentReleaseOverLegacy() {
        val update = ssh.copy(id = "5", preferred = true, minAppVersion = null)
        assertEquals(listOf(update), nativePluginCatalog(listOf(ssh, update), listOf(ssh)))
    }
}
