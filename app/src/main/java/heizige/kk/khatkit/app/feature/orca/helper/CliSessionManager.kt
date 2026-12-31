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
    internal val cards: CliCardExecutions,
    @ApplicationContext private val context: Context,
) {
    private val active = MutableStateFlow<Map<Uuid, CliChatSession>>(emptyMap())
    internal val sessions = active.asStateFlow()
    internal val writers = CliWriters()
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
                       history: CliHistoryEntry? = null, grant: CliCardGrant? = null): CliChatSession {
        require(release in adapters.releases.value.orEmpty() && release.manifest.transport.primary == "stdio")
        require(history == null || (history.cli.executable == release.manifest.id && history.resumeArguments() != null))
        if (history != null) {
            check(!writers.reserved(CliWriters.Key(root, release.manifest.id, history.id))) { "native_writer_busy" }
            active.value.values.find { it.workspace == workspace && it.agent == release.manifest.id &&
                it.state.value.session == history.id }?.let { return it }
        }
        val execution = grant?.let {
            require(release.manifest.supportsCards)
            cards.create(CliCardOwner(workspace, root, release.manifest.id, release.sha256, id.toString()))
        }
        val host = execution?.let { runtime ->
            CliCardMcpHost(runtime.owner, requireNotNull(grant), runtime) {
                active.value[id]?.execution === runtime && !adapters.isRevoked(release)
            }
        }
        val session = CliChatSession(workspace, root, id, release, history, archive, execution, host, workspaces)
        check(id !in active.value)
        active.update { it + (id to session) }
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
                        val server = host?.let(::CliCardServer)
                        var config: java.io.File? = null
                        try {
                            val endpoint = server?.start()
                            if (host != null && session.agent == "claude") {
                                config = java.io.File.createTempFile("mcp-", ".json", context.cacheDir).canonicalFile
                                config.writeText(host.claudeConfig(requireNotNull(endpoint)).toString())
                            }
                            val process = workspaces.openCli(workspace, session.agent, args, dir, config)
                            session.process = process
                            try {
                                session.run(process, parser::handle, bridge, endpoint) { native ->
                                    check(!writers.reserved(CliWriters.Key(root, session.agent, native)))
                                    bindings.edit().putString("$workspace:${session.agent}:$id", native).apply()
                                }
                            } finally {
                                if (process.isAlive) process.terminateWorkspaceTree()
                            }
                        } finally {
                            config?.delete()
                            server?.close()
                        }
                    }
                } finally { dir?.deleteRecursivelyNoFollow() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                session.failed()
            } finally {
                host?.close()
                withContext(NonCancellable) { execution?.close() }
            }
        }
        return session
    }

    @Synchronized internal fun close(session: CliChatSession) {
        if (active.value[session.id] !== session) return
        session.cardHost?.close()
        session.job.cancel()
        session.job.invokeOnCompletion {
            active.update { if (it[session.id] === session) it - session.id else it }
        }
    }

    internal suspend fun transfer(session: CliChatSession, entry: CliHistoryEntry, tab: Uuid): Boolean {
        val key = CliWriters.Key(session.root, session.agent, entry.id)
        synchronized(this) {
            if (active.value[session.id] !== session || !session.job.isActive ||
                adapters.isRevoked(session.release) || !writers.reserve(key, tab)) return false
            if (!session.freeze(entry)) {
                writers.release(tab)
                return false
            }
            close(session)
        }
        return withContext(NonCancellable + Dispatchers.IO) {
            session.job.join()
            val process = session.process ?: return@withContext false
            !process.isAlive || process.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)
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
    val question: JsonObject? = null,
    val efforts: Map<String, List<String>> = emptyMap(), val effort: String? = null,
    val skills: List<JsonObject> = emptyList(), val skill: JsonObject? = null,
    val commands: List<String> = emptyList(),
    val queued: List<String> = emptyList(), val steering: String? = null,
    val epoch: Uuid? = null, val queuePaused: Boolean = false,
    val timeline: CliTimeline = CliTimeline(),
)

/** Exactly one consumer owns the parser, stdin and pending decisions for this process. */
internal class CliChatSession(
    val workspace: String, val root: String, val id: Uuid, val release: CliRelease, history: CliHistoryEntry?,
    private val archive: CliConversationRepository? = null,
    val execution: CliCardExecution? = null,
    val cardHost: CliCardMcpHost? = null,
    private val projects: WorkspaceRepository? = null,
) {
    val agent = release.manifest.id
    val capabilities = CliCapabilities(release.manifest)
    suspend fun files(query: String): List<String> = withContext(Dispatchers.IO) {
        if ("filePaths" !in capabilities || projects?.getById(workspace)?.root != root) return@withContext emptyList()
        try {
            cliFileMatches(projects.resolveProjectPath(workspace).toPath(), query)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            emptyList()
        }
    }
    val editor by lazy { ChatInputState() }
    lateinit var job: Job
    @Volatile var process: Process? = null
    private val initial = Conversation.ofId(id).copy(
        title = history?.title.orEmpty(),
        messageNodes = history?.let { TerminalTranscript().history(it.turns) }.orEmpty(),
    )
    private val current = MutableStateFlow(CliLiveState(TerminalChatState(initial), history?.id))
    val state = current.asStateFlow()
    @Volatile var ptyFallback = false
    private data class Event(val type: String, val text: String? = null, val line: JsonObject? = null,
                             val photos: List<UIMessagePart.Image> = emptyList(),
                             val expectedTurn: String? = null, val answers: JsonObject? = null,
                             val epoch: Uuid? = null)
    private val queue = Channel<Event>(32)
    private val requests = mutableListOf<JsonObject>()
    private val answered = mutableSetOf<JsonElement>()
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
        archive.save(workspace, agent, native, nodes, (savedCount - 2).coerceAtLeast(0), snapshot.chat.busy)
        savedCount = nodes.size
        savedAt = System.nanoTime()
        dirty = false
    }
    private fun updateChat(change: (TerminalChatState) -> TerminalChatState) =
        current.update { it.copy(chat = change(it.chat)) }

    @Synchronized fun freeze(entry: CliHistoryEntry): Boolean {
        val live = state.value
        if (!live.canHandoff(entry, agent) || cardHost?.pending?.value != null) return false
        return current.compareAndSet(live, live.copy(exited = true, chat = live.chat.copy(ready = false)))
    }

    @Synchronized fun send(text: String, photos: List<UIMessagePart.Image>): Boolean {
        if (!state.value.chat.canControl || (text.isBlank() && photos.isEmpty()) || text.length > 32000 ||
            photos.size > 4 || photos.isNotEmpty() && "images" !in release.manifest.capabilities) return false
        updateChat { it.copy(sending = true) }
        if (queue.trySend(Event("send", text, photos = photos)).isSuccess) return true
        updateChat { it.copy(sending = false) }
        return false
    }
    @Synchronized fun enqueue(text: String): Boolean {
        val live = state.value
        if (!live.chat.busy || live.exited || text.isBlank() || text.length > 32000 || live.queued.size >= 8) return false
        current.update { it.copy(queued = it.queued + text) }
        return true
    }
    @Synchronized fun withdraw(index: Int, expected: String) {
        current.update {
            if (it.queued.getOrNull(index) !== expected) it
            else it.copy(queued = it.queued.filterIndexed { i, _ -> i != index })
        }
    }
    @Synchronized private fun nextQueued(): Event? {
        val live = state.value
        if (!live.chat.canControl || live.queued.isEmpty() || live.queuePaused) return null
        current.update { it.copy(queued = it.queued.drop(1), chat = it.chat.copy(sending = true)) }
        return Event("send", live.queued.first())
    }
    fun steer(text: String): Boolean {
        val live = state.value
        if ("steer" !in capabilities || live.turn == null || !live.chat.busy || live.steering != null ||
            text.isBlank() || text.length > 32000) return false
        if (!current.compareAndSet(live, live.copy(steering = text))) return false
        if (queue.trySend(Event("steer", text, expectedTurn = live.turn)).isSuccess) return true
        current.update { it.copy(steering = null) }
        return false
    }
    fun answer(request: JsonObject, answers: JsonObject) =
        queue.trySend(Event("answer", line = request, answers = answers))
    fun effort(value: String) = current.update {
        if (it.chat.canControl && value in it.efforts[it.chat.model].orEmpty()) it.copy(effort = value) else it
    }
    fun skill(value: JsonObject?) = current.update {
        if (it.chat.canControl && (value == null || value in it.skills)) it.copy(skill = value) else it
    }
    fun decide(request: JsonObject, allow: Boolean) = queue.trySend(Event(if (allow) "allow" else "deny", line = request))
    @Synchronized fun cancel() {
        val live = state.value
        if (!live.chat.busy || live.epoch == null) return
        current.update { it.copy(queuePaused = true) }
        queue.trySend(Event("cancel", expectedTurn = live.turn, epoch = live.epoch))
    }
    @Synchronized fun resumeQueue() {
        val live = state.value
        if (!live.chat.canControl || live.queued.isEmpty()) return
        if (send(live.queued.first(), emptyList())) current.update { it.copy(queued = it.queued.drop(1), queuePaused = false) }
    }
    fun model(name: String) = queue.trySend(Event("model", name))
    fun failed() = current.update { it.copy(exited = true, approval = null, question = null, steering = null,
        chat = it.chat.copy(ready = false, sending = false, busy = false, interrupted = true)) }

    suspend fun run(process: Process, parse: (String) -> String, bridge: CliImageBridge?, endpoint: String? = null,
                    onBound: (String) -> Unit) = coroutineScope {
        val writer = process.outputStream.bufferedWriter()
        val reader = launch {
            process.inputStream.buffered().use { stream ->
                while (true) {
                    val line = stream.frame() ?: break
                    if (line.isNotBlank()) {
                        val frame = Json.parseToJsonElement(line).jsonObject
                        check(cardHost?.containsSecret(frame) != true)
                        queue.send(Event("line", line = frame))
                    }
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
            var pendingStop: Event? = null
            while (isActive) {
                val s = state.value
                var next: Event? = null
                if (event.type == "cancel" && event.epoch == s.epoch && agent == "codex" && s.turn == null) {
                    pendingStop = event
                } else if (event.type == "allow" || event.type == "deny") {
                    if (s.approval != null && s.approval === event.line && !s.exited) {
                        resolve(s.approval.getValue("id"), true)
                        writer.write(s.approval.getValue(event.type).jsonObject.toString() + "\n")
                        writer.flush()
                    }
                } else if ((event.type != "model" || s.chat.ready && !s.chat.busy && event.text in s.models) &&
                    (event.type != "answer" || s.question != null && event.line === s.question && !s.exited) &&
                    (event.type != "steer" || s.chat.busy && s.turn != null && event.expectedTurn == s.turn) &&
                    (event.type != "cancel" || s.chat.busy && event.epoch == s.epoch && "cancel" in release.manifest.capabilities &&
                        (event.expectedTurn == null || event.expectedTurn == s.turn))) {
                    val batch = if (event.photos.isEmpty()) null else
                        checkNotNull(bridge).prepare(null, event.photos, event.text.orEmpty())
                    val input = buildJsonObject {
                        put("type", event.type)
                        put("session", s.session)
                        put("turn", s.turn)
                        put("text", event.text)
                        put("model", if (event.type == "model") event.text else s.chat.model)
                        if (event.type == "answer") {
                            put("requestId", s.question!!.getValue("id"))
                            put("answers", requireNotNull(event.answers))
                            s.question["input"]?.let { put("questionInput", it) }
                        } else event.line?.let { put("line", it) }
                        if (event.type == "send" && release.manifest.abiVersion == 2) {
                            s.effort?.let { put("effort", it) }
                            s.skill?.let { put("skill", it) }
                        }
                        batch?.let { put("images", JsonArray(it.files.map { f -> JsonPrimitive("$CLI_IMAGE_MOUNT/${f.name}") })) }
                    }
                    val result = Json.parseToJsonElement(parse(input.toString())).jsonObject
                    check("__error" !in result && result["error"]?.jsonPrimitive?.booleanOrNull != true &&
                        result["login"]?.jsonPrimitive?.booleanOrNull != true)
                    val writes = result["write"]?.jsonArray.orEmpty()
                    check(writes.size <= 8 && (event.type !in setOf("send", "steer", "answer") || writes.size == 1))
                    if (event.type == "answer") {
                        val requestId = s.question!!.getValue("id")
                        val outgoing = writes.single().jsonObject
                        check(if (agent == "claude") outgoing["response"]?.jsonObject?.get("request_id") == requestId
                            else outgoing["id"] == requestId)
                        resolve(requestId, true)
                    }
                    // Once initialized, unsolicited frames cannot produce stdin. Only an explicit
                    // user action can answer a request, even when the CLI prints approval-like text.
                    check(event.type != "line" || !s.chat.ready || writes.isEmpty())
                    // A session/open handshake or user turn can have effects even if its reply is lost.
                    if (event.type == "send" || event.type == "line" && writes.isNotEmpty()) ptyFallback = false
                    if (event.type == "model") current.update { it.copy(chat = it.chat.copy(model = event.text), effort = null) }
                    if (event.type == "send") {
                        answer = ""
                        answered.clear()
                        current.update { it.copy(timeline = CliTimeline(), skill = null, epoch = Uuid.random(),
                            queuePaused = it.queuePaused && it.queued.isNotEmpty()) }
                        val user = UIMessage.user(event.text.orEmpty())
                        val node = MessageNode.of(user.copy(parts = user.parts + event.photos))
                        updateChat { it.copy(sending = false, busy = true, conversation = it.conversation.copy(
                            messageNodes = it.conversation.messageNodes + node)) }
                        dirty = true
                        checkpoint(true)
                    }
                    for (line in writes) {
                        val outgoing = when {
                            cardHost == null || s.chat.ready || agent == "claude" -> line.jsonObject
                            agent == "codex" -> cardHost.configureCodex(line.jsonObject, requireNotNull(endpoint), s.session)
                            else -> cardHost.configureAcp(line.jsonObject, requireNotNull(endpoint), s.session,
                                result.string("mcpHttp") == "true")
                        }
                        writer.write(outgoing.toString() + "\n")
                    }
                    if (writes.isNotEmpty()) writer.flush()
                    reduce(result)
                    if (s.session == null) state.value.session?.let(onBound)
                    if ("delta" in result || "done" in result) dirty = true
                    checkpoint("done" in result || s.session == null)
                    if (state.value.chat.ready) timeout.cancel()
                    if (result.string("done") == "true") {
                        pendingStop = null
                        if (result.string("status") in setOf("failed", "interrupted")) {
                            current.update { it.copy(queuePaused = true) }
                        } else next = nextQueued()
                    } else if (pendingStop != null && state.value.turn != null) {
                        next = pendingStop
                        pendingStop = null
                    }
                }
                event = next ?: queue.receive()
            }
        } finally {
            process.terminateWorkspaceTree()
            reader.cancel()
            errors.cancel()
            timeout.cancel()
            withContext(NonCancellable) { checkpoint(true) }
        }
    }

    private fun present() {
        val first = requests.firstOrNull()
        current.update { it.copy(question = first?.takeIf { q -> "questions" in q },
            approval = first?.takeUnless { q -> "questions" in q }) }
    }

    private fun resolve(id: JsonElement, local: Boolean) {
        requests.removeAll { it["id"] == id }
        if (local) answered.add(id)
        present()
    }

    private fun record(frame: JsonObject) {
        val live = state.value
        if ("timeline" !in capabilities || !live.chat.busy) return
        val timeline = live.timeline.reduce(frame, System.currentTimeMillis())
        if (timeline === live.timeline) return
        val nodes = live.chat.conversation.messageNodes.toMutableList()
        val index = nodes.indexOfLast { it.role == heizige.kk.khatkit.ai.core.MessageRole.USER }
        if (index < 0) return
        nodes[index] = nodes[index].withTimeline(timeline)
        current.update { it.copy(timeline = timeline,
            chat = it.chat.copy(conversation = it.chat.conversation.copy(messageNodes = nodes))) }
        dirty = true
    }

    private fun receipt(kind: String, detail: JsonObject) {
        record(buildJsonObject { putJsonObject("event") {
            put("id", Uuid.random().toString()); put("kind", kind); put("finished", true); put("detail", detail)
        } })
    }

    private fun reduce(result: JsonObject) {
        fun text(key: String) = result[key]?.jsonPrimitive?.contentOrNull
        text("session")?.let { native ->
            require(native.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,159}")))
            check(state.value.session == null || state.value.session == native)
            cardHost?.bind(native)
            current.update { it.copy(session = native) }
        }
        if (result["ready"]?.jsonPrimitive?.booleanOrNull == true) updateChat { it.copy(ready = true) }
        text("turn")?.let { turn -> current.update { it.copy(turn = turn) } }
        text("tool")?.let { name -> current.update { it.copy(tool = name.take(160).ifBlank { null }) } }
        result["models"]?.jsonArray?.let { models ->
            current.update { it.copy(models = models.take(200).map { m -> m.jsonPrimitive.content }.filter { n -> n.length <= 160 }) }
        }
        if ("effort" in capabilities) (result["efforts"] as? JsonArray)?.let { models ->
            val choices = models.take(200).associate { m ->
                m.jsonObject.string("model").orEmpty() to m.jsonObject.getValue("options").jsonArray
                    .map { it.jsonPrimitive.content }.distinct()
            }
            current.update { it.copy(efforts = choices) }
        }
        if ("skills" in capabilities) (result["skills"] as? JsonArray)?.let { list ->
            current.update { it.copy(skills = list.filterIsInstance<JsonObject>().filter { skill ->
                !skill.string("name").isNullOrBlank() && !skill.string("path").isNullOrBlank()
            }.distinctBy { skill -> skill.string("path") }) }
        }
        if ("commands" in capabilities) (result["commands"] as? JsonArray)?.let { commands ->
            val valid = commands.mapNotNull { entry ->
                (entry as? JsonObject)?.string("name") ?: (entry as? JsonPrimitive)?.contentOrNull
            }.filter { it.matches(Regex("[A-Za-z0-9:_-]{1,100}")) }.distinct().take(128)
            current.update { it.copy(commands = valid) }
        }
        (result["events"] as? JsonArray)?.forEach { record(buildJsonObject { put("event", it) }) }
        record(result)
        result["steered"]?.let { accepted ->
            state.value.steering?.let { input ->
                receipt("steer", buildJsonObject { put("text", input); put("accepted", accepted) })
                current.update { it.copy(steering = null) }
            }
        }
        result["resolved"]?.let { id ->
            if (answered.remove(id) || requests.any { it["id"] == id }) {
                receipt("serverRequest/resolved", buildJsonObject { put("id", id) })
                resolve(id, false)
            }
        }
        (result["question"] as? JsonObject)?.let { question ->
            check("questions" in capabilities && state.value.chat.busy)
            require(question.getValue("questions").jsonArray.size in 1..32)
            enqueueRequest(question)
        }
        result["approval"]?.jsonObject?.let { request ->
            check(state.value.chat.busy && "approval" in release.manifest.capabilities)
            check(request.getValue("description").toString().length <= 512 * 1024)
            enqueueRequest(request)
        }
        (text("delta") ?: text("finalText")?.takeIf { answer.isEmpty() })
            ?.takeIf { state.value.chat.busy && it.isNotEmpty() }?.let { delta ->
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
        if (result["done"]?.jsonPrimitive?.booleanOrNull == true) {
            requests.clear()
            current.update { it.copy(chat = it.chat.copy(busy = false), turn = null, tool = null, epoch = null,
                approval = null, question = null, steering = null) }
        }
    }

    private fun enqueueRequest(request: JsonObject) {
        val id = request.getValue("id")
        require(id is JsonPrimitive && id != JsonNull && requests.size < 32)
        if (id in answered || requests.any { it["id"] == id }) return
        requests += request
        present()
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
