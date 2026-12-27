package heizige.kk.khatkit.app.feature.workspace.helper

import com.termux.terminal.TerminalEmulator
import heizige.kk.khatkit.app.feature.orca.data.OrcaCli

private val terminalDialog = Regex(
    "sign in with|log in with|provide your own api key|enter (your |the )?(api key|password|verification code)|" +
        "press enter to (continue|confirm)|do you trust|would you like to (proceed|run|allow)|" +
        "yes, (proceed|allow)|allow (once|always)|permission required|trust (this|the) (workspace|folder)|" +
        "\\[y/n]|\\(y/n\\)|\\(y\\)es/\\(n\\)o|登录方式|输入密码|是否允许|是否信任|确认执行",
    RegexOption.IGNORE_CASE,
)
private val placeholder = Regex(
    "^(explain this codebase|implement |fix |find and fix |write tests |summarize |run /review|improve documentation|" +
        "use /skills|try |type your message|ask anything|ask codex|type a message|ask gemini|send a message)",
    RegexOption.IGNORE_CASE,
)
private val prompt = Regex("""^\s*[│┃]?\s*([›❯»>])\s*(.*?)\s*[│┃]?$""")
private val border = Regex("""^[─━╭╮╰╯│┃┌┐└┘═▀▄╹╻▔▁\s]{3,}$""")
private val startupChoice = Regex(
    """^(?:_\s*OpenAI Codex\b|\d+[.)]\s+(?:Try new model|Use existing model|Sign in with|Provide your own API key|Yes,|No,))""",
    RegexOption.IGNORE_CASE,
)

/** Read rendered cells, not ANSI bytes. Split at the *cursor row*, not the last occurrence
 * of the prompt glyph: OpenCode also draws that same gutter below and above its editor. */
internal fun TerminalEmulator.chatFrame(cli: OrcaCli? = null, profile: TerminalProfile? = null): TerminalFrame {
    val first = -minOf(screen.activeTranscriptRows, 300)
    var row = cursorRow
    while (row > first && screen.getLineWrap(row - 1)) row--
    val line = screen.getSelectedText(0, row, mColumns - 1, cursorRow).trimEnd()
    val above = if (row > first) screen.getSelectedText(0, first, mColumns - 1, row - 1) else ""
    val below = if (cursorRow + 1 < mRows) screen.getSelectedText(0, cursorRow + 1, mColumns - 1, mRows - 1) else ""
    val text = "$above\n$line\n$below"
    return TerminalFrame(text, line, if (row == cursorRow) cursorCol else null, profile, above, below, modelPicker(cli, text.takeLast(4500)))
}

internal class TerminalFrame(
    text: String,
    val cursorLine: String = text.substringAfterLast('\n'),
    cursorColumn: Int? = null,
    profile: TerminalProfile? = null,
    above: String = text.substringBeforeLast(cursorLine, ""),
    below: String = text.substringAfterLast(cursorLine, ""),
    val picker: CliPicker? = null,
) {
    private val line = cursorLine.replace('\u00a0', ' ').trimEnd()
    private val custom = profile?.editor?.matcher(line)?.takeIf { it.matches() }
    private val gutter = line.trimStart().startsWith('┃') && profile?.rail != false
    private val editor = when {
        profile?.editor != null -> custom?.group(2)
        gutter -> line.trim().trim('┃').trim()
        else -> prompt.matchEntire(line)?.let {
            val marker = it.groupValues[1]
            val supported = profile == null || marker in profile.markers
            if (supported) it.groupValues[2].trim() else null
        }
    }
    val input = if (editor != null && cursorColumn != null && cursorColumn <= line.indexOf(editor) &&
        placeholder.containsMatchIn(editor)
    ) "" else editor
    val marker = line.firstOrNull { it in (profile?.markers ?: "›❯»>┃") }
    val output = if (input == null) text else above
    private val footer = below.take(1400)
    val model = profile?.model?.capture(if (profile.modelInBody) text.takeLast(3600) else footer, profile.modelInBody)
        ?.trim()?.removeSuffix(profile.modelSuffix)?.trim()?.takeIf { it.isNotBlank() }
    val mode = custom?.group(1)?.ifBlank { null } ?: profile?.mode?.capture(footer)?.let { raw ->
        profile.modes.firstOrNull { raw.length >= 2 && it.startsWith(raw) } ?: raw
    }
    // Old login output in scrollback is not an active approval prompt.
    private val context = if (input == null) text.trimEnd().takeLast(1400) else {
        above.trimEnd().substringAfterLast('\n') + "\n" + footer
    }
    val overlay = picker != null || profile?.requireMode == true && (input == null || mode == null) ||
        profile?.overlay?.matcher(text.takeLast(4500))?.find() == true
    val busy = interruptHint.containsMatchIn(text.trimEnd().takeLast(550))
    val dialogOutsideEditor = terminalDialog.containsMatchIn(context)
    val dialog = dialogOutsideEditor || terminalDialog.containsMatchIn(line) ||
        profile?.blockedMode?.let { mode?.endsWith(it) } == true
}

private val interruptHint = Regex("""(?i)\besc\s+(?:to\s+)?(?:interrupt|cancel|stop)\b|ctrl\+c to interrupt|press esc again""")
private val thought = Regex("""(?i)^(?:[+✦•✧✻✽⏺●◇◆▸▾]\s*)?(?:thoughts?|thinking|reasoning)\s*[:：]""")
private val chrome = Regex("""(?i)^(?:\? for shortcuts|\d+% context left|esc to interrupt|ctrl\+c to exit|\[process completed\b|press enter to exit)""")
private val separator = Regex("-{10,}")
private val fenceStart = Regex("""^(`{3,}|~{3,})""")

/** PTY fallback only. Model-specific decorations are recognized at row boundaries,
 * never by replacing arbitrary words inside an answer (notably in fenced code). */
internal class TerminalChatParser(private val profile: TerminalProfile?) {
    fun lines(frame: String): List<String> = buildList {
        var fence: String? = null
        var inGutter = false
        var stripIndent = false
        var hidden = false
        for (raw in frame.takeLast(48_000).lineSequence()) {
            val line = raw.trimEnd().replace('\u00a0', ' ')
            val row = line.trimStart()
            if (fence != null) {
                add(if (stripIndent) line.removePrefix("  ") else line)
                if (row.startsWith(fence) && row.trim(fence[0]).isEmpty()) fence = null
                continue
            }
            if (profile?.hideUntilAnswer == true && row.startsWith("► ")) {
                val label = row.drop(2).trim('*', ' ')
                if (label == "THINKING" || label == "ANSWER") {
                    if (lastOrNull()?.matches(separator) == true) removeAt(lastIndex)
                    hidden = label == "THINKING"
                    continue
                }
            }
            if (hidden) continue
            if (profile?.rail != false && row.startsWith('┃')) {
                // The question is a block with a left rail, not a shell-style prompt.
                val body = row.trim('┃').trim()
                if (body.isBlank() || profile?.mode?.matcher(body)?.matches() == true || body.startsWith("Ask anything…")) continue
                if (inGutter) this[lastIndex] = last() + "\n" + body else add("┃ $body")
                inGutter = true
                continue
            }
            inGutter = false
            if (border.matches(row) || chrome.containsMatchIn(row) || row in emptyPrompts ||
                profile?.status?.matcher(row)?.find() == true || thought.containsMatchIn(row)
            ) continue
            val prefix = profile?.replyPrefix?.takeIf { row.startsWith(it) }
            val body = when {
                prefix != null -> row.removePrefix(prefix).also { stripIndent = true }
                stripIndent -> line.removePrefix("  ")
                else -> line
            }
            fence = fenceStart.find(body.trimStart())?.value
            add(body)
        }
    }.dropLastWhile(String::isBlank)

    fun question(line: String): String? {
        val text = when {
            line.startsWith("┃ ") && profile?.rail != false -> line.drop(2)
            profile?.editor != null -> profile.editor.matcher(line).takeIf { it.matches() }?.group(2)
            else -> prompt.matchEntire(line)?.let {
                val marker = it.groupValues[1]
                if (profile != null && marker !in profile.markers) null else it.groupValues[2]
            }
        }?.trim() ?: return null
        return text.takeUnless { it.isEmpty() || startupChoice.containsMatchIn(it) }
    }

    private companion object {
        val emptyPrompts = setOf("›", "❯", "»", ">", "┃", "•", "⏺", "✦")
    }
}
