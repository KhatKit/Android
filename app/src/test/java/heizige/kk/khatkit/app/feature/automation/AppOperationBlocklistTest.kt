package heizige.kk.khatkit.app.feature.automation

import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.net.Uri
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.feature.automation.helper.BackgroundAppSessionManager
import heizige.kk.khatkit.app.feature.record.helper.OperationRecordManager
import heizige.kk.khatkit.bridge.impl.AccessibilityBridgeHolder
import heizige.kk.khatkit.bridge.impl.AccessibilityBridgeImpl
import heizige.kk.khatkit.bridge.impl.AppOperationBlocklistRepository
import heizige.kk.khatkit.bridge.impl.SystemBridgeImpl
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class AppOperationBlocklistTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test
    fun recordingSkipsBlockedAppsAndResumesAfterRemoval() {
        val service = Robolectric.buildService(KhatKitAccessibilityService::class.java).create().get()
        AccessibilityBridgeHolder.attach(AccessibilityBridgeImpl(service))
        val settings = AppOperationBlocklistRepository(context)
        val click = AccessibilityEvent(AccessibilityEvent.TYPE_VIEW_CLICKED).apply {
            packageName = "com.example.bank"
            text.add("private")
        }
        try {
            assertTrue(OperationRecordManager.start(context))
            settings.setBlocked("com.example.bank", true)
            OperationRecordManager.onAccessibilityEvent(click)
            assertTrue(OperationRecordManager.state.value.steps.isEmpty())
            settings.setBlocked("com.example.bank", false)
            OperationRecordManager.onAccessibilityEvent(click)
            assertEquals(1, OperationRecordManager.state.value.steps.size)
        } finally {
            OperationRecordManager.discard(context)
            AccessibilityBridgeHolder.detach()
        }
    }

    @Test
    fun blockedBackgroundStartIsRejectedBeforeSetup() {
        AppOperationBlocklistRepository(context).setBlocked("com.example.bank", true)
        val result = BackgroundAppSessionManager.start(context, "com.example.bank") {
            error("No virtual display should be created")
        }
        assertEquals(context.getString(R.string.automation_app_blocked, "com.example.bank"), JSONObject(result).getString("error"))
    }

    @Test
    fun activeWindowIsProtectedEvenWhenTheForegroundEventIsStale() {
        val service = Robolectric.buildService(KhatKitAccessibilityService::class.java).create().get()
        val bridge = AccessibilityBridgeImpl(service)
        bridge.foregroundPackage = "com.example.other"
        shadowOf(service).setRootInActiveWindow(AccessibilityNodeInfo().apply {
            packageName = "com.example.bank"
            text = "private"
        })
        val settings = AppOperationBlocklistRepository(context)
        assertTrue(bridge.dumpWindow().isNotEmpty())
        settings.setBlocked("com.example.bank", true)
        assertTrue(bridge.dumpWindow().isEmpty())
        assertTrue(bridge.findNodes(mapOf("text" to "private")).isEmpty())
        assertFalse(bridge.tap(20f, 20f))
        assertFalse(bridge.globalAction("back"))
        assertEquals(context.getString(heizige.kk.khatkit.R.string.khatkit_accessibility_blocked), bridge.captureScreen())
        settings.setBlocked("com.example.bank", false)
        assertTrue(bridge.tap(20f, 20f))
    }

    @Test
    fun cardCannotOpenALinkResolvedToABlockedApp() {
        val url = "https://example.com/account"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        shadowOf(context.packageManager).addResolveInfoForIntent(intent, ResolveInfo().apply {
            isDefault = true
            activityInfo = ActivityInfo().apply {
                packageName = "com.example.bank"
                name = "com.example.bank.Main"
                applicationInfo = ApplicationInfo().apply { packageName = "com.example.bank" }
            }
        })
        assertEquals("com.example.bank", intent.resolveActivity(context.packageManager)?.packageName)
        AppOperationBlocklistRepository(context).setBlocked("com.example.bank", true)
        assertFalse(SystemBridgeImpl(context).openUrl(url))
    }

    @Test
    fun cardCannotStartAnExplicitActivityOfABlockedApp() {
        val bridge = SystemBridgeImpl(context)
        val settings = AppOperationBlocklistRepository(context)
        settings.setBlocked("com.example.bank", true)
        assertFalse(bridge.launchApp("com.example.bank", "com.example.bank.Main"))
        settings.setBlocked("com.example.bank", false)
        assertTrue(bridge.launchApp("com.example.bank", "com.example.bank.Main"))
    }

    @Test
    fun changesApplyToExistingAndNewClientsByExactPackage() {
        val settings = AppOperationBlocklistRepository(context)
        val client = AppOperationBlocklistRepository(context)
        assertFalse(client.isBlocked("com.example.bank"))
        settings.setBlocked("com.example.bank", true)
        assertTrue(client.isBlocked("com.example.bank"))
        assertTrue(AppOperationBlocklistRepository(context).isBlocked("com.example.bank"))
        assertFalse(client.isBlocked("com.example.bank.demo"))
        settings.setBlocked("com.example.bank", false)
        assertFalse(client.isBlocked("com.example.bank"))
    }
}
