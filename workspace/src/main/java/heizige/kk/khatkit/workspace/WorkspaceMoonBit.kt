package heizige.kk.khatkit.workspace

import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID

/** Offline packages selected by the user. Never run a downloaded installer script. */
enum class MoonBitPackage(val abi: String, val machine: String, val sha256: String) {
    ARM64("arm64-v8a", "aarch64", "239f401389abe4130bae7c5c9f354e2282ec5de938823ffaecc6bd3d9bec4dfc"),
    AMD64("x86_64", "x86_64", "578dae6dfa7abb5d2a3e7c5072457daeacfeb0ae025623a987a576d43cc10e74");

    val compilerUrl get() = "https://cli.moonbitlang.com/binaries/$ENCODED/moonbit-linux-$machine.tar.gz"

    companion object {
        const val VERSION = "1.0.0-rc3+59b6157b9"
        private val ENCODED = VERSION.replace("+", "%2B")
        val coreUrl = "https://cli.moonbitlang.com/cores/core-$ENCODED.tar.gz"
        const val CORE_SHA256 = "29b5deb23d0deee17dfac59f71a68e74df41d5c6fc3a94a8029a50404c88c5e8"
    }
}

enum class MoonBitStage { CHECKSUM, EXTRACT, BUILD, VALIDATE }

/** All mutations run under the workspace command lock. The selector lives outside the guest. */
class WorkspaceMoonBit(linuxDir: File) {
    private val parent = requireNotNull(linuxDir.parentFile).canonicalFile
    private val linux = parent.resolve(linuxDir.name)
    private val selector = parent.resolve("managed-moonbit")
    private val pattern = Regex("(enabled|disabled|staging):([a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12})")
    private fun folder(id: String) = linux.resolve(".khatkit-moonbit-$id")

    data class Installation(val id: String, val enabled: Boolean, val incomplete: Boolean = false)

    fun installation(): Installation? {
        if (!Files.isRegularFile(selector.toPath(), LinkOption.NOFOLLOW_LINKS) || selector.length() > 64) return null
        val match = pattern.matchEntire(selector.readText()) ?: return null
        val id = match.groupValues[2]
        if (match.groupValues[1] == "staging") return Installation(id, enabled = false, incomplete = true)
        val home = folder(id)
        return Installation(id, match.groupValues[1] == "enabled" && home.canonicalFile == home &&
            home.resolve("bin/moon").isFile && home.resolve("lib/core").isDirectory)
    }

    internal fun activeHome(): String? {
        val current = installation()?.takeIf { it.enabled } ?: return null
        return "/${folder(current.id).name}"
    }

    private fun select(current: Installation) {
        val next = File.createTempFile("moonbit-", ".tmp", selector.parentFile)
        try {
            val status = when {
                current.incomplete -> "staging"
                current.enabled -> "enabled"
                else -> "disabled"
            }
            next.writeText("$status:${current.id}")
            Files.move(next.toPath(), selector.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            next.delete()
        }
    }

    fun setEnabled(expected: Installation, enabled: Boolean, verify: (File) -> Unit) {
        check(!expected.incomplete && installation() == expected)
        val home = folder(expected.id)
        if (enabled) {
            check(home.canonicalFile == home.absoluteFile && home.resolve("bin/moon").isFile)
            verify(home)
        }
        checkInterrupted()
        select(expected.copy(enabled = enabled))
    }

    fun uninstall(expected: Installation) {
        check(installation() == expected && !expected.enabled)
        check(linux.canonicalFile == linux.absoluteFile)
        val home = folder(expected.id)
        if (!expected.incomplete) select(expected.copy(incomplete = true))
        if (Files.exists(home.toPath(), LinkOption.NOFOLLOW_LINKS)) check(home.deleteRecursivelyNoFollow())
        check(selector.delete())
    }

    fun install(
        release: MoonBitPackage, archives: List<() -> InputStream>, extractor: RootfsInstaller,
        progress: (MoonBitStage) -> Unit, verify: (File) -> Unit,
    ) {
        require(archives.size == 2)
        check(!Files.exists(selector.toPath(), LinkOption.NOFOLLOW_LINKS))
        check(linux.isDirectory && linux.canonicalFile == linux.absoluteFile)
        val id = UUID.randomUUID().toString()
        val home = folder(id)
        check(home.mkdir())
        val staging = Installation(id, enabled = false, incomplete = true)
        var selected = false
        try {
            // Persist the exact folder before copying anything. On process death never infer
            // ownership by scanning guest names, or activate a partially verified compiler.
            select(staging)
            progress(MoonBitStage.CHECKSUM)
            val packages = archives.mapIndexed { index, open ->
                val archive = home.resolve("$index.tar.gz")
                open().use { copyVerified(it, archive) } to archive
            }.toMap()
            check(packages.keys == setOf(release.sha256, MoonBitPackage.CORE_SHA256)) { "MOON_PACKAGE_MISMATCH" }
            progress(MoonBitStage.EXTRACT)
            extractor.extractTar(packages.getValue(release.sha256), home) {}
            extractor.extractTar(packages.getValue(MoonBitPackage.CORE_SHA256), home.resolve("lib")) {}
            packages.values.forEach { check(it.delete()) }
            home.resolve("bin").walkTopDown().filter { it.isFile }.forEach { check(it.setExecutable(true, true)) }
            check(home.resolve("bin/moonc").isFile && home.resolve("lib/core").isDirectory)
            verify(home)
            checkInterrupted()
            check(installation() == staging)
            select(Installation(id, true))
            selected = true
        } finally {
            if (!selected && linux.canonicalFile == linux && home.deleteRecursivelyNoFollow() &&
                installation() == staging) selector.delete()
        }
    }

    private fun checkInterrupted() {
        if (Thread.currentThread().isInterrupted) throw InterruptedException()
    }

    private fun copyVerified(input: InputStream, file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        var size = 0L
        file.outputStream().use { output ->
            while (true) {
                checkInterrupted()
                val count = input.read(buffer)
                if (count < 0) break
                size += count
                check(size <= 192L * 1024 * 1024) { "MOON_PACKAGE_MISMATCH" }
                digest.update(buffer, 0, count)
                output.write(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
