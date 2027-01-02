package heizige.kk.khatkit.engine

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LuaRuntimePackageTest {
    @get:Rule val temporary = TemporaryFolder()
    private val manifest = """{"kind":"dependency","plugin_id":"lua-runtime","version":"1.0.0","runtime_api":1,"abi":["x86_64"]}"""
    private fun elf(machine: Int = 62): ByteArray = ByteArray(128).apply {
        listOf<Byte>(127, 69, 76, 70, 2, 1).forEachIndexed { index, byte -> this[index] = byte }
        this[18] = machine.toByte()
    }

    private fun archive(
        manifest: String = this.manifest,
        library: ByteArray = elf(),
        extra: String? = null,
    ): File = temporary.newFile().also { file ->
        ZipOutputStream(file.outputStream()).use { zip ->
            mapOf("manifest.json" to manifest.encodeToByteArray(), "lib/x86_64/libkhatkit_lua.so" to library)
                .plus(extra?.let { mapOf(it to byteArrayOf(1)) }.orEmpty()).forEach { (name, bytes) ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(bytes)
                    zip.closeEntry()
                }
        }
    }

    private fun rejects(archive: File, hash: String = LuaRuntime.sha256(archive), abis: List<String> = listOf("x86_64")) {
        val root = temporary.newFolder()
        assertThrows(IllegalArgumentException::class.java) {
            LuaRuntimePackage(root).install(archive, hash, abis)
        }
        assertFalse(File(root, "installed.json").exists())
    }

    @Test fun verifiedInstallWorksOfflineAndRejectsTamperedCache() {
        val archive = archive()
        val packages = LuaRuntimePackage(temporary.newFolder())
        assertEquals("not_installed", packages.status(listOf("x86_64"), true))
        assertEquals("abi_unsupported", packages.status(listOf("armeabi-v7a"), true))
        val library = packages.install(archive, LuaRuntime.sha256(archive), listOf("x86_64"))
        assertEquals("cached_unverified", packages.status(listOf("x86_64"), false))
        assertEquals("cached_verified", packages.status(listOf("x86_64"), true))
        assertEquals("abi_unsupported", packages.status(listOf("arm64-v8a"), true))
        assertEquals(library, packages.cached(listOf("x86_64")))
        library.file.setWritable(true)
        library.file.appendBytes(byteArrayOf(9))
        assertEquals("verification_failed", packages.status(listOf("x86_64"), true))
        assertNull(packages.cached(listOf("x86_64")))
        assertEquals(library.sha256, packages.install(archive, LuaRuntime.sha256(archive), listOf("x86_64")).sha256)
    }

    @Test fun hashIsMandatoryAndMustMatch() {
        rejects(archive(), "")
        rejects(archive(), "0".repeat(64))
    }

    @Test fun rejectsOtherPluginsAndApiVersions() {
        rejects(archive(manifest.replace("lua-runtime", "terminal")))
        rejects(archive(manifest.replace("\"runtime_api\":1", "\"runtime_api\":2")))
    }

    @Test fun rejectsTraversalAndWrongElfArchitecture() {
        rejects(archive(extra = "../escaped.so"))
        rejects(archive(library = elf(183)))
        rejects(archive(library = ByteArray(128)))
    }

    @Test fun decompressionIsBoundedByActualBytes() {
        rejects(archive(library = ByteArray(8 * 1024 * 1024 + 1)))
    }

    @Test fun cacheCannotSelectAnotherDeviceAbi() {
        val packages = LuaRuntimePackage(temporary.newFolder())
        val archive = archive()
        packages.install(archive, LuaRuntime.sha256(archive), listOf("x86_64"))
        assertNull(packages.cached(listOf("arm64-v8a")))
    }
}
