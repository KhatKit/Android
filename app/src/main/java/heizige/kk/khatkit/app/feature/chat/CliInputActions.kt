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
import androidx.compose.runtime.produceState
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
import heizige.kk.khatkit.app.feature.orca.data.string
import heizige.kk.khatkit.app.feature.orca.helper.CliChatSession
import heizige.kk.khatkit.app.feature.orca.helper.CliLiveState
import heizige.kk.khatkit.app.feature.orca.helper.cliFileQuery
import heizige.kk.khatkit.app.feature.orca.helper.completeCliFile
import heizige.kk.khatkit.app.feature.workspace.helper.ImageSupport
import heizige.kk.khatkit.uikit.mochi.KkActivityIndicator
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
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
        CliTimelinePanel(cli.state.conversation.messageNodes)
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
            cli.handoff?.let { transfer ->
                var ask by remember(structured) { mutableStateOf(false) }
                MochiChipGroup(modifier = Modifier.fillMaxWidth()) {
                    MochiChip(label = stringResource(R.string.orca_transfer), selected = false,
                        onClick = { if (selected()) { dismiss(); ask = true } })
                }
                MochiDialog(visible = ask, title = stringResource(R.string.orca_transfer),
                    message = stringResource(R.string.orca_transfer_description),
                    onDismissRequest = { ask = false },
                    actions = persistentListOf(
                        MochiDialogAction(stringResource(R.string.cancel), role = MochiDialogActionRole.Cancel) { ask = false },
                        MochiDialogAction(stringResource(R.string.confirm), role = MochiDialogActionRole.Primary) {
                            ask = false
                            if (selected()) transfer()
                        },
                    ))
            }
            heizige.kk.khatkit.app.feature.orca.CliCardControls(structured, selected)
            val draft = input.textContent.text.toString()
            if (!obscured && "filePaths" in structured.capabilities && (live.chat.canControl || live.chat.busy) &&
                input.textContent.selection.start == draft.length && input.textContent.selection.collapsed) {
                cliFileQuery(draft)?.let { query ->
                    androidx.compose.runtime.key(structured, query) {
                        val matches by produceState(emptyList<String>()) {
                            delay(220)
                            value = structured.files(query)
                        }
                        if (matches.isNotEmpty()) MochiChipGroup(modifier = Modifier.fillMaxWidth()) {
                            matches.forEach { path ->
                                MochiChip(label = path, selected = false, modifier = Modifier.widthIn(max = 260.dp),
                                    onClick = {
                                        if (selected() && input.textContent.text.toString() == draft)
                                            input.setMessageText(completeCliFile(draft, path))
                                    })
                            }
                        }
                    }
                }
            }
            if (live.chat.canControl && draft.startsWith('/') && ' ' !in draft && live.commands.isNotEmpty()) {
                MochiChipGroup(modifier = Modifier.fillMaxWidth()) {
                    live.commands.filter { it.startsWith(draft.drop(1), true) }.forEach { command ->
                        MochiChip(label = "/$command", selected = false, onClick = {
                            if (selected()) input.setMessageText("/$command ")
                        })
                    }
                }
            }
            StructuredCliControls(structured, live, selected, ::dismiss)
            val canQueue = live.chat.busy && live.queued.size < 8 && input.messageContent.isEmpty()
            val canSend = live.chat.canControl || canQueue
            if (live.chat.busy || live.queued.isNotEmpty()) {
                MochiChipGroup(modifier = Modifier.fillMaxWidth()) {
                    if (!live.chat.busy && live.queued.isNotEmpty()) {
                        MochiChip(label = stringResource(R.string.chat_coding_resume), selected = false,
                            enabled = live.chat.canControl, onClick = { if (selected()) structured.resumeQueue() })
                    }
                    if (live.chat.busy) {
                        MochiChip(label = stringResource(R.string.orca_cli_queue), selected = false,
                            enabled = canQueue && !input.isEmpty(), onClick = {
                                if (selected() && structured.enqueue(input.textContent.text.toString())) input.clearInput()
                            })
                        if ("steer" in structured.capabilities && live.turn != null) {
                            MochiChip(label = stringResource(R.string.orca_cli_steer), selected = false,
                                enabled = live.steering == null && !input.isEmpty() && input.messageContent.isEmpty(),
                                onClick = {
                                    if (selected() && structured.steer(input.textContent.text.toString())) input.clearInput()
                                })
                        }
                    }
                    live.queued.forEachIndexed { i, text ->
                        MochiChip(label = stringResource(R.string.orca_cli_withdraw, text.take(32)), selected = false,
                            onClick = { if (selected()) structured.withdraw(i, text) })
                    }
                }
            }
            fun submit() {
                val photos = input.messageContent.filterIsInstance<UIMessagePart.Image>()
                if (!selected() || photos.size != input.messageContent.size) return
                if (live.chat.busy) {
                    if (canQueue && structured.enqueue(input.textContent.text.toString())) input.clearInput()
                    return
                }
                val before = live.chat.conversation.messageNodes
                if (structured.send(input.textContent.text.toString(), photos)) {
                    anchor.anchorNextUserMessage(before)
                    dismiss()
                    input.clearInput()
                }
            }
            if (attachments != null) {
                ChatInput(state = input, loading = false, settings = settings,
                    terminalAgent = agentName, inputEnabled = live.chat.canControl || live.chat.busy, terminalSelected = selected,
                    attachmentActions = attachments, onSendClick = { submit() }, onConfigureVoice = configureVoice,
                    enableSearch = false, onUpdateSearchMode = {}, onUpdateAssistant = {},
                    onUpdateSearchRepository = {}, onMoreClick = {}, onCancelClick = {}, onLongSendClick = {})
            } else {
                ChatInputBar(state = input, canSend = canSend && !obscured && !input.isEmpty(),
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
        live.question?.let { CliQuestion(session, it, selected) }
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
    } else if (live.models.isNotEmpty() || live.skills.isNotEmpty()) {
        val title = stringResource(R.string.model_list_select_model)
        val sheet = rememberMochiSheetState()
        val effortTitle = stringResource(R.string.reasoning_picker_title)
        val skillTitle = stringResource(R.string.extension_selector_tab_skills)
        val efforts = live.efforts[live.chat.model].orEmpty()
        MochiChipGroup(modifier = Modifier.fillMaxWidth()) {
            MochiChip(
                label = listOfNotNull(live.chat.model ?: title, live.effort, live.skill?.string("name")).joinToString(" · "),
                selected = false, enabled = live.chat.canControl,
                modifier = Modifier.widthIn(max = 240.dp),
                leadingIcon = { MochiLucideIcon("cpu", size = 16.dp) },
                onClick = { dismissInput(); sheet.show() },
            )
        }
        CliChoiceSheet(state = sheet, title = title) {
            if (efforts.isNotEmpty()) mochiListSection(key = "efforts", header = effortTitle) {
                rows(efforts, key = { "effort:$it" }) { choice ->
                    MochiListRow(title = choice, checked = live.effort == choice,
                        onClick = { if (selected()) session.effort(choice); sheet.hide() })
                }
            }
            if (live.skills.isNotEmpty()) mochiListSection(key = "skills", header = skillTitle) {
                rows(live.skills, key = { "skill:${it.string("path")}" }) { choice ->
                    MochiListRow(title = choice.string("name").orEmpty(), subtitle = choice.string("path"),
                        checked = live.skill == choice, onClick = {
                            if (selected()) session.skill(choice.takeUnless { it == live.skill })
                            sheet.hide()
                        })
                }
            }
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
