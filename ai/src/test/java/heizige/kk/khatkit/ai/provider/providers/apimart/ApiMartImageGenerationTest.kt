package heizige.kk.khatkit.ai.provider.providers.apimart

import com.sun.net.httpserver.HttpServer
import heizige.kk.khatkit.ai.provider.CustomBody
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.ModelType
import heizige.kk.khatkit.ai.provider.ProviderSetting
import heizige.kk.khatkit.ai.util.KeyRoulette
import heizige.kk.khatkit.ai.util.json
import heizige.kk.khatkit.common.http.okhttp.OkHttpClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import kotlin.io.encoding.Base64

class ApiMartImageGenerationTest {
    @Test
    fun `video roles and custom duration are preserved and videos accept string URLs`() {
        val body = ApiMartMediaGenerationHelper.buildVideoBody(
            "MiniMax-H3", "A landscape", 1, "auto", emptyList(),
            listOf(
                CustomBody("duration", JsonPrimitive(6)),
                CustomBody("resolution", JsonPrimitive("720p")),
                CustomBody("image_with_roles", json.parseToJsonElement(
                    """[{"url":"https://example.com/first.jpg","role":"first_frame"}]"""
                )),
            ),
        )
        assertEquals(JsonPrimitive(6), body["duration"])
        assertEquals(JsonPrimitive("720p"), body["resolution"])
        assertTrue(body["image_with_roles"].toString().contains("first_frame"))
        assertEquals(listOf("https://example.com/video.mp4"),
            ApiMartMediaGenerationHelper.completedImageUrls(parse(
                """{"data":{"status":"completed","result":{"videos":[{"url":"https://example.com/video.mp4"}]}}}"""
            ), "videos"))
        assertTrue(runCatching {
            ApiMartMediaGenerationHelper.buildVideoBody("MiniMax-H3", "Hi", 2, "auto", emptyList(), emptyList())
        }.isFailure)
    }

    @Test
    fun `video generation emits a download URL without loading the video into memory`() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val submitted = CompletableDeferred<String>()
        server.createContext("/") { exchange ->
            val body = if (exchange.requestURI.path == "/videos/generations") {
                submitted.complete(exchange.requestBody.bufferedReader().readText())
                """{"data":[{"task_id":"video"}]}"""
            } else {
                """{"data":{"status":"completed","result":{"videos":[{"url":"https://example.com/video.mp4"}]}}}"""
            }.toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
            exchange.close()
        }
        server.start()
        try {
            val output = withTimeout(10_000) {
                ApiMartMediaGenerationHelper(OkHttpClient(), KeyRoulette.default(), pollingIntervalMillis = 1)
                    .generate(ProviderSetting.OpenAI(baseUrl = "http://127.0.0.1:${server.address.port}"),
                        Model(modelId = "MiniMax-H3", type = ModelType.VIDEO), "Scene", 1, "auto")
                    .toList().single()
            }
            assertTrue(submitted.await().contains("MiniMax-H3"))
            assertEquals("video/mp4", output.mimeType)
            assertEquals("https://example.com/video.mp4", output.downloadUrl)
            assertEquals("", output.data)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `pixel size reference URLs and required fields survive custom parameters`() {
        val body = ApiMartMediaGenerationHelper.buildBody(
            modelId = "gpt-image-2.6-flare",
            prompt = "Landscape",
            count = 2,
            size = "1536X1024",
            images = listOf("https://example.com/reference.png"),
            customBody = listOf(CustomBody("prompt", JsonPrimitive("wrong")), CustomBody("quality", JsonPrimitive("high"))),
        )
        assertEquals(JsonPrimitive("Landscape"), body["prompt"])
        assertEquals(JsonPrimitive("1536x1024"), body["size"])
        assertEquals(JsonPrimitive("high"), body["quality"])
        assertTrue(body["image_urls"].toString().contains("https://example.com/reference.png"))
        assertFalse(body.containsKey("resolution"))
    }

    @Test
    fun `terminal failure and missing outputs cannot look like successful generation`() {
        assertNull(ApiMartMediaGenerationHelper.completedImageUrls(parse("""{"data":{"status":"processing"}}""")))
        val failure = runCatching {
            ApiMartMediaGenerationHelper.completedImageUrls(parse("""{"data":{"status":"failed","error":{"message":"No credits"}}}"""))
        }.exceptionOrNull()
        assertEquals("No credits", failure?.message)
        assertTrue(runCatching {
            ApiMartMediaGenerationHelper.completedImageUrls(parse("""{"data":{"status":"completed","result":{"images":[]}}}"""))
        }.isFailure)
    }

    @Test
    fun `submit poll and download preserve task auth without sending the key to the CDN`() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val base = "http://127.0.0.1:${server.address.port}"
        val polls = AtomicInteger()
        val requests = mutableListOf<Pair<String, String?>>()
        val png = byteArrayOf(1, 2, 3, 4)
        server.createContext("/") { exchange ->
            synchronized(requests) { requests += exchange.requestURI.path to exchange.requestHeaders.getFirst("Authorization") }
            val response = when (exchange.requestURI.path) {
                "/v1/images/generations" -> """{"data":[{"task_id":"task-1","status":"submitted"}]}"""
                "/v1/tasks/task-1" -> if (polls.incrementAndGet() == 1) {
                    """{"data":{"status":"processing"}}"""
                } else {
                    """{"data":{"status":"completed","result":{"images":[{"url":["$base/result.png"]}]}}}"""
                }
                else -> null
            }
            val bytes = response?.toByteArray() ?: png
            exchange.responseHeaders.add("Content-Type", if (response == null) "image/png" else "application/json")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
            exchange.close()
        }
        server.start()
        try {
            val helper = ApiMartMediaGenerationHelper(OkHttpClient(), KeyRoulette.default(), pollingIntervalMillis = 1)
            val results = withTimeout(10_000) {
                helper.generate(
                    ProviderSetting.OpenAI(baseUrl = "$base/v1/", apiKey = "test-key"),
                    Model(modelId = "gpt-image-2.6-flare"), "Landscape", 1, "auto",
                ).toList()
            }
            assertEquals(1, results.size)
            assertEquals(Base64.encode(png), results.single().data)
            assertEquals("image/png", results.single().mimeType)
            assertEquals(2, polls.get())
            assertEquals("Bearer test-key", requests.first().second)
            assertTrue(requests.filter { it.first.startsWith("/v1/tasks/") }.all { it.second == "Bearer test-key" })
            assertNull(requests.last().second)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `cancellation stops polling instead of leaving a background loop`() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val polled = CompletableDeferred<Unit>()
        val count = AtomicInteger()
        server.createContext("/") { exchange ->
            val body = if (exchange.requestURI.path.endsWith("/images/generations")) {
                """{"data":{"task_id":"wait"}}"""
            } else {
                count.incrementAndGet()
                polled.complete(Unit)
                """{"data":{"status":"processing"}}"""
            }.toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
            exchange.close()
        }
        server.start()
        try {
            val job = async {
                ApiMartMediaGenerationHelper(OkHttpClient(), KeyRoulette.default(), pollingIntervalMillis = 1_000)
                    .generate(ProviderSetting.OpenAI(baseUrl = "http://127.0.0.1:${server.address.port}"), Model(), "Wait", 1, "auto")
                    .toList()
            }
            withTimeout(10_000) { polled.await() }
            job.cancelAndJoin()
            assertTrue(job.isCancelled)
            assertEquals(1, count.get())
        } finally {
            server.stop(0)
        }
    }

    private fun parse(value: String) = json.parseToJsonElement(value).jsonObject
}
