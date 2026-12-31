package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.workspace.terminateWorkspaceTree
import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.URI
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

private val languageServers = mapOf(
    "rust-analyzer" to emptyList<String>(), "gopls" to emptyList(), "clangd" to emptyList(),
    "pyright-langserver" to listOf("--stdio"), "typescript-language-server" to listOf("--stdio"),
    "kotlin-language-server" to emptyList(),
)

internal fun workspaceSymbolTool(workspace: String, repository: WorkspaceRepository) = Tool(
    name = "workspace_project_symbols",
    description = "Find declarations in /workspace. Uses the local symbol index by default. " +
        "Optionally launch an already installed language server with approval; servers may run project scripts. " +
        "No automatic installation. Results identify the actual source.",
    parameters = { InputSchema.Obj(buildJsonObject {
        put("query", workspaceStringProperty("Exact identifier to look up"))
        putJsonObject("server") {
            put("type", "string")
            put("enum", JsonArray(languageServers.keys.map(::JsonPrimitive)))
        }
    }, listOf("query")) },
    needsApproval = { true },
    execute = { input -> withContext(Dispatchers.IO) {
        val query = input.jsonObject.requiredString("query")
        require(query.length in 1..256 && query.matches(Regex("[\\p{L}_$][\\p{L}\\p{N}_$]*")))
        val server = input.jsonObject.string("server")
        val locations = server?.let {
            val args = languageServers.getValue(it)
            try {
                val process = repository.openCli(workspace, it, args, null)
                try {
                    coroutineScope {
                        val watchdog = launch(start = CoroutineStart.UNDISPATCHED) {
                            try { delay(12_000) } finally { if (process.isAlive) process.terminateWorkspaceTree() }
                        }
                        val discard = launch { process.errorStream.use { stream ->
                            val buffer = ByteArray(4096)
                            while (stream.read(buffer) >= 0) ensureActive()
                        } }
                        try {
                            WorkspaceLsp(process.inputStream, process.outputStream).lookup(query)
                        } finally {
                            watchdog.cancel()
                            discard.cancel()
                        }
                    }
                } finally {
                    if (process.isAlive) process.terminateWorkspaceTree()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) { null }
        }
        val response = buildJsonObject {
            if (!locations.isNullOrEmpty()) {
                put("source", server)
                put("matches", locations)
            } else {
                put("source", "local_index")
                put("fallback", server != null)
                val result = searchProjectSymbols(repository.resolveProjectPath(workspace, "/workspace"), "", query, true, 80)
                put("truncated", result["truncated"] == true)
                putJsonArray("matches") {
                    for (match in result["matches"] as List<*>) {
                        val hit = match as Map<*, *>
                        addJsonObject {
                            put("path", hit["path"] as String); put("line", hit["line"] as Int)
                            put("column", hit["column"] as Int); put("text", hit["text"] as String)
                        }
                    }
                }
            }
        }
        listOf(UIMessagePart.Text(response.toString()))
    } },
)

/** Read-only LSP client: never dispatch workspace edits, commands or additional requests from a server. */
internal class WorkspaceLsp(input: InputStream, private val output: OutputStream) {
    private val stream = DataInputStream(input.buffered())
    private var remaining = 4 * 1024 * 1024

    private fun write(id: Int?, method: String, params: JsonObject) {
        val bytes = buildJsonObject {
            put("jsonrpc", "2.0")
            if (id != null) put("id", id)
            put("method", method)
            put("params", params)
        }.toString().toByteArray()
        output.write("Content-Length: ${bytes.size}\r\n\r\n".toByteArray())
        output.write(bytes)
        output.flush()
    }

    private fun receive(id: Int): JsonElement {
        repeat(128) {
            val header = StringBuilder()
            while (!header.endsWith("\r\n\r\n")) {
                require(header.length < 4096)
                header.append(stream.readUnsignedByte().toChar())
            }
            val length = header.lines().single { it.startsWith("Content-Length:", true) }
                .substringAfter(':').trim().toInt()
            require(length in 1..minOf(remaining, 1024 * 1024))
            remaining -= length
            val bytes = ByteArray(length)
            stream.readFully(bytes)
            val message = Json.parseToJsonElement(bytes.decodeToString(throwOnInvalidSequence = true)).jsonObject
            if ("method" in message) {
                require("id" !in message)
                return@repeat
            }
            if (message["id"] == JsonPrimitive(id)) return message.getValue("result")
        }
        error("LSP response limit")
    }

    fun lookup(query: String): JsonArray {
        write(1, "initialize", buildJsonObject {
            put("processId", JsonNull); put("rootUri", "file:///workspace")
            putJsonObject("capabilities") { putJsonObject("workspace") { putJsonObject("symbol") {} } }
        })
        val provider = receive(1).jsonObject.getValue("capabilities").jsonObject["workspaceSymbolProvider"]
        require(provider == JsonPrimitive(true) || provider is JsonObject)
        write(null, "initialized", buildJsonObject {})
        write(2, "workspace/symbol", buildJsonObject { put("query", query) })
        return JsonArray(receive(2).jsonArray.mapNotNull { entry ->
            val symbol = entry.jsonObject
            if (symbol["name"] != JsonPrimitive(query)) return@mapNotNull null
            val location = symbol.getValue("location").jsonObject
            val uri = URI(location.getValue("uri").jsonPrimitive.content)
            val path = uri.path ?: return@mapNotNull null
            if (uri.scheme != "file" || uri.authority != null || !path.startsWith("/workspace/") ||
                path.split('/').any { it == ".." || it == "." } || '\\' in path) return@mapNotNull null
            val start = location["range"]?.jsonObject?.get("start")?.jsonObject ?: return@mapNotNull null
            buildJsonObject {
                put("path", path.removePrefix("/workspace/"))
                put("line", start.getValue("line").jsonPrimitive.int + 1)
                put("column", start.getValue("character").jsonPrimitive.int + 1)
                put("kind", symbol["kind"] ?: JsonNull)
            }
        }.take(80))
    }
}
