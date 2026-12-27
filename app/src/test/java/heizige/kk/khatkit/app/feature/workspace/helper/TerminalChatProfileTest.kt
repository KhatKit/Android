package heizige.kk.khatkit.app.feature.workspace.helper

import heizige.kk.khatkit.app.feature.orca.data.CliControl
import heizige.kk.khatkit.app.feature.orca.data.CliHistoryEntry
import heizige.kk.khatkit.app.feature.orca.data.CliHistoryTurn
import heizige.kk.khatkit.app.feature.orca.data.OrcaCli
import heizige.kk.khatkit.app.feature.orca.helper.CliModel
import heizige.kk.khatkit.app.feature.orca.data.parseCliModels
import heizige.kk.khatkit.app.feature.orca.data.control
import heizige.kk.khatkit.app.feature.orca.data.resumeArguments
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal fun OrcaCli.fixtureProfile() =
    TerminalProfile(java.io.File("../cli-adapters/examples/terminal/$executable.json").readText())

class TerminalChatProfileTest {
    private val exchange = "  ┃\n  ┃  hi\n  ┃\n\n   + Thought: 312ms\n\n   Hi! How can I help?\n\n   ▣ Build · Big Pickle · 6.1s"
    private val open = OrcaCli.OpenCode
    private val profile = open.fixtureProfile()
    private val history = CliHistoryEntry(open, "ses_123", "Greeting", 1, listOf(
        CliHistoryTurn("before", "earlier"), CliHistoryTurn("hi", "**Hi!** How can I help?"),
    ))

    private fun openFrame(editor: String = "", mode: String = "Build") = TerminalFrame(
        "$exchange\n  ┃\n  ┃  $editor\n  ┃\n  ┃  $mode · Big Pickle OpenCode\n  ┃\n", "  ┃  $editor", 5, profile,
        above = exchange, below = "  ┃\n  ┃  $mode · Big Pickle OpenCode\n  ┃\n",
    )

    @Test fun openCodeFirstFrameWithoutAnyComposerEvent() {
        val frame = openFrame("Ask anything… \"Fix broken tests\"")
        assertEquals("", frame.input)
        assertEquals("Build", frame.mode)
        assertEquals("Big Pickle", frame.model)
        val transcript = TerminalTranscript(profile)
        assertEquals(listOf("hi", "Hi! How can I help?"), transcript.render(frame.output).map { it.currentMessage.toText() })
        val repeated = exchange + "\n  ┃  hi\n  + Thought: Responding to greeting\n  hi\n\n  Hello again!\n  ▣ Plan · Big Pickle · 1.2s"
        assertEquals(listOf("hi", "Hi! How can I help?", "hi", "Hello again!"), transcript.render(repeated).map { it.currentMessage.toText() })
    }

    @Test fun eachToolStripsOnlyItsOwnDecorations() {
        val samples = mapOf(
            OrcaCli.Codex to "› hi\n• Explored\n  └ List ls\n• Working (2s • esc to interrupt)\n• Hello\n─ Worked for 3s ──",
            OrcaCli.Claude to "❯\u00a0hi\n⏺ Read(file)\n  ⎿ Read 3 lines\n✻ Thinking…\n⏺ Hello\n✻ Sautéed for 3s",
            OrcaCli.Gemini to "│ > hi │\n✦ Thinking: greeting\n✦ Hello\n90% context left",
            open to "┃ hi\n+ Thought: Responding to greeting\nhi\n\nHello\n▣ Build · Big Pickle · 3s",
            OrcaCli.Aider to "architect> hi\n--------------\n► **THINKING**\nnotes\n------------\n► **ANSWER**\nHello\nTokens: 104 sent, 96 received.",
        )
        for ((cli, frame) in samples) {
            val messages = TerminalTranscript(cli.fixtureProfile()).render(frame)
            assertEquals(cli.name, listOf("hi", "Hello"), messages.map { it.currentMessage.toText() })
        }
    }

    @Test fun markdownAndQuotedConsoleSnippetsStayInOneAnswer() {
        val answer = "Here\n```text\n> next\n+ Thought: literal\n│ > example │\nTokens: 104 sent\n```\n> quote"
        assertEquals(listOf("test", answer), TerminalTranscript(OrcaCli.Codex.fixtureProfile())
            .render("› test\n• $answer").map { it.currentMessage.toText() })
    }

    @Test fun nativeTranscriptFillsScrolledHistoryAndCannotBeOverwrittenByRepaint() = runBlocking {
        val chat = TerminalChatSession({ openFrame() }, { true }, { error("no paste") }, { error("no enter") }, open, profile = profile)
        chat.refresh()
        val ids = chat.state.value.conversation.messageNodes.map { it.id }
        chat.startSync(this, MutableStateFlow(0L), readHistory = { listOf(history) })
        try {
            withTimeout(3_000) { chat.state.first { it.conversation.messageNodes.size == 4 } }
            assertEquals(history.id, chat.sessionId.value)
            chat.refresh()
            val nodes = chat.state.value.conversation.messageNodes
            assertEquals(ids, nodes.takeLast(2).map { it.id })
            assertEquals(listOf("before", "earlier", "hi", "**Hi!** How can I help?"), nodes.map { it.currentMessage.toText() })
        } finally { chat.stopSync() }
    }

    @Test fun unrelatedSessionsNeverMatchOnSubstringOrJustAnEmptyPrompt() {
        assertFalse(history.matchesQuestions(listOf("h")))
        assertFalse(history.matchesQuestions(emptyList()))
        assertFalse(history.matchesQuestions(listOf("other session", "hi")))
        assertTrue(history.matchesQuestions(listOf("hi")))
        assertNull(history.copy(id = "--other").resumeArguments())
        assertEquals(listOf("--session", "ses_123"), history.resumeArguments())
        assertEquals(listOf("resume", "ses_123"), history.copy(cli = OrcaCli.Codex).resumeArguments())
        assertNull(history.copy(cli = OrcaCli.Aider).resumeArguments())
    }

    @Test fun eachCliHasItsOwnCommandsAndAiderRejectsExtraInput() {
        for (cli in listOf(OrcaCli.Codex, OrcaCli.Gemini, OrcaCli.Claude)) {
            assertEquals("\u001b[Z", cli.control(CliControl.Mode)?.text)
        }
        assertEquals("\t", open.control(CliControl.Mode)?.text)
        assertEquals("/chat-mode architect", OrcaCli.Aider.control(CliControl.Mode, "architect")?.text)
        assertNull(OrcaCli.Aider.control(CliControl.Mode, "not a mode"))
    }

    @Test fun catalogNeverUsesTerminalTextAndGroupsDuplicateLabelsByProvider() {
        val data = """
            Select model     esc
            + Tho
            ▣
            Hello
            {"id":"opencode/big-pickle","name":"Big Pickle","variants":[]}
            {"id":"vendor/one","name":"Same model","variants":["high","low"]}
            {"id":"vendor/one","name":"Same model","variants":["high","low"]}
            {"id":"vendor/two\n/exit","name":"bad","variants":[]}
            {"id":"another/one","name":"Same model","variants":[]}
        """.trimIndent()
        val models = parseCliModels(open, data)
        assertEquals(listOf("another/one", "opencode/big-pickle", "vendor/one"), models.map { it.id })
        assertTrue(models[1].efforts.isEmpty())
        assertEquals(listOf("high", "low"), models[2].efforts)
        assertEquals("vendor", models[2].provider)
    }

    @Test fun catalogReadsOnlySupportedDiscoveryRecords() {
        val claude = """{"type":"control_response","response":{"subtype":"success","response":{"models":[{"value":"sonnet","displayName":"Sonnet","supportsEffort":true,"supportedEffortLevels":["medium"]},{"value":"unavailable","disabled":true}]}}}"""
        assertEquals(CliModel("sonnet", "Sonnet", "", listOf("medium")), parseCliModels(OrcaCli.Claude, claude).single())
        assertEquals("gemini-2.5-pro", parseCliModels(OrcaCli.Gemini, "Available Gemini Models:\ngemini-2.5-pro (Pro)\n  Context limit: 10").single().id)
        assertEquals("model-x", parseCliModels(OrcaCli.Codex, """{"id":"model-x","name":"Model X","variants":["medium"]}""").single().id)
        assertEquals("api", parseCliModels(OrcaCli.Aider, "- api/model-x\n- bad\nCommands   esc").single().provider)
    }

    @Test fun modelSwitchConfirmsOnlyMatchingNameAndDoesNotTouchDraftOrHistory() = runBlocking {
        val pick = CliModel("opencode/flash", "Flash Free", "opencode", listOf("low", "high"))
        val writes = mutableListOf<String>()
        var frame = openFrame()
        val chat = TerminalChatSession({ frame }, { true }, { error("no user paste") }, {
            writes += "enter"
            frame = when (writes.count { it == "enter" }) {
                1 -> TerminalFrame("Select model    esc", profile = profile, picker = CliPicker(false, "Big Pickle"))
                2 -> TerminalFrame("Select variant   esc", profile = profile, picker = CliPicker(true, "Default"))
                else -> TerminalFrame("┃  hi\n┃ ", "┃ ", 2, profile, below = "┃ Build · Flash Free OpenCode · high")
            }
        }, open, profile = profile) { key ->
            writes += key
            frame = when (key) {
                "/models" -> openFrame(key)
                "Flash Free" -> TerminalFrame("Select model    esc", profile = profile, picker = CliPicker(false, key))
                "high" -> TerminalFrame("Select variant   esc", profile = profile, picker = CliPicker(true, key))
                else -> error("unexpected input")
            }
        }
        chat.setModels(listOf(pick))
        chat.edit("draft")
        chat.chooseModel(pick, "high") { true }
        assertEquals(listOf("/models", "enter", "Flash Free", "enter", "high", "enter"), writes)
        assertEquals("Flash Free", chat.state.value.model)
        assertEquals("high", chat.state.value.effort)
        assertEquals("draft", chat.state.value.draft)
        assertEquals(listOf("hi"), chat.questions())
    }

    @Test fun activeNativeSessionRejectsForeignOverlayOnReopen() {
        var frame = openFrame()
        val chat = TerminalChatSession({ frame }, { true }, { error("no paste") }, { error("no enter") }, open, profile = profile)
        chat.restore(history)
        val messages = chat.state.value.conversation.messageNodes
        for (output in listOf("┃  hi   Commands          esc\n Jump to message", "┃ other\nSelect variant   esc\nSearch\nlow\n", "┃  nCo\n de")) {
            frame = TerminalFrame("$output\n┃ ", "┃ ", 2, profile, below = "┃ Build · TestModel OpenCode")
            chat.refresh()
            assertEquals(messages, chat.state.value.conversation.messageNodes)
        }
    }

    @Test fun neverConfirmChangedSelectionOrPromptAndNeverTargetAnotherTab() = runBlocking {
        var frame = openFrame()
        val writes = mutableListOf<String>()
        val choice = CliModel("opencode/test", "Test", "opencode")
        val chat = TerminalChatSession({ frame }, { true }, { error("no paste") }, { error("no enter") }, open, profile = profile) {
            writes += it
            frame = TerminalFrame("Allow once\n> ", profile = profile)
        }
        chat.setModels(listOf(choice))
        chat.chooseModel(choice) { true }
        chat.control(CliControl.Mode) { true }
        frame = openFrame("typing")
        chat.control(CliControl.Mode) { true }
        frame = openFrame()
        chat.chooseModel(choice) { false }
        assertEquals(listOf("/models"), writes)
    }
}
