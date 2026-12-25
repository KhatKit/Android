package heizige.kk.khatkit.app.feature.chat.components.ai

import heizige.kk.khatkit.uikit.mochi.MochiTextButton
import heizige.kk.khatkit.uikit.mochi.MochiDialog
import heizige.kk.khatkit.uikit.mochi.rememberKkHaptics
import heizige.kk.khatkit.uikit.mochi.rememberKkIcon
import heizige.kk.khatkit.uikit.mochi.KkSurface
import ui.feice.mochi.theme.MochiTheme
import heizige.kk.khatkit.app.core.ui.icons.files.insertDriveFile
import heizige.kk.khatkit.app.core.ui.icons.media.image
import heizige.kk.khatkit.app.core.ui.icons.media.mic
import heizige.kk.khatkit.app.core.ui.icons.media.photoCamera
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import heizige.kk.khatkit.uikit.mochi.Toast
import heizige.kk.khatkit.ai.provider.ModelAbility
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.asr.ASRStatus
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.datastore.getSelectedASRProvider
import heizige.kk.khatkit.app.core.data.datastore.getCurrentAssistant
import heizige.kk.khatkit.app.core.data.datastore.getCurrentChatModel
import heizige.kk.khatkit.app.core.data.datastore.getQuickMessagesOfAssistant
import heizige.kk.khatkit.app.core.data.files.FilesManager
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.model.QuickMessage
import heizige.kk.khatkit.app.feature.chat.data.MessageQueueState
import heizige.kk.khatkit.app.feature.chat.data.QueuedMessage
import heizige.kk.khatkit.app.feature.chat.components.ai.completion.ChatCompletionContext
import heizige.kk.khatkit.app.feature.chat.components.ai.completion.ChatCompletionItem
import heizige.kk.khatkit.app.feature.chat.components.ai.completion.ChatCompletionList
import heizige.kk.khatkit.app.feature.chat.components.ai.completion.ChatCompletionProvider
import heizige.kk.khatkit.app.feature.chat.components.ai.completion.ChatInputCommand
import heizige.kk.khatkit.app.feature.chat.components.ai.completion.findCommand
import heizige.kk.khatkit.app.feature.chat.components.ai.completion.suggestCommands
import heizige.kk.khatkit.app.core.ui.components.permission.PermissionChecklist
import heizige.kk.khatkit.app.feature.chat.components.ui.KeepScreenOn
import heizige.kk.khatkit.app.core.ui.components.ui.permission.PermissionManager
import heizige.kk.khatkit.app.core.ui.components.ui.permission.PermissionRecordAudio
import heizige.kk.khatkit.app.core.ui.components.ui.permission.rememberPermissionState
import heizige.kk.khatkit.app.core.ui.context.LocalASRState
import heizige.kk.khatkit.app.core.ui.context.LocalSettings
import heizige.kk.khatkit.app.feature.chat.hooks.ChatInputState
import heizige.kk.khatkit.app.core.util.SoundEffectPlayer
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import heizige.kk.khatkit.app.feature.chat.data.VoicePhase
import heizige.kk.khatkit.app.feature.chat.data.VoiceSessionState
import kotlin.uuid.Uuid
import heizige.kk.khatkit.app.core.ui.icons.utility.verifiedUser
import heizige.kk.khatkit.app.core.ui.icons.media.videocam
import heizige.kk.khatkit.app.core.ui.icons.utility.add
import heizige.kk.khatkit.app.core.ui.icons.navigation.moreVert
import heizige.kk.khatkit.app.core.ui.icons.navigation.arrowUpward
import heizige.kk.khatkit.app.core.ui.icons.automation.bolt
import heizige.kk.khatkit.app.core.ui.icons.navigation.close
import ui.feice.mochi.basic.MochiComposerBar
import ui.feice.mochi.basic.MochiComposerBarDefaults
import ui.feice.mochi.basic.MochiComposerReplyBanner
import ui.feice.mochi.basic.MochiComposerIconButton
import ui.feice.mochi.effect.elastic.mochiPressDeform
import ui.feice.mochi.basic.MochiDropdownDefaults
import ui.feice.mochi.basic.MochiPopoverButton
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import heizige.kk.khatkit.uikit.mochi.kkPressState
import heizige.kk.khatkit.app.core.ui.components.ai.ReasoningButton
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import heizige.kk.khatkit.app.core.ui.icons.ai.psychology
import heizige.kk.khatkit.app.core.ui.icons.utility.search
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults





@Composable
fun ChatInput(
    state: ChatInputState,
    loading: Boolean,
    settings: Settings,
    enableSearch: Boolean,
    onUpdateSearchMode: (SearchMode) -> Unit,
    modifier: Modifier = Modifier,
    completionProviders: List<ChatCompletionProvider> = emptyList(),
    commands: List<ChatInputCommand> = emptyList(),
    onUpdateAssistant: (Assistant) -> Unit,
    onUpdateSearchRepository: (Int) -> Unit,
    onMoreClick: () -> Unit,
    attachmentActions: ChatAttachmentPickerActions? = null,
    onCancelClick: () -> Unit,
    onSendClick: () -> Unit,
    onLongSendClick: () -> Unit,
    /** 长按发送键但未配置语音识别模型时，点「去配置」跳到语音设置页。 */
    onConfigureVoice: () -> Unit = {},
    messageQueue: MessageQueueState = MessageQueueState(),
    onRemoveQueuedMessage: (Uuid) -> Unit = {},
    onBeginEditQueuedMessage: (Uuid) -> QueuedMessage? = { null },
    onFinishEditQueuedMessage: (Uuid, List<UIMessagePart>?) -> Unit = { _, _ -> },
    onResumeMessageQueue: () -> Unit = {},
    onSendQueuedMessageNow: (Uuid) -> Unit = {},
    onStartVoiceMode: (() -> Unit)? = null,
    voiceState: VoiceSessionState = VoiceSessionState(),
    onStopVoiceMode: () -> Unit = {},
    terminalAgent: String? = null,
    inputEnabled: Boolean = true,
    terminalSelected: () -> Boolean = { true },
) {

    val assistant = settings.getCurrentAssistant()
    val terminal = terminalAgent != null
    val stillSelected by rememberUpdatedState(terminalSelected)
    val placeholder = if (terminalAgent != null) stringResource(R.string.orca_page_message_cli, terminalAgent)
        else stringResource(R.string.chat_input_placeholder)

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    var trayExpanded by rememberSaveable { mutableStateOf(false) }
    var permissionSheetVisible by remember { mutableStateOf(false) }

    fun runCommand(command: ChatInputCommand) {
        state.setMessageText("")
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        command.onRun()
    }

    fun runTypedCommand(): Boolean {
        if (state.isEditing()) return false
        val command = commands.findCommand(state.textContent.text.toString()) ?: return false
        runCommand(command)
        return true
    }

    fun sendMessage() {
        if (!inputEnabled || !stillSelected() || runTypedCommand()) return
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        if (loading && state.isEmpty()) onCancelClick() else onSendClick()
    }

    fun sendMessageWithoutAnswer() {
        if (runTypedCommand()) return
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        if (loading && state.isEmpty()) onCancelClick() else onLongSendClick()
    }

    val asr = LocalASRState.current
    val asrState by asr.state.collectAsState()
    val haptics = rememberKkHaptics()
    val soundEffectPlayer: SoundEffectPlayer = rememberAppEntryPoint().soundEffectPlayer()
    LaunchedEffect(Unit) {
        soundEffectPlayer.preload(R.raw.asr_start, R.raw.asr_stop)
    }
    val asrPermission = rememberPermissionState(PermissionRecordAudio)
    PermissionManager(permissionState = asrPermission)
    // Some ASR providers dispatch the final transcript after returning to Idle. Invalidate
    // callbacks on navigation or a new recording, never just because the status is Idle.
    var recording by remember(state) { mutableStateOf<Any?>(null) }
    DisposableEffect(state, asr) {
        onDispose {
            if (terminal && recording != null && asr.state.value.status in listOf(ASRStatus.Listening, ASRStatus.Connecting)) asr.stop()
            recording = null
        }
    }
    // The navigation host retains underlying pages. Losing the active CLI must also end
    // recording; disposing the page alone is not sufficient on a terminal/role switch.
    val voiceTargetActive = !terminal || stillSelected()
    LaunchedEffect(voiceTargetActive, asrState.isRecording) {
        if (terminal && recording != null && !voiceTargetActive) {
            recording = null
            if (asr.state.value.status == ASRStatus.Listening || asr.state.value.status == ASRStatus.Connecting) asr.stop()
        }
    }
    LaunchedEffect(asrState.status) {
        when (asrState.status) {
            ASRStatus.Listening -> {
                haptics.longPress()
                soundEffectPlayer.play(R.raw.asr_start)
            }

            ASRStatus.Stopping -> {
                haptics.confirm()
                soundEffectPlayer.play(R.raw.asr_stop)
            }

            else -> {}
        }
    }
    LaunchedEffect(asrState.errorMessage) {
        asrState.errorMessage?.takeIf { it.isNotBlank() }?.let { message ->
            Toast.show(message = message, isError = true)
        }
    }

    val asrConfigureHint = stringResource(R.string.chat_page_voice_configure_asr)
    // 未配置语音识别模型的提示弹层（长按发送键时弹出）
    var asrSetupSheetVisible by remember { mutableStateOf(false) }
    val selectedAsrProvider = settings.getSelectedASRProvider()

    /**
     * 长按发送键 = 语音输入（语音转文字填进输入框）。
     * 没配语音识别模型（[ASRState.isAvailable] == false）时不进录音，只弹「去配置」提示。
     */
    fun startVoiceInput() {
        if (!inputEnabled || !stillSelected() || asrState.isRecording) return
        // 同时检查设置中的选中项和控制器状态：空白 API key / 本地模型路径会被视为未配置。
        if (selectedAsrProvider == null || !asrState.isAvailable) {
            asrSetupSheetVisible = true
            return
        }
        if (!asrPermission.allRequiredPermissionsGranted) {
            asrPermission.requestPermissions()
            return
        }
        val base = state.textContent.text.toString()
        val token = Any()
        recording = token
        var lastText = base
        asr.start { transcript ->
            if (terminal && (recording !== token || !stillSelected() || state.textContent.text.toString() != lastText)) return@start
            lastText = voiceDraftText(base, transcript, terminal)
            state.setMessageText(lastText)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        MessageQueuePanel(
            state = messageQueue,
            onRemove = onRemoveQueuedMessage,
            onBeginEdit = onBeginEditQueuedMessage,
            onFinishEdit = onFinishEditQueuedMessage,
            onResume = onResumeMessageQueue,
            onSendNow = onSendQueuedMessageNow,
            generating = loading,
        )
        if (voiceState.phase != VoicePhase.Off) {
            VoiceModeRow(state = voiceState, onStop = onStopVoiceMode, onRetry = { onStartVoiceMode?.invoke() })
        }
        ChatInputBar(
            state = state,
            onSend = ::sendMessage,
            canSend = inputEnabled && !state.isEmpty(), enabled = inputEnabled,
            placeholder = placeholder,
            trayExpanded = trayExpanded,
            onTrayExpandedChange = { trayExpanded = it },
            replyBanner = if (state.isEditing()) ({
                MochiComposerReplyBanner(
                    sender = stringResource(R.string.editing),
                    previewText = state.textContent.text.toString(),
                    onDismiss = state::clearInput,
                )
            }) else state.quote?.let { quote -> {
                MochiComposerReplyBanner(
                    sender = quote.sender,
                    previewText = quote.text,
                    onDismiss = state::clearQuote,
                )
            } },
            attachmentsRow = if (state.messageContent.isNotEmpty()) ({ MediaFileInputRow(state = state) }) else null,
            textField = { textStyle, placeholderColor ->
                TextInputRow(
                    state = state, terminal = terminal, enabled = inputEnabled, placeholder = placeholder,
                    completionProviders = completionProviders,
                    commands = commands,
                    onRunCommand = ::runCommand,
                    onSendMessage = ::sendMessage,
                    onFocused = { trayExpanded = false },
                    textStyle = textStyle,
                    placeholderColor = placeholderColor,
                )
            },
            trailingAction = {
                MochiBlurCrossfade(
                    targetState = when {
                        asrState.isRecording -> SendButtonState.Recording
                        loading && state.isEmpty() -> SendButtonState.Stop
                        state.isEmpty() -> SendButtonState.Idle
                        else -> SendButtonState.Send
                    },
                    contentAlignment = Alignment.Center,
                ) { buttonState ->
                    SendButton(
                        state = buttonState,
                        onClick = {
                            if (asrState.isRecording) asr.stop()
                            else if (state.isEmpty() && !loading) startVoiceInput()
                            else sendMessage()
                        },
                        onLongClick = ::startVoiceInput,
                    )
                }
            },
            attachmentTray = {
                val model = settings.getCurrentChatModel()
                val hasReasoning = model?.abilities?.contains(ModelAbility.REASONING) == true
                val pickerCount = if (terminal) 0 else if (hasReasoning) 2 else 1
                val tiles = buildList {
                    attachmentActions?.let { actions ->
                        add(PanelTile(image, stringResource(R.string.chat_input_photo), PanelTone.Primary) { trayExpanded = false; actions.onPickImage() })
                        add(PanelTile(photoCamera, stringResource(R.string.chat_input_camera), PanelTone.Secondary) { trayExpanded = false; actions.onTakePicture() })
                        if (!terminal) add(PanelTile(insertDriveFile, stringResource(R.string.chat_input_file), PanelTone.Tertiary) { trayExpanded = false; actions.onPickFile() })
                    }
                    add(PanelTile(mic, stringResource(R.string.chat_input_voice), PanelTone.Secondary) { trayExpanded = false; startVoiceInput() })
                    onStartVoiceMode?.let { start ->
                        add(PanelTile(videocam, stringResource(R.string.chat_input_voice_mode), PanelTone.Primary) { trayExpanded = false; start() })
                    }
                    if (!terminal) add(PanelTile(moreVert, stringResource(R.string.more_options), PanelTone.Tertiary) { trayExpanded = false; onMoreClick() })
                    if (!terminal) add(PanelTile(verifiedUser, stringResource(R.string.chat_input_permissions), PanelTone.Secondary) { permissionSheetVisible = true })
                    if (!terminal && !state.isEmpty()) {
                        add(PanelTile(arrowUpward, stringResource(R.string.chat_input_send_without_reply), PanelTone.Primary) { trayExpanded = false; sendMessageWithoutAnswer() })
                    }
                }
                ComposerAttachmentGrid(itemCount = tiles.size + pickerCount) { index ->
                    when {
                        index < tiles.size -> PanelAction(tiles[index])
                        index == tiles.size -> SearchPickerButton(
                            enableSearch = enableSearch,
                            settings = settings,
                            onUpdateSearchMode = onUpdateSearchMode,
                            onUpdateSearchRepository = onUpdateSearchRepository,
                            model = model,
                            button = { buttonModifier, checked, onClick ->
                                PanelAction(
                                    tile = PanelTile(search, stringResource(R.string.search_picker_search), PanelTone.Primary, onClick),
                                    modifier = buttonModifier,
                                    selected = checked,
                                )
                            },
                        )
                        else -> ReasoningButton(
                            reasoningLevel = assistant.reasoningLevel,
                            onUpdateReasoningLevel = { onUpdateAssistant(assistant.copy(reasoningLevel = it)) },
                            button = { buttonModifier, checked, onClick ->
                                PanelAction(
                                    tile = PanelTile(psychology, stringResource(R.string.reasoning_picker_title), PanelTone.Tertiary, onClick),
                                    modifier = buttonModifier,
                                    selected = checked,
                                )
                            },
                        )
                    }
                }
            },
        )
        if (loading || asrState.isRecording) KeepScreenOn()
    }

    // 长按发送键但没配语音识别模型：只提示去配置，不进录音
    // U7b-2c：去 if 门控，显隐交给 MochiSheet 内部状态（收起有动画，内容只读布尔不读空值）。
    // U7b-5：纯提示 + 一个跳转动作，改成 MochiDialog（不再占半屏 sheet）。
    MochiDialog(
        show = asrSetupSheetVisible,
        onDismissRequest = { asrSetupSheetVisible = false },
        title = asrConfigureHint,
    ) {
        MochiTextButton(
            onClick = {
                asrSetupSheetVisible = false
                onConfigureVoice()
            },
        ) {
            Text(stringResource(R.string.setting_page_config))
        }
    }

    PrimaryBottomSheet(
            visible = permissionSheetVisible,
            title = stringResource(R.string.greeting_title_permissions),
            imageVector = verifiedUser,
            onDismiss = { permissionSheetVisible = false },
            scrollable = true,
        ) { _ ->
            PermissionChecklist(compact = true)
        }

}

/** Dictation edits the draft only. Newlines/control keys must never become PTY submissions. */
internal fun voiceDraftText(base: String, transcript: String, terminal: Boolean): String {
    val spacer = if (base.isBlank() || transcript.isBlank()) "" else " "
    val value = if (terminal) transcript.replace(terminalVoiceControls, " ") else transcript
    return base + spacer + value
}

private val terminalVoiceControls = Regex("""[\x00-\x1f\x7f-\x9f]+""")

/** Shared editor and floating composer. The transport determines which actions are available. */
@Composable
internal fun ChatInputBar(
    state: ChatInputState,
    canSend: Boolean,
    placeholder: String,
    onSend: () -> Unit,
    enabled: Boolean = true,
    trayExpanded: Boolean = false,
    onTrayExpandedChange: ((Boolean) -> Unit)? = null,
    replyBanner: (@Composable () -> Unit)? = null,
    attachmentsRow: (@Composable () -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    attachmentTray: (@Composable () -> Unit)? = null,
    textField: (@Composable (androidx.compose.ui.text.TextStyle, Color) -> Unit)? = null,
) {
    MochiComposerBar(
        value = state.textContent.text.toString(), onValueChange = state::setMessageText,
        onSend = onSend, canSend = canSend, enabled = enabled, placeholder = placeholder,
        trayExpanded = trayExpanded, onTrayExpandedChange = onTrayExpandedChange,
        replyBanner = replyBanner, attachmentsRow = attachmentsRow,
        trailingAction = trailingAction, attachmentTray = attachmentTray,
        textField = textField ?: { style, color ->
            var focused by remember { mutableStateOf(false) }
            ChatInputTextField(
                state = state, enabled = enabled,
                modifier = Modifier.fillMaxWidth().testTag("chat_input").onFocusChanged { focused = it.isFocused },
                placeholder = placeholder, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                onSendMessage = onSend, sendOnEnter = true, textStyle = style,
                placeholderColor = color, focused = focused,
            )
        },
    )
}

private enum class SendButtonState { Idle, Send, Stop, Recording }

/**
 * 照 Mochi demo：空输入显示玻璃语音按钮，有草稿显示实心发送按钮。
 * 生成中且没字时停止生成，录音时停止录音；保留长按语音输入。
 * 状态之间用 [MochiBlurCrossfade] 模糊替换。
 */
@Composable
private fun SendButton(
    state: SendButtonState,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MochiTheme.colorScheme
    val feedback = MochiTheme.feedback
    if (state == SendButtonState.Idle) {
        MochiComposerIconButton(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = modifier.testTag("chat_send_button"),
        ) {
            ui.feice.mochi.icons.MochiLucideIcon(
                "mic",
                contentDescription = stringResource(R.string.chat_input_voice),
                size = 22.dp,
            )
        }
        return
    }
    Box(
        modifier = modifier
            .size(MochiComposerBarDefaults.ButtonSize)
            .testTag("chat_send_button")
            .mochiPressDeform()
            .clip(CircleShape)
            .combinedClickable(
                interactionSource = null,
                indication = null,
                onClick = {
                    feedback.perform(ui.feice.mochi.sound.MochiSoundCue.Settle)
                    onClick()
                },
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        MochiBlurCrossfade(state) { s ->
            val container = when (s) {
                SendButtonState.Idle -> Color.Transparent
                SendButtonState.Send -> cs.primary
                SendButtonState.Stop, SendButtonState.Recording -> cs.onSurface
            }
            val content = when (s) {
                SendButtonState.Idle -> cs.onSurfaceVariant
                SendButtonState.Send -> cs.onPrimary
                SendButtonState.Stop, SendButtonState.Recording -> cs.surface
            }
            Box(
                Modifier
                    .size(MochiComposerBarDefaults.ButtonSize)
                    .background(container, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = when (s) {
                        SendButtonState.Stop, SendButtonState.Recording -> close
                        SendButtonState.Idle -> mic
                        SendButtonState.Send -> arrowUpward
                    },
                    contentDescription = stringResource(
                        when (s) {
                            SendButtonState.Stop -> R.string.stop
                            SendButtonState.Recording -> R.string.asr_button_stop
                            SendButtonState.Idle -> R.string.chat_input_voice
                            else -> R.string.send
                        },
                    ),
                    tint = content,
                    modifier = Modifier.size(if (s == SendButtonState.Idle) 22.dp else 18.dp),
                )
            }
        }
    }
}
@Composable
private fun TextInputRow(
    state: ChatInputState,
    terminal: Boolean,
    enabled: Boolean,
    placeholder: String,
    completionProviders: List<ChatCompletionProvider>,
    commands: List<ChatInputCommand>,
    onRunCommand: (ChatInputCommand) -> Unit,
    onSendMessage: () -> Unit,
    textStyle: androidx.compose.ui.text.TextStyle,
    placeholderColor: Color,
    onFocused: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val settings = LocalSettings.current
    val filesManager: FilesManager = rememberAppEntryPoint().filesManager()
    val assistant = settings.getCurrentAssistant()
    val quickMessages = remember(settings.quickMessages, assistant.quickMessageIds) {
        settings.getQuickMessagesOfAssistant(assistant)
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        var isFocused by remember { mutableStateOf(false) }
        var completionList by remember { mutableStateOf<ChatCompletionList?>(null) }
        val receiveContentListener = remember(
            state, terminal, settings.displaySetting.pasteLongTextAsFile, settings.displaySetting.pasteLongTextThreshold
        ) {
            ReceiveContentListener { transferableContent ->
                when {
                    transferableContent.hasMediaType(MediaType.Image) -> {
                        transferableContent.consume { item ->
                            val uri = item.uri
                            if (uri != null) {
                                state.addImages(
                                    filesManager.createChatFilesByContents(
                                        listOf(uri)
                                    )
                                )
                            }
                            uri != null
                        }
                    }

                    !terminal && settings.displaySetting.pasteLongTextAsFile && transferableContent.hasMediaType(MediaType.Text) -> {
                        transferableContent.consume { item ->
                            val text = item.text?.toString()
                            if (text != null && text.length > settings.displaySetting.pasteLongTextThreshold) {
                                val document = filesManager.createChatTextFile(text)
                                state.addFiles(listOf(document))
                                true
                            } else {
                                false
                            }
                        }
                    }

                    else -> transferableContent
                }
            }
        }

        LaunchedEffect(completionProviders, isFocused) {
            if (!isFocused || completionProviders.isEmpty()) {
                completionList = null
                return@LaunchedEffect
            }

            snapshotFlow {
                ChatCompletionContext(
                    text = state.textContent.text.toString(),
                    selection = state.textContent.selection,
                )
            }.debounce(120).collectLatest { context ->
                val lists = withContext(Dispatchers.Default) {
                    completionProviders.mapNotNull { provider ->
                        try {
                            provider.complete(context)
                                ?.takeIf { it.items.isNotEmpty() }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                    }
                }
                val primary = lists.firstOrNull()
                completionList = primary?.let { list ->
                    val mergedItems = lists
                        .filter { it.replacementRange == list.replacementRange }
                        .flatMap { it.items }
                        .distinctBy { it.label to it.insertText }
                        .sortedWith(
                            compareByDescending<ChatCompletionItem> { it.sortScore }
                                .thenBy { it.label.length }
                                .thenBy { it.label.lowercase() }
                        )
                        .take(8)
                    list.copy(items = mergedItems)
                }
            }
        }

        fun commandContext() = ChatCompletionContext(state.textContent.text.toString(), state.textContent.selection)
        val commandItems by remember(state, commands) {
            derivedStateOf(structuralEqualityPolicy()) {
                if (state.isEditing() || commands.isEmpty()) emptyList()
                else commands.suggestCommands(commandContext()).map {
                    ChatCompletionItem("/${it.name}", it.name, detail = it.label)
                }
            }
        }
        if (isFocused && commandItems.isNotEmpty()) {
            CompletionPopup(
                items = commandItems,
                onItemClick = { item ->
                    // Validate against the live text before replacing what may now be a different draft.
                    if (!state.isEditing()) {
                        commands.suggestCommands(commandContext()).firstOrNull { it.name == item.insertText }
                            ?.let(onRunCommand)
                    }
                },
            )
        } else completionList?.takeIf { it.items.isNotEmpty() }?.let { list ->
            CompletionPopup(
                items = list.items,
                onItemClick = { item ->
                    state.applyCompletion(list.replacementRange, item)
                    completionList = null
                },
            )
        }

        ChatInputTextField(
            state = state, enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("chat_input")
                .contentReceiver(receiveContentListener)
                .onFocusChanged {
                    isFocused = it.isFocused
                    if (it.isFocused) onFocused()
                },
            placeholder = placeholder,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = if (terminal || settings.displaySetting.sendOnEnter) ImeAction.Send else ImeAction.Default
            ),
            onSendMessage = onSendMessage,
            sendOnEnter = terminal || settings.displaySetting.sendOnEnter,
            textStyle = textStyle,
            placeholderColor = placeholderColor,
            focused = isFocused,
            leadingContent = if (quickMessages.isNotEmpty()) {
                {
                    QuickMessageButton(quickMessages = quickMessages, state = state)
                }
            } else null,
        )
    }
}

@Composable
private fun ChatInputTextField(
    state: ChatInputState,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    placeholder: String,
    keyboardOptions: KeyboardOptions,
    onSendMessage: () -> Unit = {},
    sendOnEnter: Boolean = false,
    textStyle: androidx.compose.ui.text.TextStyle = MochiTheme.textStyles.body,
    placeholderColor: Color = MochiTheme.colorScheme.onSurfaceVariant,
    focused: Boolean = false,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    multiline: Boolean = false,
) {
    val keyboardAction: () -> Unit = {
        if (sendOnEnter && !state.isEmpty()) {
            onSendMessage()
        }
    }
    // Native state-based text editing preserves selection, IME composition and rich
    // draft operations. Mochi's composer supplies the surrounding surface and controls.
    val cs = MochiTheme.colorScheme
    val fieldScroll = rememberScrollState()
    val singleLine = sendOnEnter && !multiline
    val typingEffect = rememberChatInputTypingEffect(state.textContent, focused, singleLine)
    BasicTextField(
        state = state.textContent,
        enabled = enabled,
        scrollState = fieldScroll,
        modifier = modifier,
        textStyle = textStyle,
        cursorBrush = SolidColor(cs.primary),
        lineLimits = when {
            multiline -> TextFieldLineLimits.MultiLine()
            sendOnEnter -> TextFieldLineLimits.SingleLine
            else -> TextFieldLineLimits.MultiLine(1, 5)
        },
        keyboardOptions = keyboardOptions,
        onKeyboardAction = { keyboardAction() },
        onTextLayout = { typingEffect.layout.result = it },
        decorator = { innerTextField ->
            Row(
                modifier = Modifier.heightIn(min = MochiComposerBarDefaults.PlatterMinHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                leadingContent?.invoke()
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(
                            start = if (leadingContent == null) 14.dp else 0.dp,
                            end = 14.dp,
                            top = 8.dp,
                            bottom = 8.dp,
                        ),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (state.textContent.text.isEmpty()) {
                        ui.feice.mochi.basic.Text(
                            text = placeholder,
                            style = MochiTheme.textStyles.body,
                            color = placeholderColor,
                        )
                    }
                    ChatInputTypingContent(
                        effect = typingEffect,
                        scroll = fieldScroll,
                        singleLine = singleLine,
                        color = if (textStyle.color == Color.Unspecified) cs.onSurface else textStyle.color,
                        innerTextField = innerTextField,
                    )
                }
                trailingContent?.invoke()
            }
        },
    )
}

@Composable
private fun CompletionPopup(
    items: List<ChatCompletionItem>,
    onItemClick: (ChatCompletionItem) -> Unit,
) {
    KkSurface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 280.dp),
        shape = ui.feice.mochi.shape.MochiRoundedRectangle(18.dp),
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        ) {
            items(
                items = items,
                key = { item -> "${item.label}:${item.insertText}" },
            ) { item ->
                KkSurface(
                    onClick = { onItemClick(item) },
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.Transparent,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item.icon?.let { icon ->
                            Icon(
                                imageVector = rememberKkIcon(icon),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            item.detail?.let { detail ->
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun ChatInputState.applyCompletion(
    replacementRange: TextRange,
    item: ChatCompletionItem,
) {
    val textLength = textContent.text.length
    val start = replacementRange.min.coerceIn(0, textLength)
    val end = replacementRange.max.coerceIn(start, textLength)
    textContent.edit {
        replace(start, end, item.insertText)
        selection = TextRange(start + item.insertText.length)
    }
}

@Composable
private fun QuickMessageButton(
    quickMessages: List<QuickMessage>,
    state: ChatInputState,
) {
    var expanded by remember { mutableStateOf(false) }
    val colors = MochiTheme.colorScheme
    MochiPopoverButton(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        width = 280.dp,
        buttonMinHeight = 40.dp,
        buttonPadding = PaddingValues(horizontal = 8.dp),
        contentPadding = PaddingValues(6.dp),
        colors = MochiDropdownDefaults.iconDropdownColors(buttonColor = Color.Transparent),
        behavior = MochiDropdownDefaults.iconBehavior(),
        popover = {
            val appendLabel = stringResource(R.string.chat_input_append)
            val replaceLabel = stringResource(R.string.chat_input_replace)
            quickMessages.forEach { quickMessage ->
                val interaction = remember { MutableInteractionSource() }
                val haptics = rememberKkHaptics()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .kkPressState(interaction)
                        .clip(MochiTheme.shapes.medium)
                        .combinedClickable(
                            interactionSource = interaction,
                            indication = null,
                            onClickLabel = appendLabel,
                            onLongClickLabel = replaceLabel,
                            onClick = {
                                haptics.confirm()
                                state.appendText(quickMessage.content)
                                expanded = false
                            },
                            onLongClick = {
                                haptics.confirm()
                                state.replaceText(quickMessage.content)
                                expanded = false
                            },
                        )
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Text(quickMessage.title, style = MochiTheme.textStyles.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(quickMessage.content, style = MochiTheme.textStyles.footnote, color = colors.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        },
    ) {
        Icon(bolt, stringResource(R.string.chat_input_quick_messages))
    }
}

private enum class PanelTone { Primary, Secondary, Tertiary }

private class PanelTile(
    val icon: ImageVector,
    val label: String,
    val tone: PanelTone,
    val onClick: () -> Unit,
)

/** 与 Mochi ComposerAttachmentGrid 示例同一套底板、四列尺寸和图标间距。 */
@Composable
private fun ComposerAttachmentGrid(itemCount: Int, itemContent: @Composable (Int) -> Unit) {
    val cardShape = remember { MochiRoundedRectangle(20.dp) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MochiDefaults.groupedContainer(), cardShape)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        repeat((itemCount + 3) / 4) { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Top,
            ) {
                repeat(4) { column ->
                    val index = row * 4 + column
                    if (index < itemCount) {
                        Box(Modifier.weight(1f)) { itemContent(index) }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PanelAction(tile: PanelTile, modifier: Modifier = Modifier, selected: Boolean? = null) {
    val colors = MochiTheme.colorScheme
    val (container, content) = when (tile.tone) {
        PanelTone.Primary -> if (selected == true) colors.primary to colors.onPrimary
            else colors.primaryContainer to colors.onPrimaryContainer
        PanelTone.Secondary -> if (selected == true) colors.secondary to colors.onSecondary
            else colors.secondaryContainer to colors.onSecondaryContainer
        PanelTone.Tertiary -> if (selected == true) colors.tertiary to colors.onTertiary
            else colors.tertiaryContainer to colors.onTertiaryContainer
    }
    val iconShape = remember { MochiRoundedRectangle(14.dp) }
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .kkPressState(interaction)
            .semantics { if (selected != null) this.selected = selected }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = tile.onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier.size(48.dp).background(container, iconShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(tile.icon, contentDescription = null, modifier = Modifier.size(28.dp), tint = content)
        }
        Text(
            text = tile.label,
            style = MochiTheme.textStyles.footnote,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
