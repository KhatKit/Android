package heizige.kk.khatkit.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardParserTest {
    @Test fun newCardsDefaultToWasm() {
        assertEquals("wasm", CardManifest(name = "new_card").engine)
        val card = CardParser.parse(
            """{"name":"new_card","abi_version":1,"entry":{"wasm":"card.wasm"}}""",
        ).getOrThrow()
        assertEquals("wasm", card.engine)
        assertTrue(card.isWasm)
        assertEquals(1, card.abiVersion)
    }

    @Test fun defaultEngineDoesNotInventAnAbiVersion() {
        val card = CardParser.parse("""{"name":"new_card"}""").getOrThrow()
        assertTrue(card.isWasm)
        assertNull(card.abiVersion)
    }

    @Test fun legacyPackagesWithOmittedEngineKeepTheirScriptSelection() {
        for (entry in listOf(
            """{"lua":"main.lua"}""",
            """{"js":"main.js"}""",
            """{"lua":"main.lua","js":"main.js"}""",
        )) {
            val card = CardParser.parse("""{"name":"legacy","entry":$entry}""").getOrThrow()
            assertEquals("auto", card.engine)
            assertFalse(card.isWasm)
            assertEquals(card, CardParser.parse(CardParser.serialize(card)).getOrThrow())
        }
    }

    @Test fun explicitlySelectedScriptEnginesRemainAvailable() {
        for (engine in listOf("lua", "js", "auto", "command")) {
            val card = CardParser.parse("""{"name":"optional","engine":"$engine"}""").getOrThrow()
            assertEquals(engine, card.engine)
            assertFalse(card.isWasm)
        }
    }

    @Test fun wasmDeclarationTakesPrecedenceOverLegacyScriptEntries() {
        val runtime = CardParser.parse(
            """{"name":"mixed","runtime":"wasm","abi_version":1,"entry":{"lua":"main.lua"}}""",
        ).getOrThrow()
        assertEquals("wasm", runtime.engine)
        assertTrue(runtime.isWasm)

        val entry = CardParser.parse(
            """{"name":"mixed","abi_version":1,"entry":{"wasm":"card.wasm","lua":"main.lua"}}""",
        ).getOrThrow()
        assertEquals("wasm", entry.engine)
        assertTrue(entry.isWasm)
    }

    @Test fun invalidAndNullEngineValuesAreNotReinterpretedAsLua() {
        assertTrue(CardParser.parse("""{"name":"invalid","engine":null}""").isFailure)
        val invalid = CardParser.parse(
            """{"name":"invalid","engine":"typo","entry":{"lua":"main.lua"}}""",
        ).getOrThrow()
        assertTrue(CardValidator.validate(invalid).any { it.code == "ENGINE_UNKNOWN" })
    }
}
