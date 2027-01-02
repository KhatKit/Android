package heizige.kk.khatkit.engine

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipFile
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Only the selected native library is extracted, into an app-private immutable hash directory. */
internal class LuaRuntimePackage(private val root: File) {
    private val json = Json { ignoreUnknownKeys = true }
    private val recordFile get() = File(root, "installed.json")

    data class Library(val file: File, val sha256: String)

    @Serializable
    private data class Manifest(
        val kind: String = "",
        @SerialName("plugin_id") val pluginId: String = "",
        val version: String = "",
        @SerialName("runtime_api") val runtimeApi: Int = 0,
        val abi: List<String> = emptyList(),
    )

    @Serializable
    private data class Record(
        val packageSha256: String,
        val librarySha256: String,
        val abi: String,
        val runtimeApi: Int,
    )

    fun status(supportedAbis: List<String>, verify: Boolean): String {
        if (supportedAbis.none { it in KNOWN_ABIS }) return "abi_unsupported"
        if (!recordFile.isFile) return "not_installed"
        return try {
            inspect(supportedAbis, verify)
            if (verify) "cached_verified" else "cached_unverified"
        } catch (error: Exception) {
            when (error.message) {
                "LUA_RUNTIME_ABI_UNSUPPORTED" -> "abi_unsupported"
                "LUA_RUNTIME_API_MISMATCH" -> "api_mismatch"
                else -> "verification_failed"
            }
        }
    }

    fun cached(supportedAbis: List<String>): Library? =
        runCatching { inspect(supportedAbis, true) }.getOrNull()

    private fun inspect(supportedAbis: List<String>, verify: Boolean): Library {
        require(recordFile.isFile && recordFile.length() in 1..4096)
        val record = json.decodeFromString<Record>(recordFile.readText())
        require(record.runtimeApi == LuaRuntime.API_VERSION) { "LUA_RUNTIME_API_MISMATCH" }
        require(record.abi in supportedAbis) { "LUA_RUNTIME_ABI_UNSUPPORTED" }
        require(record.abi in KNOWN_ABIS && HASH.matches(record.packageSha256) && HASH.matches(record.librarySha256))
        val library = libraryFile(record.packageSha256, record.abi)
        require(library.isFile && library.length() in 1..LuaRuntime.MAX_LIBRARY_BYTES)
        if (verify) require(LuaRuntime.sha256(library) == record.librarySha256)
        return Library(library, record.librarySha256)
    }

    fun install(archive: File, expectedHash: String, supportedAbis: List<String>): Library {
        require(HASH.matches(expectedHash.lowercase())) { "LUA_RUNTIME_HASH_REQUIRED" }
        require(archive.isFile && archive.length() in 1..MAX_PACKAGE_BYTES) { "LUA_RUNTIME_PACKAGE_SIZE" }
        require(LuaRuntime.sha256(archive).equals(expectedHash, true)) { "LUA_RUNTIME_HASH_MISMATCH" }
        root.mkdirs()
        ZipFile(archive).use { zip ->
            val entries = zip.entries().asSequence().toList()
            require(entries.size <= 64 && entries.map { it.name }.distinct().size == entries.size) {
                "LUA_RUNTIME_PACKAGE_ENTRIES"
            }
            require(entries.all { entry ->
                val name = entry.name.removeSuffix("/")
                name.isNotEmpty() && !name.contains('\\') && !name.contains(':') &&
                    name.split('/').none { it.isEmpty() || it == "." || it == ".." }
            }) { "LUA_RUNTIME_PACKAGE_PATH" }
            val manifestEntry = zip.getEntry("manifest.json") ?: error("LUA_RUNTIME_MANIFEST_MISSING")
            val manifestBytes = zip.getInputStream(manifestEntry).use { it.readLimited(64 * 1024) }
            val manifest = json.decodeFromString<Manifest>(manifestBytes.decodeToString())
            require(manifest.kind == "dependency" && manifest.pluginId == LuaRuntime.MARKET_NAME) { "LUA_RUNTIME_PACKAGE_ID" }
            require(manifest.runtimeApi == LuaRuntime.API_VERSION) { "LUA_RUNTIME_API_MISMATCH" }
            require(Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,63}").matches(manifest.version)) { "LUA_RUNTIME_VERSION_INVALID" }
            val abi = supportedAbis.firstOrNull { it in KNOWN_ABIS && it in manifest.abi }
                ?: error("LUA_RUNTIME_ABI_UNSUPPORTED")
            val entry = zip.getEntry("lib/$abi/libkhatkit_lua.so") ?: error("LUA_RUNTIME_LIBRARY_MISSING")
            val libraryBytes = zip.getInputStream(entry).use { it.readLimited(LuaRuntime.MAX_LIBRARY_BYTES.toInt()) }
            require(libraryBytes.size.toLong() in 20..LuaRuntime.MAX_LIBRARY_BYTES) { "LUA_RUNTIME_LIBRARY_SIZE" }
            val machine = (libraryBytes[18].toInt() and 255) or ((libraryBytes[19].toInt() and 255) shl 8)
            val expectedMachine = if (abi == "arm64-v8a") 183 else 62
            require(
                libraryBytes.take(6) == listOf<Byte>(127, 69, 76, 70, 2, 1) && machine == expectedMachine,
            ) { "LUA_RUNTIME_ELF_INVALID" }

            val hash = expectedHash.lowercase()
            val library = libraryFile(hash, abi)
            library.parentFile!!.mkdirs()
            val temporary = File.createTempFile("lua-", ".so", library.parentFile)
            try {
                FileOutputStream(temporary).use { output -> output.write(libraryBytes); output.fd.sync() }
                check(temporary.setReadOnly()) { "LUA_RUNTIME_READONLY_FAILED" }
                val libraryHash = LuaRuntime.sha256(temporary)
                if (library.isFile && LuaRuntime.sha256(library) != libraryHash) {
                    check(!LuaRuntime.isLoaded(library) && library.delete()) { "LUA_RUNTIME_CACHE_CORRUPT" }
                }
                if (!library.isFile) {
                    check(temporary.renameTo(library)) { "LUA_RUNTIME_INSTALL_FAILED" }
                }
                val record = Record(hash, libraryHash, abi, manifest.runtimeApi)
                val recordTemp = File.createTempFile("record-", ".json", root)
                try {
                    FileOutputStream(recordTemp).use { output ->
                        output.write(json.encodeToString(record).encodeToByteArray())
                        output.fd.sync()
                    }
                    check(recordTemp.renameTo(recordFile)) { "LUA_RUNTIME_RECORD_FAILED" }
                } finally {
                    recordTemp.delete()
                }
                return Library(library, libraryHash)
            } finally {
                temporary.delete()
            }
        }
    }

    private fun libraryFile(hash: String, abi: String) = File(root, "$hash/$abi/libkhatkit_lua.so")

    private fun InputStream.readLimited(limit: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            require(output.size() + count <= limit) { "LUA_RUNTIME_ENTRY_TOO_LARGE" }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    companion object {
        private const val MAX_PACKAGE_BYTES = 8L * 1024 * 1024
        private val KNOWN_ABIS = setOf("arm64-v8a", "x86_64")
        private val HASH = Regex("[0-9a-f]{64}")
    }
}
