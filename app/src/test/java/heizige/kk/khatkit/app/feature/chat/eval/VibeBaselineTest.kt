package heizige.kk.khatkit.app.feature.chat.eval

import android.app.Application
import heizige.kk.khatkit.engine.WasmScriptEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

internal suspend fun bills() = baseline("B02") {
    fixtures.resolve("B02/project").copyRecursively(project)
    freeze()
    val initial = project.snapshot()
    val target = scratch.resolve("target")
    fun moon(action: String): CommandResult {
        val copy = java.nio.file.Files.createTempDirectory(scratch.toPath(), "compiler-").toFile()
        project.copyRecursively(copy)
        return copy.command("moon", action, "--frozen", "--target", "wasm",
            "--target-dir", target.absolutePath, "-j", "1")
    }
    val failure = moon("check")
    fact("initialExit", failure.exit)
    check(failure.exit == 1 && "bills.mbt:" in failure.output && "[4014]" in failure.output &&
        "has type : String" in failure.output && "wanted   : Int" in failure.output)
    val diagnosis = "bills.mbt:4014 String -> Int"
    fact("diagnostic", diagnosis)
    event("check.failed")
    edit("bills-1", "bills.mbt", """unwrap_or("0")""", "unwrap_or(0)", diagnosis)
    check(project.snapshot() - "bills.mbt" == initial - "bills.mbt")
    for (action in listOf("check", "build")) {
        val result = moon(action)
        fact(action, result.exit)
        check(result.exit == 0)
        event("$action.passed")
    }
    val wasm = target.walk().single { it.extension == "wasm" }
    fact("wasm", wasm.fingerprint())
    val native = System.getenv("KHATKIT_NATIVE_LIB") ?: return@baseline "blocked_jni"
    // Robolectric and plain JVM tests have different class loaders. Each must own its JNI path.
    val library = File(native).copyTo(scratch.resolve(File(native).name))
    System.load(library.absolutePath)
    val manifest = """{"name":"bills","version":"0.1.0","runtime":"wasm","abi_version":1,"capabilities":[]}"""
    val engine = WasmScriptEngine.create(wasm.readBytes(), manifest)
    try {
        val cases = listOf(
            emptyList<List<Any>>() to emptyMap<String, Int>(),
            listOf(listOf("2025-01", 1230), listOf("2026-01", 770), listOf("2025-01", -30)) to
                mapOf("2025-01" to 1200, "2026-01" to 770),
            listOf(listOf("2026-12", 0), listOf("2026-11", -1)) to
                mapOf("2026-12" to 0, "2026-11" to -1),
        )
        cases.forEachIndexed { index, (rows, expected) ->
            val actual = engine.eval("", mapOf("rows" to rows)).getOrThrow()
            check(actual.mapValues { (_, v) -> (v as Number).toDouble() } ==
                expected.mapValues { it.value.toDouble() })
            event("wasmi.$index.passed")
        }
        fact("wasmiAssertions", cases.size)
    } finally { engine.close() }
    "passed"
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class VibeBaselineTest {
    @Test fun failureCompressionAndResume() = runBlocking {
        assertEquals("passed", recovery())
    }
    @Test fun compilerDiagnosisAndRealHost() = runBlocking {
        assertEquals(if (System.getenv("KHATKIT_NATIVE_LIB") == null) "blocked_jni" else "passed", bills())
    }
}
