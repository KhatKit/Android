package heizige.kk.khatkit.app.feature.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.context.LocalSettings
import heizige.kk.khatkit.app.feature.workspace.helper.TerminalChatSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiComposerBar
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiTitleBar

/** Normal KhatKit conversation UI, but the only backend is the selected live terminal. */
@Composable
internal fun TerminalChatPage(
    chat: TerminalChatSession,
    screenChanges: StateFlow<Long>,
    agent: String,
    finished: Boolean,
    workspace: String,
    onTerminal: () -> Unit,
    stillSelected: () -> Boolean,
) {
    val state by chat.state.collectAsStateWithLifecycle()
    val nav = LocalNavController.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    fun dismissInput() {
        focus.clearFocus(force = true)
        keyboard?.hide()
    }
    val switchToTerminal = {
        dismissInput()
        onTerminal()
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val terminal = stringResource(R.string.workspace_terminal_title)
    val listState = rememberLazyListState()
    val anchor = remember { ChatScrollAnchorState(followReply = true) }
    DisposableEffect(chat, lifecycle) {
        val reader = scope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Conflated revisions: don't copy a whole screen on every token or in the background.
                screenChanges.collect {
                    chat.refresh()
                    delay(120)
                }
            }
        }
        onDispose {
            reader.cancel()
            keyboard?.hide()
        }
    }
    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        MochiTitleBar(
            title = agent,
            subtitle = workspace,
            navigationIcon = { MochiBackButton(onClick = { dismissInput(); nav.popBackStack() }) },
            actions = {
                MochiBarIconButton(
                    onClick = switchToTerminal, navId = "cli-terminal", contentKey = "terminal",
                    modifier = Modifier.semantics { contentDescription = terminal },
                ) { MochiLucideIcon("terminal") }
            },
        )
        Box(Modifier.weight(1f)) {
            ChatList(
                innerPadding = PaddingValues(0.dp),
                conversation = state.conversation,
                state = listState,
                previewState = rememberLazyListState(),
                scrollAnchor = anchor,
                loading = false,
                previewMode = false,
                settings = LocalSettings.current,
                terminalTranscript = true,
            )
        }
        val notice = when {
            finished -> R.string.workspace_terminal_exited
            state.interrupted -> R.string.orca_page_check_input
            state.needsTerminal -> R.string.orca_page_terminal_required
            state.pendingInput -> R.string.orca_page_pending_input
            !state.ready -> R.string.orca_page_wait_prompt
            state.invalidInput -> R.string.orca_page_input_limit
            else -> null
        }
        if (notice != null) {
            MochiListSection {
                MochiListRow(title = stringResource(notice), value = terminal, onClick = switchToTerminal)
            }
        }
        if (!finished && !state.needsTerminal) {
            MochiComposerBar(
                value = state.draft,
                onValueChange = chat::edit,
                onSend = {
                    if (state.canSend) scope.launch {
                        chat.send { lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && stillSelected() }
                    }
                },
                canSend = state.canSend,
                enabled = !state.sending,
                placeholder = stringResource(R.string.orca_page_message_cli, agent),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}
