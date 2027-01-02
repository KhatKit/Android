package heizige.kk.khatkit.workspace

import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.OutputStream
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream

class RootfsInstallerTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test fun officialUbuntuBaseLayoutWhenProvided() {
        val path = System.getenv("KHATKIT_UBUNTU_AMD64")
        org.junit.Assume.assumeNotNull(path)
        val archive = File(requireNotNull(path))
        val digest = MessageDigest.getInstance("SHA-256").digest(archive.readBytes()).joinToString("") { "%02x".format(it) }
        assertEquals("6bc2cde3930ad088b3bb46fa45279e96d25bc3810f209850ecbe4722711874f9", digest)
        val target = tmp.newFolder("ubuntu")
        createInstaller().extractTar(archive, target) {}
        RootfsPatcher().patch(target)
        for (binary in listOf("bin/sh", "bin/bash", "usr/bin/env", "usr/bin/uname")) {
            assertEquals(binary, true, target.resolve(binary).canExecute())
        }
        assertEquals(true, target.resolve("etc/resolv.conf").isFile)
    }

    @Test fun pinnedDownloadRejectsMismatchAndNeverReplacesAnExistingLinuxTree() {
        val archive = tmp.newFile("ubuntu.tar.gz")
        GZIPOutputStream(archive.outputStream()).use {
            it.writeTarEntry("./", '5', ByteArray(0))
            it.writeTarEntry("./bin/sh", '0', "sample".toByteArray())
            it.write(ByteArray(TAR_BLOCK * 2))
        }
        val bytes = archive.readBytes()
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/ubuntu.tar.gz") { exchange ->
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/ubuntu.tar.gz"
            val manager = WorkspaceManager(tmp.newFolder())
            val installer = RootfsInstaller(manager)
            val stages = mutableListOf<RootfsInstallStage>()
            assertThrows(IllegalStateException::class.java) {
                installer.install("test", url, { stages += it.stage }, "0".repeat(64))
            }
            assertFalse(manager.hasRootfs("test"))
            assertFalse(RootfsInstallStage.EXTRACTING in stages)
            installer.install("test", url, { stages += it.stage }, digest)
            assertEquals(RootfsInstallStage.INSTALLED, stages.last())
            val shell = manager.linuxDir("test").resolve("bin/sh")
            assertEquals("sample", shell.readText())
            shell.writeText("existing")
            assertThrows(IllegalStateException::class.java) {
                installer.install("test", url, freshSha256 = digest)
            }
            assertEquals("existing", shell.readText())
        } finally {
            server.stop(0)
        }
    }

    @Test fun failedEnvironmentSetupLeavesAnEmptyTargetForRetry() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        fun image(path: String, broken: Boolean): String {
            val data = java.io.ByteArrayOutputStream()
            GZIPOutputStream(data).use {
                it.writeTarEntry("bin/sh", '0', "shell".toByteArray())
                it.writeTarEntry("etc/", '5', ByteArray(0))
                if (broken) it.writeTarEntry("etc/resolv.conf/invalid", '0', "conflict".toByteArray())
                it.write(ByteArray(TAR_BLOCK * 2))
            }
            val bytes = data.toByteArray()
            server.createContext(path) { exchange ->
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        }
        val invalid = image("/broken.tar.gz", true)
        val valid = image("/ok.tar.gz", false)
        server.start()
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            val manager = WorkspaceManager(tmp.newFolder())
            val installer = RootfsInstaller(manager)
            val stages = mutableListOf<RootfsInstallStage>()
            val failure = assertThrows(IllegalStateException::class.java) {
                installer.install("test", "$base/broken.tar.gz", { stages += it.stage }, invalid)
            }
            assertEquals("Cannot update workspace DNS", failure.message)
            assertFalse(RootfsInstallStage.INSTALLED in stages)
            assertEquals(0, manager.linuxDir("test").list()!!.size)
            installer.install("test", "$base/ok.tar.gz", { stages += it.stage }, valid)
            assertEquals(RootfsInstallStage.INSTALLED, stages.last())
            assertEquals("shell", manager.linuxDir("test").resolve("bin/sh").readText())
            assertEquals(true, manager.linuxDir("test").resolve("etc/resolv.conf").isFile)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `extract skips OTHER entry data exactly once`() {
        // OTHER 条目 (如 GNU sparse) 带 size>0 数据区, 双重 skip 会让后续 header 错位
        val archive = tmp.newFile("rootfs.tar.gz")
        GZIPOutputStream(archive.outputStream()).use { out ->
            out.writeTarEntry("a.txt", '0', "hello".toByteArray())
            out.writeTarEntry("sparse.bin", 'S', ByteArray(700) { 1 })
            out.writeTarEntry("b.txt", '0', "world".toByteArray())
            out.write(ByteArray(TAR_BLOCK * 2))
        }

        val target = tmp.newFolder("out")
        createInstaller().extractTar(archive, target) {}

        assertEquals("hello", File(target, "a.txt").readText())
        assertEquals("world", File(target, "b.txt").readText())
        assertFalse(File(target, "sparse.bin").exists())
    }

    @Test
    fun `extract handles directories and zero size entries`() {
        val archive = tmp.newFile("rootfs.tar.gz")
        GZIPOutputStream(archive.outputStream()).use { out ->
            out.writeTarEntry("dir/", '5', ByteArray(0))
            out.writeTarEntry("dir/file.txt", '0', "content".toByteArray())
            out.write(ByteArray(TAR_BLOCK * 2))
        }

        val target = tmp.newFolder("out")
        createInstaller().extractTar(archive, target) {}

        assertEquals(true, File(target, "dir").isDirectory)
        assertEquals("content", File(target, "dir/file.txt").readText())
    }

    private fun createInstaller() = RootfsInstaller(WorkspaceManager(tmp.newFolder()))

    private fun OutputStream.writeTarEntry(name: String, type: Char, data: ByteArray) {
        val header = ByteArray(TAR_BLOCK)
        name.toByteArray(Charsets.UTF_8).copyInto(header, 0)
        "0000755".toByteArray().copyInto(header, 100)
        data.size.toLong().toOctalField().copyInto(header, 124)
        header[156] = type.code.toByte()
        write(header)
        write(data)
        val padding = (TAR_BLOCK - data.size % TAR_BLOCK) % TAR_BLOCK
        write(ByteArray(padding))
    }

    private fun Long.toOctalField(): ByteArray =
        toString(8).padStart(11, '0').toByteArray(Charsets.UTF_8)

    companion object {
        private const val TAR_BLOCK = 512
    }
}
