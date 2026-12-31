package heizige.kk.khatkit.app.feature.orca.data

import heizige.kk.khatkit.app.feature.orca.helper.installCommand
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class CliAdapterTest {
    private val descriptor = CliDescriptor("sixth", "sixth", "1.0.0", 1, "wasm",
        CliInstall("npm", "@org/sixth", "2.3.4"), CliTransport("stdio", listOf("acp")), emptySet())
    private val wasm = byteArrayOf(0,97,115,109,1,0,0,0,0,1,0)
    private val key = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()

    private fun pack(extra: String? = null, descriptor: CliDescriptor = this.descriptor): Pair<CliRelease, ByteArray> {
        val archive = ByteArrayOutputStream()
        ZipOutputStream(archive).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(Json.encodeToString(descriptor).toByteArray())
            zip.putNextEntry(ZipEntry("adapter.wasm"))
            zip.write(wasm)
            if (extra != null) zip.putNextEntry(ZipEntry(extra))
        }
        val bytes = archive.toByteArray()
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        val signature = Signature.getInstance("SHA256withECDSA").run {
            initSign(key.private)
            update(bytes)
            Base64.getEncoder().encodeToString(sign())
        }
        return CliRelease(descriptor, hash, signature, "published") to bytes
    }

    @Test fun v2RequiresValidSignatureAndFutureVersionsFailClosed() {
        val (v2, bytes) = pack(descriptor = descriptor.copy(abiVersion = 2))
        assertArrayEquals(wasm, v2.verify(bytes, key.public.encoded))
        assertTrue(runCatching { v2.copy(status = "revoked").verify(bytes, key.public.encoded) }.isFailure)
        val (future, unsupported) = pack(descriptor = descriptor.copy(abiVersion = 3))
        assertTrue(runCatching { future.verify(unsupported, key.public.encoded) }.isFailure)
    }

    @Test fun acceptsMatchingSignedPackageOnly() {
        val (release, bytes) = pack()
        val public = key.public.encoded
        assertArrayEquals(wasm, release.verify(bytes, public))
        assertTrue(runCatching { release.verify(bytes + 1.toByte(), public) }.isFailure)
        assertTrue(runCatching { release.verify(bytes) }.isFailure)
        assertTrue(runCatching { release.copy(status = "revoked").verify(bytes, public) }.isFailure)
        assertTrue(runCatching { release.copy(manifest = descriptor.copy(version = "1.0.1")).verify(bytes, public) }.isFailure)
        val (other, bad) = pack("../adapter.wasm")
        assertTrue(runCatching { other.verify(bad, public) }.isFailure)
    }

    @Test fun sixthCliUsesPinnedTemplateWithoutHostChanges() {
        assertTrue("@org/sixth@2.3.4" in installCommand(descriptor))
        val python = descriptor.copy(install = CliInstall("pip", "sixth-chat", "1.1.2"))
        assertTrue("sixth-chat==1.1.2" in installCommand(python))
        assertTrue(runCatching { descriptor.copy(id = "../other") }.isFailure)
        assertTrue(runCatching { descriptor.copy(install = CliInstall("npm", "invalid name", "1.0.0")) }.isFailure)
        assertTrue(runCatching { descriptor.copy(transport = CliTransport("stdio", listOf("invalid argument"))) }.isFailure)
    }
}
