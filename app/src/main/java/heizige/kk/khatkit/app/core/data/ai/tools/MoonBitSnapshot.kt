package heizige.kk.khatkit.app.core.data.ai.tools

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.UUID
import kotlinx.serialization.json.*

internal fun ByteArray.agentDigest(): String =
    MessageDigest.getInstance("SHA-256").digest(this).joinToString("") { "%02x".format(it) }

internal fun File.moonBytes(limit: Int): ByteArray {
    require(absoluteFile == canonicalFile && isFile && length() <= limit)
    val result = ByteArray(length().also { require(it <= limit) }.toInt())
    inputStream().buffered().use { input ->
        java.io.DataInputStream(input).readFully(result)
        require(input.read() == -1)
    }
    return result
}

internal fun moonSources(root: File): Map<String, ByteArray> {
    val sources = sortedMapOf<String, ByteArray>()
    var remaining = 2 * 1024 * 1024
    fun collect(dir: File) {
        require(dir.canonicalFile == dir.absoluteFile)
        val files = requireNotNull(dir.listFiles())
        require(files.size <= 256)
        files.forEach { file ->
            val path = file.relativeTo(root).invariantSeparatorsPath
            require(!Files.isSymbolicLink(file.toPath()))
            when {
                path == "_build" -> require(file.isDirectory)
                path == "card/pkg.generated.mbti" -> require(file.isFile)
                path == "card" || path == "locales" -> collect(file)
                path in MoonBitTemplate.files || path.startsWith("card/") && path.endsWith(".mbt") ||
                    path.startsWith("locales/") && path.endsWith(".json") -> {
                    val bytes = file.moonBytes(remaining)
                    remaining -= bytes.size
                    sources[path] = bytes
                }
                else -> throw IllegalArgumentException("Unexpected entry in isolated card project: $path")
            }
        }
    }
    collect(root)
    require(sources.keys.containsAll(MoonBitTemplate.files.keys))
    return sources
}

internal fun Map<String, ByteArray>.sourceDigest() = buildJsonObject {
    toSortedMap().forEach { (name, bytes) -> put(name, bytes.agentDigest()) }
}.toString().encodeToByteArray().agentDigest()

/** Private cache, never a model-provided path. A changed source or binary invalidates the ticket. */
internal class MoonBitSnapshot(cache: File, workspace: String, owner: String) {
    private val base = cache.resolve("$workspace\u0000$owner".encodeToByteArray().agentDigest())

    fun store(sources: Map<String, ByteArray>, wasm: ByteArray, compiler: String): JsonObject {
        val ref = UUID.randomUUID().toString()
        val dir = base.resolve(ref)
        check(dir.mkdirs())
        val receipt = buildJsonObject {
            put("snapshot", ref)
            put("source_sha256", sources.sourceDigest())
            put("wasm_sha256", wasm.agentDigest())
            put("toolchain_sha256", compiler.encodeToByteArray().agentDigest())
        }
        sources.filterKeys { it == "manifest.json" || it.startsWith("locales/") }.forEach { (name, bytes) ->
            dir.resolve(name).apply { parentFile!!.mkdirs(); writeBytes(bytes) }
        }
        dir.resolve("card.wasm").writeBytes(wasm)
        dir.resolve("receipt.json").writeText(receipt.toString())
        return receipt
    }

    fun load(ref: String, sources: Map<String, ByteArray>, validate: Boolean): Pair<ByteArray, String> {
        require(UUID.fromString(ref).toString() == ref)
        val dir = base.resolve(ref)
        val receipt = Json.parseToJsonElement(dir.resolve("receipt.json").moonBytes(4096).decodeToString()).jsonObject
        require(receipt.string("snapshot") == ref && receipt.string("source_sha256") == sources.sourceDigest())
        val wasm = dir.resolve("card.wasm").moonBytes(8 * 1024 * 1024)
        require(wasm.agentDigest() == receipt.string("wasm_sha256"))
        val manifest = dir.resolve("manifest.json").moonBytes(4096)
        require(manifest.contentEquals(sources.getValue("manifest.json")))
        val marker = dir.resolve("validated")
        if (validate) {
            GeneratedWasmAbi.validate(wasm, manifest.decodeToString())
            marker.writeText(receipt.toString().encodeToByteArray().agentDigest())
        } else {
            require(marker.isFile && marker.readText() == receipt.toString().encodeToByteArray().agentDigest())
        }
        return wasm to manifest.decodeToString()
    }
}
