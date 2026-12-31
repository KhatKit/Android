package heizige.kk.khatkit.app.feature.orca.helper

import heizige.kk.khatkit.app.core.network.McpDispatcher
import io.ktor.http.*
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.CancellationException

/** Ephemeral, loopback-only Streamable HTTP. No query-string credentials or web-server settings. */
internal class CliCardServer(private val host: CliCardMcpHost) : AutoCloseable {
    private val engine = embeddedServer(CIO, host = "127.0.0.1", port = 0) {
        routing {
            post("/mcp") {
                val auth = call.request.headers[HttpHeaders.Authorization]
                if (!host.accepts(auth) || call.request.headers[HttpHeaders.Origin] != null)
                    return@post call.respond(HttpStatusCode.Forbidden)
                if (call.request.contentLength() !in 1L..512L * 1024 ||
                    !call.request.contentType().match(ContentType.Application.Json))
                    return@post call.respond(HttpStatusCode.BadRequest)
                val outcome = try {
                    host.dispatch(auth, call.receiveText())
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    return@post call.respond(HttpStatusCode.BadRequest)
                }
                when (outcome) {
                    null -> call.respond(HttpStatusCode.Conflict)
                    McpDispatcher.Outcome.Accepted -> call.respond(HttpStatusCode.Accepted)
                    is McpDispatcher.Outcome.Reply -> call.respondText(outcome.payload.toString(), ContentType.Application.Json)
                }
            }
        }
    }

    suspend fun start(): String {
        engine.startSuspend(wait = false)
        val port = engine.engine.resolvedConnectors().single().port
        return "http://127.0.0.1:$port/mcp"
    }

    override fun close() {
        host.close()
        engine.stop(0, 1000)
    }
}
