package heizige.kk.khatkit.engine

import heizige.kk.khatkit.card.CardManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineSelectionTest {
    @Test fun defaultEngineUsesWasmEvenWhenOptionalScriptsArePresent() {
        assertEquals(
            EngineKind.WASM,
            EngineFactory.resolve(CardManifest.DEFAULT_ENGINE, hasLua = true, hasJs = true),
        )
    }

    @Test fun explicitlySelectedLuaAndJsRemainAvailable() {
        assertEquals(EngineKind.LUA, EngineFactory.resolve("lua", hasLua = true, hasJs = true))
        assertEquals(EngineKind.JS, EngineFactory.resolve("js", hasLua = true, hasJs = true))
        assertEquals(EngineKind.COMMAND, EngineFactory.resolve("command", hasLua = false, hasJs = false))
    }

    @Test fun legacyAutoUsesDeclaredScriptEntriesAndKeepsJsPriority() {
        assertEquals(EngineKind.JS, EngineFactory.resolve("auto", hasLua = true, hasJs = true))
        assertEquals(EngineKind.JS, EngineFactory.resolve("auto", hasLua = false, hasJs = true))
        assertEquals(EngineKind.LUA, EngineFactory.resolve("auto", hasLua = true, hasJs = false))
    }

    @Test fun autoWithoutScriptEntriesDoesNotImplicitlySelectLua() {
        assertEquals(EngineKind.WASM, EngineFactory.resolve("auto", hasLua = false, hasJs = false))
    }

    @Test fun wasmRuntimeKeepsPrecedenceOverLegacyEngineMetadata() {
        assertEquals(
            EngineKind.WASM,
            EngineFactory.resolve("lua", hasLua = true, hasJs = false, runtime = "wasm"),
        )
    }

    @Test fun unknownEngineDoesNotSilentlyRunLua() {
        val error = runCatching {
            EngineFactory.resolve("typo", hasLua = true, hasJs = false)
        }.exceptionOrNull()
        assertTrue(error is CardExecutionException)
        assertEquals("ENGINE_UNKNOWN", (error as CardExecutionException).code)
    }
}
