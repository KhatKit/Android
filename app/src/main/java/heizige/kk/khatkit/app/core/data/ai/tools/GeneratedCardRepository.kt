package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.hub.CardCache
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

/** No trial inputs, outputs, workspace IDs, authorizations or capability handles in a saved card. */
internal data class LocalProgram(
    val language: String,
    val source: String,
    val wasm: ByteArray? = null,
) {
    val digest get() = (language + ":" + source.encodeToByteArray().agentDigest() + ":" +
        wasm?.agentDigest().orEmpty()).encodeToByteArray().agentDigest()

    fun validate() {
        require(language in setOf("javascript", "lua", "wasm") && source.isNotBlank())
        require((language == "wasm") == (wasm != null))
        require(source.encodeToByteArray().size <= if (wasm == null) 65536 else 2 * 1024 * 1024)
        wasm?.let { GeneratedWasmAbi.validate(it, MoonBitTemplate.manifest) }
    }
}

@Serializable
internal data class LocalVersion(
    val name: String, val version: String, val purpose: String, val language: String, val digest: String,
    val revision: String = UUID.randomUUID().toString(),
) {
    fun validate() {
        require(name.matches(Regex("[a-z][a-z0-9_]{0,39}")))
        require(version.matches(Regex("""[0-9]{1,6}\.[0-9]{1,6}\.[0-9]{1,6}""")))
        require(purpose.isNotBlank() && purpose.length <= 240 && purpose.none(Char::isISOControl))
    }

    fun manifest() = buildJsonObject {
        put("name", name)
        put("version", version)
        put("description", purpose)
        val engine = if (language == "javascript") "js" else language
        put("engine", engine)
        putJsonObject("entry") { put(engine, if (engine == "wasm") "card.wasm" else "main.$engine") }
        if (engine == "wasm") Json.parseToJsonElement(MoonBitTemplate.manifest).jsonObject.forEach { (k, v) -> put(k, v) }
    }.toString()
}

@Serializable
internal data class LocalInstallation(
    val current: LocalVersion,
    val previous: LocalVersion? = null,
    val enabled: Boolean = true,
)

/** Private no-backup root per assistant. Only the atomic index, not a version directory, grants visibility. */
internal class GeneratedCardRepository(private val root: File) {
    private val cache = CardCache(root)

    private fun index(name: String) = cache.cardDir(name, "1").parentFile!!.resolve("active.json")

    fun get(name: String): LocalInstallation? = synchronized(lock) {
        val file = index(name)
        if (!file.isFile) null else Json.decodeFromString<LocalInstallation>(file.readText()).also {
            it.current.validate()
            require(it.current.name == name)
        }
    }

    fun list(): List<LocalInstallation> = synchronized(lock) {
        cache.installOrder().mapNotNull { runCatching { get(it) }.getOrNull() }
    }

    private fun activate(state: LocalInstallation) {
        val target = index(state.current.name)
        val temp = File.createTempFile("index", ".tmp", target.parentFile)
        try {
            temp.writeText(Json.encodeToString(state))
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }

    fun install(version: LocalVersion, expected: String?, program: LocalProgram) = synchronized(lock) {
        version.validate()
        program.validate()
        require(version.language == program.language && version.digest == program.digest)
        val old = get(version.name)
        require(old?.current?.revision == expected)
        val dir = cache.cardDir(version.name, version.version)
        require(!dir.exists()) { "Choose a fresh version" }
        dir.parentFile!!.mkdirs()
        val stage = Files.createTempDirectory(root.toPath(), "candidate-").toFile()
        try {
            stage.resolve("card.json").writeText(version.manifest())
            when (version.language) {
                "wasm" -> {
                    stage.resolve("manifest.json").writeText(version.manifest())
                    stage.resolve("card.wasm").writeBytes(requireNotNull(program.wasm))
                    stage.resolve("source.json").writeText(program.source)
                }
                "javascript" -> stage.resolve("main.js").writeText(program.source)
                "lua" -> stage.resolve("main.lua").writeText(program.source)
            }
            require(read(stage, version).digest == version.digest)
            Files.move(stage.toPath(), dir.toPath(), StandardCopyOption.ATOMIC_MOVE)
            cache.recordInstall(version.name)
            activate(LocalInstallation(version, old?.current, enabled = old?.enabled ?: true))
        } finally {
            if (stage.exists()) stage.deleteRecursively()
        }
    }

    private fun read(dir: File, version: LocalVersion): LocalProgram {
        require(dir.resolve("card.json").readText() == version.manifest())
        val loaded = CardCache(root).load(dir)
        require(loaded.manifest.name == version.name && loaded.manifest.version == version.version)
        val source = if (version.language == "wasm") {
            require(loaded.wasmManifestJson == version.manifest())
            dir.resolve("source.json").readText()
        } else loaded.scriptText
        return LocalProgram(version.language, source, loaded.wasmBytes).also { require(it.digest == version.digest) }
    }

    fun resolve(version: LocalVersion): LocalProgram = synchronized(lock) {
        require(get(version.name)?.takeIf { it.enabled }?.current == version)
        read(cache.cardDir(version.name, version.version), version)
    }

    /** Only the local settings UI may change visibility. Invalidate even a pre-pause approval. */
    fun setEnabled(state: LocalInstallation, enabled: Boolean) = synchronized(lock) {
        require(get(state.current.name) == state)
        if (state.enabled != enabled) {
            activate(state.copy(current = state.current.copy(revision = UUID.randomUUID().toString()), enabled = enabled))
        }
    }

    fun revert(state: LocalInstallation) = synchronized(lock) {
        val previous = requireNotNull(state.previous)
        require(previous.name == state.current.name && get(previous.name) == state)
        read(cache.cardDir(previous.name, previous.version), previous).validate()
        activate(LocalInstallation(previous.copy(revision = UUID.randomUUID().toString()), state.current, state.enabled))
    }

    fun uninstall(version: LocalVersion) = synchronized(lock) {
        require(get(version.name)?.current == version)
        check(index(version.name).delete())
        check(cache.uninstall(version.name))
    }

    private companion object {
        val lock = Any()
    }
}
