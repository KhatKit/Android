package heizige.kk.khatkit.app.feature.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.context.LocalSettings
import heizige.kk.khatkit.app.core.ui.shell.LocalKkBarBackdrop
import heizige.kk.khatkit.app.core.ui.theme.CustomColors
import heizige.kk.khatkit.app.feature.chat.components.ai.ChatInputTextField
import heizige.kk.khatkit.app.feature.chat.hooks.ChatInputState
import heizige.kk.khatkit.app.feature.workspace.helper.TerminalChatSession
import heizige.kk.khatkit.app.feature.orca.data.OrcaCli
import heizige.kk.khatkit.app.feature.orca.helper.CliModel
import heizige.kk.khatkit.uikit.mochi.LocalMochiScrollEdgeProgress
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiComposerBar
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiTitleBar

/** Live and saved CLI sessions get ChatPage's list, formatting, scrolling and floating input,
 * without constructing a ChatViewModel or dispatching a second request to a configured assistant. */
@Composable
internal fun CliConversationPage(
    conversation: Conversation,
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    onTerminal: (() -> Unit)? = null,
    composer: @Composable (ChatScrollAnchorState) -> Unit,
) {
    val settings = LocalSettings.current
    val listState = rememberLazyListState()
    val anchor = rememberChatScrollAnchor(conversation, settings)
    LaunchedEffect(conversation.id) {
        if (conversation.messageNodes.isNotEmpty()) listState.requestScrollToItem(conversation.messageNodes.size + 5)
    }
    ChatPageLayout(
        settings = settings,
        scrollState = listState,
        topBar = {
            MochiTitleBar(
                title = title,
                subtitle = subtitle,
                background = CustomColors.pageContainerColor,
                backgroundProgress = LocalMochiScrollEdgeProgress.current,
                backdrop = LocalKkBarBackdrop.current,
                navigationIcon = { MochiBackButton(onClick = onBack) },
                actions = {
                    if (onTerminal != null) {
                        val label = stringResource(R.string.workspace_terminal_title)
                        MochiBarIconButton(
                            onClick = onTerminal, navId = "cli-terminal", contentKey = "terminal",
                            modifier = Modifier.semantics { contentDescription = label },
                        ) { MochiLucideIcon("terminal") }
                    }
                },
            )
        },
        composer = { composer(anchor) },
    ) { padding ->
        ChatList(
            innerPadding = padding, conversation = conversation, state = listState,
            previewState = rememberLazyListState(), scrollAnchor = anchor,
            loading = false, previewMode = false, settings = settings, terminalTranscript = true,
        )
    }
}

@Composable
internal fun TerminalChatPage(
    chat: TerminalChatSession,
    agent: String,
    finished: Boolean,
    workspace: String,
    onTerminal: () -> Unit,
    stillSelected: () -> Boolean,
    loadModels: suspend (OrcaCli) -> List<CliModel> = { emptyList() },
) {
    val state by chat.state.collectAsStateWithLifecycle()
    val nav = LocalNavController.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val editor = remember(chat) { ChatInputState().apply { setMessageText(chat.state.value.draft) } }
    fun dismissInput() {
        focus.clearFocus(force = true)
        keyboard?.hide()
    }
    val switchToTerminal = { dismissInput(); onTerminal() }
    DisposableEffect(chat) {
        chat.refresh()
        onDispose { keyboard?.hide() }
    }
    LaunchedEffect(chat) {
        snapshotFlow { editor.textContent.text.toString() }.collect {
            if (it != chat.state.value.draft) chat.edit(it)
        }
    }
    CliConversationPage(
        conversation = state.conversation,
        title = agent,
        subtitle = workspace,
        onBack = { dismissInput(); nav.popBackStack() },
        onTerminal = switchToTerminal,
    ) { anchor ->
        val notice = when {
            finished -> R.string.workspace_terminal_exited
            state.interrupted -> R.string.orca_page_check_input
            state.needsTerminal -> R.string.orca_page_terminal_required
            state.controlFailed -> R.string.orca_control_failed
            state.busy -> null
            state.pendingInput -> R.string.orca_page_pending_input
            !state.ready -> R.string.orca_page_wait_prompt
            state.invalidInput -> R.string.orca_page_input_limit
            else -> null
        }
        val showInput = !finished && !state.needsTerminal
        Column(if (showInput) Modifier else Modifier.navigationBarsPadding()) {
            if (notice != null) {
                MochiListSection {
                    MochiListRow(
                        title = stringResource(notice), value = stringResource(R.string.workspace_terminal_title),
                        onClick = switchToTerminal,
                    )
                }
            }
            if (showInput) {
                CliChatControls(
                    chat = chat, state = state,
                    selected = { lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && stillSelected() },
                    dismissInput = ::dismissInput, loadModels = loadModels,
                )
                fun send() {
                    val text = editor.textContent.text.toString()
                    if (text != chat.state.value.draft) chat.edit(text)
                    if (!chat.state.value.canSend) return
                    dismissInput()
                    scope.launch {
                        val before = chat.state.value.conversation.messageNodes
                        chat.send { lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && stillSelected() }
                        if (chat.state.value.draft.isEmpty()) {
                            anchor.anchorNextUserMessage(before)
                            if (editor.textContent.text.toString() == text) editor.clearInput()
                        }
                    }
                }
                val placeholder = stringResource(R.string.orca_page_message_cli, agent)
                MochiComposerBar(
                    value = state.draft, onValueChange = chat::edit, onSend = ::send,
                    canSend = state.canSend, enabled = !state.sending, placeholder = placeholder,
                    textField = { style, color ->
                        var focused by remember { mutableStateOf(false) }
                        ChatInputTextField(
                            state = editor, enabled = !state.sending,
                            modifier = Modifier.fillMaxWidth().testTag("chat_input").onFocusChanged { focused = it.isFocused },
                            placeholder = placeholder, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            onSendMessage = ::send, sendOnEnter = true, textStyle = style,
                            placeholderColor = color, focused = focused,
                        )
                    },
                )
            }
        }
    }
}
