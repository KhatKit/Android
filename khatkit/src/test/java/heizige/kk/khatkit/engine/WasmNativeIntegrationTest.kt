package heizige.kk.khatkit.engine

import heizige.kk.khatkit.card.CardParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Uses the actual compiled MoonBit artifact and JNI host, rather than CLI mock responses. */
class WasmNativeIntegrationTest {
    class Store {
        var note = "before"
        fun kvGet(key: String, fallback: String): String = if (key == "note") note else fallback
        fun kvSet(key: String, value: String) { if (key == "note") note = value }
    }
    class I18n { fun locale(): String = "zh" }
    class Ui {
        var tree: Map<String, Any?>? = null
        fun show(root: Map<String, Any?>, options: Map<String, Any?>?) { tree = root }
    }

    @Test fun moonbitArtifactRunsWithTheDefaultWasmManifest() {
        assumeTrue(RustEngineTest.NativeLib.available)
        val cardDir = File(System.getenv("KHATKIT_CARDS_REPO") ?: "../../../KhatKitCards", "moonbit/dist/daily_note")
        assumeTrue("MoonBit fixture must be available", File(cardDir, "card.wasm").isFile)
        val manifest = JsonObject(
            Json.parseToJsonElement(File(cardDir, "manifest.json").readText()).jsonObject -
                setOf("engine", "runtime"),
        ).toString()
        val parsed = CardParser.parse(manifest).getOrThrow()
        assertEquals(EngineKind.WASM, EngineFactory.resolve(parsed.engine, false, false))
        val store = Store()
        val engine = WasmScriptEngine.create(File(cardDir, "card.wasm").readBytes(), manifest)
        try {
            engine.define("i18n", I18n())
            engine.define("store", store)
            assertEquals(true, engine.eval("", mapOf("note" to "from default wasm")).getOrThrow()["ok"])
            assertEquals("from default wasm", store.note)
        } finally { engine.close() }
    }

    @Test fun moonbitRunAndWidgetShareTheStoreAndUseTheInjectedHost() {
        assumeTrue(RustEngineTest.NativeLib.available)
        val cardDir = File(System.getenv("KHATKIT_CARDS_REPO") ?: "../../../KhatKitCards", "moonbit/dist/daily_note")
        assumeTrue("MoonBit fixture must be available", File(cardDir, "card.wasm").isFile)
        val store = Store()
        val ui = Ui()
        val engine = WasmScriptEngine.create(cardDir)
        try {
            engine.define("i18n", I18n())
            engine.define("store", store)
            engine.define("ui", ui)
            assertEquals(true, engine.eval("", mapOf("note" to "from run")).getOrThrow()["ok"])
            assertEquals("from run", store.note)
            assertEquals(true, engine.evalWidget(mapOf("widget" to mapOf(
                "action" to "save", "values" to mapOf("note" to "from widget"),
            ))).getOrThrow()["ok"])
            assertEquals("from widget", store.note)
            assertEquals("Column", ui.tree?.get("__ui"))
            assertTrue(ui.tree?.get("children") is List<*>)
        } finally { engine.close(); engine.close() }
    }
}
