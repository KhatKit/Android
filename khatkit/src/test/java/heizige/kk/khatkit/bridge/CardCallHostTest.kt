package heizige.kk.khatkit.bridge

import heizige.kk.khatkit.card.CardManifest
import heizige.kk.khatkit.card.CardValidator
import heizige.kk.khatkit.engine.EngineKind
import heizige.kk.khatkit.engine.EngineResult
import heizige.kk.khatkit.exec.CardRunContext
import heizige.kk.khatkit.exec.CardRunManager
import heizige.kk.khatkit.hub.LoadedCard
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.asContextElement
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CardCallHostTest {
    @Test fun refusedNestedOperationStopsDescendantsAndCannotBeAskedAgain() {
        var active = true
        val parent = CardCallScope(null, { active }, {}, approvedTool = "khatkit__parent")
        val child = parent.restrict(null)
        assertEquals(null, child.approvedTool)
        var asked = 0
        val gate = child.guard("child") { _, _, _ -> asked++; active = false; true }
        assertFalse(gate.request("title", "detail", "file_delete"))
        active = true
        assertFalse(gate.request("title", "detail", "file_delete"))
        assertEquals(1, asked)
        assertTrue(parent.stopped)
        assertFalse(parent.allowsCard("parent"))
        assertEquals(false, child.methodAllowed?.invoke("fs.delete"))
    }

    @Test fun callerScopeCannotExpandAfterDispatchOrAcrossDescendants() = inRun {
        val chat = kotlin.uuid.Uuid.random()
        var permitted = false
        var revokeOnLookup = false
        var lookups = 0
        val runs = mutableListOf<String>()
        val parent = card("parent", targets = listOf("child"))
        val child = card("child", callers = listOf("parent"))
        val host = CardCallHost({
            lookups++
            if (revokeOnLookup) permitted = false
            child
        }) { _, _, _, next, _ ->
            val scope = requireNotNull(next.scope)
            assertEquals(chat, scope.conversationId)
            assertEquals(false, scope.methodAllowed?.invoke("root.shell"))
            assertEquals(false, scope.methodAllowed?.invoke("system.launchApp"))
            assertEquals(false, scope.allowsCard("other"))
            scope.recordRun("child-run")
            EngineResult.Ok(emptyMap())
        }
        fun dispatch(): CardCallBridge {
            val origin = CardCallScope(chat, { permitted && it == "child" }, { runs += it }) { it != "root.shell" }
            val chain = CardCallChain.root("parent", origin.restrict { it != "system.launchApp" })
            return host.bind(parent.manifest, context("parent"), chain)
        }
        val bridge = dispatch()
        assertEquals("CARD_CALL_DISABLED", bridge.code("child"))
        assertEquals(0, lookups)
        permitted = true
        revokeOnLookup = true
        assertEquals("CARD_CALL_DISABLED", bridge.code("child"))
        assertEquals(0, lookups)
        val revoked = dispatch()
        assertEquals("CARD_CALL_DISABLED", revoked.code("child"))
        assertEquals(1, lookups)
        assertTrue(runs.isEmpty())
        permitted = true
        revokeOnLookup = false
        assertEquals("CARD_CALL_DISABLED", revoked.code("child"))
        assertEquals(true, dispatch().call("child", null)["ok"])
        assertEquals(listOf("child-run"), runs)
    }

    @Test fun ignoredGrandchildFailureStopsParentAndSiblingsWithOriginalCode() = inRun {
        val parent = card("parent", targets = listOf("child"))
        val child = card("child", targets = listOf("leaf"), callers = listOf("parent"))
        val leaf = card("leaf", callers = listOf("child"))
        for ((code, response) in listOf(
            "USER_DENIED" to EngineResult.Err("USER_DENIED", "private"),
            "PERMISSION_REVOKED" to EngineResult.Ok(mapOf("ok" to false, "code" to "PERMISSION_REVOKED")),
            "UI_CONTEXT_EXPIRED" to EngineResult.Ok(mapOf("ui_pending" to true)),
        )) {
            val scope = CardCallScope(null, { true }, {})
            var runs = 0
            lateinit var host: CardCallHost
            host = CardCallHost({ if (it == "child") child else leaf }) { target, _, _, next, _ ->
                runs++
                if (target == leaf) response else {
                    host.bind(child.manifest, context("child"), next).call("leaf", null)
                    EngineResult.Ok(mapOf("ok" to true))
                }
            }
            val bridge = host.bind(parent.manifest, context("parent"), CardCallChain.root("parent", scope.restrict(null)))
            assertEquals(code, bridge.code("child"))
            assertFalse(scope.guard("parent") { _, _, _ -> error("cannot ask again") }.request("", "", ""))
            assertEquals(code, bridge.code("child"))
            assertEquals(code, scope.stopFailure?.code)
            assertFalse(scope.stopFailure!!.message.contains("private"))
            assertEquals(2, runs)
        }
    }

    @Test fun expiredAndSuspendedChildCallsStopTheWholeChatInvocation() = inRun {
        val parent = card("parent", targets = listOf("child"))
        val child = card("child", callers = listOf("parent"))
        var runs = 0
        val host = CardCallHost({ child }) { _, _, _, _, _ -> runs++; awaitCancellation() }
        for (expired in listOf(true, false)) {
            val scope = CardCallScope(null, { true }, {})
            val deadline = if (expired) 1L else System.currentTimeMillis() + 500L
            val bridge = host.bind(parent.manifest, context("parent").copy(deadlineAt = deadline),
                CardCallChain.root("parent", scope.restrict(null)))
            assertEquals("CARD_CALL_TIMEOUT", bridge.code("child"))
            assertEquals("CARD_CALL_TIMEOUT", scope.stopFailure?.code)
            assertFalse(scope.allowsCard("parent"))
            assertEquals(if (expired) 0 else 1, runs)
        }
    }

    @Test fun recoverableErrorsAndUnscopedCallsDoNotLatch() = inRun {
        val parent = card("parent", targets = listOf("child"))
        val child = card("child", callers = listOf("parent"))
        val scope = CardCallScope(null, { true }, {})
        var response: EngineResult = EngineResult.Err("BAD_INPUT", "change input")
        val host = CardCallHost({ child }) { _, _, _, _, _ -> response }
        val bridge = host.bind(parent.manifest, context("parent"), CardCallChain.root("parent", scope))
        assertEquals("BAD_INPUT", bridge.code("child"))
        response = EngineResult.Ok(mapOf("code" to "TIMEOUT", "ok" to true))
        assertEquals(true, bridge.call("child", null)["ok"])
        assertFalse(scope.stopped)
        val local = host.bind(parent.manifest, context("parent"), null)
        response = EngineResult.Err("TIMEOUT", "timeout")
        assertEquals("TIMEOUT", local.code("child"))
        response = EngineResult.Ok(emptyMap())
        assertEquals(true, local.call("child", null)["ok"])
    }

    @Test
    fun childRunsWithOneComputePermitAndKeepsTheTrackedParent() = runBlocking {
        val child = card("child", callers = listOf("parent"))
        val parent = card("parent", targets = listOf("child"))
        val manager = CardRunManager(this, maxConcurrent = 1) { current, args ->
            EngineResult.Ok(args + ("card" to current.manifest.name))
        }
        val host = CardCallHost({ child }) { target, args, parentRun, _, _ ->
            assertEquals("parent-run-id", parentRun)
            manager.run(target, args)
        }
        val result = withTimeout(5_000) {
            manager.run(parent, emptyMap()) { current, _ ->
                val bridge = host.bind(current.manifest, BridgeContext("parent", "lua", 1,
                    interactionId = "parent-run-id"), null)
                EngineResult.Ok(bridge.call("child", mapOf("n" to 2, "__khatkit_trigger" to "AI")))
            }
        }
        assertEquals(mapOf("ok" to true, "value" to mapOf("n" to 2, "card" to "child")), result.getOrThrow())
    }

    @Test
    fun declinesUndeclaredMissingUnexportedAndPrivilegedEntries() = inRun {
        val parent = card("parent", targets = listOf("child"))
        var installed: LoadedCard? = null
        val bridge = CardCallHost({ installed }) { _, _, _, _, _ -> error("must not execute") }
            .bind(parent.manifest, context("parent"), null)
        assertEquals("CARD_CALL_NAME", bridge.code("../child"))
        assertEquals("CARD_CALL_NOT_DECLARED", bridge.code("other"))
        assertEquals("CARD_CALL_NOT_INSTALLED", bridge.code("child"))
        installed = card("child")
        assertEquals("CARD_CALL_NOT_EXPORTED", bridge.code("child"))
        for (forbidden in listOf("net", "crypto", "fs", "store", "root", "ui")) {
            installed = card("child", callers = listOf("parent"), bridges = listOf(forbidden))
            assertEquals("CARD_CALL_CAPABILITIES", bridge.code("child"))
        }
    }

    @Test
    fun rejectsCyclesAndSharesBudgetAcrossSiblingCalls() = inRun {
        val parent = card("parent", targets = listOf("child"), callers = listOf("child"))
        val child = card("child", targets = listOf("parent"), callers = listOf("parent"))
        lateinit var host: CardCallHost
        host = CardCallHost({ if (it == "child") child else parent }) { target, _, _, chain, _ ->
            EngineResult.Ok(host.bind(target.manifest, context("child"), chain).call("parent", null))
        }
        val bridge = host.bind(parent.manifest, context("parent"), null)
        repeat(12) {
            val actual = bridge.call("child", null)["value"] as Map<*, *>
            assertEquals("CARD_CALL_CYCLE", (actual["error"] as Map<*, *>)["code"])
        }
        assertEquals("CARD_CALL_LIMIT", bridge.code("child"))
        val depthThree = CardCallChain.root("first").descend("second")!!.descend("third")!!.descend("parent")!!
        assertEquals("CARD_CALL_DEPTH", host.bind(parent.manifest, context("parent"), depthThree).code("child"))
    }

    @Test
    fun cancellingParentStopsChildBeforeReusingPermit() = runBlocking {
        val child = card("child", callers = listOf("parent"))
        val parent = card("parent", targets = listOf("child"))
        val started = CompletableDeferred<Unit>()
        val stopped = CompletableDeferred<Unit>()
        val manager = CardRunManager(this, maxConcurrent = 1) { _, _ ->
            try {
                started.complete(Unit)
                awaitCancellation()
            } finally {
                stopped.complete(Unit)
            }
        }
        val host = CardCallHost({ child }) { target, args, _, _, _ -> manager.run(target, args) }
        withTimeout(5_000) {
            val running = async {
                manager.run(parent, emptyMap()) { current, _ ->
                    EngineResult.Ok(host.bind(current.manifest, context("parent"), null).call("child", null))
                }
            }
            started.await()
            running.cancelAndJoin()
            stopped.await()
            assertEquals(EngineResult.Ok(emptyMap()), manager.run(parent, emptyMap()) { _, _ -> EngineResult.Ok(emptyMap()) })
        }
    }

    @Test
    fun validatorRejectsIncompleteOrUnsafeDeclarations() {
        val parent = card("parent", targets = listOf("child")).manifest
        assertTrue(CardValidator.validate(parent).isEmpty())
        val invalid = parent.copy(requires = CardManifest.Requires())
        assertTrue(CardValidator.validate(invalid).any { it.code == "CARD_CALL_BRIDGE" })
        val child = card("child", callers = listOf("parent"), bridges = listOf("net")).manifest
        assertTrue(CardValidator.validate(child).any { it.code == "CARD_CALL_CAPABILITIES" })
    }

    private fun inRun(block: () -> Unit) = runBlocking {
        withContext(CardRunContext.current.asContextElement(CardRunContext(coroutineContext.job))) { block() }
    }

    private fun context(name: String) = BridgeContext(name, "lua", 1)

    private fun CardCallBridge.code(name: String) = (call(name, null)["error"] as? Map<*, *>)?.get("code")

    private fun card(name: String, targets: List<String> = emptyList(), callers: List<String> = emptyList(),
        bridges: List<String> = emptyList()): LoadedCard {
        val manifest = CardManifest(name = name, engine = "lua", entry = CardManifest.Entry(lua = "main.lua"),
            requires = CardManifest.Requires(bridges = bridges + if (targets.isEmpty()) emptyList() else listOf("card")),
            tags = CardManifest.Tags("data", "convert"),
            cardCalls = CardManifest.CardCalls(targets, callers))
        return LoadedCard(manifest, File("."), "", EngineKind.LUA)
    }
}
