package heizige.kk.khatkit.app.feature.orca.helper

import heizige.kk.khatkit.app.core.network.*
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*

internal data class CliCardOwner(
    val workspace: String, val root: String, val adapter: String, val digest: String, val session: String,
    val generation: String = UUID.randomUUID().toString(),
)

internal data class CliCardGrant(val cards: Map<String, String>, val cloud: Boolean)
internal data class CliCardDecision(val owner: CliCardOwner, val native: String, val tool: String, val input: JsonObject)

internal interface CliCardRuntime {
    suspend fun descriptors(grant: CliCardGrant): List<McpToolDescriptor>
    suspend fun search(query: String, grant: CliCardGrant): JsonObject
    suspend fun install(arguments: JsonObject): McpToolResult
    suspend fun run(name: String, fingerprint: String, arguments: JsonObject): McpToolResult
    suspend fun read(ref: String, offset: Int): McpToolResult = McpToolResult("""{"error":"UNKNOWN_REFERENCE"}""", true)
}

/** One non-transferable object per launched process. No default assistant, global MCP or shared approvals. */
internal class CliCardMcpHost(
    val owner: CliCardOwner,
    grant: CliCardGrant,
    private val runtime: CliCardRuntime,
    private val active: () -> Boolean,
) : McpToolHost, AutoCloseable {
    private val grant = grant.copy(cards = grant.cards.toMap())
    private val secret = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also {
        SecureRandom().nextBytes(it)
    })
    private val lock = Mutex()
    private val decision = MutableStateFlow<CliCardDecision?>(null)
    val pending = decision.asStateFlow()
    private var response: CompletableDeferred<Boolean>? = null
    @Volatile private var native: String? = null
    @Volatile private var closed = false
    private val dispatcher = McpDispatcher(this)
    private val claims = mutableSetOf<JsonElement>()

    @Synchronized fun bind(id: String) {
        require(!closed && id.isNotBlank() && (native == null || native == id))
        native = id
    }

    fun authorization() = "Bearer $secret"
    fun containsSecret(frame: JsonObject) = frame.toString().contains(secret)
    private fun validate(endpoint: String) {
        require(!closed && active() && endpoint.matches(Regex("http://127\\.0\\.0\\.1:[0-9]{1,5}/mcp")))
    }

    fun claudeConfig(endpoint: String): JsonObject {
        require(owner.adapter == "claude")
        validate(endpoint)
        return buildJsonObject {
            putJsonObject("mcpServers") {
                putJsonObject("khatkit") {
                    put("type", "http"); put("url", endpoint)
                    putJsonObject("headers") { put("Authorization", authorization()) }
                }
            }
        }
    }

    fun configureAcp(line: JsonObject, endpoint: String, expected: String?, http: Boolean): JsonObject {
        require(owner.adapter in setOf("opencode", "gemini"))
        validate(endpoint)
        val method = line["method"]?.jsonPrimitive?.content
        if (method != "session/new" && method != "session/load") return line
        require(http)
        val params = line.getValue("params").jsonObject
        require(if (expected == null) method == "session/new" else
            method == "session/load" && params["sessionId"] == JsonPrimitive(expected))
        require(params["cwd"] == JsonPrimitive("/workspace") && params["mcpServers"] == JsonArray(emptyList()))
        val server = buildJsonObject {
            put("type", "http"); put("name", "khatkit"); put("url", endpoint)
            putJsonArray("headers") {
                addJsonObject { put("name", "Authorization"); put("value", authorization()) }
            }
        }
        return JsonObject(line + ("params" to JsonObject(params + ("mcpServers" to JsonArray(listOf(server))))))
    }

    /** Called on host-owned output only, after the parser returns. No environment or argv credential. */
    fun configureCodex(line: JsonObject, endpoint: String, expected: String?): JsonObject {
        require(owner.adapter == "codex")
        validate(endpoint)
        val method = line["method"]?.jsonPrimitive?.content
        if (method != "thread/start" && method != "thread/resume") return line
        val params = line.getValue("params").jsonObject
        require((expected == null && method == "thread/start") ||
            (expected != null && method == "thread/resume" && params["threadId"] == JsonPrimitive(expected)))
        require("config" !in params && ("cwd" !in params || params["cwd"] == JsonPrimitive("/workspace")))
        val config = buildJsonObject {
            putJsonObject("mcp_servers") {
                putJsonObject("khatkit") {
                    put("url", endpoint)
                    putJsonObject("http_headers") { put("Authorization", authorization()) }
                    put("tool_timeout_sec", 300)
                }
            }
        }
        return JsonObject(line + ("params" to JsonObject(params + ("config" to config))))
    }
    fun accepts(header: String?): Boolean = !closed && active() && header != null &&
        MessageDigest.isEqual(header.toByteArray(), authorization().toByteArray())

    suspend fun dispatch(header: String?, raw: String): McpDispatcher.Outcome? {
        if (!accepts(header)) return null
        val frame = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull()
        if (frame?.get("method") == JsonPrimitive("tools/call")) {
            val id = frame["id"] as? JsonPrimitive ?: return null
            if (id == JsonNull || !synchronized(claims) { claims.size < 4096 && claims.add(id) }) return null
        }
        return dispatcher.dispatch(raw)
    }

    @Synchronized fun decide(request: CliCardDecision, allow: Boolean) {
        if (decision.value === request) response?.complete(allow && !closed && active())
    }

    @Synchronized override fun close() {
        closed = true
        response?.complete(false)
        decision.value = null
    }

    private suspend fun confirm(request: CliCardDecision): Boolean {
        val result = CompletableDeferred<Boolean>()
        synchronized(this) {
            if (closed || !active()) return false
            response = result
            decision.value = request
        }
        return try {
            withTimeoutOrNull(120_000) { result.await() } == true && !closed && active()
        } finally {
            synchronized(this) { decision.value = null; response = null }
        }
    }

    override suspend fun listTools(): List<McpToolDescriptor> = buildList {
        if (closed || !active()) return@buildList
        add(McpToolDescriptor(SEARCH, "Find authorized local cards and, if enabled, cloud cards. Never installs or runs.",
            schema("query")))
        if (grant.cloud) add(McpToolDescriptor(INSTALL,
            "Request installation of a specific cloud version. A new grant is required for execution.",
            schema("name", "version", "hash")))
        if (grant.cards.isNotEmpty()) add(McpToolDescriptor(READ,
            "Read one confirmed card result page. Pass ref and decimal byte offset as strings.", schema("ref", "offset")))
        addAll(runtime.descriptors(grant).filter { tool ->
            tool.name !in reserved && tool.name.startsWith(PREFIX) && tool.name.removePrefix(PREFIX) in grant.cards
        })
    }

    override suspend fun callTool(name: String, arguments: JsonObject): McpToolResult = lock.withLock {
        if (closed || !active()) return denied("SESSION_EXPIRED")
        val bound = native ?: return denied("SESSION_NOT_BOUND")
        if (arguments.keys.any { it.startsWith("__") }) return denied("INVALID_ARGUMENTS")
        try {
            if (name == SEARCH) {
                val query = arguments["query"] as? JsonPrimitive
                if (arguments.size != 1 || query?.isString != true || query.content.length !in 1..128)
                    return denied("INVALID_ARGUMENTS")
                return McpToolResult(runtime.search(query.content, grant).toString())
            }
            val card = name.removePrefix(PREFIX)
            if (name == READ) {
                val ref = (arguments["ref"] as? JsonPrimitive)?.content
                val offset = (arguments["offset"] as? JsonPrimitive)?.content?.toIntOrNull()
                if (arguments.size != 2 || ref == null || ref.length != 36 || offset == null || offset < 0)
                    return denied("INVALID_ARGUMENTS")
                if (!confirm(CliCardDecision(owner, bound, name, arguments))) return denied("USER_DENIED")
                return runtime.read(ref, offset)
            }
            if (name == INSTALL) {
                if (!grant.cloud || arguments.keys != setOf("name", "version", "hash") ||
                    arguments.values.any { it !is JsonPrimitive || !it.isString || it.content.length !in 1..160 })
                    return denied("INSTALL_NOT_AUTHORIZED")
            } else if (!name.startsWith(PREFIX) || card !in grant.cards) {
                return denied("CARD_NOT_AUTHORIZED")
            }
            if (!confirm(CliCardDecision(owner, bound, name, arguments))) return denied("USER_DENIED")
            val output = if (name == INSTALL) runtime.install(arguments)
                else runtime.run(card, grant.cards.getValue(card), arguments)
            if (closed || !active()) denied("SESSION_EXPIRED") else output
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            denied("CARD_EXECUTION_FAILED")
        }
    }

    companion object {
        private const val PREFIX = "khatkit__"
        private const val SEARCH = "khatkit__search_cards"
        private const val INSTALL = "khatkit__install_card"
        private const val READ = "khatkit__read_card_result"
        private val reserved = setOf(SEARCH, INSTALL, READ)
        private fun denied(code: String) = McpToolResult("""{"error":"$code"}""", true)
        private fun schema(vararg names: String) = buildJsonObject {
            put("type", "object")
            putJsonObject("properties") { names.forEach { putJsonObject(it) { put("type", "string") } } }
            put("required", JsonArray(names.map(::JsonPrimitive)))
            put("additionalProperties", false)
        }
    }
}
