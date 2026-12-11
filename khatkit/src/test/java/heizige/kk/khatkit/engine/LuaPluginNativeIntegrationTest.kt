package heizige.kk.khatkit.engine

import com.sun.net.httpserver.HttpServer
import heizige.kk.khatkit.hub.HubClient
import heizige.kk.khatkit.hub.HubItemSummary
import java.io.File
import java.net.InetSocketAddress
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LuaPluginNativeIntegrationTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun downloadedPluginInstallsCachesAndRunsWithoutTheBaseLibrary() = runBlocking {
        assumeFalse("Run in a fresh worker to exercise System.load", LuaRuntime.isAvailable)
        val path = System.getProperty("khatkit.lua.native.path") ?: System.getenv("KHATKIT_LUA_NATIVE_LIB")
        assumeTrue(path != null && File(path).isFile)
        val library = File(path!!)
        assumeTrue(library.length() <= LuaRuntime.MAX_LIBRARY_BYTES)
        val manifest = """{"kind":"dependency","plugin_id":"lua-runtime","version":"1.0.0","runtime_api":1,"abi":["x86_64"]}"""
        val archive = temporary.newFile("plugin.zip")
        ZipOutputStream(archive.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifest.encodeToByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("lib/x86_64/libkhatkit_lua.so"))
            library.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
        val bytes = archive.readBytes()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/items/lua/download") { exchange ->
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        val hub = HubClient("http://127.0.0.1:${server.address.port}")
        try {
            val item = HubItemSummary(id = "lua", kind = "dependency", sha256 = LuaRuntime.sha256(archive))
            val downloaded = hub.downloadExtension(item, temporary.newFolder())
            val packages = LuaRuntimePackage(temporary.newFolder())
            val installed = packages.install(downloaded, item.sha256, listOf("x86_64"))
            downloaded.delete()
            assertEquals(installed, packages.cached(listOf("x86_64")))
            LuaRuntime.load(installed.file, installed.sha256)
            val engine = EngineFactory.create(EngineKind.LUA)
            try {
                val result = engine.eval("return { value = args.value + 1 }", mapOf("value" to 41)).getOrThrow()
                assertEquals(42L, result["value"])
            } finally {
                engine.close()
            }
        } finally {
            hub.close()
            server.stop(0)
        }
    }
}
