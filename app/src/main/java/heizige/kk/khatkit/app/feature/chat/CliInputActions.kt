package heizige.kk.khatkit.app.feature.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.feature.chat.components.ai.ChatAttachmentPickerActions
import heizige.kk.khatkit.app.feature.chat.components.ai.ChatInput
import heizige.kk.khatkit.app.feature.chat.components.ai.ChatInputBar
import heizige.kk.khatkit.app.feature.chat.hooks.ChatInputState
import heizige.kk.khatkit.app.feature.orca.cliDisplayName
import heizige.kk.khatkit.app.feature.orca.helper.CliChatSession
import heizige.kk.khatkit.app.feature.orca.helper.CliLiveState
import heizige.kk.khatkit.app.feature.workspace.helper.ImageSupport
import heizige.kk.khatkit.uikit.mochi.KkActivityIndicator
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.theme.MochiDefaults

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
    val agentName = cliDisplayName(cli.agent)
    DisposableEffect(chat) { onDispose { keyboard?.hide() } }
    Column(if (cli.canCompose) Modifier else Modifier.navigationBarsPadding()) {
        cli.inputNotice?.let { message ->
            val action = cli.resume ?: cli.terminal
            val loading = message == R.string.orca_history_loading || message == R.string.workspace_terminal_loading ||
                message == R.string.orca_page_wait_prompt
            MochiListSection(modifier = Modifier.padding(horizontal = MochiDefaults.PageHorizontalPadding)) {
                MochiListRow(
                    title = when {
                        cli.structured != null && cli.terminal != null -> stringResource(R.string.orca_page_new_session, agentName)
                        cli.terminal != null -> stringResource(R.string.workspace_terminal_title)
                        else -> stringResource(message)
                    },
                    subtitle = if (cli.terminal != null) stringResource(message) else null,
                    loading = loading,
                    chevron = action != null && !loading,
                    onClick = action?.let { { dismiss(); it() } },
                )
            }
        }
        val structured = cli.structured
        if (structured != null && cli.canCompose) {
            val live by structured.state.collectAsStateWithLifecycle()
            StructuredCliControls(structured, live, selected, ::dismiss)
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
                    terminalAgent = agentName, inputEnabled = live.chat.canControl, terminalSelected = selected,
                    attachmentActions = attachments, onSendClick = { submit() }, onConfigureVoice = configureVoice,
                    enableSearch = false, onUpdateSearchMode = {}, onUpdateAssistant = {},
                    onUpdateSearchRepository = {}, onMoreClick = {}, onCancelClick = {}, onLongSendClick = {})
            } else {
                ChatInputBar(state = input, canSend = live.chat.canControl && !obscured && !input.isEmpty(),
                    enabled = live.chat.ready, placeholder = stringResource(R.string.orca_page_message_cli, agentName),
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
                    terminalAgent = agentName, inputEnabled = !cli.state.sending,
                    terminalSelected = selected, attachmentActions = attachments,
                    onSendClick = { submit() }, onConfigureVoice = configureVoice,
                    enableSearch = false, onUpdateSearchMode = {}, onUpdateAssistant = {},
                    onUpdateSearchRepository = {}, onMoreClick = {}, onCancelClick = {}, onLongSendClick = {},
                )
            } else {
                // A read-only or unavailable cache must not prevent text-only PTY transport.
                ChatInputBar(
                    state = input, canSend = cli.state.canSend && !obscured, enabled = !cli.state.sending,
                    placeholder = stringResource(R.string.orca_page_message_cli, agentName), onSend = { submit() },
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

@Composable
private fun StructuredCliControls(
    session: CliChatSession,
    live: CliLiveState,
    selected: () -> Boolean,
    dismissInput: () -> Unit,
) {
    if (live.chat.busy) {
        val request = live.approval
        CliRunStatus(
            name = cliDisplayName(session.agent),
            tool = live.tool,
            approval = request,
            onDecision = { allow -> if (request != null && selected()) session.decide(request, allow) },
            onStop = if ("cancel" in session.release.manifest.capabilities) ({
                if (selected()) session.cancel()
            }) else null,
        )
    } else if (live.models.isNotEmpty()) {
        val title = stringResource(R.string.model_list_select_model)
        val sheet = rememberMochiSheetState()
        MochiChipGroup(modifier = Modifier.fillMaxWidth()) {
            MochiChip(
                label = live.chat.model ?: title, selected = false, enabled = live.chat.canControl,
                modifier = Modifier.widthIn(max = 240.dp),
                leadingIcon = { MochiLucideIcon("cpu", size = 16.dp) },
                onClick = { dismissInput(); sheet.show() },
            )
        }
        CliChoiceSheet(state = sheet, title = title) {
            mochiListSection(key = "models") {
                rows(live.models.distinct(), key = { it }) { model ->
                    val current = model == live.chat.model
                    MochiListRow(
                        title = model, selected = current, checked = current, enabled = live.chat.canControl,
                        onClick = {
                            sheet.hide()
                            if (!current && selected()) session.model(model)
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun CliRunStatus(
    name: String,
    tool: String?,
    approval: JsonObject?,
    onDecision: (Boolean) -> Unit,
    onStop: (() -> Unit)?,
) {
    var reviewing by remember(approval) { mutableStateOf(approval != null) }
    MochiListSection(modifier = Modifier.padding(horizontal = MochiDefaults.PageHorizontalPadding)) {
        MochiListRow(
            title = if (approval == null) tool ?: name else stringResource(R.string.workspace_detail_tool_approval),
            subtitle = if (approval != null) tool ?: name else null,
            leading = {
                if (approval == null) KkActivityIndicator() else MochiLucideIcon("shield")
            },
            onClick = if (approval == null) null else ({ reviewing = true }),
            trailing = if (onStop != null) ({
                MochiIconButton(size = 44.dp, onClick = onStop) {
                    MochiLucideIcon("square", contentDescription = stringResource(R.string.stop))
                }
            }) else null,
        )
    }
    if (approval == null) return
    val description = approval.getValue("description")
    // Mochi also dismisses after an action. Only explicit decisions answer the CLI.
    MochiDialog(
        visible = reviewing, title = stringResource(R.string.orca_cli_approval, name),
        message = (description as? JsonPrimitive)?.content ?: description.toString(),
        onDismissRequest = { reviewing = false },
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.approval_deny), role = MochiDialogActionRole.Cancel) {
                onDecision(false)
            },
            MochiDialogAction(stringResource(R.string.approval_allow_once), role = MochiDialogActionRole.Primary) {
                onDecision(true)
            },
        ),
    )
}
