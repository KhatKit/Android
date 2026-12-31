package heizige.kk.khatkit.app.feature.chat

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import heizige.kk.khatkit.app.LocalKkNavController
import heizige.kk.khatkit.app.feature.chat.data.ChatTab
import androidx.compose.ui.platform.LocalResources
import ui.feice.mochi.navigation.MochiTitleBar
import heizige.kk.khatkit.uikit.mochi.LocalMochiScrollEdgeProgress
import ui.feice.mochi.effect.content.mochiBlurReveal
import androidx.compose.ui.draw.clipToBounds
import ui.feice.mochi.navigation.MochiTitleBarDefaults
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults
import ui.feice.mochi.basic.MochiBarGroup
import ui.feice.mochi.basic.MochiBarGroupItem
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.mutableIntStateOf
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import heizige.kk.khatkit.uikit.mochi.KkSurface
import ui.feice.mochi.shape.MochiCapsule
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.mochiBackdropSource
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.CliChatTarget
import heizige.kk.khatkit.app.core.ui.context.LocalSettings
import heizige.kk.khatkit.app.core.ui.icons.utility.terminal
import heizige.kk.khatkit.app.core.ui.icons.utility.search
import heizige.kk.khatkit.app.core.ui.theme.CustomColors
import heizige.kk.khatkit.app.core.ui.shell.LocalKkBarBackdrop
import heizige.kk.khatkit.uikit.mochi.KkBarIconScope
import heizige.kk.khatkit.uikit.mochi.kkBarButtonColors
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import heizige.kk.khatkit.app.core.ui.components.ui.UIAvatar
import heizige.kk.khatkit.app.core.ui.components.ui.RoleAvatar
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import ui.feice.mochi.navigation.MochiSidebarLayout
import ui.feice.mochi.navigation.MochiSidebarState
import ui.feice.mochi.navigation.MochiSidebarStyle
import ui.feice.mochi.navigation.rememberMochiSidebarState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.adaptive.currentWindowDpSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import heizige.kk.khatkit.app.feature.genui.LocalGenerativeUiAction
import heizige.kk.khatkit.app.feature.genui.LocalGenerativeUiRetry
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import heizige.kk.khatkit.uikit.mochi.Toast
import heizige.kk.khatkit.ai.provider.BuiltInTools
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.core.MessageRole
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.datastore.findProvider
import heizige.kk.khatkit.app.core.data.datastore.getCurrentAssistant
import heizige.kk.khatkit.app.core.data.datastore.getCurrentChatModel
import heizige.kk.khatkit.app.core.data.datastore.getSelectedASRProvider
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.model.GroupChat
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.feature.chat.data.ChatError
import heizige.kk.khatkit.app.feature.chat.components.ui.ErrorCardsDisplay
import heizige.kk.khatkit.app.feature.chat.components.ai.ChatAttachmentPickerActions
import heizige.kk.khatkit.app.feature.chat.components.ai.ChatInput
import heizige.kk.khatkit.app.core.ui.components.ai.AssistantPickerSheet
import heizige.kk.khatkit.app.feature.orca.OrcaCliPicker
import heizige.kk.khatkit.app.feature.orca.cliDisplayName
import heizige.kk.khatkit.app.core.data.datastore.getAssistantById
import heizige.kk.khatkit.app.core.data.datastore.findModelProviderName
import heizige.kk.khatkit.app.feature.chat.components.ai.FilesPicker
import heizige.kk.khatkit.app.feature.chat.components.ai.SearchMode
import heizige.kk.khatkit.app.feature.chat.components.ai.completion.ChatCompletionProvider
import heizige.kk.khatkit.app.feature.chat.components.ai.completion.WorkspaceCompletionProvider
import heizige.kk.khatkit.app.feature.chat.components.ai.completion.ChatInputCommand
import heizige.kk.khatkit.app.feature.chat.components.ai.CompressContextDialog
import heizige.kk.khatkit.app.feature.chat.components.ai.rememberChatAttachmentPickerActions
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.context.Navigator
import heizige.kk.khatkit.app.feature.chat.hooks.ChatInputState
import heizige.kk.khatkit.app.core.ui.components.message.ChatMessageSelectionManager
import heizige.kk.khatkit.app.core.ui.components.message.LocalChatMessageSelectionManager
import heizige.kk.khatkit.app.core.ui.hooks.rememberSearchExpandState
import heizige.kk.khatkit.app.core.data.datastore.ChatSidebarStyle
import heizige.kk.khatkit.app.core.util.navigateToChatPage
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid
import heizige.kk.khatkit.app.core.ui.icons.utility.add
import heizige.kk.khatkit.app.core.ui.icons.navigation.arrowBack
import heizige.kk.khatkit.app.core.ui.icons.navigation.close
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet
import ui.feice.mochi.basic.mochiSheetBackdrop
import heizige.kk.khatkit.app.core.ui.icons.navigation.menu
import heizige.kk.khatkit.app.core.ui.shell.MochiPageScaffold
import heizige.kk.khatkit.app.feature.chat.data.isArchivedGroupConversation
import heizige.kk.khatkit.app.feature.chat.data.VoicePhase
import heizige.kk.khatkit.app.feature.chat.components.ui.CodingRunPanel
import heizige.kk.khatkit.app.LocalPageRoute









@Composable
fun ChatPage(
    id: Uuid, text: String?, files: List<Uri>, nodeId: Uuid? = null, messageId: Uuid? = null,
    cliTarget: CliChatTarget? = null,
) {
    // Both transports use the same page and navigation stack. An ephemeral CLI id must never
    // initialize a role conversation, restore its Room draft or start a provider request.
    val cli = cliTarget?.let { rememberCliBackend(id, it, hiltViewModel(), nodeId) }
    val vm = if (cli == null) hiltViewModel<ChatViewModel, ChatViewModel.Factory>(
        key = "chat-${id}", creationCallback = { it.create(id.toString()) },
    ) else null
    val navController = LocalNavController.current
    val setting = vm?.settings?.collectAsStateWithLifecycle()?.value ?: LocalSettings.current
    val conversation = cli?.state?.conversation ?: requireNotNull(vm).conversation.collectAsStateWithLifecycle().value
    val loadingJob = vm?.conversationJob?.collectAsStateWithLifecycle()?.value
    val processingStatus = vm?.processingStatus?.collectAsStateWithLifecycle()?.value
    val currentChatModel = vm?.currentChatModel?.collectAsStateWithLifecycle()?.value
    val enableWebSearch = vm?.enableWebSearch?.collectAsStateWithLifecycle()?.value ?: false
    val errors = vm?.errors?.collectAsStateWithLifecycle()?.value.orEmpty()

    // SIDE1：侧边栏状态交给 Mochi（开合/遮罩/跟手拖拽/预测性返回都在 MochiSidebarLayout 里）
    val sidebarState = rememberMochiSidebarState()
    val softwareKeyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    // Clear input focus so popup transitions cannot reopen the keyboard.
    LaunchedEffect(sidebarState.isOpen) {
        if (sidebarState.isOpen) {
            focusManager.clearFocus(force = true)
            softwareKeyboardController?.hide()
        }
    }

    val windowAdaptiveInfo = currentWindowDpSize()
    val sidebarStyle = when (setting.displaySetting.chatSidebarStyle) {
        ChatSidebarStyle.PUSH -> MochiSidebarStyle.Push
        ChatSidebarStyle.FLOATING -> MochiSidebarStyle.Floating
    }
    // 推开样式沿用 >=840dp 的永久双栏；主动选择浮动后让库在所有宽度下管理面板和手势。
    val isBigScreen = windowAdaptiveInfo.width >= 840.dp &&
        sidebarStyle == MochiSidebarStyle.Push

    // Track visits even if the drawer was never opened. Covered pages stay composed during
    // navigation and must not bring back a tab closed from the foreground page.
    val drawerVm: ChatDrawerViewModel = hiltViewModel(viewModelStoreOwner = LocalActivity.current as ComponentActivity)
    val pageRoute = LocalPageRoute.current
    val foreground = LocalKkNavController.current?.currentRoute == pageRoute
    val role = conversation.assistantId.takeIf { cli == null && conversation.type == GroupChat.TYPE_DIRECT }
    val firstQuestion = if (conversation.title.isBlank()) {
        conversation.messageNodes.firstOrNull { it.role == MessageRole.USER }?.currentMessage
    } else null
    val title = remember(conversation.title, firstQuestion) {
        conversation.title.ifBlank { firstQuestion?.toText().orEmpty() }.trim().take(96).replace('\n', ' ')
    }
    val tab = remember(id, cliTarget, cli?.sessionId, cli?.workspace, role, title) {
        ChatTab(
            id = id.toString(),
            cli = cliTarget?.copy(sessionId = cli?.sessionId ?: cliTarget.sessionId),
            workspace = cli?.workspace.orEmpty(),
            assistantId = role?.toString(),
            title = title,
        )
    }
    // Conversation.ofId is a placeholder until ChatManager resolves the actual role.
    val ready = cli != null || conversation.newConversation || conversation.messageNodes.isNotEmpty() || title.isNotBlank()
    LaunchedEffect(foreground, ready, tab) {
        if (foreground && ready) drawerVm.visit(tab)
    }

    var newTabProject by rememberSaveable { mutableStateOf<String?>(null) }
    val drawer: @Composable () -> Unit = {
        ChatDrawerContent(
            navController = navController,
            current = conversation.takeIf { cli == null },
            vm = vm,
            settings = setting,
            sidebarState = sidebarState.takeUnless { isBigScreen },
            drawerVm = drawerVm,
            currentTab = tab,
            onNewProjectTab = { newTabProject = it },
        )
    }

    // 进入大屏（永久抽屉）模式时重置抽屉状态为关闭，
    // 避免从横屏旋转回竖屏后，模态抽屉残留为打开状态且无法关闭（#1304）
    LaunchedEffect(isBigScreen) {
        if (isBigScreen && sidebarState.isOpen) {
            sidebarState.close()
        }
    }

    val startVoiceMode: () -> Unit = if (vm != null) rememberVoiceModeStarter(vm, setting) else ({})
    val inputState = if (cli != null) rememberCliEditor(cli) else requireNotNull(vm).inputState

    // 初始化输入状态（处理传入的 files 和 text 参数）
    LaunchedEffect(files, text) {
        vm?.importDraft(text, files)
    }

    val chatListState = rememberLazyListState()
    var chatListInitialized by rememberSaveable(id.toString()) { mutableStateOf(false) }
    LaunchedEffect(messageId, conversation.messageNodes.size) {
        val target = messageId ?: return@LaunchedEffect
        if (conversation.messageNodes.isEmpty()) return@LaunchedEffect
        vm?.focusMessage(target)
    }

    LaunchedEffect(nodeId, conversation.messageNodes.size) {
        if (!chatListInitialized && conversation.messageNodes.isNotEmpty()) {
            if (nodeId != null) {
                val index = conversation.messageNodes.indexOfFirst { it.id == nodeId }
                if (index >= 0) {
                    chatListState.scrollToItem(index)
                }
            } else {
                chatListState.requestScrollToItem(conversation.currentMessages.size + 5)
            }
            chatListInitialized = true
        }
    }

    val archived = conversation.isArchivedGroupConversation()

    val scaffold: @Composable (Boolean) -> Unit = { bigScreen ->
        ChatScaffold(
            onStartVoiceMode = startVoiceMode,
            inputState = inputState,
            loadingJob = loadingJob,
            processingStatus = processingStatus,
            setting = setting,
            conversation = conversation,
            sidebarState = sidebarState,
            navController = navController,
            vm = vm,
            chatListState = chatListState,
            enableWebSearch = enableWebSearch,
            currentChatModel = currentChatModel,
            bigScreen = bigScreen,
            errors = errors,
            cli = cli,
            onDismissError = { vm?.dismissError(it) },
            onClearAllErrors = { vm?.clearAllErrors() },
            archived = archived,
        )
    }

    when {
        isBigScreen -> {
            // 大屏（永久侧栏）：Mochi 没有"常驻"样式，这里用一排定宽栏放同一份内容，
            // 侧栏开着时抽屉语义不需要（没有遮罩/手势），所以 state 传 null。
            Row(modifier = Modifier.fillMaxSize()) {
                // 常驻侧栏不经过 MochiSidebarLayout，系统栏 insets 在这里自己垫（抽屉内容不再垫）
                Box(
                    modifier = Modifier
                        .width(320.dp)
                        .fillMaxHeight()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                ) {
                    drawer()
                }
                Box(modifier = Modifier.weight(1f)) { scaffold(true) }
            }
        }

        else -> {
            // SIDE1：外层换成 Mochi 的侧栏布局 —— 遮罩、左缘拖出、跟手收起、
            // 预测性返回先收侧栏、圆角与按压反馈全部由 Mochi 负责；
            // 页面里没有任何外观分支。
            MochiSidebarLayout(
                state = sidebarState,
                style = sidebarStyle,
                sidebar = { drawer() },
            ) {
                scaffold(false)
            }
        }
    }
    ProjectTabSheet(
        projectId = newTabProject,
        settings = setting,
        drawerVm = drawerVm,
        onDismiss = { newTabProject = null },
        onOpen = {
            newTabProject = null
            if (!isBigScreen) sidebarState.close()
        },
        onRole = { assistant ->
            drawerVm.switchRole(assistant.id, conversation.takeIf { cli == null }) { target ->
                if (cli != null || target != id) navController.clearAndNavigate(Screen.Chat(target.toString()))
            }
        },
    )
}

/** ChatPage, live CLI and CLI history use the same edge effects and measured, floating composer.
 * The caller supplies only the actions that its backend actually supports. */
@Composable
internal fun ChatPageLayout(
    settings: Settings,
    scrollState: LazyListState,
    topBar: @Composable () -> Unit,
    composer: @Composable () -> Unit,
    overlay: (@Composable () -> Unit)? = null,
    content: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    var heightPx by remember { mutableIntStateOf(0) }
    val height = with(LocalDensity.current) { heightPx.toDp() }
    // The top bar's blur source is cropped to a strip. Record the entire body separately
    // for the bottom controls, never including the composer or errors in their own backdrop.
    val backdrop = rememberMochiBackdrop(background = CustomColors.pageContainerColor)
        .takeIf { settings.displaySetting.effectsEnabled }
    MochiPageScaffold(
        modifier = Modifier.clipToBounds(),
        scrollUnderTopBar = true,
        scrollEdgeProgress = MochiScrollEdgeDefaults.progress(scrollState),
        topBar = topBar,
        floatingActionButton = {
            Box(Modifier.fillMaxWidth().onSizeChanged { heightPx = it.height }) {
                CompositionLocalProvider(LocalMochiBackdrop provides backdrop, content = composer)
            }
        },
        containerColor = CustomColors.pageContainerColor,
        edgeFade = false, // Fade the list, not the background.
    ) { insets ->
        // The measured height already includes IME/navigation bar insets.
        val padding = PaddingValues(top = insets.calculateTopPadding(), bottom = height)
        Box(Modifier.fillMaxSize().mochiBackdropSource(backdrop)) { content(padding) }
        if (overlay != null) {
            CompositionLocalProvider(LocalMochiBackdrop provides backdrop) {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.BottomCenter) {
                    overlay()
                }
            }
        }
    }
}

@Composable
internal fun rememberChatScrollAnchor(conversation: Conversation, settings: Settings): ChatScrollAnchorState {
    val mode = settings.displaySetting.chatScrollMode
    return remember(conversation.id, mode) {
        ChatScrollAnchorState(followReply = mode == heizige.kk.khatkit.app.core.data.datastore.ChatScrollMode.FOLLOW_REPLY)
    }
}

/**
 * 角色聊天与历史记录共用的消息界面。
 * @param archived 旧群聊只展示历史和导出，不提供输入与消息修改。
 */
@Composable
internal fun ChatScaffold(
    onStartVoiceMode: () -> Unit,
    inputState: ChatInputState,
    loadingJob: Job?,
    processingStatus: String? = null,
    setting: Settings,
    bigScreen: Boolean,
    conversation: Conversation,
    sidebarState: MochiSidebarState,
    navController: Navigator,
    vm: ChatViewModel?,
    chatListState: LazyListState,
    cli: CliChatBackend? = null,
    enableWebSearch: Boolean,
    currentChatModel: Model?,
    errors: List<ChatError>,
    onDismissError: (Uuid) -> Unit,
    onClearAllErrors: () -> Unit,
    archived: Boolean = false,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val workspaceRepository = if (vm != null) rememberAppEntryPoint().workspaceRepository() else null
    var previewMode by rememberSaveable { mutableStateOf(false) }
    var previewSearchQuery by rememberSaveable { mutableStateOf("") }
    val assistant = if (cli != null) setting.getCurrentAssistant() else setting.getAssistantById(conversation.assistantId) ?: setting.getCurrentAssistant()
    val messageSelection = remember(conversation.id) { ChatMessageSelectionManager() }
    val chatScrollAnchor = rememberChatScrollAnchor(conversation, setting)
    LaunchedEffect(previewMode, sidebarState.isOpen) { messageSelection.hide() }
    var showRolePicker by remember { mutableStateOf(false) }
    var showFilesSheet by remember { mutableStateOf(false) }
    var showCompressDialog by remember { mutableStateOf(false) }
    // U7b-2d：附件选择面板宿主接收 sheetState（退出动画），打开/关闭仍由 showFilesSheet 驱动。
    val filesSheet = rememberMochiSheetState()
    // U7b-6：state 由这里持有，去 if 门控。
    val roleSheet = rememberMochiSheetState()
    val skillSheet = rememberMochiSheetState()
    if (vm != null) {
        androidx.compose.runtime.key(inputState) { ChatSkillSheet(skillSheet, inputState::appendText) }
        LaunchedEffect(showRolePicker) { if (showRolePicker) roleSheet.show() else roleSheet.hide() }
        AssistantPickerSheet(
                sheetState = roleSheet,
                settings = setting,
                currentAssistant = assistant,
                conversationId = conversation.id.takeIf { conversation.type == GroupChat.TYPE_DIRECT },
                onAssistantSelected = {
                    showRolePicker = false
                    vm.switchRole(it.id) { target ->
                        navigateToChatPage(navController, target)
                    }
                },
                onDismiss = { showRolePicker = false },
                externalCli = { OrcaCliPicker(onDismiss = { showRolePicker = false }) },
            )
    }
    val attachmentPickerActions = if (vm == null && cli?.session?.images == null &&
        "images" !in cli?.structured?.release?.manifest?.capabilities.orEmpty()) null else rememberChatAttachmentPickerActions(
        inputState = inputState,
        setting = setting,
        onAttachmentAdded = { showFilesSheet = false },
    )

    val completionProviders = remember(
        assistant.workspaceId,
        conversation.workspaceCwd,
        workspaceRepository,
    ) {
        val workspace = assistant.workspaceId?.takeIf { workspaceRepository != null }?.let { workspaceId ->
            listOf(
                WorkspaceCompletionProvider(
                    workspaceId = workspaceId.toString(),
                    repository = requireNotNull(workspaceRepository),
                    currentCwd = conversation.workspaceCwd,
                )
            )
        }.orEmpty()
        workspace
    }

    if (vm != null) TTSAutoPlay(vm = vm, setting = setting, conversation = conversation)

    KkSurface(
        color = androidx.compose.material3.MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxSize()
            .mochiSheetBackdrop(filesSheet)
    ) {
        // 用 MochiPageScaffold：Miuix 下自动建立 backdrop 并只包住内容槽，
        // 顶栏作为兄弟节点采样（KernelSU MainActivity.kt:306 同构）。
        // 助手背景要画在**内容槽里面**（见下面），不能留在 Scaffold 外面：
        // backdrop 只录制内容槽那棵子树，画在槽外就不在模糊源里，顶栏会糊不到它。
        // U3b：输入栏改悬浮层，不再占 scaffold bottomBar 的纵向位置。
        val inputBarOverlay: @Composable () -> Unit = composer@{
            if (cli != null) {
                CliInputActions(
                    cli, inputState, chatScrollAnchor, sidebarState.isOpen || previewMode,
                    attachments = attachmentPickerActions, settings = setting,
                    configureVoice = { navController.navigate(Screen.SettingSpeech) },
                )
                return@composer
            }
            requireNotNull(vm)
            val messageQueue by vm.messageQueue.collectAsStateWithLifecycle()
            val voiceState by vm.voiceSession.state.collectAsStateWithLifecycle()
            if (archived) {
                Text(
                    stringResource(R.string.chat_page_archived_group_banner),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
                        .padding(16.dp),
                )
            } else Column {
                ChatSelectionBar(messageSelection, inputState)
                CodingRunPanel(vm = vm, generating = loadingJob != null)
                heizige.kk.khatkit.app.feature.chat.components.ui.ChatCardRunStatus(vm)
                // 底部模型 chip 行：替代原来顶栏副标题，快速切换当前角色使用的模型
                ChatModelChipRow(
                    settings = setting,
                    assistant = assistant,
                    onSelectModel = { modelId ->
                        vm.updateSettings(
                            setting.copy(
                                assistants = setting.assistants.map { a ->
                                    if (a.id == assistant.id) a.copy(chatModelId = modelId) else a
                                }
                            )
                        )
                    },
                )
                ChatInput(
                onStartVoiceMode = onStartVoiceMode,
                voiceState = voiceState,
                onStopVoiceMode = vm.voiceSession::stop,
                state = inputState,
                messageQueue = messageQueue,
                onRemoveQueuedMessage = vm::removeQueuedMessage,
                onBeginEditQueuedMessage = vm::beginEditQueuedMessage,
                onFinishEditQueuedMessage = vm::finishEditQueuedMessage,
                onResumeMessageQueue = vm::resumeMessageQueueManager,
                onSendQueuedMessageNow = vm::sendQueuedMessageNow,
                loading = loadingJob != null,
                settings = setting,
                completionProviders = completionProviders,
                commands = listOf(
                    ChatInputCommand("compress", stringResource(R.string.chat_page_compress_context)) {
                        showCompressDialog = true
                    },
                    ChatInputCommand("skill", stringResource(R.string.chat_skill_load_to_draft)) { skillSheet.show() },
                    ChatInputCommand("skills", stringResource(R.string.skills_page_title)) {
                        navController.navigate(Screen.Skills)
                    },
                ),
                onCancelClick = {
                    vm.stopGeneration()
                },
                enableSearch = enableWebSearch,
                onUpdateSearchMode = { mode ->
                    val current = setting.getCurrentAssistant()
                    val model = setting.getCurrentChatModel()
                    vm.updateSettings(
                        setting.copy(
                            assistants = setting.assistants.map { assistant ->
                                if (assistant.id == current.id) {
                                    assistant.copy(enableWebSearch = mode == SearchMode.LOCAL)
                                } else {
                                    assistant
                                }
                            },
                            providers = if (model == null) {
                                setting.providers
                            } else {
                                setting.providers.map { provider ->
                                    provider.editModel(
                                        model.copy(
                                            tools = if (mode == SearchMode.BUILT_IN) {
                                                model.tools + BuiltInTools.Search
                                            } else {
                                                model.tools - BuiltInTools.Search
                                            }
                                        )
                                    )
                                }
                            },
                        )
                    )
                },
                onSendClick = {
                    if (currentChatModel == null) {
                        Toast.show(resources.getString(R.string.chat_page_configure_model_first), isError = true)
                        return@ChatInput
                    }
                    if (inputState.isEditing()) {
                        vm.handleMessageEdit(
                            parts = inputState.getContents(),
                            messageId = inputState.editingMessage!!,
                        )
                    } else {
                        chatScrollAnchor.anchorNextUserMessage(conversation.messageNodes)
                        vm.handleMessageSend(inputState.getContents())
                    }
                    vm.clearSentDraft()
                },
                onLongSendClick = {
                    if (inputState.isEditing()) {
                        vm.handleMessageEdit(
                            parts = inputState.getContents(),
                            messageId = inputState.editingMessage!!,
                        )
                    } else {
                        chatScrollAnchor.anchorNextUserMessage(conversation.messageNodes)
                        vm.handleMessageSend(content = inputState.getContents(), answer = false)
                    }
                    vm.clearSentDraft()
                },
                // 长按发送键但没配语音识别模型 → 弹「去配置」→ 跳到语音设置页
                onConfigureVoice = { navController.navigate(Screen.SettingSpeech) },
                onUpdateAssistant = {
                    vm.updateSettings(
                        setting.copy(
                            assistants = setting.assistants.map { assistant ->
                                if (assistant.id == it.id) {
                                    it
                                } else {
                                    assistant
                                }
                            }
                        )
                    )
                },
                onUpdateSearchRepository = { index ->
                    vm.updateSettings(
                        setting.copy(
                            searchServiceSelected = index
                        )
                    )
                },
                onMoreClick = {
                    showFilesSheet = true
                },
                attachmentActions = attachmentPickerActions,
            )
            }
        }
        val previewListState = rememberLazyListState()
        val welcomeListState = rememberLazyListState()
        val showWelcome = cli == null && !archived && !previewMode && conversation.messageNodes.isEmpty()
        ChatPageLayout(
            settings = setting,
            scrollState = when {
                previewMode -> previewListState
                showWelcome -> welcomeListState
                else -> chatListState
            },
            composer = inputBarOverlay,
            overlay = if (previewMode || vm == null) null else ({ ErrorCardsDisplay(errors, onDismissError, onClearAllErrors) }),
            topBar = {
                TopBar(
                    settings = setting,
                    cli = cli,
                    // 顶栏角色与正文背景**同一个对象**：:315 已经按
                    // getAssistantById(conversation.assistantId) ?: getCurrentAssistant()
                    // 解析过，这里不再让顶栏自己解析一遍（两处各解析一次正是历史 bug 的温床）。
                    role = assistant,
                    bigScreen = bigScreen,
                    sidebarState = sidebarState,
                    previewMode = previewMode,
                    searchQuery = previewSearchQuery,
                    onSearchQueryChange = { previewSearchQuery = it },
                    onCollapseSearch = {
                        previewMode = false
                        previewSearchQuery = ""
                    },
                    onClickMenu = {
                        previewMode = !previewMode
                    },
                    onRoleClick = {
                        if (cli == null) showRolePicker = true
                        else navController.navigate(Screen.OrcaHistory(cli.workspaceId, cli.agent))
                    },
                )
            },
        ) { innerPadding ->
            // 角色由本函数 :315 解析好的 `assistant`（= getAssistantById(会话角色) ?: 当前角色）
            // 传入，与顶栏、ChatInput 全部同源。背景图/流光不再自己解析全局 currentAssistant。
            AssistantBackground(assistant = assistant, modifier = Modifier)
            CompositionLocalProvider(
                LocalChatMessageSelectionManager provides messageSelection.takeUnless { cli != null || archived || previewMode },
                LocalGenerativeUiAction provides
                    if (vm == null || archived || previewMode || loadingJob != null) null else vm::handleGenerativeUiAction,
                LocalGenerativeUiRetry provides
                    if (vm == null || archived || previewMode || loadingJob != null) null else vm::retryGenerativeUi,
            ) {
                ChatList(
                    terminalTranscript = cli != null,
                    innerPadding = innerPadding,
                    conversation = conversation,
                    state = chatListState,
                    previewState = previewListState,
                    scrollAnchor = chatScrollAnchor,
                    loading = loadingJob != null,
                    processingStatus = processingStatus,
                    previewMode = previewMode,
                    previewSearchQuery = previewSearchQuery,
                    onPreviewSearchQueryChange = { previewSearchQuery = it },
                    settings = setting,
                    onRegenerate = {
                        chatScrollAnchor.anchorTurnOf(conversation.messageNodes, it.id)
                        vm?.regenerateAtMessage(it)
                    },
                    onEdit = { message ->
                        if (!archived && vm != null) {
                            inputState.editingMessage = message.id
                            inputState.setContents(message.parts)
                        }
                    },
                    onForkMessage = {
                        if (vm != null) scope.launch {
                            val fork = vm.forkMessage(message = it)
                            navigateToChatPage(navController, chatId = fork.id)
                        }
                    },
                    onDelete = {
                        if (loadingJob != null) {
                            vm?.showDeleteBlockedWhileGeneratingError()
                        } else {
                            vm?.deleteMessage(it)
                        }
                    },
                    onUpdateMessage = { newNode ->
                        vm?.updateConversation(
                            conversation.copy(
                                messageNodes = conversation.messageNodes.map { node ->
                                    if (node.id == newNode.id) {
                                        newNode
                                    } else {
                                        node
                                    }
                                }
                            ))
                        vm?.saveConversationAsync()
                    },
                    onTranslate = { message, locale ->
                        vm?.translateMessage(message, locale)
                    },
                    onClearTranslation = { message ->
                        vm?.clearTranslationField(message.id)
                    },
                    onJumpToMessage = { index ->
                        previewMode = false
                        scope.launch {
                            chatListState.requestScrollToItem(index)
                        }
                    },
                    onToolApproval = { toolCallId, approved, reason, messageId, branchId ->
                        vm?.handleToolApproval(toolCallId, approved, reason, sourceMessage = messageId, sourceBranch = branchId)
                    },
                    onToolAnswer = { toolCallId, answer, messageId, branchId ->
                        vm?.handleToolAnswer(toolCallId, answer, sourceMessage = messageId, sourceBranch = branchId)
                    },
                )
            }

            // 空会话欢迎层：发出第一条消息（messageNodes 变非空）就整层淡出。
            // 盖在 ChatList 之上，而不是塞进它的 LazyColumn 当一个 item ——
            // 列表为空时本来没有项，塞进去会让 item 数凭空 +1，滚动条比例、
            // 「滚到底部」的目标索引、自动跟随这几套算术都得跟着改口径。
            if (vm != null && attachmentPickerActions != null) ChatWelcomeHost(
                visible = showWelcome,
                welcome = if (setting.displaySetting.showChatWidgetBoard) ({ vm.welcome }) else null,
                model = currentChatModel,
                greetingName = setting.displaySetting.userNickname.ifBlank { assistant.name },
                onConnectModel = { navController.navigate(Screen.SettingProvider) },
                onDraft = inputState::appendText,
                onPickDocument = attachmentPickerActions.onPickFile,
                onPickImage = attachmentPickerActions.onPickImage,
                inputBarHeight = innerPadding.calculateBottomPadding(),
                topInset = innerPadding.calculateTopPadding(),
                listState = welcomeListState,
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (vm == null || attachmentPickerActions == null) return@KkSurface
        LaunchedEffect(showFilesSheet) { if (showFilesSheet) filesSheet.show() else filesSheet.hide() }
        ChatFilesPickerSheet(
            sheetState = filesSheet,
                inputState = inputState,
                setting = setting,
                conversation = conversation,
                assistant = assistant,
                vm = vm,
                attachmentPickerActions = attachmentPickerActions,
                onStartVoiceMode = onStartVoiceMode,
                onOpenCompress = {
                    showFilesSheet = false
                    showCompressDialog = true
                },
                onDuplicateConversation = if (!archived && loadingJob == null && processingStatus == null) ({
                    scope.launch {
                        try {
                            val copy = vm.duplicateConversation()
                            showFilesSheet = false
                            navigateToChatPage(navController, chatId = copy.id)
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            Toast.show(resources.getString(R.string.chat_page_copy_conversation_failed), isError = true)
                        }
                    }
                }) else null,
                onDismiss = { showFilesSheet = false },
            )
        if (showCompressDialog) {
            CompressContextDialog(
                onDismiss = { showCompressDialog = false },
                onConfirm = vm::handleCompressContext,
            )
        }
    }
}

@Composable
private fun ChatFilesPickerSheet(
    sheetState: MochiSheetState,
    inputState: ChatInputState,
    setting: Settings,
    conversation: Conversation,
    assistant: Assistant,
    vm: ChatViewModel,
    attachmentPickerActions: ChatAttachmentPickerActions,
    onStartVoiceMode: () -> Unit,
    onOpenCompress: () -> Unit,
    onDuplicateConversation: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val voiceState by vm.voiceSession.state.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var showInjectionSheet by remember { mutableStateOf(false) }

    fun dismissAll() {
        showInjectionSheet = false
        onDismiss()
    }

    // 面板开着时把返回登记到本页的拦截器：键盘/手势返回先关面板，不会把整页 pop 掉。
    val pageRoute = heizige.kk.khatkit.app.LocalPageRoute.current
    val sheetBackToken = remember { Any() }
    val sheetVisible = sheetState.isVisible
    DisposableEffect(sheetVisible) {
        if (sheetVisible) {
            heizige.kk.khatkit.app.PageBackInterceptor.push(sheetBackToken, pageRoute) {
                dismissAll()
                true
            }
        } else {
            heizige.kk.khatkit.app.PageBackInterceptor.pop(sheetBackToken)
        }
        onDispose { heizige.kk.khatkit.app.PageBackInterceptor.pop(sheetBackToken) }
    }

    // 面板自己也有 PredictiveBackHandler（MochiSheet），但它只在 LocalMochiPredictiveBack 为 true 时挂；
    // 有页内浮层登记时 RouteActivity 会把 MochiNavHost 的预测返回关掉，这里显式打开，
    // 让返回手势跟手收起面板（预览的是面板，不是整页侧滑）。
    androidx.compose.runtime.CompositionLocalProvider(
        ui.feice.mochi.navigation.LocalMochiPredictiveBack provides setting.displaySetting.mochiPredictiveBack,
    ) {
        PrimaryBottomSheet(
            state = sheetState,
            title = stringResource(R.string.more_options),
            imageVector = add,
            onDismiss = { dismissAll() },
        ) { _ ->
        FilesPicker(
            conversation = conversation,
            state = inputState,
            assistant = assistant,
            mcpManager = vm.mcpManager,
            onOpenCompress = onOpenCompress,
            onUpdateAssistant = {
                vm.updateSettings(
                    setting.copy(
                        assistants = setting.assistants.map { assistant ->
                            if (assistant.id == it.id) {
                                it
                            } else {
                                assistant
                            }
                        }
                    )
                )
            },
            onUpdateConversation = {
                vm.updateConversation(it)
                vm.saveConversationAsync()
            },
            showInjectionSheet = showInjectionSheet,
            onShowInjectionSheetChange = { showInjectionSheet = it },
            onDismiss = { dismissAll() },
            onTakePic = attachmentPickerActions.onTakePicture,
            onPickImage = attachmentPickerActions.onPickImage,
            onPickVideo = attachmentPickerActions.onPickVideo,
            onPickAudio = attachmentPickerActions.onPickAudio,
            onPickFile = attachmentPickerActions.onPickFile,
            onDuplicateConversation = onDuplicateConversation,
            onStartVoiceMode = if (
                setting.getSelectedASRProvider()?.supportsServerVadVoiceMode == true &&
                voiceState.phase == VoicePhase.Off
            ) {
                {
                    dismissAll()
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                    onStartVoiceMode()
                }
            } else null,
        )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopBar(
    settings: Settings,
    cli: CliChatBackend?,
    /**
     * 本会话的角色，由 [ChatScaffold] 用
     * `getAssistantById(conversation.assistantId) ?: getCurrentAssistant()` 解析后传入。
     * 顶栏与正文背景（[AssistantBackground]）共用同一个实例，避免两处各解析一次而分叉。
     */
    role: Assistant,
    sidebarState: MochiSidebarState,
    bigScreen: Boolean,
    previewMode: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onCollapseSearch: () -> Unit,
    onClickMenu: () -> Unit,
    onRoleClick: () -> Unit,
) {
    // 搜索（预览）展开进度：预测返回手势跟手收起
    val searchExpand = rememberSearchExpandState(
        expanded = previewMode,
        onCollapse = onCollapseSearch,
    )
    val searchProgress = searchExpand.progress
    val searchVisible by remember { derivedStateOf { searchProgress.value > 0.001f } }

    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(previewMode) {
        if (previewMode) {
            delay(100)
            searchFocus.requestFocus()
        }
    }

    // 顶栏角色名：chip 显示用（副标题移到底部模型 chip 行，这里不再计算 roleModelName）。
    val topBarRole = role
    val roleName = cli?.let { cliDisplayName(it.agent) }
        ?: if (settings.init) "" else topBarRole.name.ifBlank { stringResource(R.string.assistant_page_default_assistant) }

    // 自定义助手背景透到顶栏。
    val cs = MochiTheme.colorScheme
    // 栏按钮配色照 Mochi 实例（demo 的聊天页/目录页）：白胶囊（浅色）/ 深胶囊（深色）+ 深色图标。
    // 按设置里的按钮样式：玻璃或实心，见 uikit 的 kkBarButtonColors。
    val barColors = kkBarButtonColors()

    Box(Modifier.fillMaxWidth()) {
        // 标题区的点击（切换角色）与搜索框，放在 MochiTitleBar **下面**画：
        // 栏里的按钮（搜索 / 角色面板）在上面先吃触摸，标题区没有 pointerInput，
        // 点标题才会落到这一层。以前这层画在栏上面，左右各让 64dp 仍压住搜索按钮左半边，
        // 点搜索像没反应 —— 现在把层级换过来，两边都能点。
        // 栏高 56、左右各让出 64 给按钮
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .fillMaxWidth()
                .height(MochiTitleBarDefaults.Height)
                .padding(horizontal = MochiButtonDefaults.BarHorizontalPadding + 64.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (!searchVisible) {
                // 角色 chip：顶栏标题位换成显式胶囊（头像 + 角色名），点击切换角色；
                // 模型名不再上顶栏（底部有模型 chip 行）。settings 未初始化时不可点。
                if (!settings.init) {
                    val roleChipDesc = stringResource(R.string.chat_topbar_role_chip, roleName)
                    KkSurface(
                        onClick = onRoleClick,
                        shape = MochiCapsule,
                        color = cs.onSurface.copy(alpha = 0.08f),
                        modifier = Modifier.semantics { contentDescription = roleChipDesc },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            RoleAvatar(
                                name = roleName,
                                value = role.avatar,
                                avatarShape = role.avatarShape,
                                defaultIconName = settings.findModelProviderName(
                                    role.chatModelId ?: settings.chatModelId
                                ),
                                avatarColor = role.avatarColor,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = roleName,
                                style = MochiTheme.textStyles.subhead,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 160.dp),
                            )
                        }
                    }
                }
            } else {
                val navTitle = MochiTheme.textStyles.navTitle
                Box(
                    Modifier
                        .fillMaxWidth()
                        .mochiBlurReveal({ searchProgress.value }, rise = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (searchQuery.isBlank()) {
                        Text(
                            stringResource(R.string.history_page_search),
                            style = navTitle,
                            color = cs.onSurfaceVariant.copy(alpha = 0.5f),
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = navTitle.copy(color = cs.onSurface),
                        cursorBrush = SolidColor(cs.primary),
                        modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
                    )
                }
            }
        }
        // 顶栏以 MochiTitleBar 承担底栏（背景 / 渐变 / 玻璃）和按钮；
        // 角色名已改为上方的胶囊 chip，模型名已移到底部模型 chip 行——标题与副标题留空。
        MochiTitleBar(
            title = "",
            subtitle = null,
            background = CustomColors.pageContainerColor,
            // 搜索展开时标题模糊退场，让位给搜索框
            titleProgress = { 1f - searchProgress.value },
            backgroundProgress = LocalMochiScrollEdgeProgress.current,
            // 页面骨架（MochiPageScaffold）统一录正文、下发来源；材质没开玻璃时它是 null
            backdrop = LocalKkBarBackdrop.current,
            navigationIcon = { KkBarIconScope {
                // 侧边栏 ↔ 返回在同一个按钮里交叉淡化。大屏常驻侧边栏，只有搜索态才出返回键。
                val p = searchProgress.value
                if (!bigScreen || p > 0.001f) {
                    MochiBarIconButton(
                        onClick = { if (p >= 0.5f) onCollapseSearch() else sidebarState.open() },
                        colors = barColors,
                        modifier = if (bigScreen) Modifier.graphicsLayer { alpha = searchProgress.value } else Modifier,
                        navId = "sidebar",
                        contentKey = if (p >= 0.5f) "back" else "menu",
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (!bigScreen) {
                                Icon(
                                    imageVector = menu,
                                    contentDescription = stringResource(R.string.chat_page_messages_menu),
                                    tint = cs.onSurface,
                                    modifier = Modifier.size(22.dp).graphicsLayer {
                                        alpha = 1f - searchProgress.value
                                        translationX = searchProgress.value * 12.dp.toPx()
                                    },
                                )
                            }
                            Icon(
                                imageVector = arrowBack,
                                contentDescription = null,
                                tint = cs.onSurface,
                                modifier = Modifier.size(22.dp).graphicsLayer {
                                    alpha = searchProgress.value
                                    translationX = (1f - searchProgress.value) * -12.dp.toPx()
                                },
                            )
                        }
                    }
                } }
            },
            actions = {
                KkBarIconScope {
                    val searching = searchProgress.value >= 0.5f
                    // Only PTY sessions can switch views without starting another process.
                    val toTerminal = cli?.takeIf { it.session != null }?.terminal
                    if (!searching && toTerminal != null) {
                        val focus = LocalFocusManager.current
                        val keyboard = LocalSoftwareKeyboardController.current
                        MochiBarGroup(navId = "actions", colors = barColors) {
                            MochiBarGroupItem(
                                onClick = { focus.clearFocus(force = true); keyboard?.hide(); toTerminal() },
                                navId = "cli-terminal", contentKey = "terminal",
                            ) { Icon(terminal, stringResource(R.string.workspace_terminal_title)) }
                            MochiBarGroupItem(navId = "search", contentKey = "search", onClick = onClickMenu) {
                                Icon(search, stringResource(R.string.chat_page_search_messages))
                            }
                        }
                        return@KkBarIconScope
                    }
                    MochiBarIconButton(
                        onClick = if (searching) onCollapseSearch else onClickMenu,
                        colors = barColors,
                        navId = "search",
                        contentKey = if (searching) "close" else "search",
                    ) {
                        // 搜索 ↔ 取消：Mochi 模糊交叉淡化保持按钮位置不变，取消时同时收起并清空搜索。
                        MochiBlurCrossfade(
                            if (searching) 1 else 0,
                        ) { icon ->
                            when (icon) {
                                0 -> Icon(search, stringResource(R.string.chat_page_search_messages))
                                else -> Icon(close, stringResource(R.string.chat_page_cancel_search))
                            }
                        }
                    }
                }
            },
        )
    }
}
