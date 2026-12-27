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
private val aiderPrompt = Regex("""^\s*((?:ask|architect|code|help|diff|whole|udiff|diff-fenced|editor-diff|editor-whole|context|multi)?(?: multi)?)>\s*(.*)$""")
private val openCodeMode = Regex("""^[┃│▣□▪◉\s]*([\p{L}\d_-]+)\s*[·•]\s*(.+)""")
private val claudeMode = Regex("""(?i)(plan mode|accept edits|bypass permissions|auto mode|delegate mode)\s+on\b""")
private val codexMode = Regex("""(?i)\b(plan mode|default mode)\b""")
private val geminiMode = Regex("""(?i)\b(auto[- ]edit|yolo|plan mode|accept edits)\b""")
private val border = Regex("""^[─━╭╮╰╯│┃┌┐└┘═▀▄╹╻▔▁\s]{3,}$""")
private val startupChoice = Regex(
    """^(?:_\s*OpenAI Codex\b|\d+[.)]\s+(?:Try new model|Use existing model|Sign in with|Provide your own API key|Yes,|No,))""",
    RegexOption.IGNORE_CASE,
)

/** Read rendered cells, not ANSI bytes. Split at the *cursor row*, not the last occurrence
 * of the prompt glyph: OpenCode also draws that same gutter below and above its editor. */
internal fun TerminalEmulator.chatFrame(cli: OrcaCli? = null): TerminalFrame {
    val first = -minOf(screen.activeTranscriptRows, 300)
    var row = cursorRow
    while (row > first && screen.getLineWrap(row - 1)) row--
    val line = screen.getSelectedText(0, row, mColumns - 1, cursorRow).trimEnd()
    val above = if (row > first) screen.getSelectedText(0, first, mColumns - 1, row - 1) else ""
    val below = if (cursorRow + 1 < mRows) screen.getSelectedText(0, cursorRow + 1, mColumns - 1, mRows - 1) else ""
    val text = "$above\n$line\n$below"
    return TerminalFrame(text, line, if (row == cursorRow) cursorCol else null, cli, above, below, modelPicker(cli, text.takeLast(4500)))
}

internal class TerminalFrame(
    text: String,
    val cursorLine: String = text.substringAfterLast('\n'),
    cursorColumn: Int? = null,
    cli: OrcaCli? = null,
    above: String = text.substringBeforeLast(cursorLine, ""),
    below: String = text.substringAfterLast(cursorLine, ""),
    val picker: CliPicker? = null,
) {
    private val line = cursorLine.replace('\u00a0', ' ').trimEnd()
    private val aider = if (cli == OrcaCli.Aider) aiderPrompt.matchEntire(line) else null
    private val gutter = line.trimStart().startsWith('┃') && (cli == OrcaCli.OpenCode || cli == null)
    private val editor = when {
        aider != null -> aider.groupValues[2]
        gutter -> line.trim().trim('┃').trim()
        else -> prompt.matchEntire(line)?.let {
            val marker = it.groupValues[1]
            val supported = when (cli) {
                OrcaCli.Codex -> marker in "›»"
                OrcaCli.Claude -> marker in "❯>"
                OrcaCli.Gemini -> marker == ">"
                OrcaCli.OpenCode, OrcaCli.Aider -> false
                null -> true
            }
            if (supported) it.groupValues[2].trim() else null
        }
    }
    val input = if (editor != null && cursorColumn != null && cursorColumn <= line.indexOf(editor) &&
        placeholder.containsMatchIn(editor)
    ) "" else editor
    val marker = line.firstOrNull { it in "›❯»>┃" }
    val output = if (input == null) text else above
    private val footer = below.take(1400)
    private val open = if (cli == OrcaCli.OpenCode) footer.lineSequence().mapNotNull(openCodeMode::matchEntire).firstOrNull() else null
    val model = when (cli) {
        OrcaCli.OpenCode -> open?.groupValues?.get(2)?.trim()?.removeSuffix("OpenCode")?.trim()?.takeIf { it.isNotBlank() }
        OrcaCli.Codex -> codexModel.find(footer)?.value
        OrcaCli.Gemini -> geminiModel.find(footer)?.value
        OrcaCli.Claude -> claudeModel.findAll(text.takeLast(3600)).lastOrNull()?.groupValues?.get(1)
        OrcaCli.Aider -> aiderModel.findAll(text.takeLast(3600)).lastOrNull()?.groupValues?.get(1)
        null -> null
    }
    val mode = when (cli) {
        OrcaCli.OpenCode -> open?.groupValues?.get(1)?.let { raw ->
            when {
                raw.length >= 2 && "Build".startsWith(raw) -> "Build"
                raw.length >= 2 && "Plan".startsWith(raw) -> "Plan"
                else -> raw
            }
        }
        OrcaCli.Aider -> aider?.groupValues?.get(1)?.ifBlank { null }
        OrcaCli.Claude -> claudeMode.find(footer)?.groupValues?.get(1)
        OrcaCli.Codex -> codexMode.find(footer)?.value
        OrcaCli.Gemini -> geminiMode.find(footer)?.value
        null -> null
    }
    // Old login output in scrollback is not an active approval prompt.
    private val context = if (input == null) text.trimEnd().takeLast(1400) else {
        above.trimEnd().substringAfterLast('\n') + "\n" + footer
    }
    val overlay = picker != null || (cli == OrcaCli.OpenCode &&
        (input == null || mode == null || openCodeOverlay.containsMatchIn(text.takeLast(4500))))
    val busy = interruptHint.containsMatchIn(text.trimEnd().takeLast(550))
    val dialogOutsideEditor = terminalDialog.containsMatchIn(context)
    val dialog = dialogOutsideEditor || terminalDialog.containsMatchIn(line) ||
        (cli == OrcaCli.Aider && mode?.endsWith("multi") == true)
}

private val openCodeOverlay = Regex("""(?im)\b(?:commands|switch session|select model|select variant|select agent|connect provider|command palette|session actions|message actions)\s{2,}esc\b""")
private val interruptHint = Regex("""(?i)\besc\s+(?:to\s+)?(?:interrupt|cancel|stop)\b|ctrl\+c to interrupt|press esc again""")
private val codexModel = Regex("""(?i)\b(?:gpt-[\w.-]+|o[1-9][-\w.]*)""")
private val geminiModel = Regex("""(?i)\bgemini-[\w.-]+""")
private val claudeModel = Regex("""(?im)^\s*[▛▜▝▘▐▀█ ▀]*((?:Opus|Sonnet|Haiku|Fable)\s+[\d.]+)""")
private val aiderModel = Regex("""(?im)^(?:Main )?Model:\s*(\S+)""")
private val thought = Regex("""(?i)^(?:[+✦•✧✻✽⏺●◇◆▸▾]\s*)?(?:thoughts?|thinking|reasoning)\s*[:：]""")
private val chrome = Regex("""(?i)^(?:\? for shortcuts|\d+% context left|esc to interrupt|ctrl\+c to exit|\[process completed\b|press enter to exit)""")
private val codexChrome = Regex("""(?i)^(?:[•◦✶]\s*(?:Working|Thinking|Waiting for background terminal|Reconnecting)\b.*(?:\.\.\.|…|esc to interrupt)|─+\s*(?:Worked for|Context compacted)|gpt-[\w.-]+\s+.*[·•].*(?:% left|/workspace|~/)|[•◦]\s*(?:Explored|Ran .+|Edited .+|Searched (?:for|the web).*)$|[└│] )""")
private val claudeChrome = Regex("""(?i)^(?:[✳✶✻✽✢✦·*]\s*[^ ]+(?:…|\.\.\.| for \d)|⏵⏵|⎿|[⏺●]\s*(?:Read|Edit|Write|Bash|Fetch|Grep|Glob|Search|Task|Agent)\(|.*\(shift\+tab to cycle\))""")
private val geminiChrome = Regex("""(?i)^(?:[✦✧✻✽⠋⠙⠹⠸⠼⠴⠦⠧⠇⠏]\s*.*(?:esc to cancel|esc to interrupt)|(?:[│╭]\s*)?[✓✔✗⊷]\s+(?:Shell|ReadFile|WriteFile|Edit|SearchText)\b|(?:no sandbox|sandbox:|YOLO mode|auto-edit mode)\b|.*\d+% context left)""")
private val openCodeChrome = Regex("""(?i)^(?:[▣□▪◉]\s*.*[·•]|(?:Build|Plan)\s+[·•]\s+|(?:tab|shift\+tab) agents|/workspace\s+.*ctrl\+p|.*ctrl\+p commands$|[~↳→←⚙]\s*(?:Read|Write|Edit|Bash|Grep|Glob|WebFetch)\b)""")
private val aiderRule = Regex("-{10,}")
private val aiderChrome = Regex("""(?i)^(?:Tokens?:\s*[\d.,k]+\s+(?:sent|in)|Cost:\s*\$|Applied edit to |Commit [0-9a-f]+ |You can use /undo|Repo-map:|Git repo:|Aider v\d|(?:Main |Weak |Editor )?Model: |[─━]{3,})""")
private val fenceStart = Regex("""^(`{3,}|~{3,})""")

/** PTY fallback only. Model-specific decorations are recognized at row boundaries,
 * never by replacing arbitrary words inside an answer (notably in fenced code). */
internal class TerminalChatParser(private val cli: OrcaCli?) {
    private val status = when (cli) {
        OrcaCli.Codex -> codexChrome
        OrcaCli.Claude -> claudeChrome
        OrcaCli.Gemini -> geminiChrome
        OrcaCli.OpenCode -> openCodeChrome
        OrcaCli.Aider -> aiderChrome
        null -> null
    }
    private val replyPrefix = when (cli) {
        OrcaCli.Codex -> "• "
        OrcaCli.Claude -> "⏺ "
        OrcaCli.Gemini -> "✦ "
        else -> null
    }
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
            if (cli == OrcaCli.Aider && row.startsWith("► ")) {
                val label = row.drop(2).trim('*', ' ')
                if (label == "THINKING" || label == "ANSWER") {
                    if (lastOrNull()?.matches(aiderRule) == true) removeAt(lastIndex)
                    hidden = label == "THINKING"
                    continue
                }
            }
            if (hidden) continue
            if ((cli == OrcaCli.OpenCode || cli == null) && row.startsWith('┃')) {
                // The question is a block with a left rail, not a shell-style prompt.
                val body = row.trim('┃').trim()
                if (body.isBlank() || openCodeMode.matches(body) || body.startsWith("Ask anything…")) continue
                if (inGutter) this[lastIndex] = last() + "\n" + body else add("┃ $body")
                inGutter = true
                continue
            }
            inGutter = false
            if (border.matches(row) || chrome.containsMatchIn(row) || row in emptyPrompts ||
                status?.containsMatchIn(row) == true || thought.containsMatchIn(row)
            ) continue
            val prefix = replyPrefix?.takeIf { row.startsWith(it) }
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
            line.startsWith("┃ ") && (cli == OrcaCli.OpenCode || cli == null) -> line.drop(2)
            cli == OrcaCli.Aider -> aiderPrompt.matchEntire(line)?.groupValues?.get(2)
            else -> prompt.matchEntire(line)?.let {
                val marker = it.groupValues[1]
                if (cli == OrcaCli.Codex && marker !in "›»" || cli == OrcaCli.Gemini && marker != ">" ||
                    cli == OrcaCli.Claude && marker !in "❯>" || cli == OrcaCli.OpenCode && marker != "›"
                ) null else it.groupValues[2]
            }
        }?.trim() ?: return null
        return text.takeUnless { it.isEmpty() || startupChoice.containsMatchIn(it) }
    }

    private companion object {
        val emptyPrompts = setOf("›", "❯", "»", ">", "┃", "•", "⏺", "✦")
    }
}
