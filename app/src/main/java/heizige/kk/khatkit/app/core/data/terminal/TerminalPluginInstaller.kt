package heizige.kk.khatkit.app.core.data.terminal

import android.content.Context
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class TerminalManifest(
    val kind: String,
    @SerialName("plugin_id") val pluginId: String,
    @SerialName("api_version") val apiVersion: String,
    val version: String = "",
    @SerialName("entry_class") val entryClass: String = "",
    val abi: List<String> = emptyList(),
)

object TerminalPluginInstaller {
    private const val MAX_ZIP_BYTES = 8L * 1024 * 1024
    private const val MAX_UNZIPPED_BYTES = 32L * 1024 * 1024
    private val json = Json { ignoreUnknownKeys = true }
    private val mutations = Mutex()

    fun pluginsRoot(context: Context) = File(context.filesDir, "plugins/terminal")
    fun versionDir(context: Context, record: TerminalPluginRecord) = File(pluginsRoot(context), record.directory)
    fun nativeLibDir(context: Context, record: TerminalPluginRecord): File? {
        val abi = android.os.Build.SUPPORTED_ABIS.firstOrNull { it in record.abi } ?: return null
        return File(versionDir(context, record), "lib/$abi").takeIf { it.isDirectory }
    }

    suspend fun install(
        context: Context, zipFile: File, expectedSha256: String, itemId: String, version: String,
    ): Result<TerminalPluginRecord> = withContext(Dispatchers.IO) {
        runCatching { mutations.withLock {
            require(zipFile.isFile && zipFile.length() in 1..MAX_ZIP_BYTES) { "terminal plugin zip size out of range" }
            val sha = sha256(zipFile)
            require(sha.equals(expectedSha256.trim(), true)) { "plugin sha256 mismatch" }
            ZipFile(zipFile).use { zip ->
                val metadata = requireNotNull(zip.getEntry("manifest.json"))
                require(metadata.size in 1..131072)
                val manifest = json.decodeFromString(
                    TerminalManifest.serializer(),
                    zip.getInputStream(metadata).bufferedReader().use { it.readText() },
                )
                require(manifest.kind == "dependency" && manifest.pluginId == TerminalPluginInfo.ID)
                require(manifest.version == version && version.matches(Regex("[A-Za-z0-9][A-Za-z0-9._+-]*")))
                require(manifest.apiVersion == TerminalPluginInfo.API && manifest.entryClass == TerminalPluginInfo.ENTRY)
                require(manifest.abi.sorted() == listOf("arm64-v8a", "x86_64") &&
                    android.os.Build.SUPPORTED_ABIS.any { it in manifest.abi })
                val names = setOf("manifest.json", "classes.dex") + manifest.abi.map { "lib/$it/libtermux.so" }
                require(zip.size() == names.size && zip.entries().asSequence().map { it.name }.toSet() == names)
                val root = pluginsRoot(context).apply { mkdirs() }
                // Publish by switching the DataStore record only after DEX and JNI both load.
                // A new native path also permits repairing a damaged install in this process.
                val previous = TerminalPluginRepository(context).read()
                val temp = File(root, "runtime-${java.util.UUID.randomUUID()}")
                check(temp.mkdir())
                var committed = false
                try {
                    var total = 0L
                    val hashes = names.associateWith { name ->
                        val entry = zip.getEntry(name)
                        require(entry.size in 1..MAX_UNZIPPED_BYTES)
                        total += entry.size
                        require(total <= MAX_UNZIPPED_BYTES)
                        val out = File(temp, name).apply { parentFile?.mkdirs() }
                        zip.getInputStream(entry).use { input ->
                            out.outputStream().use { output ->
                                check(out.setReadOnly())
                                val buffer = ByteArray(16384)
                                var written = 0L
                                while (true) {
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    written += n
                                    require(written <= entry.size)
                                    output.write(buffer, 0, n)
                                }
                                require(written == entry.size)
                            }
                        }
                        sha256(out)
                    }
                    val record = TerminalPluginRecord(manifest.pluginId, version, manifest.entryClass,
                        manifest.abi, sha, itemId, System.currentTimeMillis(), hashes, temp.name)
                    check(TerminalPluginLoader.isLoadable(context, record))
                    TerminalPluginRepository(context).write(record)
                    committed = true
                    previous?.let { versionDir(context, it).deleteRecursively() }
                    record
                } finally {
                    if (!committed) temp.deleteRecursively()
                }
            }
        } }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
    }

    suspend fun uninstall(context: Context): Boolean = withContext(Dispatchers.IO) {
        mutations.withLock {
            TerminalPluginRepository(context).clear()
            TerminalPluginLoader.invalidate()
            !pluginsRoot(context).exists() || pluginsRoot(context).deleteRecursively()
        }
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) { val count = input.read(buffer); if (count <= 0) break; digest.update(buffer, 0, count) }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
