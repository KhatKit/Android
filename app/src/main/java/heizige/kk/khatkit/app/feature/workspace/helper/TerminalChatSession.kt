package heizige.kk.khatkit.app.feature.workspace.helper

import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalSession
import heizige.kk.khatkit.ai.core.MessageRole
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.model.MessageNode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.uuid.Uuid

/** A live view of one PTY, not an assistant conversation or a second model request. Main thread only. */
internal class TerminalChatSession(
    private val screen: () -> TerminalFrame,
    private val running: () -> Boolean,
    private val paste: (String) -> Unit,
    private val enter: () -> Unit,
) {
    constructor(session: TerminalSession) : this(
        screen = { session.emulator?.chatFrame() ?: TerminalFrame("") },
        running = { session.isRunning && session.emulator != null },
        paste = { session.emulator.paste(it) },
        enter = { session.write("\r") },
    )

    private val mutable = MutableStateFlow(TerminalChatState())
    val state = mutable.asStateFlow()
    private val transcript = TerminalTranscript()
    private var reader: Job? = null

    // Full-screen CLIs can replace their entire buffer before the chat page is ever opened.
    // Observe one conflated stream per CLI tab, never one reader per screen or per token.
    fun startSync(scope: CoroutineScope, changes: StateFlow<Long>) {
        if (reader != null) return
        reader = scope.launch {
            changes.collect {
                refresh()
                delay(120)
            }
        }
    }

    fun stopSync() {
        reader?.cancel()
        reader = null
    }

    fun edit(text: String) {
        mutable.update { it.copy(draft = text, interrupted = false) }
    }

    fun refresh() = refresh(screen())

    private fun refresh(frame: TerminalFrame) {
        // A paste can cause several onTextChanged callbacks before Enter. Freeze the
        // pre-send transcript so none of those repaints becomes a committed question.
        if (state.value.sending) return
        val nodes = if (frame.dialog) null else transcript.render(frame.output)
        mutable.update { old ->
            old.copy(
                conversation = if (nodes == null) old.conversation else old.conversation.copy(messageNodes = nodes),
                needsTerminal = frame.dialog,
                pendingInput = !frame.input.isNullOrBlank(),
                ready = running() && frame.input != null,
            )
        }
    }

    suspend fun send(stillSelected: () -> Boolean) {
        if (state.value.sending || !stillSelected()) return
        val original = screen()
        refresh(original)
        val before = state.value
        if (!before.canSend) return
        val body = before.draft
        mutable.update { it.copy(sending = true) }
        var submitted = false
        try {
            // Termux negotiates bracketed paste. Check the editor again before the
            // delayed Enter: a modal or another tab may have taken over in the meantime.
            paste(body)
            delay(120)
            if (!stillSelected() || !running()) return
            val frame = screen()
            if (frame.marker != original.marker || frame.input == null || frame.dialogOutsideEditor) return
            // The pasted question itself can mention sign-in, passwords or confirmations.
            if (frame.dialog && frame.input != body.trim()) return
            if (frame.input.isBlank() && frame.output != original.output) return
            if (frame.input.isNotBlank() && frame.input != body.trim()) return
            enter()
            submitted = true
            transcript.sent(body)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: RuntimeException) {
            // A closing PTY can reject a write. Never retry a possibly partial paste.
        } finally {
            mutable.update {
                it.copy(
                    sending = false,
                    draft = if (submitted && it.draft == body) "" else it.draft,
                    interrupted = !submitted,
                )
            }
            refresh()
        }
    }
}

internal data class TerminalChatState(
    val conversation: Conversation = Conversation.ofId(Uuid.random()),
    val draft: String = "",
    val ready: Boolean = false,
    val needsTerminal: Boolean = false,
    val pendingInput: Boolean = false,
    val sending: Boolean = false,
    val interrupted: Boolean = false,
) {
    // An unbracketed newline is a second submission. Control sequences and multiline
    // pastes belong in the terminal, not in the chat transport.
    val invalidInput get() = draft.any { it.isISOControl() } || draft.toByteArray().size > 4000
    val canSend get() = ready && !sending && !needsTerminal && !pendingInput && !interrupted && draft.isNotBlank() && !invalidInput
}

private val terminalDialog = Regex(
    "sign in with|log in with|provide your own api key|enter (your |the )?(api key|password|verification code)|" +
        "press enter to (continue|confirm)|do you trust|would you like to (proceed|run|allow)|" +
        "yes, (proceed|allow)|allow (once|always)|\\[y/n]|\\(y/n\\)|登录方式|输入密码|是否允许|是否信任|确认执行",
    RegexOption.IGNORE_CASE,
)
private val prompt = Regex("^\\s*[│┃]?\\s*[›❯»>]\\s*(.*?)\\s*[│┃]?$")
private val placeholder = Regex(
    "^(explain this codebase|implement |fix |find and fix |write tests |summarize |run /review|improve documentation|use /skills|try |type your message|ask anything)",
    RegexOption.IGNORE_CASE,
)

/** Read rendered cells rather than ANSI bytes. Only the cursor row can be an editable prompt. */
internal fun TerminalEmulator.chatFrame(): TerminalFrame {
    val first = -minOf(screen.activeTranscriptRows, 300)
    var row = cursorRow
    while (row > first && screen.getLineWrap(row - 1)) row--
    return TerminalFrame(
        text = screen.getSelectedText(0, first, mColumns - 1, mRows - 1),
        cursorLine = screen.getSelectedText(0, row, mColumns - 1, cursorRow).trimEnd(),
        cursorColumn = if (row == cursorRow) cursorCol else null,
    )
}

internal class TerminalFrame(text: String, cursorLine: String = text.substringAfterLast('\n'), cursorColumn: Int? = null) {
    private val line = cursorLine.trimEnd()
    private val editor = prompt.matchEntire(line)?.groupValues?.get(1)
        ?: line.takeIf { it.trimStart().startsWith('┃') }?.trim()?.trim('┃')?.trim()
    // A grey suggestion at the start of an empty editor is not a previous user turn.
    val input = if (editor != null && cursorColumn != null && cursorColumn <= line.indexOf(editor) &&
        placeholder.containsMatchIn(editor)
    ) "" else editor
    val marker = line.firstOrNull { it in "›❯»>┃" }
    val output = if (input == null) text else text.substringBeforeLast(line)
    // Don't treat login instructions in old scrollback as a new approval request.
    // A prompt immediately after a question may itself be a confirmation editor.
    private val context = if (input == null) text.trimEnd().takeLast(1400) else {
        val above = output.trimEnd().substringAfterLast('\n')
        above + "\n" + text.substringAfterLast(line).takeLast(1400)
    }
    val dialogOutsideEditor = terminalDialog.containsMatchIn(context)
    val dialog = dialogOutsideEditor || terminalDialog.containsMatchIn(line)
}

private val divider = Regex("^[─━╭╮╰╯│┌┐└┘═\\s]{3,}$")
private val footer = Regex("^(\\? for shortcuts|[0-9]+% context left|esc to interrupt|ctrl\\+c to exit)", RegexOption.IGNORE_CASE)

/** Full-screen CLIs redraw existing rows. Project the current buffer, never append every repaint. */
internal class TerminalTranscript {
    private var nodes = emptyList<MessageNode>()
    private var previous = emptyList<String>()
    private var submitted: String? = null
    private var baseline = emptyList<String>()
    private data class Turn(val question: String, val reply: String)

    fun sent(body: String) {
        submitted = body
        baseline = previous
        nodes = (nodes + MessageNode.of(UIMessage.user(body))).takeLast(80)
    }

    fun render(frame: String): List<MessageNode> {
        val lines = frame.takeLast(48_000).lineSequence().map { it.trimEnd() }
            .filterNot { divider.matches(it) || footer.containsMatchIn(it.trimStart()) || it.trim() in markers }
            .toList().dropLastWhile(String::isBlank)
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
            val echo = fresh.indexOfFirst { (promptText(it) ?: it.trim()) == body.trim() }
            val afterEcho = if (echo < 0) fresh else fresh.drop(echo + 1)
            if (fresh.any { promptText(it) != null }) {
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
        for (line in lines) {
            val next = promptText(line)
            if (next != null) {
                finish()
                question = next
            } else if (question != null) reply.appendLine(line)
        }
        finish()
    }.takeLast(80)

    private fun merge(turns: List<Turn>, fromSubmitted: Boolean = false): List<MessageNode> {
        val users = nodes.indices.filter { nodes[it].role == MessageRole.USER }
        fun answer(index: Int) = nodes.getOrNull(index + 1)?.takeIf { it.role == MessageRole.ASSISTANT }
        val known = users.map { Turn(nodes[it].currentMessage.toText(), answer(it)?.currentMessage?.toText().orEmpty()) }
        val offset = if (fromSubmitted) users.lastIndex else align(known, turns)
        if (offset + turns.size < known.size) return nodes // incomplete repaint
        val result = nodes.take(users.getOrNull(offset.coerceAtLeast(0)) ?: nodes.size).toMutableList()
        turns.forEachIndexed { index, turn ->
            val existing = users.getOrNull(index + offset)
            result += if (existing == null) MessageNode.of(UIMessage.user(turn.question)) else nodes[existing]
            val prior = existing?.let { answer(it) }
            when {
                prior != null && (turn.reply.isEmpty() || prior.currentMessage.toText() == turn.reply) -> result += prior
                prior != null -> result += prior.copy(messages = listOf(
                    prior.currentMessage.copy(parts = listOf(UIMessagePart.Text(turn.reply))),
                ))
                turn.reply.isNotEmpty() -> result += MessageNode.of(UIMessage.assistant(turn.reply))
            }
        }
        nodes = result.takeLast(80)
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
        if (lines.isEmpty() || last.currentMessage.role != MessageRole.ASSISTANT) return nodes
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

    private fun promptText(line: String): String? {
        val text = prompt.matchEntire(line)?.groupValues?.get(1)?.trim() ?: return null
        return text.takeUnless { it.isEmpty() || startupMarker.containsMatchIn(it) }
    }

    private companion object {
        // Codex's boxed `>_` logo and startup choices also begin with a prompt glyph.
        val startupMarker = Regex(
            "^(?:_\\s*OpenAI Codex\\b|\\d+[.)]\\s+(?:Try new model|Use existing model|Sign in with|Provide your own API key))",
            RegexOption.IGNORE_CASE,
        )
        val markers = setOf("›", "❯", "»", ">")
    }
}
