package heizige.kk.khatkit.hub

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HubExtensionDownloadTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun nativeExtensionNeedsMarketHashAndVerifiesDownloadedBytes() = runBlocking {
        val payload = "extension archive".encodeToByteArray()
        val hash = MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") { "%02x".format(it) }
        val requests = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/items/42/download") { exchange ->
            requests.incrementAndGet()
            exchange.sendResponseHeaders(200, payload.size.toLong())
            exchange.responseBody.use { it.write(payload) }
        }
        server.start()
        val hub = HubClient("http://127.0.0.1:${server.address.port}")
        try {
            val item = HubItemSummary(id = "42", name = "lua-runtime", kind = "dependency", sha256 = hash)
            val file = hub.downloadExtension(item, temporary.newFolder())
            assertArrayEquals(payload, file.readBytes())
            val invalidHash = runCatching {
                hub.downloadExtension(item.copy(sha256 = "0".repeat(64)), temporary.newFolder())
            }.exceptionOrNull()
            assertTrue(invalidHash is IllegalArgumentException)
            val requestsBeforeMissingHash = requests.get()
            val missingHash = runCatching {
                hub.downloadExtension(item.copy(sha256 = ""), temporary.newFolder())
            }.exceptionOrNull()
            assertTrue(missingHash is IllegalArgumentException)
            assertEquals(requestsBeforeMissingHash, requests.get())
        } finally {
            hub.close()
            server.stop(0)
        }
    }
}
