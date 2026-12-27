package heizige.kk.khatkit.app.feature.workspace.helper

import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.feature.orca.data.OrcaCli
import heizige.kk.khatkit.app.feature.orca.helper.CliModel
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import kotlin.uuid.Uuid

/** Never infer vision from a model name, a different provider or a 'reasoning' flag. */
internal enum class ImageSupport { Supported, Unsupported, Unknown }

internal fun List<CliModel>.imageSupport(id: String?, label: String?): ImageSupport {
    val model = if (id != null) singleOrNull { it.id == id } else singleOrNull { it.label == label || it.id == label }
    return when (model?.imageInput) {
        true -> ImageSupport.Supported
        false -> ImageSupport.Unsupported
        null -> ImageSupport.Unknown
    }
}

internal const val CLI_IMAGE_MOUNT = "/kk-images"
private const val MAX_IMAGE_BYTES = 20L * 1024 * 1024
private val generatedPath = Regex("""(?:@)?/kk-images/[0-9a-f]{16}\.(?:png|jpg|webp|gif)""")

internal data class CliImageBatch(
    val images: List<UIMessagePart.Image>, val files: List<File>, val wire: String, val caption: String,
) {
    fun discard() = files.forEach { it.delete() }
}

/** A private bind mount per CLI tab. Only explicitly selected files are copied on Send. Never
 * expose the Android upload directory, a content URI, the original filename or a shell command. */
internal class CliImageBridge(private val uploads: File, val directory: File) {
    fun prepare(cli: OrcaCli?, images: List<UIMessagePart.Image>, caption: String): CliImageBatch {
        require(images.size in 1..4)
        require(caption.none(Char::isISOControl))
        val root = uploads.canonicalFile
        val dest = directory.canonicalFile
        require(dest == directory.parentFile!!.canonicalFile.resolve(directory.name) && dest.isDirectory)
        val created = mutableListOf<File>()
        try {
            for (image in images) {
                val uri = URI(image.url)
                require(uri.scheme == "file" && uri.authority == null)
                val original = File(uri)
                val file = root.resolve(original.name)
                require(original.parentFile?.canonicalFile == root && file.canonicalFile == file)
                require(Files.isRegularFile(file.toPath(), NOFOLLOW_LINKS) && file.length() in 1..MAX_IMAGE_BYTES)
                val ext = imageFormat(file)
                val name = Uuid.random().toString().replace("-", "").take(16) + ".$ext"
                val target = dest.resolve(name)
                Files.newOutputStream(target.toPath(), CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { output ->
                    created += target
                    Files.newInputStream(file.toPath(), NOFOLLOW_LINKS).use { input ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            total += n
                            require(total <= MAX_IMAGE_BYTES)
                            output.write(buffer, 0, n)
                        }
                        require(total > 0L)
                    }
                }
            }
            val prefix = if (cli == OrcaCli.Gemini) "@" else ""
            val paths = created.joinToString(" ") { "$prefix$CLI_IMAGE_MOUNT/${it.name}" }
            val wire = "Read image: $paths" + if (caption.isBlank()) "" else " | $caption"
            require(wire.toByteArray().size <= 4000)
            return CliImageBatch(images, created, wire, caption)
        } catch (error: Throwable) {
            created.forEach { it.delete() }
            throw error
        }
    }

    private fun imageFormat(file: File): String {
        val header = ByteArray(12)
        Files.newInputStream(file.toPath(), NOFOLLOW_LINKS).use { java.io.DataInputStream(it).readFully(header) }
        return when {
            header.take(8) == listOf(137, 80, 78, 71, 13, 10, 26, 10).map { it.toByte() } -> "png"
            header[0] == (-1).toByte() && header[1] == (-40).toByte() && header[2] == (-1).toByte() -> "jpg"
            header.decodeToString(0, 6) in setOf("GIF87a", "GIF89a") -> "gif"
            header.decodeToString(0, 4) == "RIFF" && header.decodeToString(8, 12) == "WEBP" -> "webp"
            else -> error("Unsupported image format")
        }
    }
}

/** A history record is never permission to load a file. Remove our own transport wrapper only;
 * real image parts come exclusively from the in-memory selection belonging to this tab. */
internal fun cliDisplayQuestion(text: String): String {
    if (!text.startsWith("Read image: ")) return text
    val refs = text.removePrefix("Read image: ").substringBefore(" | ").split(' ')
    if (refs.size !in 1..4 || !refs.all(generatedPath::matches)) return text
    return text.substringAfter(" | ", "").ifBlank { "[${refs.size} × ${refs.first().substringAfterLast('.').uppercase()}]" }
}
