package heizige.kk.khatkit.app.feature.orca.helper

import heizige.kk.khatkit.app.core.network.McpToolResult
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.util.Base64
import java.util.UUID
import kotlinx.serialization.json.*

/** Bounded snapshots, private to one live process. Never open paths received in MCP read requests. */
internal class CliCardResults(private val files: File) {
    private val snapshots = mutableMapOf<String, ByteArray>()
    private var used = 0

    private fun snapshot(bytes: ByteArray, kind: String): JsonObject {
        if (snapshots.size >= 32 || bytes.size > 8 * 1024 * 1024 - used)
            return buildJsonObject { put("error", "RESULT_QUOTA_EXCEEDED") }
        val id = UUID.randomUUID().toString()
        snapshots[id] = bytes
        used += bytes.size
        return buildJsonObject { put("ref", id); put("bytes", bytes.size); put("kind", kind) }
    }

    fun protect(name: String, result: McpToolResult): McpToolResult {
        require(name.matches(Regex("[a-z][a-z0-9_-]{0,63}")))
        val root = files.resolve("khatkit/store/$name/files")
        fun visit(value: JsonElement): JsonElement = when (value) {
            is JsonObject -> JsonObject(value.mapValues { visit(it.value) })
            is JsonArray -> JsonArray(value.map(::visit))
            is JsonPrimitive -> {
                val path = value.content.removePrefix("file://")
                if (!path.startsWith("${files.parent}/") && !value.content.startsWith("file://")) value
                else {
                    val file = File(path)
                    if (!path.startsWith("${root.absolutePath}/") || file.canonicalFile != file ||
                        !Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS) || file.length() !in 1..4_194_304)
                        JsonPrimitive("[private file]")
                    else {
                        val data = Files.newInputStream(file.toPath(), LinkOption.NOFOLLOW_LINKS).use { stream ->
                            val buffer = ByteArray(file.length().toInt().coerceIn(0, 4_194_304))
                            java.io.DataInputStream(stream).readFully(buffer)
                            check(stream.read() == -1)
                            buffer
                        }
                        snapshot(data, if (file.extension.lowercase() in setOf("png", "jpg", "jpeg", "webp")) "image" else "file")
                    }
                }
            }
        }
        val json = runCatching { Json.parseToJsonElement(result.text) }.getOrNull() ?: JsonPrimitive(result.text)
        val text = visit(json).toString()
        return result.copy(text = if (text.length > 32768) snapshot(text.toByteArray(), "json").toString() else text)
    }

    fun read(ref: String, offset: Int): McpToolResult {
        val data = snapshots[ref]
        if (data == null || offset !in data.indices) return McpToolResult("""{"error":"UNKNOWN_REFERENCE"}""", true)
        val end = minOf(data.size, offset + 12288)
        return McpToolResult(buildJsonObject {
            put("base64", Base64.getEncoder().encodeToString(data.copyOfRange(offset, end)))
            if (end < data.size) put("nextOffset", end)
        }.toString())
    }

    fun clear() { snapshots.clear(); used = 0 }
}
