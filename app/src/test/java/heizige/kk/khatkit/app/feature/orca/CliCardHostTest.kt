package heizige.kk.khatkit.app.feature.orca

import heizige.kk.khatkit.app.core.network.*
import heizige.kk.khatkit.app.feature.orca.helper.*
import java.net.URL
import android.app.Application
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class CliCardHostTest {
    private val log = mutableListOf<String>()
    private val runtime = object : CliCardRuntime {
        override suspend fun descriptors(grant: CliCardGrant) =
            listOf("khatkit__demo", "khatkit__other", "run_flow").map { McpToolDescriptor(it, it, null) }
        override suspend fun search(query: String, grant: CliCardGrant) = buildJsonObject { put("query", query) }
        override suspend fun install(arguments: JsonObject) = McpToolResult("installed").also { log += "install" }
        override suspend fun run(name: String, fingerprint: String, arguments: JsonObject) =
            McpToolResult("ok").also { log += "$name:$fingerprint" }
    }

    private fun host(cloud: Boolean = false, agent: String = "codex") = CliCardMcpHost(
        CliCardOwner("one", "project", agent, "signed", "local"),
        CliCardGrant(mapOf("demo" to "hash"), cloud), runtime,
    ) { true }.also { it.bind("native") }

    @Test fun acpRequiresHttpNegotiationAndClaudeConfigIsNotShared() {
        val url = "http://127.0.0.1:32001/mcp"
        val rpc = Json.parseToJsonElement("""{"method":"session/load","params":{
            "sessionId":"native","cwd":"/workspace","mcpServers":[]}}""").jsonObject
        val claude = host(agent = "claude")
        for (agent in listOf("gemini", "opencode")) {
            val acp = host(agent = agent)
            assertTrue(runCatching { acp.configureAcp(rpc, url, "native", false) }.isFailure)
            assertTrue(runCatching { acp.configureAcp(rpc, url, "other", true) }.isFailure)
            val configured = acp.configureAcp(rpc, url, "native", true)
            assertTrue(acp.containsSecret(configured))
            assertFalse(claude.containsSecret(configured))
            assertFalse(acp.containsSecret(claude.claudeConfig(url)))
            assertTrue(runCatching { acp.claudeConfig(url) }.isFailure)
            acp.close()
        }
        claude.close()
    }

    @Test fun cannotCrossGrantsOrApproveTwiceOrReplayAnEffect() = runBlocking {
        withTimeout(5000) {
            val one = host()
            val two = host()
            val raw = """{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"khatkit__demo"}}"""
            assertEquals(listOf("khatkit__search_cards", "khatkit__read_card_result", "khatkit__demo"),
                one.listTools().map { it.name })
            assertNull(two.dispatch(one.authorization(), raw))
            val first = async { one.dispatch(one.authorization(), raw) }
            val second = async { two.dispatch(two.authorization(), raw) }
            val request = one.pending.filterNotNull().first()
            two.pending.filterNotNull().first()
            two.decide(request, true)
            one.decide(request, true)
            one.decide(request, false)
            assertNotNull(first.await())
            assertNull(one.dispatch(one.authorization(), raw))
            two.close()
            assertTrue(second.await().toString().contains("USER_DENIED"))
            assertFalse(two.accepts(two.authorization()))
            assertEquals(listOf("demo:hash"), log)
            one.close()
        }
    }

    @Test fun hostAddsConfigOnlyAfterParsingAndOnlyToTheExpectedThread() {
        val session = host()
        val rpc = Json.parseToJsonElement("""{"method":"thread/resume","params":{"threadId":"native"}}""").jsonObject
        val url = "http://127.0.0.1:32001/mcp"
        val output = session.configureCodex(rpc, url, "native")
        assertTrue(session.containsSecret(output))
        assertFalse(session.containsSecret(rpc))
        assertFalse(host().containsSecret(output))
        assertTrue(runCatching { session.configureCodex(rpc, url, "other") }.isFailure)
        assertTrue(runCatching { session.configureCodex(rpc, "https://example.org/mcp", "native") }.isFailure)
        assertTrue(runCatching { session.configureCodex(output, url, "native") }.isFailure)
        session.close()
    }

    @Test fun installingDoesNotAuthorizeExecution() = runBlocking {
        withTimeout(5000) {
            val server = host(true)
            val args = Json.parseToJsonElement("""{"name":"other","hash":"pin","version":"1"}""").jsonObject
            val install = async { server.callTool("khatkit__install_card", args) }
            server.decide(server.pending.filterNotNull().first(), true)
            assertFalse(install.await().isError)
            assertTrue(server.callTool("khatkit__other", args).isError)
            assertTrue(server.callTool("khatkit__search_cards", args).isError)
            assertEquals(listOf("install"), log)
            server.close()
        }
    }

    @Test fun routeRequiresProcessBearerAndRejectsBrowserOrigins() = runBlocking {
        val session = host()
        CliCardServer(session).use { server ->
            val endpoint = URL(server.start())
            assertEquals("127.0.0.1", endpoint.host)
            val client = OkHttpClient()
            fun request(auth: String, origin: Boolean = false): Int {
                val request = Request.Builder().url(endpoint).header("Authorization", auth)
                    .post("""{"id":1,"method":"tools/list"}""".toRequestBody("application/json".toMediaType()))
                if (origin) request.header("Origin", "http://localhost")
                return client.newCall(request.build()).execute().use { it.code }
            }
            assertEquals(403, request("wrong"))
            assertEquals(403, request(session.authorization(), true))
            assertEquals(200, request(session.authorization()))
        }
    }
}
