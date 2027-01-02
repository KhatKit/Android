package heizige.kk.khatkit.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * End-to-end built-in JS and independently installed Lua runtime tests.
 *
 * 只在通过 KHATKIT_NATIVE_LIB 指定了宿主平台 .so 时运行；
 * Android 真机由 jniLibs 自动加载，不走这里。
 */
class RustEngineTest {

    @Test fun navigationRequestsAreDataInBothEngines() {
        assumeTrue(NativeLib.available && NativeLib.luaAvailable)
        for ((kind, code) in mapOf(
            RustScriptEngine.KIND_JS to "return {device_action:'home'};",
            RustScriptEngine.KIND_LUA to "return {device_action='home'}",
        )) {
            val engine = RustScriptEngine.create(kind)
            try {
                assertEquals(mapOf("device_action" to "home"), engine.eval(code, emptyMap()).getOrThrow())
            } finally {
                engine.close()
            }
        }
    }

    class FakeTool {
        fun readText(path: String): String = "native:$path"
        fun add(a: Int, b: Int): Int = a + b
    }

    @Test
    fun luaEngineRuns() {
        assumeTrue(NativeLib.luaAvailable)
        val engine = RustScriptEngine.create(RustScriptEngine.KIND_LUA)
        engine.define("tool", FakeTool())
        val result = engine.eval(
            "return { text = tool.readText('a.txt'), sum = tool.add(2, 5) }",
            emptyMap(),
        ).getOrThrow()
        assertEquals("native:a.txt", result["text"])
        assertEquals(7L, result["sum"])
        engine.close()
    }

    @Test
    fun luaCanvasConstructorReachesTheSharedParserAndRejectsInvalidDrawingData() {
        assumeTrue(NativeLib.luaAvailable)
        val engine = RustScriptEngine.create(RustScriptEngine.KIND_LUA)
        try {
            engine.define("ui", heizige.kk.khatkit.ui.HeadlessUiBridge)
            val output = engine.eval("""
                local node = ui.Canvas { height=200, commands={
                  {op="circle",cx=50,cy=50,radius=20,color="#3366FF"},
                  {op="text",x=10,y=20,text="Canvas"}
                } }
                local bad = pcall(function() return ui.Canvas {commands={{op="circle",cx=0,cy=0,radius=-1}}} end)
                local unknown = pcall(function() return ui.Canvas {commands={{op="rect",x=0,y=0,width=1,height=1,script="run()"}}} end)
                return { node=node, bad=bad, unknown=unknown }
            """.trimIndent(), emptyMap()).getOrThrow()
            @Suppress("UNCHECKED_CAST")
            val node = heizige.kk.khatkit.ui.UiNodeParser.parse(output["node"] as Map<String, Any?>)
            assertEquals("Canvas", node.type)
            assertEquals(false, output["bad"])
            assertEquals(false, output["unknown"])
        } finally {
            engine.close()
        }
    }

    @Test
    fun jsEngineRuns() {
        assumeTrue(NativeLib.available)
        val engine = RustScriptEngine.create(RustScriptEngine.KIND_JS)
        engine.define("tool", FakeTool())
        val result = engine.eval(
            "return { text: tool.readText('b.txt'), sum: tool.add(3, 4) };",
            emptyMap(),
        ).getOrThrow()
        assertEquals("native:b.txt", result["text"])
        assertEquals(7L, result["sum"])
        engine.close()
    }

    @Test
    fun luaReadsArgs() {
        assumeTrue(NativeLib.luaAvailable)
        val engine = RustScriptEngine.create(RustScriptEngine.KIND_LUA)
        val result = engine.eval(
            "return { first = args.paths[1], quality = args.quality }",
            mapOf("quality" to 80, "paths" to listOf("a.pdf", "b.pdf")),
        ).getOrThrow()
        assertEquals("a.pdf", result["first"])
        assertEquals(80L, result["quality"])
        engine.close()
    }

    @Test
    fun luaRequireModule() {
        assumeTrue(NativeLib.luaAvailable)
        val engine = RustScriptEngine.create(RustScriptEngine.KIND_LUA)
        engine.defineModule("my.math", "local M = {}; function M.add(a, b) return a + b end; return M")
        val result = engine.eval(
            "local m = require('my.math'); return { sum = m.add(20, 22) }",
            emptyMap(),
        ).getOrThrow()
        assertEquals(42L, result["sum"])
        engine.close()
    }

    @Test
    fun jsRequireModule() {
        assumeTrue(NativeLib.available)
        val engine = RustScriptEngine.create(RustScriptEngine.KIND_JS)
        engine.defineModule("my.tools", "module.exports = { double: function (x) { return x * 2; } };")
        val result = engine.eval(
            "var t = require('my.tools'); return { value: t.double(21) };",
            emptyMap(),
        ).getOrThrow()
        assertEquals(42L, result["value"])
        engine.close()
    }

    object NativeLib {
        val luaAvailable: Boolean by lazy {
            val path = System.getProperty("khatkit.lua.native.path")
                ?: System.getenv("KHATKIT_LUA_NATIVE_LIB")
                ?: return@lazy false
            val file = File(path)
            if (!file.isFile) return@lazy false
            runCatching { LuaRuntime.load(file, LuaRuntime.sha256(file)) }.isSuccess
        }

        val available: Boolean by lazy {
            val path = System.getProperty("khatkit.native.path")
                ?: System.getenv("KHATKIT_NATIVE_LIB")
                ?: return@lazy false
            val file = File(path)
            if (!file.exists()) return@lazy false
            runCatching { System.load(file.absolutePath) }.isSuccess
        }
    }
}
