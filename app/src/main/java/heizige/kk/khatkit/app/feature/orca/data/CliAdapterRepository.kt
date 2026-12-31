package heizige.kk.khatkit.app.feature.orca.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import heizige.kk.khatkit.dependency.DependencySignature
import heizige.kk.khatkit.engine.WasmScriptEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

private const val LIMIT = 8 * 1024 * 1024
private const val MAX_ABI = 2
private val versionPattern = Regex("[0-9]{1,6}(\\.[0-9]{1,6}){2}")

@Serializable internal data class CliInstall(val type: String, val `package`: String, val version: String)
@Serializable internal data class CliTransport(val primary: String, val args: List<String>, val resumeFlag: String? = null)
@Serializable internal data class CliDescriptor(
    val id: String, val executable: String, val version: String, val abiVersion: Int, val runtime: String,
    val install: CliInstall, val transport: CliTransport, val capabilities: Set<String>,
) {
    init {
        require(id.matches(Regex("[a-z][a-z0-9_-]{0,47}")) && executable == id)
        require(version.matches(versionPattern) && install.version.matches(versionPattern))
        require(install.type in setOf("npm", "pip"))
        require(install.`package`.matches(Regex("(@[a-z0-9_-]+/)?[a-z0-9][a-z0-9_.-]{0,90}")))
        require(install.type == "npm" || '/' !in install.`package`)
        require(transport.primary in setOf("stdio", "pty") && transport.args.size <= 16)
        require((transport.args + listOfNotNull(transport.resumeFlag)).all { it.matches(Regex("[a-zA-Z0-9._-]{1,64}")) })
    }
}

@Serializable internal data class CliRelease(val manifest: CliDescriptor, val sha256: String, val signature: String, val status: String)
internal val CliDescriptor.supportsCards get() = abiVersion == 2 && transport.primary == "stdio" &&
    id in setOf("codex", "claude", "opencode", "gemini") && "cards" in capabilities
@Serializable private data class Catalog(val schema: String, val issuedAt: Long, val releases: List<CliRelease>)
private val codec = Json { ignoreUnknownKeys = true }

private fun verifiedIndex(bytes: ByteArray): Catalog {
    val envelope = codec.parseToJsonElement(bytes.decodeToString()).jsonObject
    val payload = envelope.getValue("payload").jsonPrimitive.content
    require(DependencySignature.verify(payload.toByteArray(), envelope.getValue("signature").jsonPrimitive.content))
    return codec.decodeFromString<Catalog>(payload).also { require(it.schema == "khatkit-cli-v1") }
}

private fun InputStream.bounded(limit: Int): ByteArray {
    val result = ByteArrayOutputStream()
    val buffer = ByteArray(16384)
    while (true) {
        val n = read(buffer)
        if (n < 0) break
        require(result.size() + n <= limit)
        result.write(buffer, 0, n)
    }
    return result.toByteArray()
}

internal fun CliRelease.verify(bytes: ByteArray, key: ByteArray = DependencySignature.pinnedPublicKeyDer()): ByteArray {
    require(status == "published" && manifest.runtime == "wasm" && manifest.abiVersion in 1..MAX_ABI)
    require(bytes.size <= LIMIT && DependencySignature.verify(bytes, signature, key))
    require(MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) } == sha256)
    val files = mutableMapOf<String, ByteArray>()
    ZipInputStream(bytes.inputStream()).use { zip ->
        while (true) {
            val name = zip.nextEntry?.name ?: break
            require(name !in files)
            files[name] = zip.bounded(when (name) {
                "manifest.json", "locales/en.json", "locales/zh.json" -> 16384
                "adapter.wasm" -> LIMIT
                "icon.png" -> 262144
                else -> error("Unknown CLI entry")
            })
        }
    }
    require(codec.decodeFromString<CliDescriptor>(files.getValue("manifest.json").decodeToString()) == manifest)
    return files.getValue("adapter.wasm").also {
        require(it.size > 8 && it.copyOf(8).contentEquals(byteArrayOf(0,97,115,109,1,0,0,0)))
    }
}

@Singleton
class CliAdapterRepository @Inject constructor(@ApplicationContext context: Context) {
    private val dir = context.noBackupFilesDir.resolve("cli-adapters")
    private val lock = Mutex()
    private val catalog = MutableStateFlow<List<CliRelease>?>(null)
    internal val releases = catalog.asStateFlow()
    private val revoked = MutableStateFlow(emptySet<String>())
    internal val revocations = revoked.asStateFlow()
    internal fun isRevoked(release: CliRelease) = release.sha256 in revoked.value

    private fun fetch(path: String, limit: Int): ByteArray =
        URL("https://heizige.top/api/khatkit/cli/$path").openConnection().apply {
            connectTimeout = 8000
            readTimeout = 20000
            useCaches = false
        }.getInputStream().use { it.bounded(limit) }

    private fun commit(file: File, bytes: ByteArray) {
        dir.mkdirs()
        val tmp = File.createTempFile("cli-", ".tmp", dir)
        try {
            tmp.writeBytes(bytes)
            Files.move(tmp.toPath(), file.toPath(), ATOMIC_MOVE)
        } finally { tmp.delete() }
    }

    internal suspend fun refresh() = withContext(Dispatchers.IO) {
        lock.withLock {
            val file = dir.resolve("index.json")
            val previous = if (file.exists()) verifiedIndex(file.readBytes()) else null
            val bytes = try { fetch("index.json?maxAbi=$MAX_ABI", 1024 * 1024) } catch (_: IOException) { null }
            val index = if (bytes == null) checkNotNull(previous) else verifiedIndex(bytes).also {
                check(previous == null || it.issuedAt >= previous.issuedAt)
                commit(file, bytes)
            }
            revoked.value = index.releases.filter { it.status == "revoked" }.map { it.sha256 }.toSet()
            catalog.value = index.releases.filter {
                it.status == "published" && it.manifest.abiVersion in 1..MAX_ABI && it.manifest.runtime == "wasm" &&
                    it.sha256.matches(Regex("[0-9a-f]{64}"))
            }.groupBy { it.manifest.id }.values.map { versions ->
                versions.maxBy { it.manifest.version.split('.').joinToString("") { n -> n.padStart(6, '0') } }
            }
        }
    }

    internal suspend fun load(release: CliRelease) = withContext(Dispatchers.IO) {
        lock.withLock {
            require(release in catalog.value.orEmpty() && !isRevoked(release))
            val file = dir.resolve("${release.sha256}.kkcli")
            val m = release.manifest
            val cached = file.isFile
            val archive = if (cached) file.readBytes() else fetch("${m.id}/${m.version}/download", LIMIT)
            val wasm = release.verify(archive)
            check(WasmScriptEngine.isAvailable)
            WasmScriptEngine.Parser(wasm).use {
                check("__error" !in Json.parseToJsonElement(it.handle("""{"type":"probe"}""")).jsonObject)
            }
            if (!cached) commit(file, archive)
            wasm
        }
    }
}
