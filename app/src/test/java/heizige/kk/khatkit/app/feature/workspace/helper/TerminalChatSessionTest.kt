package heizige.kk.khatkit.app.feature.workspace.helper

import heizige.kk.khatkit.ai.core.MessageRole
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalChatSessionTest {
    private var frame = "› "
    private var alive = true
    private val writes = mutableListOf<String>()
    private val chat = TerminalChatSession({ TerminalFrame(frame) }, { alive }, { writes += it }, { writes += "\r" })
    private val messages get() = chat.state.value.conversation.messageNodes.map { it.currentMessage }

    @Test fun redrawBetweenPasteAndEnterDoesNotCommitTwice() = runBlocking {
        chat.edit("你好 🌊")
        val send = launch(start = CoroutineStart.UNDISPATCHED) { chat.send { true } }
        frame = "› 你好 🌊"
        chat.refresh()
        chat.send { true }
        send.join()
        frame += "\nfirst\nsecond\n› "
        chat.refresh()
        assertEquals(listOf("你好 🌊", "\r"), writes)
        assertEquals("", chat.state.value.draft)
        assertEquals(listOf("你好 🌊", "first\nsecond"), messages.map { it.toText() })
        assertEquals(listOf(MessageRole.USER, MessageRole.ASSISTANT), messages.map { it.role })
    }

    @Test fun ownEchoCanMentionConfirmationButAnActualDialogStillBlocksEnter() = runBlocking {
        val question = "确认执行是什么意思？"
        chat.edit(question)
        val send = launch(start = CoroutineStart.UNDISPATCHED) { chat.send { true } }
        frame = "› $question"
        send.join()
        assertEquals(listOf(question, "\r"), writes)
        frame = "› $question\nanswered\n› "
        chat.edit("next")
        val next = launch(start = CoroutineStart.UNDISPATCHED) { chat.send { true } }
        frame = "确认执行\n› next"
        next.join()
        assertEquals(listOf(question, "\r", "next"), writes)
        assertTrue(chat.state.value.interrupted)
    }

    private val codexStartup = """
        WARNING: proceeding, even though we could not update PATH:
        Refusing to create helper binaries under temporary dir
        ╭────────────────────────────────────────────╮
        │ >_ OpenAI Codex (v0.110.0)                 │
        │ model: gpt-5.2-codex /model to change      │
        │ directory: /workspace                      │
        ╰────────────────────────────────────────────╯
        Tip: New Build faster with Codex.
    """.trimIndent()

    @Test fun codexStartupAndMenuAreNotChatTurns() {
        frame = "$codexStartup\n› "
        chat.refresh()
        assertTrue(messages.isEmpty())
        frame = "> 1. Try new model\n  2. Use existing model\n$codexStartup\n› term101\n• 收到\n› "
        chat.refresh()
        assertEquals(listOf("term101", "• 收到"), messages.map { it.toText() })
        frame = frame.substringAfter("/model to change")
        chat.refresh()
        assertEquals(listOf("term101", "• 收到"), messages.map { it.toText() })
    }

    @Test fun startupNeverEntersSavedTurnAndRealRepliesMayDescribeTheBanner() = runBlocking {
        frame = "$codexStartup\n› "
        chat.edit("Explain this codebase")
        chat.send { true }
        val answer = "Tip: use /model to change it.\nOpenAI Codex (v0.110.0)\ndirectory: /workspace"
        frame = "$codexStartup\n› Explain this codebase\n$answer\n› "
        chat.refresh()
        assertEquals(listOf("Explain this codebase", answer), messages.map { it.toText() })
    }

    @Test fun startupFilteringDoesNotHideAnAnswerWhenTheCliDoesNotEcho() = runBlocking {
        frame = "Welcome to Claude Code!\n? for shortcuts\n❯ "
        chat.edit("hello")
        chat.send { true }
        frame = "Welcome to Claude Code!\nno echo here\n❯ "
        chat.refresh()
        assertEquals(listOf("hello", "no echo here"), messages.map { it.toText() })
    }

    @Test fun terminalStartedTurnsAndStreamingKeepIds() {
        frame = "❯ first\nanswer\n> second\npartial\n› \n? for shortcuts"
        chat.refresh()
        val ids = messages.map { it.id }
        repeat(3) { chat.refresh() }
        frame = frame.replace("partial", "complete")
        chat.refresh()
        assertEquals(ids, messages.map { it.id })
        assertEquals(listOf("first", "answer", "second", "complete"), messages.map { it.toText() })
    }

    @Test fun repeatedPromptAfterScrollAndTerminalContinuation() = runBlocking {
        frame = "› earlier\nprevious\n› "
        repeat(2) { index ->
            chat.edit("same")
            chat.send { true }
            frame = frame.dropLast(2) + "› same\nanswer $index\n› "
            if (index == 1) frame = frame.substringAfter("previous\n")
            chat.refresh()
        }
        frame = frame.dropLast(2) + "❯ from terminal\nthird\n❯ "
        chat.refresh()
        assertEquals(listOf("earlier", "previous", "same", "answer 0", "same", "answer 1", "from terminal", "third"), messages.map { it.toText() })
    }

    @Test fun noLateEnterAfterTabChangeExitDialogOrCancellation() = runBlocking {
        for (reason in listOf("tab", "exit", "approval", "cancel")) {
            frame = "› "
            alive = true
            var selected = true
            writes.clear()
            chat.edit(reason)
            val send = launch(start = CoroutineStart.UNDISPATCHED) { chat.send { selected } }
            when (reason) {
                "tab" -> selected = false
                "exit" -> alive = false
                "approval" -> frame = "Would you like to proceed?\n❯ Yes, proceed"
                "cancel" -> send.cancelAndJoin()
            }
            send.join()
            assertEquals(listOf(reason), writes)
            assertEquals(reason, chat.state.value.draft)
            assertTrue(chat.state.value.interrupted)
            assertFalse(chat.state.value.sending)
        }
    }

    @Test fun signInConfirmationAndExistingTerminalDraftStayInTerminal() = runBlocking {
        chat.edit("draft")
        for (screen in listOf("", "Sign in with ChatGPT\nProvide your own API key", "确认执行", "[Y/n]", "Do you trust this folder?\n› ", "› half typed", "Starting…")) {
            frame = screen
            chat.send { true }
            assertFalse(screen, chat.state.value.canSend)
        }
        assertTrue(writes.isEmpty())
        frame = "Sign in with ChatGPT\nSigned in\n› "
        chat.refresh()
        assertTrue(chat.state.value.canSend)
    }

    @Test fun neverSubmitToAnEditorThatReplacedTheOriginalPrompt() = runBlocking {
        chat.edit("keep this")
        val send = launch(start = CoroutineStart.UNDISPATCHED) { chat.send { true } }
        frame = "different menu\n> "
        send.join()
        assertEquals(listOf("keep this"), writes)
        assertTrue(chat.state.value.interrupted)
    }

    @Test fun knownInputHintsDoNotBecomeChatTurns() {
        for (hint in listOf("› Explain this codebase", "❯ Try fixing the tests", "│ > Type your message │", "┃ Ask anything...")) {
            val view = TerminalFrame(hint, hint, 2)
            assertEquals(hint, "", view.input)
            assertEquals("", view.output)
        }
    }

    @Test fun validateUtf8BytesAndRejectControlSequences() = runBlocking {
        for (body in listOf(" ", "a\nb", "a\rb", "a\u001b[1A", "a\u0085b", "界".repeat(1334))) {
            chat.edit(body)
            chat.send { true }
        }
        assertTrue(writes.isEmpty())
        chat.edit("界".repeat(1333) + "!")
        assertTrue(chat.state.value.canSend)
    }

    @Test fun failedPasteOrEnterKeepsDraftAndDoesNotAffectAnotherTab() = runBlocking {
        for (failPaste in listOf(true, false)) {
            val other = TerminalChatSession({ TerminalFrame(frame) }, { true }, { if (failPaste) error("closed") }, { error("closed") })
            other.edit("unsent")
            other.send { true }
            assertTrue(other.state.value.interrupted)
            assertEquals("unsent", other.state.value.draft)
            assertTrue(other.state.value.conversation.messageNodes.isEmpty())
        }
        assertFalse(chat.state.value.interrupted)
        assertTrue(chat.state.value.draft.isEmpty())
    }
}
