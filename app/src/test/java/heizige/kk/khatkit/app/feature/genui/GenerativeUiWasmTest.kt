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

    @Test fun tipCalculatorFieldsSurviveWasmPersistenceAndSubmitTheirEditedValues() {
        loadNative()
        val form = parseGenerativeUiSpec(Json.parseToJsonElement("""
            {"title":"Split a bill","tree":{"kind":"Column","spacing":8,"children":[
              {"kind":"NumberField","id":"bill","label":"Bill","value":200,"min":0,"step":0.01},
              {"kind":"Slider","id":"tip","label":"Tip (%)","value":15,"min":0,"max":30,"step":1},
              {"kind":"Select","id":"people","label":"People","options":["1","2","3","4"],"value":"2"},
              {"kind":"Button","label":"Calculate","action":"calculate"}
            ]},"actions":{"calculate":{"message":"Calculate the tip, total and amount per person"}}}
        """.trimIndent()))
        val output = executeGenerativeUi(
            File(assets, "card.wasm").readBytes(), File(assets, "manifest.json").readText(), form,
        )
        val restored = parseGenerativeUiSpec(output)
        assertEquals(listOf("NumberField", "Slider", "Select", "Button"), restored.root.children.map { it.type })
        val action = Json.parseToJsonElement(generativeUiActionMessage(
            output.toString(), "tip-form", "calculate",
            mapOf("bill" to 268.0, "tip" to 18.0, "people" to "3"),
        )).jsonObject
        val values = action.getValue("values").jsonObject
        assertEquals(268.0, values.getValue("bill").jsonPrimitive.double, 0.0)
        assertEquals(18.0, values.getValue("tip").jsonPrimitive.double, 0.0)
        assertEquals("3", values.getValue("people").jsonPrimitive.content)
        assertEquals("calculate", action.getValue("action").jsonPrimitive.content)
        assertEquals("moonbit-wasm", output.getValue("runtime").jsonPrimitive.content)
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

    @Test fun livePrototypeBindingsSurviveTheBundledWasmAndPersistedReplay() {
        loadNative()
        val prototype = tipPrototype()
        val output = executeGenerativeUi(
            File(assets, "card.wasm").readBytes(), File(assets, "manifest.json").readText(), prototype,
        )
        val replay = parseGenerativeUiSpec(output)
        assertEquals(prototype.bindings, replay.bindings)
        val resolved = replay.bindings.resolve(replay.root, mapOf("bill" to 268, "tip" to 18, "people" to "3"))
        assertEquals(listOf("小费 48.24", "316.24", "105.41"), resolved.children.drop(3).take(3).map { it.props["text"] })
        assertThrows(IllegalArgumentException::class.java) {
            generativeUiActionMessage(output.toString(), "live-tip", "check", mapOf("bill" to 0))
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
