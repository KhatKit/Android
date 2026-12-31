package heizige.kk.khatkit.search

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import heizige.kk.khatkit.common.http.okhttp.OkHttpClient
import heizige.kk.khatkit.common.http.okhttp.Request
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnySearchRepositoryTest {
    private val previousClient = SearchRepository.httpClient
    private lateinit var request: Request

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)

    @After
    fun tearDown() {
        server.stop(0)
        SearchRepository.httpClient = previousClient
    }

    private fun respond(body: String, code: Int = 200) {
        server.createContext("/") { exchange ->
            val bytes = body.encodeToByteArray()
            exchange.sendResponseHeaders(code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        SearchRepository.httpClient = OkHttpClient.Builder().addInterceptor { chain ->
            request = chain.request()
            chain.proceed(request.newBuilder().url("http://127.0.0.1:${server.address.port}/").build())
        }.build()
    }

    private fun requestBody() = request.body!!.bytes().decodeToString()

    private fun search(apiKey: String = "", resultSize: Int = 5) = runBlocking {
        AnySearchRepository.search(
            params = buildJsonObject { put("query", "kotlin") },
            commonOptions = SearchCommonOptions(resultSize = resultSize),
            serviceOptions = SearchOptions.AnySearchOptions(apiKey = apiKey),
        )
    }

    @Test
    fun `anonymous search omits authorization and clamps result size`() {
        respond("""{"code":0,"data":{"results":[]}}""")

        assertEquals(0, search(resultSize = 50).getOrThrow().items.size)
        assertEquals("https://api.anysearch.com/v1/search", request.url.toString())
        assertNull(request.header("Authorization"))
        assertEquals("""{"query":"kotlin","max_results":10}""", requestBody())
    }

    @Test
    fun `api key is sent as bearer token`() {
        respond("""{"code":0,"data":{"results":[]}}""")

        search(apiKey = "key").getOrThrow()
        assertEquals("Bearer key", request.header("Authorization"))
    }

    @Test
    fun `results tolerate missing optional fields`() {
        respond(
            """
            {"code":0,"data":{"results":[
                {"title":"A","url":"https://a.com","snippet":"s","content":"c","published_at":"2026-12-01T00:00:00Z"},
                {"title":"","url":"https://b.com","content":"c"}
            ]}}
            """.trimIndent()
        )

        val (first, second) = search().getOrThrow().items
        assertEquals("s", first.text)
        assertEquals("2026-12-01T00:00:00Z", first.publishedDate)
        assertEquals("c", second.text)
        assertNull(second.publishedDate)
    }

    @Test
    fun `error message from api is surfaced`() {
        respond("""{"code":-1,"message":"Daily free quota exhausted."}""", code = 402)

        assertEquals(
            "AnySearch search failed: #402 Daily free quota exhausted.",
            search().exceptionOrNull()?.message,
        )
    }

    @Test
    fun `scrape maps extracted content`() = runBlocking {
        respond("""{"code":0,"data":{"url":"https://a.com","title":"A","content":"text"}}""")

        val page = AnySearchRepository.scrape(
            params = buildJsonObject { put("url", "https://a.com") },
            commonOptions = SearchCommonOptions(),
            serviceOptions = SearchOptions.AnySearchOptions(),
        ).getOrThrow().urls.single()

        assertEquals("https://api.anysearch.com/v1/extract", request.url.toString())
        assertEquals("""{"url":"https://a.com"}""", requestBody())
        assertEquals("text", page.content)
        assertEquals("A", page.metadata?.title)
    }
}
