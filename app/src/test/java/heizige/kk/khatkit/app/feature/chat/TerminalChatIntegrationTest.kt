package heizige.kk.khatkit.app.feature.chat

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ui.feice.mochi.navigation.rememberMochiSidebarState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalOutput
import heizige.kk.khatkit.plugins.terminal.TerminalClient
import heizige.kk.khatkit.plugins.terminal.TerminalPlugin
import heizige.kk.khatkit.plugins.terminal.TermuxScreen
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.context.LocalSettings
import heizige.kk.khatkit.app.core.ui.context.Navigator
import heizige.kk.khatkit.app.core.ui.theme.ProvideMaterial3Theme
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceTerminalTab
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceTerminalTabsState
import heizige.kk.khatkit.app.feature.workspace.helper.TerminalChatSession
import heizige.kk.khatkit.app.feature.workspace.helper.WorkspaceTerminalSessionClient
import heizige.kk.khatkit.app.feature.workspace.helper.chatFrame
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ui.feice.mochi.effect.overscroll.ProvideMochiOverscroll
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.lightColorScheme

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "zh-w390dp-h844dp-xhdpi")
class TerminalChatIntegrationTest {
    @get:Rule val compose = createComposeRule()
    private val writes = StringBuilder()
    private val output = object : TerminalOutput() {
        override fun write(bytes: ByteArray, offset: Int, count: Int) {
            writes.append(String(bytes, offset, count, Charsets.UTF_8))
        }
        override fun titleChanged(old: String?, new: String?) = Unit
        override fun onCopyTextToClipboard(text: String?) = Unit
        override fun onPasteTextFromClipboard() = Unit
        override fun onBell() = Unit
        override fun onColorsChanged() = Unit
    }
    private val emulator by lazy {
        val client = TerminalClient(RuntimeEnvironment.getApplication(), WorkspaceTerminalSessionClient({}, {}))
        TerminalEmulator(output, 80, 24, 1000, client)
    }
    private fun TerminalEmulator.chatFrame() = TermuxScreen(this).chatFrame()
    private fun handle(client: WorkspaceTerminalSessionClient) = TerminalPlugin().open(
        RuntimeEnvironment.getApplication(), "test", "/", arrayOf("unused"), emptyArray(), client,
    )
    private val revision = MutableStateFlow(0L)
    private fun emit(text: String) {
        val bytes = text.toByteArray()
        emulator.append(bytes, bytes.size)
        revision.value++
    }

    @Test fun switchingViewsPreservesTheSessionAndDoesNotEnableChatForShellTabs() {
        val client = WorkspaceTerminalSessionClient({}, {})
        // No updateSize: construct the Java handle without starting a native process.
        fun session() = handle(client)
        val handle = session()
        val chat = TerminalChatSession(handle)
        val agent = WorkspaceTerminalTab(1, 1, handle, client, agent = "codex", chat = chat)
        val shell = WorkspaceTerminalTab(2, 2, session(), client)
        chat.edit("keep draft")
        val active = WorkspaceTerminalTabsState(listOf(agent, shell)).select(1)
        assertTrue(active.isChatSelected(1))
        val other = active.select(2)
        assertFalse(other.isChatSelected(1))
        assertEquals(null, other.tabs.last().cliChatRoute("workspace"))
        val route = requireNotNull(agent.cliChatRoute("workspace"))
        assertEquals(chat.conversationId.toString(), route.id)
        assertEquals("codex", route.cli?.agent)
        assertTrue(other.select(1).isChatSelected(1))
        val restored = other.select(1)
        assertTrue(restored.isChatSelected(1))
        assertSame(handle, restored.tabs.first().session)
        assertSame(chat, restored.tabs.first().chat)
        assertEquals("keep draft", chat.state.value.draft)
        assertFalse(active.copy(tabs = listOf(active.tabs.first().copy(finished = true))).isChatSelected(1))
    }

    @Test fun panelReopensSelectedCliInsteadOfADifferentNewerSession() {
        val client = WorkspaceTerminalSessionClient({}, {})
        fun tab(id: Long): WorkspaceTerminalTab {
            val handle = handle(client)
            return WorkspaceTerminalTab(id, id.toInt(), handle, client, agent = "codex", chat = TerminalChatSession(handle))
        }
        val first = tab(1)
        val second = tab(2)
        val tabs = WorkspaceTerminalTabsState(listOf(first, second), selectedTabId = first.id)
        assertSame(first, tabs.runningAgent("codex"))
        assertFalse(first.cliChatRoute("workspace") == second.cliChatRoute("workspace"))
        assertSame(second, tabs.copy(tabs = listOf(first.copy(finished = true), second)).runningAgent("codex"))
        assertEquals(null, tabs.runningAgent("aider"))
    }

    @Test fun renderedCellsDistinguishPlaceholderFromUnsentTerminalInput() {
        emit("\u001b[32m› Explain this codebase\u001b[0m\u001b[3G")
        assertEquals("", emulator.chatFrame().input)
        emit("\u001b[Kmanual draft")
        assertEquals("manual draft", emulator.chatFrame().input)
        emit("\r\u001b[2K› \u001b[2K\r❯ ")
        assertEquals("", emulator.chatFrame().input)
    }

    private fun showSession(chat: TerminalChatSession, visible: () -> Boolean, onTerminal: () -> Unit) {
        compose.setContent {
            val scope = rememberCoroutineScope()
            DisposableEffect(chat) {
                chat.startSync(scope, revision)
                onDispose { chat.stopSync() }
            }
            if (!visible()) return@setContent
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                ProvideMochiOverscroll {
                    CompositionLocalProvider(
                        LocalNavController provides remember { Navigator(mutableListOf()) },
                        LocalSettings provides remember { Settings() },
                    ) {
                        ProvideMaterial3Theme(amoled = false) {
                            val state = chat.state.collectAsStateWithLifecycle().value
                            val backend = CliChatBackend("codex", "sample", state, session = chat,
                                terminal = onTerminal, selected = { true })
                            ChatScaffold(
                                onStartVoiceMode = {}, inputState = rememberCliEditor(backend), loadingJob = null,
                                setting = LocalSettings.current, bigScreen = false, conversation = state.conversation,
                                sidebarState = rememberMochiSidebarState(), navController = LocalNavController.current,
                                vm = null, cli = backend, chatListState = rememberLazyListState(), enableWebSearch = false,
                                currentChatModel = null, errors = emptyList(), onDismissError = {}, onClearAllErrors = {},
                            )
                        }
                    }
                }
            }
        }
    }

    @Test fun terminalOnlyTurnsSurviveScreenReplacementBeforeChatOpens() {
        val visible = mutableStateOf(false)
        val chat = TerminalChatSession({ emulator.chatFrame() }, { true }, emulator::paste, { output.write("\r") })
        showSession(chat, { visible.value }, {})
        compose.runOnIdle { emit("› terminal one\r\nfirst reply\r\n› ") }
        compose.mainClock.advanceTimeBy(400)
        compose.runOnIdle {
            assertEquals(2, chat.state.value.conversation.messageNodes.size)
            emit("\u001b[2J\u001b[H› terminal two\r\nsecond reply\r\n› ")
        }
        compose.mainClock.advanceTimeBy(400)
        compose.runOnIdle { visible.value = true }
        compose.onAllNodesWithText("terminal one").assertCountEquals(1)
        compose.onNodeWithText("first reply").assertIsDisplayed()
        compose.onNodeWithText("terminal two").assertIsDisplayed()
        compose.onNodeWithText("second reply").assertIsDisplayed()
        compose.runOnIdle {
            assertTrue(writes.isEmpty())
            chat.stopSync()
            emit("after close\r\n› ")
        }
        compose.mainClock.advanceTimeBy(400)
        compose.runOnIdle { assertEquals(4, chat.state.value.conversation.messageNodes.size) }
    }

    @Test fun mainSearchNeverSendsTheQueryOrConsumesTheCliDraft() {
        emit("› first\r\nprevious reply\r\n› second\r\nnew reply\r\n› ")
        val chat = TerminalChatSession({ emulator.chatFrame() }, { true }, emulator::paste, { output.write("\r") })
        val visible = mutableStateOf(true)
        showSession(chat, { visible.value }, {})
        compose.onNode(hasSetTextAction()).performTextInput("draft")
        compose.onNodeWithContentDescription("搜索消息").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onNode(hasSetTextAction() and isFocused()).performTextInput("previous")
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithContentDescription("取消搜索").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("draft").assertIsDisplayed()
        compose.runOnIdle { visible.value = false }
        compose.waitForIdle()
        compose.runOnIdle { visible.value = true }
        compose.onNodeWithText("draft").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals("draft", chat.state.value.draft)
            assertTrue(writes.isEmpty())
        }
    }

    @Test fun realComposerSendsToEmulatorAndConfirmationReturnsToTerminal() {
        emit("\u001b[?2004h› first\r\n\u001b[32m**plain**\u001b[0m\r\n› ")
        val chat = TerminalChatSession({ emulator.chatFrame() }, { true }, emulator::paste, { output.write("\r") })
        var switched = false
        showSession(chat, { true }, { switched = true })
        compose.onNodeWithContentDescription("消息").assertIsDisplayed()
        compose.onNodeWithContentDescription("搜索消息").assertIsDisplayed()
        compose.onNodeWithText("first").assertIsDisplayed()
        compose.onNodeWithText("plain").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("你好")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.mainClock.advanceTimeBy(400)
        compose.runOnIdle {
            assertEquals("\u001b[200~你好\u001b[201~\r", writes.toString())
            emit("你好\r\nreply\r\n› ")
        }
        compose.mainClock.advanceTimeBy(400)
        compose.onAllNodesWithText("你好").assertCountEquals(1)
        compose.onNodeWithText("reply").assertIsDisplayed()
        compose.runOnIdle { emit("\r\u001b[2KWould you like to proceed?\r\n[y/n]") }
        compose.mainClock.advanceTimeBy(400)
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onNodeWithContentDescription("终端").performClick()
        compose.runOnIdle { assertTrue(switched) }
    }
}
