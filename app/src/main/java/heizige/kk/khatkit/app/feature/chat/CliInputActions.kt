package heizige.kk.khatkit.app.feature.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiDropdown
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.icons.MochiLucideIcon
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.feature.chat.components.ai.ChatAttachmentPickerActions
import heizige.kk.khatkit.app.feature.chat.components.ai.ChatInput
import heizige.kk.khatkit.app.feature.chat.components.ai.ChatInputBar
import heizige.kk.khatkit.app.feature.chat.hooks.ChatInputState
import heizige.kk.khatkit.app.feature.workspace.helper.ImageSupport
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection

/** Only the controls and delivery policy differ; the page, list and input bar belong to ChatPage. */
@Composable
internal fun CliInputActions(
    cli: CliChatBackend,
    input: ChatInputState,
    anchor: ChatScrollAnchorState,
    obscured: Boolean,
    attachments: ChatAttachmentPickerActions?,
    settings: Settings,
    configureVoice: () -> Unit,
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
        val structured = cli.structured
        if (structured != null && cli.canCompose) {
            val live by structured.state.collectAsStateWithLifecycle()
            val request = live.approval
            if (request != null) {
                MochiDialog(
                    visible = true, title = stringResource(R.string.orca_cli_approval, cli.agent),
                    message = request["description"].toString(),
                    onDismissRequest = { if (selected()) structured.decide(request, false) },
                    actions = persistentListOf(
                        MochiDialogAction(stringResource(R.string.chat_message_tool_deny), role = MochiDialogActionRole.Cancel) {
                            if (selected()) structured.decide(request, false)
                        },
                        MochiDialogAction(stringResource(R.string.chat_message_tool_approve), role = MochiDialogActionRole.Primary) {
                            if (selected()) structured.decide(request, true)
                        },
                    ),
                )
            }
            if (live.chat.busy || live.models.isNotEmpty()) {
                var expanded by remember(structured) { mutableStateOf(false) }
                MochiListSection {
                    if (live.chat.busy) {
                        MochiListRow(title = live.tool ?: cli.agent, value = stringResource(R.string.stop),
                            enabled = "cancel" in structured.release.manifest.capabilities,
                            onClick = { if (selected()) structured.cancel() })
                    } else {
                        MochiListRow(title = live.chat.model ?: stringResource(R.string.model_list_select_model),
                            onClick = { expanded = true }, trailing = {
                                MochiDropdown(expanded = expanded, onExpandedChange = { expanded = it },
                                    items = live.models.map { MochiItem(label = it) }.toImmutableList(),
                                    selectedIndex = live.models.indexOf(live.chat.model),
                                    onItemClick = {
                                        expanded = false
                                        if (selected()) structured.model(live.models[it])
                                    }) { MochiLucideIcon("chevron-down") }
                            })
                    }
                }
            }
            fun submit() {
                val photos = input.messageContent.filterIsInstance<UIMessagePart.Image>()
                if (!selected() || photos.size != input.messageContent.size) return
                val before = live.chat.conversation.messageNodes
                if (structured.send(input.textContent.text.toString(), photos)) {
                    anchor.anchorNextUserMessage(before)
                    dismiss()
                    input.clearInput()
                }
            }
            if (attachments != null) {
                ChatInput(state = input, loading = false, settings = settings,
                    terminalAgent = cli.agent, inputEnabled = live.chat.canControl, terminalSelected = selected,
                    attachmentActions = attachments, onSendClick = { submit() }, onConfigureVoice = configureVoice,
                    enableSearch = false, onUpdateSearchMode = {}, onUpdateAssistant = {},
                    onUpdateSearchRepository = {}, onMoreClick = {}, onCancelClick = {}, onLongSendClick = {})
            } else {
                ChatInputBar(state = input, canSend = live.chat.canControl && !obscured && !input.isEmpty(),
                    enabled = live.chat.ready, placeholder = stringResource(R.string.orca_page_message_cli, cli.agent),
                    onSend = { submit() })
            }
        } else if (chat != null && cli.canCompose) {
            CliChatControls(
                chat = chat, state = cli.state, selected = selected,
                dismissInput = ::dismiss, loadModels = cli.loadModels,
            )
            var warning by remember(chat, cli.state.model, cli.state.modelId, input.messageContent) { mutableStateOf<Int?>(null) }
            fun submit(allowUnknown: Boolean = false) {
                if (!selected() || chat.state.value.sending) return
                val text = input.textContent.text.toString()
                if (text != chat.state.value.draft) chat.edit(text)
                val parts = input.messageContent
                val images = parts.filterIsInstance<UIMessagePart.Image>()
                if (parts.size != images.size || images.size > 4) {
                    warning = R.string.orca_image_invalid
                    return
                }
                if (images.isNotEmpty()) {
                    when (chat.imageSupport) {
                        ImageSupport.Unsupported -> { warning = R.string.orca_image_unsupported; return }
                        ImageSupport.Unknown -> if (!allowUnknown) { warning = R.string.orca_image_unknown; return }
                        ImageSupport.Supported -> Unit
                    }
                }
                if (!chat.state.value.canControl || chat.state.value.invalidInput || input.isEmpty()) return
                dismiss()
                scope.launch {
                    val before = chat.state.value.conversation.messageNodes
                    val sent = chat.sendWithImages(images, allowUnknown) {
                        selected() && input.messageContent == parts && input.textContent.text.toString() == text
                    }
                    if (sent) {
                        anchor.anchorNextUserMessage(before)
                        if (input.messageContent == parts && input.textContent.text.toString() == text) input.clearInput()
                    } else if (images.isNotEmpty() && !chat.state.value.interrupted) {
                        warning = R.string.orca_image_invalid
                    }
                }
            }
            if (attachments != null) {
                ChatInput(
                    state = input, loading = false, settings = settings,
                    terminalAgent = cli.agent, inputEnabled = !cli.state.sending,
                    terminalSelected = selected, attachmentActions = attachments,
                    onSendClick = { submit() }, onConfigureVoice = configureVoice,
                    enableSearch = false, onUpdateSearchMode = {}, onUpdateAssistant = {},
                    onUpdateSearchRepository = {}, onMoreClick = {}, onCancelClick = {}, onLongSendClick = {},
                )
            } else {
                // A read-only or unavailable cache must not prevent text-only PTY transport.
                ChatInputBar(
                    state = input, canSend = cli.state.canSend && !obscured, enabled = !cli.state.sending,
                    placeholder = stringResource(R.string.orca_page_message_cli, cli.agent), onSend = { submit() },
                )
            }
            val unknown = warning == R.string.orca_image_unknown
            MochiDialog(
                visible = warning != null, title = stringResource(R.string.chat_input_photo),
                message = warning?.let { stringResource(it) }, onDismissRequest = { warning = null },
                actions = if (unknown) persistentListOf(
                    MochiDialogAction(stringResource(R.string.common_cancel), role = MochiDialogActionRole.Cancel),
                    MochiDialogAction(stringResource(R.string.orca_image_send_path), role = MochiDialogActionRole.Primary) {
                        warning = null
                        submit(allowUnknown = true)
                    },
                ) else persistentListOf(
                    MochiDialogAction(stringResource(R.string.common_confirm), role = MochiDialogActionRole.Primary),
                ),
            )
        }
    }
}
