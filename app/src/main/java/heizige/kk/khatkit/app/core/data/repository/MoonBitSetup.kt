package heizige.kk.khatkit.app.core.data.repository

import heizige.kk.khatkit.app.core.data.ai.tools.GeneratedWasmAbi
import heizige.kk.khatkit.app.core.data.ai.tools.MoonBitTemplate
import heizige.kk.khatkit.app.core.data.ai.tools.moonBytes
import heizige.kk.khatkit.engine.WasmScriptEngine
import heizige.kk.khatkit.workspace.MoonBitPackage
import heizige.kk.khatkit.workspace.MoonBitStage
import heizige.kk.khatkit.workspace.WorkspaceCommandResult
import heizige.kk.khatkit.workspace.deleteRecursivelyNoFollow
import java.io.File
import java.util.UUID

internal enum class MoonBitOperation { INSTALL, ENABLE, DISABLE, REMOVE }

/** Run a fresh fixture outside /workspace. A successful version command alone cannot activate a compiler. */
internal fun verifyMoonInstallation(
    home: File, release: MoonBitPackage, progress: (MoonBitStage) -> Unit,
    run: (String) -> WorkspaceCommandResult,
) {
    val fixture = home.resolve("probe-${UUID.randomUUID()}")
    check(fixture.mkdir())
    try {
        MoonBitTemplate.files.forEach { (path, text) ->
            fixture.resolve(path).apply { parentFile!!.mkdirs(); writeText(text) }
        }
        progress(MoonBitStage.BUILD)
        val probe = run($$"""
            set -e
            test "$(uname -m)" = "$${release.machine}"
            export MOON_HOME=/$${home.name}
            export MOON_TOOLCHAIN_ROOT="$MOON_HOME" PATH="$MOON_HOME/bin:$PATH"
            cd "$MOON_HOME/$${fixture.name}"
            moon version --all
            moon -C "$MOON_HOME/lib/core" bundle --warn-list -a --target wasm
            moon check --target wasm --frozen
            moon test --target wasm --frozen
            moon build --target wasm --frozen --release --target-dir _build/one
            moon build --target wasm --frozen --release --target-dir _build/two
            echo KHATKIT_MOON_BUILT
        """.trimIndent())
        check(!probe.timedOut && probe.failure == null && probe.exitCode == 0 && !probe.truncated &&
            probe.stdout.trimEnd().endsWith("KHATKIT_MOON_BUILT") &&
            (probe.stdout + probe.stderr).contains(MoonBitPackage.VERSION) &&
            (probe.stdout + probe.stderr).contains("Total tests: 2, passed: 2, failed: 0")) {
            "MOON_BUILD_FAILED"
        }
        progress(MoonBitStage.VALIDATE)
        for (target in listOf("one", "two")) {
            val bytes = fixture.resolve("_build/$target/wasm/release/build/card/card.wasm").moonBytes(8 * 1024 * 1024)
            GeneratedWasmAbi.validate(bytes, MoonBitTemplate.manifest)
            val engine = WasmScriptEngine.create(bytes, MoonBitTemplate.manifest)
            try {
                val output = engine.eval("", mapOf("text" to "中文🌱")).getOrThrow()
                check(output["count"] == 3 || output["count"] == 3L || output["count"] == 3.0) { "MOON_ASSERTION_FAILED" }
            } finally {
                engine.close()
            }
        }
    } finally {
        fixture.deleteRecursivelyNoFollow()
    }
}
