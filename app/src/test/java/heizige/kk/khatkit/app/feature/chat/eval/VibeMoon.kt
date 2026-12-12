package heizige.kk.khatkit.app.feature.chat.eval

import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit

internal data class MoonResult(
    val exit: Int,
    val total: Int,
    val failed: Int,
    val roundingFailure: Boolean,
) {
    fun passed(expected: Int) = exit == 0 && total == expected && failed == 0
}

/** Never execute commands supplied by a model. Build outputs and compiler diagnostics stay private. */
internal fun moonTest(project: File): MoonResult {
    val scratch = Files.createTempDirectory("vibe-moon-").toFile()
    try {
        val log = scratch.resolve("output")
        val process = ProcessBuilder(
            "moon", "test", "--frozen", "--target", "wasm", "-j", "1",
            "--target-dir", scratch.resolve("target").absolutePath,
        ).directory(project).redirectErrorStream(true).redirectOutput(log).start()
        try {
            if (!process.waitFor(30, TimeUnit.SECONDS)) return MoonResult(124, 0, 0, false)
            val output = log.inputStream().use { it.readNBytes(64 * 1024).decodeToString() }
            val summary = Regex("""Total tests: (\d+), passed: (\d+), failed: (\d+)\.""")
                .findAll(output).singleOrNull()?.groupValues
            return MoonResult(
                process.exitValue(),
                summary?.get(1)?.toInt() ?: -1,
                summary?.get(3)?.toInt() ?: -1,
                output.lineSequence().any {
                    it.startsWith("[vibe/cart] test cart_test.mbt:") &&
                        it.contains("(\"half cent rounds up\") failed:") && it.contains("`10 != 11`")
                },
            )
        } finally {
            if (process.isAlive) {
                process.destroyForcibly().waitFor()
            }
        }
    } finally {
        scratch.deleteRecursively()
    }
}
