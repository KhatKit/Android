package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.app.core.data.ai.AgentToolRegistry
import heizige.kk.khatkit.app.core.data.ai.needsCatalogueRefresh
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.automation.ApprovalCategory
import heizige.kk.khatkit.app.core.data.automation.ApprovalPolicy
import heizige.kk.khatkit.app.feature.automation.helper.approvalDecision
import heizige.kk.khatkit.bridge.BridgeContext
import heizige.kk.khatkit.bridge.ApprovalGate
import heizige.kk.khatkit.bridge.SystemBridge
import heizige.kk.khatkit.bridge.impl.RootCheck
import heizige.kk.khatkit.bridge.impl.RootStatus
import heizige.kk.khatkit.card.CardManifest
import heizige.kk.khatkit.engine.EngineKind
import heizige.kk.khatkit.hub.LoadedCard
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class AgentDeviceToolsTest {
    @Test fun runtimeToolDiscardsStaleResultsAndRequiresFreshCatalogueAfterRegrant() = runBlocking {
        var revision = "before"
        var enabled = true
        var inspections = 0
        val report = buildJsonObject { put("linux_workspace", "ready") }
        fun tool() = runtimeStatusTool({ revision }, { enabled }) {
            inspections++
            if (inspections == 1) revision = "regranted"
            report
        }
        val old = requireNotNull(tool())
        val revoked = listOf(UIMessagePart.Text(deviceError("PERMISSION_REVOKED").toString()))
        val args = JsonObject(emptyMap())
        assertEquals(revoked, old.execute(args))
        assertEquals(revoked, old.execute(args))
        assertEquals(1, inspections)
        assertTrue(UIMessagePart.Tool("status", old.name, "{}", output = revoked).needsCatalogueRefresh())
        val fresh = requireNotNull(tool())
        assertEquals(listOf(UIMessagePart.Text(report.toString())), fresh.execute(args))
        enabled = false
        assertNull(tool())
        assertEquals(revoked, fresh.execute(args))
        assertEquals(2, inspections)
    }

    @Test fun revocationDuringReadDiscardsResultEvenIfReenabledBeforeScriptReturns() {
        var revision = "one"
        var granted = true
        val scope = DeviceReadScope({ revision }) { granted }
        val bridge = ScriptDeviceInfo(setOf("battery")) {
            scope.read {
                revision = "replaced"
                mapOf("battery" to 42)
            }
        }
        assertEquals(deviceError("PERMISSION_REVOKED"), bridge.info("battery"))
        assertFalse(scope.valid())
        assertEquals(deviceError("PERMISSION_REVOKED"), scope.read { error("must not read") })
        val fresh = DeviceReadScope({ revision }) { granted }
        assertEquals(42, fresh.read { 42 })
        granted = false
        assertFalse(fresh.valid())
        assertEquals(deviceError("PERMISSION_REVOKED"), fresh.read { error("must not read") })
    }

    @Test fun approvalFollowsExecutableAndEffectiveCommandBackendNotJustName() {
        fun scope(shizuku: Boolean) = DeviceCardScope({ setOf(DeviceGrant.ROOT, DeviceGrant.SHIZUKU) },
            { it == "root" || shizuku }) { false }
        val original = scope(true)
        val changed = scope(false)
        val manifest = CardManifest("test", engine = "command")
        val command = LoadedCard(manifest, File("unused"), "test", EngineKind.COMMAND)
        assertNotEquals(original.cardTarget(command), changed.cardTarget(command))
        val pinned = command.copy(manifest = manifest.copy(requires = CardManifest.Requires(bridges = listOf("root"))))
        assertEquals(original.cardTarget(pinned), changed.cardTarget(pinned))
        for (replacement in listOf(command.copy(scriptText = "replacement"),
            command.copy(manifest = manifest.copy(version = "2.0.0")), pinned,
            command.copy(engineKind = EngineKind.JS), command.copy(wasmBytes = byteArrayOf(1)),
            command.copy(wasmManifestJson = "{}"))) {
            assertNotEquals(original.cardTarget(command), original.cardTarget(replacement))
        }
    }

    @Test fun flowApprovalTracksOnlyReferencedCardsAndDetectsPreviouslyUnavailableSteps() {
        val scope = DeviceCardScope({ emptySet() }, { false }) { false }
        val args = buildJsonObject { put("steps", """[{"card":"khatkit__first"},{"card":"second"}]""") }
        fun spec(name: String, script: String = "original") = AiCardSpec(name, null,
            LoadedCard(CardManifest(name), File("unused"), script, EngineKind.JS))
        fun target(vararg cards: AiCardSpec) = scope.flowTarget(args, cards.associateBy { it.name }, Json)
        val bound = target(spec("first"), spec("second"))
        assertEquals(bound, target(spec("second"), spec("first"), spec("extra")))
        assertNotEquals(bound, target(spec("first", "edited"), spec("second")))
        assertNotEquals(bound, target(spec("first")))
    }

    @Test fun appLaunchBoundToInstalledTargetBeforeAndAfterApproval() {
        val args = buildJsonObject { put("action", "launch"); put("target", "test.app") }
        val identity = "test.app:1:2:test.app.Main"
        val review = launchReview(args, identity)
        assertTrue(launchApproved(review, identity, false))
        assertFalse(launchApproved(review, "$identity.changed", false))
        assertFalse(launchApproved(review, null, false))
        assertFalse(launchApproved(args, identity, false))
        assertFalse(review.toString().contains("test.app.Main"))
        assertTrue(launchApproved(args, identity, true))
    }

    @Test fun cardActionsCheckTheActualPackageRejectChangedTargetsAndDoNotLeakShareText() {
        val calls = mutableListOf<String>()
        val prompts = mutableListOf<String>()
        val delegate = java.lang.reflect.Proxy.newProxyInstance(SystemBridge::class.java.classLoader,
            arrayOf(SystemBridge::class.java)) { _, method, _ -> calls += method.name; true } as SystemBridge
        var identity = "test.app:1:2:test.app.Main"
        var allow = true
        var afterReview = {}
        val gate = ApprovalGate { _, detail, category ->
            assertEquals(ApprovalCategory.APP_MANAGE.id, category)
            prompts += detail
            afterReview()
            true
        }
        val scoped = CardAppActions(delegate, gate, { allow }, { identity }, "test")
        assertFalse(scoped.launchApp("test.app", "other.Activity"))
        assertFalse(scoped.openUrl("file:///somewhere"))
        assertTrue(prompts.isEmpty())
        assertTrue(scoped.launchApp("test.app"))
        assertTrue(prompts.single().contains("test.app"))
        afterReview = { identity += ".new" }
        assertFalse(scoped.launchApp("test.app"))
        assertTrue(scoped.openUrl("https://example.org/private?token=secret"))
        assertTrue(prompts.last().contains("example.org"))
        afterReview = { allow = false }
        assertFalse(scoped.share("secret"))
        assertTrue(prompts.none { it.contains("secret") })
        assertEquals(listOf("launchApp", "openUrl"), calls)
    }

    @Test fun isolatedApprovalsDoNotReadGlobalOrRememberedGrants() {
        for (policy in ApprovalPolicy.entries) {
            val answer = approvalDecision(policy, true) { error("must not read ambient approval") }
            if (policy == ApprovalPolicy.DENY) assertEquals(false, answer) else assertNull(answer)
        }
        assertEquals(true, approvalDecision(ApprovalPolicy.ALWAYS_ASK, false) { true })
        assertNull(approvalDecision(ApprovalPolicy.ALWAYS_ASK, false) { false })
        assertEquals(false, approvalDecision(ApprovalPolicy.DENY, false) { true })
    }

    @Test fun continuationNeverOverridesExplicitRefusalOrUncertainOutcome() {
        fun stop(code: String) = mustStopFlow(code)
        val wrapped = heizige.kk.khatkit.engine.EngineResult.Ok(mapOf("ok" to false, "code" to "USER_DENIED"))
        assertTrue(stop(wrapped.flowFailure()!!.code))
        assertNull(heizige.kk.khatkit.engine.EngineResult.Ok(mapOf("ok" to true)).flowFailure())
        for (code in listOf("CARD_DENIED", "APPROVAL_EXPIRED", "PERMISSION_REVOKED", "CARD_CALL_DISABLED",
            "EXECUTION_TIMEOUT", "USE_DIRECT_TOOL_FOR_APPROVAL", "CARD_CANCELLED")) assertTrue(code, stop(code))
        assertFalse(stop("INVALID_INPUT"))
        assertFalse(mustStopCardTask("USE_DIRECT_TOOL_FOR_APPROVAL"))
        assertTrue(mustStopCardTask("USER_DENIED"))
    }

    @Test fun onlyAnExplicitExactLauncherExceptionCanSkipReview() {
        val launch = buildJsonObject { put("action", "launch"); put("target", "test.app") }
        val identity = "test.app:1:2:test.app.Main"
        fun matches(args: JsonObject = launch, current: String? = identity, enabled: Boolean = true,
                    policy: ApprovalPolicy = ApprovalPolicy.ALLOW) =
            launchExceptionMatches(args, identity, current, policy, enabled)
        assertTrue(matches())
        assertFalse(matches(current = null))
        assertFalse(matches(current = "test.app:1:3:test.app.Main"))
        assertFalse(matches(enabled = false))
        assertFalse(matches(policy = ApprovalPolicy.ALWAYS_ASK))
        assertFalse(matches(policy = ApprovalPolicy.DENY))
        assertFalse(matches(JsonObject(launch + ("target" to JsonPrimitive("test.app.other")))))
        assertFalse(matches(JsonObject(launch + ("action" to JsonPrimitive("find")))))
        assertFalse(matches(JsonObject(launch + ("activity" to JsonPrimitive("other")))))
    }

    @Test fun serviceStateDoesNotImplyAssistantPermission() {
        val ready = serviceReport(true, "granted", false)
        assertEquals("ready", ready.string("status"))
        assertEquals(JsonPrimitive(false), ready["assistant_enabled"])
        val disconnected = serviceReport(false, "granted", true)
        assertEquals("unavailable", disconnected.string("status"))
        assertEquals("granted", disconnected.string("authorization"))
        assertEquals("unknown", serviceReport(true, "unknown", true).string("status"))
        assertEquals("not_granted", serviceReport(true, "not_granted", true).string("status"))
    }

    @Test fun appRootDoesNotGrantAssistantRoot() {
        val ready = RootCheck(RootStatus.READY, 123)
        val disabled = rootReport(false, ready, true)
        assertEquals("disabled", disabled.string("verification"))
        assertFalse("last_check_ms" in disabled)
        val report = rootReport(true, ready, false)
        assertEquals("ready", report.string("verification"))
        assertEquals(JsonPrimitive(false), report["assistant_enabled"])
        assertEquals(JsonPrimitive(true), report["approval_required"])
        assertEquals("unknown", rootReport(true, RootCheck(RootStatus.UNKNOWN), true).string("verification"))
    }

    @Test fun approvalBoundariesAndRevocation() {
        var grants = setOf(DeviceGrant.ROOT, DeviceGrant.INFO)
        var deny = false
        val scope = DeviceCardScope({ grants }, { true }) { deny && it == ApprovalCategory.SHELL_ROOT }
        val manifest = CardManifest("test", requires = CardManifest.Requires(bridges = listOf("root")))
        val context = BridgeContext("test", "js", 0, permissions = mapOf("root.shell" to "allow"),
            methodAllowed = scope::methodAllowed)
        assertTrue(manifest.needsDeviceReview())
        assertTrue(scope.accepts(manifest))
        assertEquals("allow", context.policy("root.shell"))
        assertEquals("deny", context.policy("system.launchApp"))
        assertEquals(setOf("screen_state", "unlock"), scope.hostActions(false))
        deny = true
        assertFalse(scope.accepts(manifest))
        assertEquals("POLICY_DENIED", scope.issue(manifest))
        assertEquals("deny", context.policy("root.shell"))
        deny = false
        grants = setOf(DeviceGrant.SHIZUKU)
        assertFalse(scope.accepts(manifest))
        assertEquals("PERMISSION_REVOKED", scope.issue(manifest))
        assertFalse(scope.allowed("shizuku"))
        assertEquals("deny", context.policy("root.shell"))
        assertTrue(scope.hostActions(true).isEmpty())
    }

    @Test fun cardSearchExplainsOnlyAuthorizedBackendState() {
        val scope = DeviceCardScope({ setOf(DeviceGrant.ROOT, DeviceGrant.ACCESSIBILITY) }, { false }) { false }
        fun issue(bridge: String) = scope.issue(CardManifest("test", requires = CardManifest.Requires(bridges = listOf(bridge))))
        assertEquals("CAPABILITY_DISABLED", issue("shizuku"))
        assertEquals("ROOT_CHECK_REQUIRED", issue("root"))
        assertEquals("ACCESSIBILITY_DISCONNECTED", issue("accessibility"))
        assertNull(issue("time"))
    }

    @Test fun noAccessibilityNeededForScreenState() {
        val scope = DeviceCardScope({ AgentDevicePolicy.PERSONAL_DEFAULTS }, { false }) { false }
        assertEquals(setOf("screen_state"), scope.hostActions(false))
        assertFalse(scope.accepts(CardManifest("test", engine = "command")))
        assertFalse(scope.accepts(CardManifest("test", privilege = "elevated")))
    }

    @Test fun scriptLanguageAndDeclaredFieldsAreIndependentGrants() {
        val args = buildJsonObject {
            put("language", "lua")
            put("code", "return args.x")
        }
        val pure = scriptRequest(args)
        assertFalse(pure.allowed(true, emptySet()))
        assertTrue(pure.allowed(false, setOf(DeviceGrant.LUA)))
        val request = scriptRequest(JsonObject(args + ("capabilities" to JsonArray(listOf(JsonPrimitive("battery"))))))
        assertFalse(request.allowed(true, setOf(DeviceGrant.INFO, DeviceGrant.LUA)))
        assertTrue(request.allowed(false, setOf(DeviceGrant.INFO, DeviceGrant.SCRIPT_DEVICE, DeviceGrant.LUA)))
        val bridge = ScriptDeviceInfo(request.fields) { it }
        assertEquals("battery", bridge.info("battery"))
        assertEquals(mapOf("error" to "NOT_DECLARED"), bridge.info("storage"))
        for (invalid in listOf("language" to JsonPrimitive("shell"), "code" to JsonPrimitive("甲".repeat(22000)),
            "timeout_ms" to JsonPrimitive(120001), "capabilities" to JsonArray(listOf(JsonPrimitive("root"))))) {
            assertThrows(IllegalArgumentException::class.java) { scriptRequest(JsonObject(args + invalid)) }
        }
    }

    @Test fun searchBindsSchemaAndRevocationRemovesIt() = runBlocking {
        val script = agentTool("run_script", "script", confirm = true) { JsonNull }
        val info = agentTool("device_info", "info") { JsonNull }
        val registry = AgentToolRegistry(listOf(script, info))
        assertEquals(listOf("tool_search", "device_info"), registry.visible().map { it.name })
        registry.visible().first().execute(buildJsonObject { put("query", "运行脚本") })
        assertTrue(script in registry.visible())
        assertTrue(script.needsApproval(buildJsonObject {}))
        assertFalse(script in registry.rebind(listOf(info)).visible())
    }
}
