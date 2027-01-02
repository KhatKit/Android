package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.engine.WasmScriptEngine
import java.io.File
import org.junit.Assert.*
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MoonBitToolsTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun snapshotsRejectCrossTaskAccessAndMutableSources() {
        val sources = MoonBitTemplate.files.mapValues { it.value.encodeToByteArray() }
        val snapshots = MoonBitSnapshot(temp.root, "workspace", "run")
        val receipt = snapshots.store(sources, ByteArray(8), "compiler")
        val ref = receipt.requiredString("snapshot")
        assertThrows(IllegalArgumentException::class.java) { snapshots.load(ref, sources, false) }
        assertThrows(IllegalArgumentException::class.java) { snapshots.load(ref, sources, true) }
        assertThrows(IllegalArgumentException::class.java) {
            MoonBitSnapshot(temp.root, "workspace", "other").load(ref, sources, true)
        }
        assertThrows(IllegalArgumentException::class.java) {
            snapshots.load(ref, sources + ("card/extra.mbt" to ByteArray(0)), true)
        }
        assertThrows(IllegalArgumentException::class.java) { snapshots.load("../$ref", sources, true) }
        assertTrue(moonBitToolNames.keys.all { it.isProjectTool() })
    }

    @Test fun offlineBuildAndNativeHost() {
        val lib = System.getenv("KHATKIT_NATIVE_LIB")
        val moon = System.getenv("KHATKIT_MOON")
        assumeNotNull(lib, moon)
        System.load(File(lib!!).absolutePath)
        MoonBitTemplate.files.forEach { (path, text) ->
            temp.root.resolve(path).apply { parentFile!!.mkdirs(); writeText(text) }
        }
        fun command(step: String, success: Boolean = true): String {
            val args = listOf(moon!!, step, "--target", "wasm", "--frozen", "--target-dir", "_build/out-$step") +
                if (step == "build") listOf("--release") else emptyList()
            val process = ProcessBuilder(args)
                .directory(temp.root).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            assertEquals(output, success, process.waitFor() == 0)
            return output
        }
        val source = temp.root.resolve("card/stats.mbt")
        source.appendText("\nfn bad() -> Int { \"oops\" }\n")
        assertTrue(command("check", false).contains("stats.mbt"))
        source.writeText(MoonBitTemplate.files.getValue("card/stats.mbt"))
        command("check")
        val tests = command("test")
        assertTrue(tests, tests.contains("Total tests: 2"))
        val build = command("build")
        val file = temp.root.resolve("_build/out-build/wasm/release/build/card/card.wasm")
        assertTrue(build, file.isFile)
        val sources = moonSources(temp.root)
        val cache = MoonBitSnapshot(temp.root.resolve("_build/cache"), "test", "task")
        val ref = cache.store(sources, file.readBytes(), "moon").requiredString("snapshot")
        cache.load(ref, sources, true)
        val (bytes, manifest) = cache.load(ref, sources, false)
        val repo = GeneratedCardRepository(temp.root.resolve("_build/local"))
        val program = LocalProgram("wasm", sources.getValue("card/stats.mbt").decodeToString(), bytes)
        val version = LocalVersion("stats", "1.0.0", "Count unicode characters", "wasm", program.digest)
        repo.install(version, null, program)
        val engine = WasmScriptEngine.create(requireNotNull(repo.resolve(version).wasm), manifest)
        try {
            for ((input, expected) in mapOf("中文🌱" to 3, "" to 0, "test" to 4)) {
                val value = engine.eval("", mapOf("text" to input)).getOrThrow()
                assertEquals(expected, (value["count"] as Number).toInt())
            }
        } finally {
            engine.close()
        }
        val abi = temp.root.resolve("card/abi.mbt")
        abi.writeText(abi.readText().replace("kk_shutdown() -> Int { 0 }", "kk_shutdown() -> Int64 { 0L }"))
        command("build")
        assertThrows(IllegalArgumentException::class.java) { cache.load(ref, moonSources(temp.root), false) }
        assertThrows(IllegalArgumentException::class.java) {
            GeneratedWasmAbi.validate(file.readBytes(), MoonBitTemplate.manifest)
        }
    }
}
