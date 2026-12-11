package heizige.kk.khatkit.engine

import heizige.kk.khatkit.bridge.BridgeRegistry
import heizige.kk.khatkit.card.CardManifest
import heizige.kk.khatkit.exec.CardExecutor
import heizige.kk.khatkit.exec.CommandRunner
import heizige.kk.khatkit.hub.LoadedCard
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeFalse
import org.junit.Test

/** Also run separately with only KHATKIT_NATIVE_LIB to exercise a fresh APK without Lua. */
class OptionalLuaExecutionTest {
    private fun luaCard() = LoadedCard(
        CardManifest("optional_lua", engine = "lua", entry = CardManifest.Entry(lua = "main.lua")),
        File("."), "return { ok = true }", EngineKind.LUA,
    )

    @Test fun missingRuntimeReturnsAnExplicitErrorWithoutTryingAnotherEngine() = runBlocking {
        assumeFalse(LuaRuntime.isAvailable)
        val result = CardExecutor(BridgeRegistry()).execute(luaCard(), emptyMap())
        assertEquals("LUA_RUNTIME_REQUIRED", (result as EngineResult.Err).code)
        val error = assertThrows(CardExecutionException::class.java) { EngineFactory.create(EngineKind.LUA) }
        assertEquals("LUA_RUNTIME_REQUIRED", error.code)
    }

    @Test fun luaCallsInstallerAndPreservesItsFailure() = runBlocking {
        assumeFalse(LuaRuntime.isAvailable)
        var installs = 0
        val expected = EngineResult.Err("LUA_RUNTIME_UNAVAILABLE", "offline")
        val executor = CardExecutor(BridgeRegistry(), ensureLuaRuntime = { installs++; expected })
        assertEquals(expected, executor.execute(luaCard(), emptyMap()))
        assertEquals(1, installs)
    }

    @Test fun commandCardsNeverInstallLua() = runBlocking {
        var installs = 0
        val executor = CardExecutor(
            BridgeRegistry(), CommandRunner { "done" },
            ensureLuaRuntime = { installs++; error("must not download Lua") },
        )
        val card = LoadedCard(
            CardManifest("command", engine = "command", command = "id"), File("."), "", EngineKind.COMMAND,
        )
        assertTrue(executor.execute(card, emptyMap()) is EngineResult.Ok)
        assertEquals(0, installs)
    }
}
