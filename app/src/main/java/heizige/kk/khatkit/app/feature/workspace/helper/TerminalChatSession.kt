package heizige.kk.khatkit.app.feature.workspace.helper

import heizige.kk.khatkit.terminal.api.TerminalSession
import heizige.kk.khatkit.ai.core.MessageRole
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.model.MessageNode
import heizige.kk.khatkit.app.feature.orca.data.OrcaCli
import heizige.kk.khatkit.app.feature.orca.data.CliControl
import heizige.kk.khatkit.app.feature.orca.helper.CliModel
import heizige.kk.khatkit.app.feature.orca.data.control
import heizige.kk.khatkit.app.feature.orca.data.CliHistoryEntry
import heizige.kk.khatkit.app.feature.orca.data.CliHistoryTurn as Turn
import heizige.kk.khatkit.app.feature.chat.hooks.ChatInputState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.uuid.Uuid
import heizige.kk.khatkit.engine.WasmScriptEngine
import kotlinx.serialization.json.*

/** A live view of one PTY, not an assistant conversation or a second model request. Main thread only. */
internal class TerminalChatSession(
    private val screen: () -> TerminalFrame,
    private val running: () -> Boolean,
    private val paste: (String) -> Unit,
    private val enter: () -> Unit,
    val cli: OrcaCli? = null,
    val conversationId: Uuid = Uuid.random(),
    val images: CliImageBridge? = null,
    profile: TerminalProfile? = null,
    private val keys: (String) -> Unit = {},
) {
    constructor(
        session: TerminalSession, cli: OrcaCli? = null, id: Uuid = Uuid.random(),
        images: CliImageBridge? = null, profile: TerminalProfile? = null,
    ) : this(
        screen = { session.emulator?.chatFrame(cli, profile) ?: TerminalFrame("") },
        running = { session.isRunning && session.emulator != null },
        paste = { session.emulator?.paste(it) },
        enter = { session.write("\r") },
        cli = cli,
        conversationId = id,
        images = images,
        profile = profile,
        keys = { session.write(it) },
    )

    private val mutable = MutableStateFlow(TerminalChatState(conversation = Conversation.ofId(conversationId)))
    val state = mutable.asStateFlow()
    // Attachments and voice edits belong to the tab, not to the currently visible route.
    val editor by lazy { ChatInputState().apply { setMessageText(state.value.draft) } }
    val imageSupport get() = models.imageSupport(state.value.modelId, state.value.model)
    private val transcript = TerminalTranscript(profile)
    private var reader: Job? = null
    private val historyRequests = MutableStateFlow(0L)
    private val nativeChanges = MutableStateFlow(0L)
    private var lastOutput: String? = null
    private var dynamic = false
    private var parsed: Pair<TerminalFrame, JsonObject>? = null
    private var lastNative = emptyList<Turn>()
    private var pending: String? = null
    var models: List<CliModel> = emptyList()
        private set

    fun setModels(entries: List<CliModel>) {
        models = entries
        refresh()
    }

    private val mutableSessionId = MutableStateFlow<String?>(null)
    val sessionId = mutableSessionId.asStateFlow()

    fun restore(entry: CliHistoryEntry) {
        check(entry.cli == cli && (sessionId.value == null || sessionId.value == entry.id))
        mutableSessionId.value = entry.id
        lastNative = entry.turns
        val nodes = transcript.history(entry.turns)
        mutable.update { it.copy(conversation = it.conversation.copy(title = entry.title, messageNodes = nodes)) }
    }

    fun questions() = transcript.questions()

    // Full-screen CLIs can replace their entire buffer before the chat page is ever opened.
    // Observe one conflated stream per CLI tab, never one reader per screen or per token.
    fun startSync(
        scope: CoroutineScope,
        changes: StateFlow<Long>,
        readHistory: (suspend (String?) -> List<CliHistoryEntry>)? = null,
        available: (CliHistoryEntry) -> Boolean = { true },
        wasm: ByteArray? = null,
    ) {
        if (reader != null) return
        dynamic = wasm != null
        reader = scope.launch {
            if (wasm != null) launch {
                try {
                    WasmScriptEngine.Parser(wasm).use { parser ->
                        changes.collect {
                            val frame = screen()
                            val output = withContext(Dispatchers.Default) {
                                val event = buildJsonObject {
                                    put("type", "frame")
                                    put("above", frame.output.takeLast(48000))
                                    put("cursor", frame.cursorLine)
                                    put("input", frame.input)
                                }
                                Json.parseToJsonElement(parser.handle(event.toString())).jsonObject
                            }
                            check("__error" !in output)
                            parsed = frame to output
                            refresh(screen())
                            delay(120)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    parsed = null
                    mutable.update { it.copy(ready = false, needsTerminal = true) }
                }
            }
            if (readHistory != null) {
                val readLock = Mutex()
                suspend fun sync(): Boolean = readLock.withLock {
                    val id = sessionId.value
                    if (id == null && questions().isEmpty()) return false
                    val entries = try {
                        readHistory(id)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        return false
                    }
                    if (state.value.sending || sessionId.value != id) return false
                    val current = questions()
                    val entry = entries.singleOrNull { candidate ->
                        candidate.cli == cli && if (id != null) candidate.id == id else {
                            candidate.matchesQuestions(current) && available(candidate)
                        }
                    } ?: return false
                    val latest = entry.turns.lastOrNull() ?: return false
                    if (pending != null) {
                        if (latest.question.trim() != pending || entry.turns == lastNative) return false
                        pending = null
                    }
                    if (entry.turns != lastNative) {
                        restore(entry)
                    } else if (entry.title.isNotBlank() && entry.title != mutable.value.conversation.title) {
                        mutable.update { it.copy(conversation = it.conversation.copy(title = entry.title)) }
                    }
                    latest.reply.isNotBlank()
                }
                // A throttled read keeps up with writers that update during a long redraw. The
                // trailing read also catches a DB transaction committed after the final repaint.
                launch {
                    nativeChanges.collect {
                        if (sessionId.value != null) sync()
                        delay(600)
                    }
                }
                launch {
                    historyRequests.collectLatest {
                        delay(280)
                        if (!sync()) {
                            delay(1_300)
                            sync()
                        }
                    }
                }
            }
            if (wasm == null) changes.collect {
                refresh(screen())
                delay(120)
            }
        }
    }

    fun stopSync() {
        reader?.cancel()
        reader = null
    }

    fun edit(text: String) {
        mutable.update { it.copy(draft = text, interrupted = false, controlFailed = false) }
    }

    /** Opening the chat page is itself a read event. Never write a wake-up key to the PTY. */
    fun refresh() {
        refresh(screen())
        historyRequests.value++
    }

    private fun refresh(frame: TerminalFrame) {
        // A paste can cause several onTextChanged callbacks before Enter. Freeze the
        // pre-send transcript so none of those repaints becomes a committed question.
        if (state.value.sending) return
        // Once associated, the CLI transcript is authoritative. Menus, spinners, resize
        // artefacts and the dimmed columns beside a floating dialog can never mutate it.
        val bound = sessionId.value != null
        val blocked = frame.dialog || frame.overlay || frame.input?.startsWith('/') == true
        val result = parsed?.takeIf { it.first.output == frame.output && it.first.cursorLine == frame.cursorLine }?.second
        val output = if (dynamic) result?.get("output")?.jsonPrimitive?.contentOrNull else frame.output
        val nodes = if (bound || blocked || output == null) null else transcript.render(output)
        val changed = !blocked && lastOutput != frame.output
        if (changed) lastOutput = frame.output
        val catalogModel = frame.model?.let { label ->
            val matches = models.filter { label.startsWith(it.label, ignoreCase = true) || label == it.id }
            matches.singleOrNull { it.id == state.value.modelId } ?: matches.singleOrNull { it.label == label }
                ?: matches.singleOrNull()
        }
        mutable.update { old ->
            old.copy(
                conversation = if (nodes == null) old.conversation else old.conversation.copy(messageNodes = nodes),
                mode = if (blocked) old.mode else frame.mode,
                model = if (blocked) old.model else catalogModel?.label ?: frame.model ?: old.model,
                modelId = if (blocked || frame.model == null) old.modelId else catalogModel?.id,
                effort = if (blocked || frame.model == null) old.effort else catalogModel?.efforts?.firstOrNull { level ->
                    frame.model.endsWith("· $level", ignoreCase = true) || frame.model.endsWith("·$level", ignoreCase = true)
                },
                busy = frame.busy,
                needsTerminal = frame.dialog,
                pendingInput = !frame.input.isNullOrBlank(),
                ready = running() && frame.input != null && !frame.overlay &&
                    (!dynamic || result?.get("ready")?.jsonPrimitive?.booleanOrNull == true),
            )
        }
        if (changed) {
            if (bound) nativeChanges.value++
            historyRequests.value++
        }
    }

    /** Writes target only the selected tab. Never send Enter to login, an approval or a different menu. */
    suspend fun control(action: CliControl, value: String? = null, selected: () -> Boolean) {
        val command = cli?.control(action, value) ?: return
        if (!selected() || !running() || state.value.sending) return
        val before = screen()
        refresh(before)
        if (before.dialog || before.picker != null) return
        if (action == CliControl.Stop) {
            if (!before.busy) return
        } else if (!state.value.canControl) return
        mutable.update { it.copy(sending = true, controlFailed = false) }
        try {
            if (cli == OrcaCli.Codex && command.submit) {
                // Codex interprets a multi-byte command as pasted text, not a slash action.
                for (char in command.text) {
                    if (!selected() || !running() || screen().dialog) return
                    keys(char.toString())
                    delay(35)
                }
            } else keys(command.text)
            if (command.submit) {
                repeat(10) {
                    delay(70)
                    if (!selected() || !running()) return
                    val frame = screen()
                    if (frame.dialog || frame.picker != null || frame.busy || frame.marker != before.marker) return
                    if (frame.input == command.text) {
                        enter()
                        delay(180)
                        return
                    }
                }
            } else delay(180)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: RuntimeException) {
            mutable.update { it.copy(interrupted = true) }
        } finally {
            mutable.update { it.copy(sending = false) }
            refresh()
        }
    }

    /** Catalog choices are applied to the live PTY. Never send a search or Enter to a
     * confirmation dialog or to an editor after the user navigated to a different tab. */
    suspend fun chooseModel(model: CliModel, effort: String? = null, selected: () -> Boolean) {
        val tool = cli ?: return
        if (model !in models || !selected() || !running() || state.value.sending) return
        if (effort != null && effort !in model.efforts && effort != "default") return
        refresh(screen())
        if (!state.value.canControl) return
        val input = when (tool) {
            OrcaCli.OpenCode -> "/models"
            OrcaCli.Codex -> "/model"
            OrcaCli.Claude -> if (effort != null) "/effort $effort" else "/model ${model.id}"
            OrcaCli.Gemini, OrcaCli.Aider -> "/model ${model.id}"
        }
        mutable.update { it.copy(sending = true, controlFailed = false) }
        var applied = false
        fun valid() = selected() && running() && !screen().dialog
        suspend fun waitUntil(condition: (TerminalFrame) -> Boolean): Boolean {
            repeat(22) {
                delay(65)
                if (!valid()) return false
                if (condition(screen())) return true
            }
            return false
        }
        suspend fun selectMenu(label: String, variant: Boolean): Boolean {
            if (!waitUntil { it.picker?.effort == variant }) return false
            if (tool == OrcaCli.OpenCode) {
                // OpenCode searches display names, not provider/model IDs. Let its backend filter,
                // then require an exact, highlighted match before pressing Enter.
                if (label.isBlank() || label.any(Char::isISOControl)) return false
                keys(label)
            }
            val seen = mutableSetOf<String>()
            for (step in 0..60) {
                if (!valid()) return false
                val menu = screen().picker ?: return false
                if (menu.effort != variant) return false
                val current = menu.highlighted
                if (current != null && (current.equals(label, true) ||
                        tool == OrcaCli.Codex && (current.substringBefore(' ').equals(label, true) ||
                            !variant && current.substringBefore(' ').equals(model.id, true)))) {
                    if (!valid() || screen().picker != menu) return false
                    enter()
                    return true
                }
                if (tool == OrcaCli.OpenCode) {
                    if (step >= 18) return false
                } else if (current != null) {
                    if (!seen.add(current)) return false
                    keys("\u001b[B")
                }
                delay(90)
            }
            return false
        }
        try {
            if (tool == OrcaCli.Codex) {
                for (char in input) {
                    if (!valid()) return
                    keys(char.toString())
                    delay(35)
                }
            } else keys(input)
            if (!waitUntil { it.input == input && it.picker == null && !it.busy }) return
            enter()
            if (tool == OrcaCli.OpenCode || tool == OrcaCli.Codex) {
                if (!selectMenu(model.label, false)) return
                if (!waitUntil { it.picker?.effort == true || it.picker == null && it.input != null && !it.overlay }) return
                if (screen().picker?.effort == true) {
                    val desired = effort ?: if (tool == OrcaCli.OpenCode) "default" else screen().picker?.highlighted ?: return
                    if (!selectMenu(desired, true)) return
                }
            }
            applied = waitUntil { frame ->
                frame.picker == null && frame.input == "" && !frame.overlay &&
                    (tool != OrcaCli.OpenCode || frame.model?.startsWith(model.label, true) == true)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: RuntimeException) {
            // Failed writes must not be retried on a different prompt.
        } finally {
            if (!applied && selected() && running() && screen().let { it.picker != null && !it.dialog }) {
                runCatching { keys("\u001b") }
            }
            mutable.update { it.copy(sending = false, controlFailed = !applied) }
            refresh()
            if (applied) mutable.update { it.copy(model = model.label, modelId = model.id, effort = effort ?: it.effort) }
        }
    }

    suspend fun send(stillSelected: () -> Boolean) {
        sendWithImages(emptyList(), false, stillSelected)
    }

    suspend fun sendWithImages(
        attachments: List<UIMessagePart.Image>,
        confirmedUnknown: Boolean,
        stillSelected: () -> Boolean,
    ): Boolean {
        if (state.value.sending || !stillSelected()) return false
        val original = screen()
        refresh(original)
        val before = state.value
        if (!before.canControl || before.invalidInput || before.draft.isBlank() && attachments.isEmpty()) return false
        fun permitsImages() = attachments.isEmpty() || when (imageSupport) {
            ImageSupport.Supported -> true
            ImageSupport.Unsupported -> false
            ImageSupport.Unknown -> confirmedUnknown
        }
        if (!permitsImages()) return false
        mutable.update { it.copy(sending = true) }
        var submitted = false
        var batch: CliImageBatch? = null
        var pasted = false
        try {
            if (attachments.isNotEmpty()) {
                val bridge = images ?: return false
                val tool = cli ?: return false
                withContext(Dispatchers.IO) { batch = bridge.prepare(tool, attachments, before.draft) }
                if (!stillSelected() || !running() || state.value.draft != before.draft || !permitsImages()) return false
                val check = screen()
                if (check.model != original.model || check.mode != original.mode || check.marker != original.marker ||
                    check.dialog || check.busy || check.overlay || check.input != "") return false
            }
            val body = batch?.wire ?: before.draft
            // Keep the original no-late-Enter guarantee across file copying and bracketed paste.
            paste(body)
            pasted = true
            delay(120)
            if (!stillSelected() || !running()) return false
            val frame = screen()
            if (frame.marker != original.marker || frame.mode != original.mode || frame.input == null ||
                frame.overlay || frame.busy || frame.dialogOutsideEditor
            ) return false
            if (frame.dialog && frame.input != body.trim()) return false
            if (frame.input.isBlank() && frame.output != original.output) return false
            if (frame.input.isNotBlank() && frame.input != body.trim()) return false
            if (batch != null && (frame.model != original.model || !permitsImages())) return false
            enter()
            submitted = true
            val nodes = transcript.sent(body, batch)
            if (sessionId.value != null) pending = body.trim()
            mutable.update { it.copy(conversation = it.conversation.copy(messageNodes = nodes)) }
            return true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return false
        } finally {
            if (!submitted && batch != null) withContext(NonCancellable + Dispatchers.IO) { batch.discard() }
            mutable.update {
                it.copy(
                    sending = false,
                    draft = if (submitted && it.draft == before.draft) "" else it.draft,
                    interrupted = !submitted && (pasted || attachments.isEmpty()),
                )
            }
            refresh()
        }
    }
}

internal data class TerminalChatState(
    val conversation: Conversation = Conversation.ofId(Uuid.random()),
    val draft: String = "",
    val mode: String? = null,
    val model: String? = null,
    val modelId: String? = null,
    val effort: String? = null,
    val controlFailed: Boolean = false,
    val busy: Boolean = false,
    val ready: Boolean = false,
    val needsTerminal: Boolean = false,
    val pendingInput: Boolean = false,
    val sending: Boolean = false,
    val interrupted: Boolean = false,
) {
    // An unbracketed newline is a second submission. Control sequences and multiline
    // pastes belong in the terminal, not in the chat transport.
    val invalidInput get() = draft.any { it.isISOControl() } || draft.toByteArray().size > 4000
    val canControl get() = ready && !sending && !needsTerminal && !pendingInput && !interrupted && !busy
    val canSend get() = canControl && draft.isNotBlank() && !invalidInput
}

/** Compare complete questions, not the newest file or a substring of a prompt. */
internal fun CliHistoryEntry.matchesQuestions(questions: List<String>): Boolean {
    if (questions.isEmpty() || turns.isEmpty()) return false
    val size = minOf(turns.size, questions.size)
    return turns.takeLast(size).map { it.question.trim() } == questions.takeLast(size)
}

/** Full-screen CLIs redraw existing rows. Project the current buffer, never append every repaint. */
internal class TerminalTranscript(profile: TerminalProfile? = null) {
    private val parser = TerminalChatParser(profile)
    private var nodes = emptyList<MessageNode>()
    private var previous = emptyList<String>()
    private var submitted: String? = null
    private var baseline = emptyList<String>()
    private val nativeReplies = mutableSetOf<Uuid>()
    private val sentImages = linkedMapOf<String, CliImageBatch>()

    // Keep transport text for matching native echoes, but never expose it in the message list.
    fun questions() = nodes.filter { it.role == MessageRole.USER }.map { it.currentMessage.toText().trim() }

    private fun display(raw: List<MessageNode>): List<MessageNode> = raw.map { node ->
        if (node.role != MessageRole.USER) return@map node
        val wire = node.currentMessage.toText()
        val batch = sentImages[wire]
        val text = batch?.caption ?: cliDisplayQuestion(wire)
        if (batch == null && text == wire) return@map node
        val parts = buildList<UIMessagePart> {
            if (text.isNotBlank()) add(UIMessagePart.Text(text))
            if (batch != null) addAll(batch.images)
        }
        node.copy(messages = listOf(node.currentMessage.copy(parts = parts)))
    }

    // While writing, a CLI can save a user record before its answer, or repaint the
    // rendered (wrapped, de-formatted) version after saving the final Markdown.
    fun history(turns: List<Turn>): List<MessageNode> {
        if (turns.isEmpty()) return display(nodes)
        return display(merge(turns, native = true))
    }

    fun sent(body: String, batch: CliImageBatch? = null): List<MessageNode> {
        if (batch != null) {
            sentImages[body] = batch
            if (sentImages.size > 80) sentImages.remove(sentImages.keys.first())
        }
        submitted = body
        baseline = previous
        nodes = (nodes + MessageNode.of(UIMessage.user(body))).takeLast(80)
        return display(nodes)
    }

    fun render(frame: String): List<MessageNode> = display(renderRaw(frame))

    private fun renderRaw(frame: String): List<MessageNode> {
        val lines = parser.lines(frame)
        if (lines == previous) return nodes
        previous = lines
        val body = submitted
        if (body != null) {
            // Scrollback is a sliding window. Its new start may be a suffix of the
            // baseline rather than its first line, especially on repeated questions.
            val common = lines.indices.firstOrNull { lines[it] != baseline.getOrNull(it) } ?: lines.size
            val overlap = if (common > 0) common else (minOf(lines.size, baseline.size) downTo 1).firstOrNull { n ->
                baseline.subList(baseline.size - n, baseline.size) == lines.subList(0, n)
            } ?: 0
            val fresh = lines.drop(overlap)
            val echo = fresh.indexOfFirst { parser.question(it) == body.trim() }.let { index ->
                if (index >= 0) index else fresh.indexOfFirst { it.isNotBlank() }.takeIf {
                    it >= 0 && fresh[it].trim() == body.trim()
                } ?: -1
            }
            val afterEcho = if (echo < 0) fresh else fresh.drop(echo + 1)
            if (fresh.any { parser.question(it) != null }) {
                // A real prompt lets us switch back to the same window merge as terminal input.
                submitted = null
                baseline = emptyList()
            }
            if (echo >= 0 || submitted != null) {
                if (afterEcho.isEmpty()) return nodes
                val turns = parse(afterEcho, body)
                return merge(turns, fromSubmitted = true)
            }
        }
        val turns = parse(lines)
        return if (turns.isEmpty()) continueReply(lines) else merge(turns)
    }

    private fun parse(lines: List<String>, initial: String? = null): List<Turn> = buildList {
        var question = initial
        val reply = StringBuilder()
        fun finish() {
            question?.let { add(Turn(it, reply.toString().trim())) }
            reply.clear()
        }
        var fence: String? = null
        var echo = false
        for (line in lines) {
            val next = if (fence == null) parser.question(line) else null
            if (next != null) {
                finish()
                question = next
                echo = false
            } else if (question != null) {
                val row = line.trimStart()
                if (fence != null) {
                    if (row.startsWith(fence) && row.trim(fence[0]).isEmpty()) fence = null
                } else if (row.startsWith("```") || row.startsWith("~~~")) {
                    fence = row.takeWhile { it == row[0] }
                } else if (!echo && reply.isBlank() && row == question.trim()) {
                    // One leading, unmarked PTY echo only. Keep a later quote or genuine repeated answer.
                    echo = true
                    continue
                }
                reply.appendLine(line)
            }
        }
        finish()
    }.takeLast(80)

    private fun merge(turns: List<Turn>, fromSubmitted: Boolean = false, native: Boolean = false): List<MessageNode> {
        val users = nodes.indices.filter { nodes[it].role == MessageRole.USER }
        fun answer(index: Int) = nodes.getOrNull(index + 1)?.takeIf { it.role == MessageRole.ASSISTANT }
        val known = users.map { Turn(nodes[it].currentMessage.toText(), answer(it)?.currentMessage?.toText().orEmpty()) }
        val offset = if (fromSubmitted) users.lastIndex else align(known, turns)
        if (offset + turns.size < known.size) return nodes // incomplete repaint
        // Native records replace the window. Do not preserve earlier, untrusted TUI fragments.
        val result = if (native) mutableListOf() else nodes.take(users.getOrNull(offset.coerceAtLeast(0)) ?: nodes.size).toMutableList()
        turns.forEachIndexed { index, turn ->
            val existing = users.getOrNull(index + offset)
            result += if (existing == null) MessageNode.of(UIMessage.user(turn.question)) else nodes[existing]
            val prior = existing?.let { answer(it) }
            when {
                !native && prior != null && prior.id in nativeReplies -> result += prior
                prior != null && (turn.reply.isEmpty() || prior.currentMessage.toText() == turn.reply) -> result += prior
                prior != null -> result += prior.copy(messages = listOf(
                    prior.currentMessage.copy(parts = listOf(UIMessagePart.Text(turn.reply))),
                ))
                turn.reply.isNotEmpty() -> result += MessageNode.of(UIMessage.assistant(turn.reply))
            }
            if (native && turn.reply.isNotEmpty()) nativeReplies += result.last().id
        }
        nodes = result.takeLast(80)
        if (nativeReplies.isNotEmpty()) nativeReplies.retainAll(nodes.map { it.id }.toSet())
        return nodes
    }

    // Return the position of the first visible turn in our retained window. Negative offsets
    // mean a resize revealed older turns. Matching replies disambiguate repeated questions.
    private fun align(known: List<Turn>, turns: List<Turn>): Int {
        if (known.isEmpty()) return 0
        var best = known.size
        var score = 0
        for (offset in (1 - turns.size)..known.lastIndex) {
            val start = maxOf(0, -offset)
            val end = minOf(turns.size, known.size - offset)
            if (offset != 0 && end + offset < known.size) continue
            var matches = 0
            for (i in start until end) {
                val prior = known[i + offset]
                if (prior.question != turns[i].question) {
                    matches = 0
                    break
                }
                matches++
                if (prior.reply.isNotEmpty() && prior.reply == turns[i].reply) matches += 2
            }
            if (matches > score || matches == score && matches > 0 && offset == 0) {
                score = matches
                best = offset
            }
        }
        return best
    }

    // Ignore empty redraws, welcome screens and menus. A reply can still grow after its
    // question has scrolled away, but only stitch text when the two windows overlap.
    private fun continueReply(lines: List<String>): List<MessageNode> {
        val last = nodes.lastOrNull() ?: return nodes
        if (lines.isEmpty() || last.id in nativeReplies || last.currentMessage.role != MessageRole.ASSISTANT) return nodes
        val old = last.currentMessage.toText()
        val tail = old.lines()
        val start = lines.indexOfFirst { it.isNotBlank() }
        if (start < 0) return nodes
        val overlap = (minOf(tail.size, lines.size - start) downTo 1).firstOrNull { n ->
            tail.subList(tail.size - n, tail.size) == lines.subList(start, start + n)
        } ?: return nodes
        val extra = lines.drop(start + overlap)
        if (extra.isEmpty()) return nodes
        val text = (old + "\n" + extra.joinToString("\n")).takeLast(48_000)
        val updated = last.currentMessage.copy(parts = listOf(UIMessagePart.Text(text)))
        nodes = nodes.dropLast(1) + last.copy(messages = listOf(updated))
        return nodes
    }
}
