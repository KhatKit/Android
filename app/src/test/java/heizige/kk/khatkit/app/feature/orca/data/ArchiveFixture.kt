package heizige.kk.khatkit.app.feature.orca.data

import java.io.File

/** Exercise the same guest decoders as the release binaries without Android JNI. */
internal class ArchiveFixture(private val linux: File, private val files: File) {
    fun read(cli: OrcaCli, since: Long = 0, limit: Int = 20, sessionId: String? = null): List<CliHistoryEntry> =
        withCliFixture(cli) { parse -> CliHistoryReader(linux, files, parse).read(cli, since, limit, sessionId) }
}

internal fun parseCliModels(cli: OrcaCli, output: String) = withCliFixture(cli) { parse ->
    heizige.kk.khatkit.app.feature.orca.helper.parseCliModels(output, parse)
}

private fun <T> withCliFixture(cli: OrcaCli, block: ((String) -> String) -> T): T {
    val process = ProcessBuilder("cargo", "run", "--locked", "--quiet", "--bin", "archive_fixture",
        "--", cli.executable).directory(File("../cli-adapters")).redirectError(ProcessBuilder.Redirect.INHERIT).start()
    try {
        val writer = process.outputStream.bufferedWriter()
        val reader = process.inputStream.bufferedReader()
        return block {
            writer.write(it)
            writer.newLine()
            writer.flush()
            checkNotNull(reader.readLine())
        }
    } finally {
        process.destroy()
    }
}
