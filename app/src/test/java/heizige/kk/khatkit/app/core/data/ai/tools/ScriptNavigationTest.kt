package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.feature.chat.data.AgentCall
import heizige.kk.khatkit.app.feature.chat.data.AgentEvidence
import heizige.kk.khatkit.app.feature.chat.helper.blocksAgentRetry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ScriptNavigationTest {
    private val home = buildJsonObject { put("device_action", "home") }
    private val back = buildJsonObject { put("device_action", "back") }

    @Test fun exactOneShotApprovalRequiredAfterSuccessfulExecution() = runBlocking {
        val actions = mutableListOf<String>()
        var problem: String? = null
        val nav = ScriptNavigation({ problem }, actions::add)
        suspend fun code(output: JsonObject) = nav.dispatch("run_script", home, output).string("code")
        assertEquals("APPROVAL_EXPIRED", code(home))
        withContext(ScriptActionApproval("run_script", home)) {
            assertEquals("APPROVAL_EXPIRED", nav.dispatch("wasm_run", home, home).string("code"))
            assertEquals("APPROVAL_EXPIRED", nav.dispatch("run_script", back, back).string("code"))
            assertEquals("DEVICE_ACTION_MISMATCH", code(back))
            assertEquals("APPROVAL_EXPIRED", code(home))
        }
        for (issue in listOf("PERMISSION_REVOKED", "POLICY_DENIED", "ACCESSIBILITY_DISCONNECTED")) {
            problem = issue
            withContext(ScriptActionApproval("run_script", home)) { assertEquals(issue, code(home)) }
        }
        assertTrue(actions.isEmpty())
        problem = null
        withContext(ScriptActionApproval("run_script", home)) {
            assertNull(code(home))
            assertEquals("APPROVAL_EXPIRED", code(home))
        }
        assertEquals(listOf("home"), actions)
    }

    @Test fun bothScriptLanguagesProduceUnverifiedReceipts() = runBlocking {
        val actions = mutableListOf<String>()
        val nav = ScriptNavigation({ null }, actions::add)
        for ((language, code) in mapOf(
            "javascript" to "return {device_action:'home'};",
            "lua" to "return {device_action='home'}",
        )) {
            val args = JsonObject(home + mapOf("code" to JsonPrimitive(code), "language" to JsonPrimitive(language)))
            withContext(ScriptActionApproval("run_script", args)) {
                val result = nav.dispatch("run_script", args, home)
                assertEquals("accepted_not_verified", result.string("status"))
            }
        }
        assertEquals(listOf("home", "home"), actions)
    }

    @Test fun wasmActionRequiresMatchingManifestReviewAndExpectedValue() {
        val manifest = MoonBitTemplate.manifest.dropLast(1) + ""","device_action":"home"}"""
        val args = JsonObject(home + mapOf("input" to buildJsonObject {}, "expected" to home))
        val device = WasmDeviceInputs({ "v1" }, { false }, ScriptNavigation({ null }, { true })) { error("no read") }
        assertEquals("home", wasmDeclaration(manifest).action)
        assertThrows(IllegalArgumentException::class.java) { wasmDeclaration(manifest.replace("home", "shell")) }
        assertThrows(IllegalArgumentException::class.java) { wasmDeclaration(manifest.replace("\"home\"", "\"back\",\"device_action\":\"home\"")) }
        assertEquals(home, withWasmInputs(manifest, args, device) { home })
        for (invalid in listOf(JsonObject(args - "device_action"), JsonObject(args + back),
            JsonObject(args + ("expected" to back)))) {
            assertEquals("DEVICE_ACTION_MISMATCH",
                withWasmInputs(manifest, invalid, device) { error("must not execute") }.string("code"))
        }
        assertFalse("device_action" in scriptProperties(listOf("lua"), true))
        assertTrue("device_action" in scriptProperties(listOf("lua"), false, true))
    }

    @Test fun deniedNavigationCannotBeReissuedThroughAnotherRuntime() {
        val calls = listOf(AgentCall("a", "run_script", home.toString(), failed = true,
            evidence = AgentEvidence("denied", "device", outcome = "denied")))
        assertTrue(calls.blocksAgentRetry(UIMessagePart.Tool("b", "device_action", """{"action":"home"}""")))
        assertTrue(calls.blocksAgentRetry(UIMessagePart.Tool("c", "wasm_run", home.toString())))
        assertFalse(calls.blocksAgentRetry(UIMessagePart.Tool("d", "device_action", """{"action":"screen_state"}""")))
    }
}
