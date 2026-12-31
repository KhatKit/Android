package heizige.kk.khatkit.bridge

import heizige.kk.khatkit.bridge.impl.MediaDownloadHandler
import heizige.kk.khatkit.card.CardManifest
import heizige.kk.khatkit.engine.EngineResult
import heizige.kk.khatkit.engine.ScriptEngine
import org.junit.Assert.*
import org.junit.Test

class MediaDependencyTest {
    private class Session(val version: String)
    private class Provider(val version: String) : CardBindable,
        MediaDownloadHandler by (MediaDownloadHandler { _, _, _, _, _, _, _ -> error("not called") }) {
        override fun bindCard(cardName: String): Any = Session(version)
    }

    private class Engine : ScriptEngine {
        var session: Session? = null
        override fun define(name: String, value: Any) {
            if (name == "parser") session = value as Session
        }
        override fun defineModule(name: String, source: String) = Unit
        override fun eval(script: String, args: Map<String, Any?>) = EngineResult.Ok(emptyMap())
        override fun close() = Unit
    }

    @Test fun mediaProviderIsPinnedToEachRunAndNeverInheritedFromAnotherCard() {
        val registry = BridgeRegistry()
        val req = CardManifest.DependencyReq("parser", "1.0.0")
        val card = CardManifest(name = "media_card", requires = CardManifest.Requires(
            bridges = listOf("parser"), dependencies = listOf(req),
        ))
        val resolved = mapOf(req to Provider(req.version))
        registry.registerDynamic("parser", Provider("2.0.0"))
        assertFalse(registry.inject(Engine(), card))
        val one = Engine()
        val two = Engine()
        assertTrue(registry.inject(one, card, resolved = resolved))
        assertTrue(registry.inject(two, card, resolved = resolved))
        assertEquals(req.version, one.session?.version)
        assertNotSame(one.session, two.session)
        val preview = Engine()
        assertTrue(registry.inject(preview, card, requiredOverride = emptySet()))
        assertNull(preview.session)
    }
}
