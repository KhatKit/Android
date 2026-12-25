package heizige.kk.khatkit.app.feature.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.feature.chat.components.ai.ChatInputBar
import heizige.kk.khatkit.app.feature.chat.hooks.ChatInputState
import kotlinx.coroutines.launch
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection

/** Only the controls and delivery policy differ; the page, list and input bar belong to ChatPage. */
@Composable
internal fun CliInputActions(
    cli: CliChatBackend,
    input: ChatInputState,
    anchor: ChatScrollAnchorState,
    obscured: Boolean,
) {
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val covered by rememberUpdatedState(obscured)
    val selected = { !covered && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && cli.selected() }
    fun dismiss() {
        focus.clearFocus(force = true)
        keyboard?.hide()
    }
    val chat = cli.session
    DisposableEffect(chat) { onDispose { keyboard?.hide() } }
    Column(if (cli.canCompose) Modifier else Modifier.navigationBarsPadding()) {
        cli.inputNotice?.let { message ->
            val action = cli.resume ?: cli.terminal
            MochiListSection {
                MochiListRow(
                    title = stringResource(message),
                    value = if (cli.terminal != null) stringResource(R.string.workspace_terminal_title) else null,
                    chevron = cli.resume != null,
                    enabled = action != null,
                    onClick = { dismiss(); action?.invoke() },
                )
            }
        }
        if (chat != null && cli.canCompose) {
            CliChatControls(
                chat = chat, state = cli.state, selected = selected,
                dismissInput = ::dismiss, loadModels = cli.loadModels,
            )
            ChatInputBar(
                state = input,
                canSend = cli.state.canSend && !obscured,
                enabled = !cli.state.sending,
                placeholder = stringResource(R.string.orca_page_message_cli, cli.agent),
                onSend = {
                    val text = input.textContent.text.toString()
                    if (text != chat.state.value.draft) chat.edit(text)
                    if (selected() && chat.state.value.canSend) {
                        dismiss()
                        scope.launch {
                            val before = chat.state.value.conversation.messageNodes
                            chat.send(selected)
                            if (chat.state.value.draft.isEmpty()) {
                                anchor.anchorNextUserMessage(before)
                                if (input.textContent.text.toString() == text) input.clearInput()
                            }
                        }
                    }
                },
            )
        }
    }
}
