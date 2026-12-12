package heizige.kk.khatkit.app.feature.genui

import heizige.kk.khatkit.app.feature.genui.data.*
import heizige.kk.khatkit.app.feature.genui.helper.executeGenerativeUi
import heizige.kk.khatkit.app.feature.genui.helper.GenerativeUiBridge
import heizige.kk.khatkit.engine.EngineResult
import heizige.kk.khatkit.engine.WasmScriptEngine
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Opt in with KHATKIT_NATIVE_LIB pointing to a Linux JVM JNI build.
 * No Android device, mocks, CLI host or generated replacement for the shipped asset is used.
 */
class GenerativeUiWasmTest {
    private fun loadNative() {
        val path = System.getenv("KHATKIT_NATIVE_LIB")
        assumeTrue("Set KHATKIT_NATIVE_LIB to run the real JNI integration", path != null)
        System.load(requireNotNull(path))
        assertTrue("The desktop JNI library must be loadable by WasmScriptEngine", WasmScriptEngine.isAvailable)
    }

    private val assets = File("src/main/assets/genui")
    private val spec get() = parseGenerativeUiSpec(Json.parseToJsonElement("""
        {"title":"From MoonBit","tree":{"kind":"Column","children":[
          {"kind":"TextField","id":"name","value":"Ada"},
          {"kind":"Button","label":"Save","action":"save"}
        ]},"actions":{"save":{"message":"Save my choice"}}}
    """.trimIndent()))

    @Test fun bundledMoonbitWasmCallsTheRealBridgeAndProducesReplayableOutput() {
        loadNative()
        val output = executeGenerativeUi(
            File(assets, "card.wasm").readBytes(), File(assets, "manifest.json").readText(), spec,
        )
        assertEquals("moonbit-wasm", output["runtime"]?.jsonPrimitive?.content)
        val replay = parseGenerativeUiSpec(output)
        assertEquals("Column", replay.root.type)
        assertEquals(listOf("TextField", "Button"), replay.root.children.map { it.type })
        assertEquals("From MoonBit", replay.title)
        val action = Json.parseToJsonElement(generativeUiActionMessage(
            output.toString(), "jni-call", "save", mapOf("name" to "Grace"),
        )).jsonObject
        assertEquals("Grace", action["values"]?.jsonObject?.get("name")?.jsonPrimitive?.content)
        assertEquals("Save my choice", action["message"]?.jsonPrimitive?.content)
    }

    @Test fun bundledMoonbitPreservesCanvasCommandsAndCustomBackground() {
        loadNative()
        val drawing = parseGenerativeUiSpec(Json.parseToJsonElement("""
            {"title":"Drawing","backgroundColor":"#FFE8F0","tree":{"kind":"Canvas","height":220,
             "contentDescription":"Blue circle","commands":[
               {"op":"circle","cx":50,"cy":50,"radius":30,"color":"#3366FF"},
               {"op":"path","style":"stroke","segments":[
                 {"op":"moveTo","x":10,"y":10},{"op":"lineTo","x":90,"y":90}
               ]}
             ]}}
        """.trimIndent()))
        val output = executeGenerativeUi(
            File(assets, "card.wasm").readBytes(), File(assets, "manifest.json").readText(), drawing,
        )
        assertEquals(drawing, parseGenerativeUiSpec(output))
        assertEquals("#FFE8F0", output["backgroundColor"]?.jsonPrimitive?.content)
    }

    @Test fun unavailableCapabilityAndBrokenWasmFailWithoutRenderingTheInput() {
        loadNative()
        val wasm = File(assets, "card.wasm").readBytes()
        val manifest = File(assets, "manifest.json").readText()
        assertThrows(IllegalStateException::class.java) {
            executeGenerativeUi(wasm, manifest.replace("ui:render", "store"), spec)
        }
        assertThrows(IllegalStateException::class.java) {
            executeGenerativeUi(byteArrayOf(0, 1, 2), manifest, spec)
        }
    }

    @Test fun moonbitRejectsUnknownKindsBeforeTheBridgeAndPropagatesPropertyRejection() {
        loadNative()
        val sink = GenerativeUiBridge()
        val engine = WasmScriptEngine.create(File(assets, "card.wasm").readBytes(), File(assets, "manifest.json").readText())
        try {
            engine.define("ui", sink)
            fun run(tree: Map<String, Any?>) = engine.eval("", mapOf("spec" to mapOf("tree" to tree)))
            val unknown = run(mapOf("kind" to "WebView"))
            assertTrue(unknown is EngineResult.Err)
            assertEquals("GENUI_INVALID_TREE", (unknown as EngineResult.Err).message)
            assertNull(sink.root)
            val badProperty = run(mapOf("kind" to "Text", "text" to "Hello", "script" to "run()"))
            assertTrue(badProperty is EngineResult.Err)
            assertEquals("GENUI_BRIDGE_REJECTED", (badProperty as EngineResult.Err).message)
            assertNull(sink.root)
            val badDrawing = run(mapOf("kind" to "Canvas", "commands" to listOf(
                mapOf("op" to "circle", "cx" to 50, "cy" to 50, "radius" to -1),
            )))
            assertTrue(badDrawing is EngineResult.Err)
            assertEquals("GENUI_BRIDGE_REJECTED", (badDrawing as EngineResult.Err).message)
            assertNull(sink.root)
        } finally {
            engine.close()
        }
    }
}
