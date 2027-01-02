package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.bridge.impl.RootCheck
import heizige.kk.khatkit.bridge.impl.RootStatus
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class AgentCapabilityReportTest {
    private val report = buildJsonObject {
        put("platform", "Android")
        put("tool_calling", true)
        put("root", rootReport(true, RootCheck(RootStatus.READY, 12345L), false))
        put("selected_folder", "read_write_granted")
        put("overlay", false)
        put("notifications", false)
        put("shizuku_detail", serviceReport(false, "unknown", false))
        put("accessibility_detail", serviceReport(true, "granted", true))
        put("private_data", "never_include_me")
        putJsonObject("runtime") {
            put("js_engine", "available")
            put("lua", "cached_unverified")
            put("linux_workspace", "/private/workspace")
            put("model", "never_include_me")
        }
    }

    @Test fun promptSeparatesRootFromAssistantAndOmitsPrivateFields() {
        val prompt = environmentPrompt(report, supported = true, rootCheckAvailable = true)
        assertTrue("app=true check=ready assistant=false approval=required" in prompt)
        assertTrue("linux_workspace=unknown" in prompt)
        assertTrue("verify_root_access" in prompt)
        assertFalse("12345" in prompt || "private" in prompt || "never_include_me" in prompt)
        assertTrue(prompt.length < 1100)
        assertFalse("verify_root_access" in environmentPrompt(report, true, false))
    }

    @Test fun staleRootDetailsNeverBecomeLiveAccessOrLeakIntoAutomaticSummary() {
        val stale = RootCheck(RootStatus.READY, 12345L).copy(status = RootStatus.STALE)
        val detail = rootReport(true, stale, false)
        assertEquals(JsonPrimitive("stale"), detail["verification"])
        assertEquals(JsonPrimitive("ready"), detail["expired_result"])
        assertEquals(JsonPrimitive(12345L), detail["last_check_ms"])
        val disabled = rootReport(false, stale, false)
        assertFalse("expired_result" in disabled || "last_check_ms" in disabled)
        val snapshot = buildJsonObject { put("root", detail) }
        val prompt = environmentPrompt(snapshot, true, true)
        assertTrue("check=stale" in prompt && "history only" in prompt)
        assertFalse("12345" in prompt || "ready" in prompt)
        assertFalse("device_capabilities" in environmentPrompt(snapshot, false, true))
    }

    @Test fun modelWithoutToolsHasNoCallInstructions() {
        val prompt = environmentPrompt(report, false, true)
        assertTrue("tool_calling=false" in prompt)
        for (name in listOf("tool_search", "device_capabilities", "runtime_status", "verify_root_access")) {
            assertFalse(name in prompt)
        }
    }

    @Test fun detailReadsAreSeparateFromSummaryAndUnknownFieldsFailClosed() {
        assertEquals(setOf("root", "platform", "tool_calling"), report.capabilityDetail("root").keys)
        assertFalse("root" in report.capabilityDetail("runtime"))
        assertEquals(JsonPrimitive(false), report.capabilityDetail("permissions")["notifications"])
        assertEquals(JsonPrimitive("INVALID_FIELD"), report.capabilityDetail("private_data")["code"])
    }

    @Test fun missingComponentsDoNotAbortOtherStatusReadsOrSwallowCancellation() {
        assertNull(passiveStatus<String> { throw UnsatisfiedLinkError() })
        assertNull(passiveStatus<Boolean> { throw SecurityException() })
        assertEquals(false, passiveStatus { false })
        assertThrows(CancellationException::class.java) { passiveStatus<Unit> { throw CancellationException() } }
    }
}
