package heizige.kk.khatkit.app.feature.orca.helper

import heizige.kk.khatkit.workspace.deleteRecursivelyNoFollow
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.AppScope
import heizige.kk.khatkit.app.core.data.files.FileFolders
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.model.MessageNode
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.feature.chat.hooks.ChatInputState
import heizige.kk.khatkit.app.feature.orca.data.*
import heizige.kk.khatkit.app.feature.workspace.helper.*
import heizige.kk.khatkit.engine.WasmScriptEngine
import heizige.kk.khatkit.workspace.terminateWorkspaceTree
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.*
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.uuid.Uuid

@Singleton
class CliSessionManager @Inject constructor(
    private val scope: AppScope,
    internal val adapters: CliAdapterRepository,
    private val workspaces: WorkspaceRepository,
    internal val archive: CliConversationRepository,
    @ApplicationContext private val context: Context,
) {
    private val active = MutableStateFlow<Map<Uuid, CliChatSession>>(emptyMap())
    internal val sessions = active.asStateFlow()
    private val bindings = context.getSharedPreferences("cli-bindings", Context.MODE_PRIVATE)
    internal fun boundSession(workspace: String, agent: String, id: Uuid) =
        bindings.getString("$workspace:$agent:$id", null)

    init {
        scope.launch {
            adapters.releases.filterNotNull().combine(adapters.revocations) { releases, _ -> releases }.collect { releases ->
                for (s in active.value.values) {
                    if (adapters.isRevoked(s.release) || releases.none { it.manifest.id == s.agent }) close(s)
                }
            }
        }
    }

    @Synchronized internal fun start(workspace: String, root: String, release: CliRelease, id: Uuid = Uuid.random(),
                       history: CliHistoryEntry? = null): CliChatSession {
        require(release in adapters.releases.value.orEmpty() && release.manifest.transport.primary == "stdio")
        require(history == null || (history.cli.executable == release.manifest.id && history.resumeArguments() != null))
        if (history != null) {
            active.value.values.find { it.workspace == workspace && it.agent == release.manifest.id &&
                it.state.value.session == history.id }?.let { return it }
        }
        val session = CliChatSession(workspace, root, id, release, history, archive)
        check(id !in active.value)
        active.value += id to session
        session.job = scope.launch(Dispatchers.IO) {
            try {
                if (history != null) session.restore(history.id)
                val bytes = adapters.load(release)
                check(workspaces.matchesCli(workspace, release.manifest) && !adapters.isRevoked(release))
                val transport = release.manifest.transport
                val args = transport.args + if (history != null && transport.resumeFlag != null)
                    listOf(transport.resumeFlag, history.id) else emptyList()
                val dir = if ("images" in release.manifest.capabilities)
                    context.cacheDir.resolve("cli-images/$id").also { check(it.mkdirs()) } else null
                try {
                    val bridge = dir?.let { CliImageBridge(context.filesDir.resolve(FileFolders.UPLOAD), it) }
                    WasmScriptEngine.Parser(bytes).use { parser ->
                        if (history == null && "profile" in release.manifest.capabilities) session.ptyFallback =
                            Json.parseToJsonElement(parser.handle("""{"type":"probe"}""")).jsonObject["pty"]?.jsonPrimitive?.booleanOrNull == true
                        val process = workspaces.openCli(workspace, session.agent, args, dir)
                        try {
                            session.run(process, parser::handle, bridge) { native ->
                                bindings.edit().putString("$workspace:${session.agent}:$id", native).apply()
                            }
                        } finally {
                            if (process.isAlive) process.terminateWorkspaceTree()
                        }
                    }
                } finally { dir?.deleteRecursivelyNoFollow() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                session.failed()
            }
        }
        return session
    }

    @Synchronized internal fun close(session: CliChatSession) {
        if (active.value[session.id] !== session) return
        session.job.cancel()
        session.job.invokeOnCompletion {
            active.update { if (it[session.id] === session) it - session.id else it }
        }
    }

    internal suspend fun closeWorkspace(root: String) {
        active.value.values.filter { it.root == root }.forEach { close(it); it.job.join() }
    }
}

internal data class CliLiveState(
    val chat: TerminalChatState, val session: String? = null, val turn: String? = null,
    val approval: JsonObject? = null, val tool: String? = null, val models: List<String> = emptyList(),
    val exited: Boolean = false,
)

/** Exactly one consumer owns the parser, stdin and pending decisions for this process. */
internal class CliChatSession(
    val workspace: String, val root: String, val id: Uuid, val release: CliRelease, history: CliHistoryEntry?,
    private val archive: CliConversationRepository? = null,
) {
    val agent = release.manifest.id
    val editor by lazy { ChatInputState() }
    lateinit var job: Job
    private val initial = Conversation.ofId(id).copy(
        title = history?.title.orEmpty(),
        messageNodes = history?.let { TerminalTranscript().history(it.turns) }.orEmpty(),
    )
    private val current = MutableStateFlow(CliLiveState(TerminalChatState(initial), history?.id))
    val state = current.asStateFlow()
    @Volatile var ptyFallback = false
    private data class Event(val type: String, val text: String? = null, val line: JsonObject? = null,
                             val photos: List<UIMessagePart.Image> = emptyList())
    private val queue = Channel<Event>(32)
    private var answer = ""
    private var savedCount = 0
    private var savedAt = 0L
    private var dirty = false

    suspend fun restore(native: String) {
        val (header, nodes) = archive?.load(workspace, agent, native) ?: return
        savedCount = nodes.size
        updateChat { it.copy(conversation = it.conversation.copy(title = header.title, messageNodes = nodes)) }
    }

    private suspend fun checkpoint(force: Boolean) {
        val snapshot = state.value
        val native = snapshot.session ?: return
        if (!dirty || archive == null || !force && System.nanoTime() - savedAt < 500_000_000) return
        val nodes = snapshot.chat.conversation.messageNodes
        archive.save(workspace, agent, native, nodes, (savedCount - 1).coerceAtLeast(0), snapshot.chat.busy)
        savedCount = nodes.size
        savedAt = System.nanoTime()
        dirty = false
    }
    private fun updateChat(change: (TerminalChatState) -> TerminalChatState) =
        current.update { it.copy(chat = change(it.chat)) }

    fun send(text: String, photos: List<UIMessagePart.Image>): Boolean {
        if (!state.value.chat.canControl || (text.isBlank() && photos.isEmpty()) || text.length > 32000 ||
            photos.size > 4 || photos.isNotEmpty() && "images" !in release.manifest.capabilities) return false
        updateChat { it.copy(sending = true) }
        if (queue.trySend(Event("send", text, photos = photos)).isSuccess) return true
        updateChat { it.copy(sending = false) }
        return false
    }
    fun decide(request: JsonObject, allow: Boolean) = queue.trySend(Event(if (allow) "allow" else "deny", line = request))
    fun cancel() = queue.trySend(Event("cancel"))
    fun model(name: String) = queue.trySend(Event("model", name))
    fun failed() = current.update { it.copy(exited = true, approval = null,
        chat = it.chat.copy(ready = false, sending = false, busy = false, interrupted = true)) }

    suspend fun run(process: Process, parse: (String) -> String, bridge: CliImageBridge?,
                    onBound: (String) -> Unit) = coroutineScope {
        val writer = process.outputStream.bufferedWriter()
        val reader = launch {
            process.inputStream.buffered().use { stream ->
                while (true) {
                    val line = stream.frame() ?: break
                    if (line.isNotBlank()) queue.send(Event("line", line = Json.parseToJsonElement(line).jsonObject))
                }
            }
            queue.close()
        }
        val errors = launch {
            val buffer = ByteArray(8192)
            process.errorStream.use { while (it.read(buffer) >= 0) ensureActive() }
        }
        val timeout = launch { delay(30000); if (!state.value.chat.ready) error("CLI handshake timed out") }
        try {
            var event = Event("start")
            while (isActive) {
                val s = state.value
                if (event.type == "allow" || event.type == "deny") {
                    if (s.approval != null && s.approval === event.line && !s.exited) {
                        current.update { it.copy(approval = null) }
                        writer.write(s.approval.getValue(event.type).jsonObject.toString() + "\n")
                        writer.flush()
                    }
                } else if ((event.type != "model" || s.chat.ready && !s.chat.busy && event.text in s.models) &&
                    (event.type != "cancel" || s.chat.busy && "cancel" in release.manifest.capabilities)) {
                    val batch = if (event.photos.isEmpty()) null else
                        checkNotNull(bridge).prepare(null, event.photos, event.text.orEmpty())
                    val input = buildJsonObject {
                        put("type", event.type)
                        put("session", s.session)
                        put("turn", s.turn)
                        put("text", event.text)
                        put("model", if (event.type == "model") event.text else s.chat.model)
                        event.line?.let { put("line", it) }
                        batch?.let { put("images", JsonArray(it.files.map { f -> JsonPrimitive("$CLI_IMAGE_MOUNT/${f.name}") })) }
                    }
                    val result = Json.parseToJsonElement(parse(input.toString())).jsonObject
                    check("__error" !in result && result["error"]?.jsonPrimitive?.booleanOrNull != true &&
                        result["login"]?.jsonPrimitive?.booleanOrNull != true)
                    val writes = result["write"]?.jsonArray.orEmpty()
                    check(writes.size <= 8 && (event.type != "send" || writes.size == 1))
                    // Once initialized, unsolicited frames cannot produce stdin. Only an explicit
                    // user action can answer a request, even when the CLI prints approval-like text.
                    check(event.type != "line" || !s.chat.ready || writes.isEmpty())
                    // A session/open handshake or user turn can have effects even if its reply is lost.
                    if (event.type == "send" || event.type == "line" && writes.isNotEmpty()) ptyFallback = false
                    if (event.type == "model") updateChat { it.copy(model = event.text) }
                    if (event.type == "send") {
                        answer = ""
                        val user = UIMessage.user(event.text.orEmpty())
                        val node = MessageNode.of(user.copy(parts = user.parts + event.photos))
                        updateChat { it.copy(sending = false, busy = true, conversation = it.conversation.copy(
                            messageNodes = it.conversation.messageNodes + node)) }
                        dirty = true
                        checkpoint(true)
                    }
                    for (line in writes) writer.write(line.jsonObject.toString() + "\n")
                    if (writes.isNotEmpty()) writer.flush()
                    reduce(result)
                    if (s.session == null) state.value.session?.let(onBound)
                    if ("delta" in result || "done" in result) dirty = true
                    checkpoint("done" in result || s.session == null)
                    if (state.value.chat.ready) timeout.cancel()
                }
                event = queue.receive()
            }
        } finally {
            process.terminateWorkspaceTree()
            reader.cancel()
            errors.cancel()
            timeout.cancel()
            withContext(NonCancellable) { checkpoint(true) }
        }
    }

    private fun reduce(result: JsonObject) {
        fun text(key: String) = result[key]?.jsonPrimitive?.contentOrNull
        text("session")?.let { native ->
            require(native.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,159}")))
            check(state.value.session == null || state.value.session == native)
            current.update { it.copy(session = native) }
        }
        if (result["ready"]?.jsonPrimitive?.booleanOrNull == true) updateChat { it.copy(ready = true) }
        text("turn")?.let { turn -> current.update { it.copy(turn = turn) } }
        text("tool")?.let { name -> current.update { it.copy(tool = name.take(160).ifBlank { null }) } }
        result["models"]?.jsonArray?.let { models ->
            current.update { it.copy(models = models.take(200).map { m -> m.jsonPrimitive.content }.filter { n -> n.length <= 160 }) }
        }
        result["approval"]?.jsonObject?.let { request ->
            check(state.value.approval == null && state.value.chat.busy && "approval" in release.manifest.capabilities)
            check(request.getValue("description").toString().length <= 4096)
            current.update { it.copy(approval = request) }
        }
        text("delta")?.takeIf { state.value.chat.busy && it.isNotEmpty() }?.let { delta ->
            val first = answer.isEmpty()
            check(answer.length + delta.length <= 2_000_000)
            answer += delta
            updateChat { chat ->
                val nodes = chat.conversation.messageNodes
                val next = if (first) nodes + MessageNode.of(UIMessage.assistant(answer)) else
                    nodes.dropLast(1) + nodes.last().copy(messages = listOf(
                        nodes.last().currentMessage.copy(parts = listOf(UIMessagePart.Text(answer)))))
                chat.copy(conversation = chat.conversation.copy(messageNodes = next))
            }
        }
        if (result["done"]?.jsonPrimitive?.booleanOrNull == true) current.update {
            it.copy(chat = it.chat.copy(busy = false), turn = null, tool = null, approval = null)
        }
    }
}

private fun BufferedInputStream.frame(): String? {
    val buffer = ByteArrayOutputStream()
    while (true) {
        val b = read()
        if (b == -1) return null
        if (b == 10) return buffer.toByteArray().decodeToString(throwOnInvalidSequence = true)
        require(buffer.size() < 512 * 1024)
        buffer.write(b)
    }
}
