package heizige.kk.khatkit.app.feature.chat

import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import heizige.kk.khatkit.app.core.data.ai.tools.KhatKitToolProvider
import heizige.kk.khatkit.app.feature.chat.helper.ChatWelcomeManager
import heizige.kk.khatkit.app.core.util.AppAnalytics
import kotlinx.coroutines.Job
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.ai.ui.isEmptyInputMessage
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.feature.genui.data.GENERATIVE_UI_TOOL_NAME
import heizige.kk.khatkit.app.feature.genui.data.generativeUiActionMessage
import heizige.kk.khatkit.app.feature.genui.data.generativeUiRetryMessage
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.data.datastore.getCurrentAssistant
import heizige.kk.khatkit.app.core.data.datastore.getCurrentChatModel
import heizige.kk.khatkit.app.core.data.files.FilesManager
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.model.Avatar
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.model.MessageNode
import heizige.kk.khatkit.app.core.data.repository.ConversationRepository
import heizige.kk.khatkit.app.feature.chat.data.ChatError
import heizige.kk.khatkit.app.feature.chat.helper.ChatManager
import heizige.kk.khatkit.app.core.ui.hooks.writeStringPreference
import heizige.kk.khatkit.app.feature.chat.hooks.ChatInputState
import heizige.kk.khatkit.app.core.util.UiState
import heizige.kk.khatkit.app.core.util.base64Decode
import heizige.kk.khatkit.uikit.mochi.Toast
import heizige.kk.khatkit.app.core.util.UpdateChecker
import java.util.Locale
import kotlin.uuid.Uuid
import heizige.kk.khatkit.app.feature.chat.data.selectRoleChat
import heizige.kk.khatkit.app.feature.chat.helper.VoiceSessionManager
import heizige.kk.khatkit.ai.core.MessageRole
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.feature.chat.data.AgentTask
import heizige.kk.khatkit.app.feature.chat.helper.canInitializeLinux
import heizige.kk.khatkit.workspace.RootfsInstallProgress
import heizige.kk.khatkit.workspace.RootfsInstallStage
import heizige.kk.khatkit.app.feature.chat.data.CodingRun
import heizige.kk.khatkit.app.feature.chat.data.CodingRunRepository
import heizige.kk.khatkit.app.feature.chat.helper.rechecked
import heizige.kk.khatkit.app.feature.chat.helper.refreshVerification
import heizige.kk.khatkit.app.feature.chat.helper.selectsCodingTask
import heizige.kk.khatkit.app.feature.chat.helper.hasProjectProgress
import heizige.kk.khatkit.app.feature.chat.data.CodingChangeRepository
import heizige.kk.khatkit.app.feature.chat.data.CodingFileChange
import heizige.kk.khatkit.app.feature.chat.components.ui.CodingRunDetails
import heizige.kk.khatkit.app.feature.chat.components.ui.CodingChangePreview
import heizige.kk.khatkit.workspace.WorkspaceCommandRead
import heizige.kk.khatkit.app.core.util.generateUnifiedDiff
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext





private const val TAG = "ChatViewModel"

@HiltViewModel(assistedFactory = ChatViewModel.Factory::class)
class ChatViewModel @AssistedInject constructor(
    @Assisted id: String,
    private val context: Application,
    private val settingsStore: SettingsRepository,
    private val conversationRepo: ConversationRepository,
    private val chatService: ChatManager,
    val updateChecker: UpdateChecker,
    private val analytics: AppAnalytics,
    private val filesManager: FilesManager,
    private val codingRunRepository: CodingRunRepository,
    private val codingChangeRepository: CodingChangeRepository,
    private val workspaceRepository: WorkspaceRepository,
    private val cardRunDao: heizige.kk.khatkit.app.core.data.db.dao.CardRunDAO,
    private val draftRepository: heizige.kk.khatkit.app.core.data.files.ChatDraftRepository,
    private val appScope: heizige.kk.khatkit.app.AppScope,
    welcomeProvider: dagger.Lazy<KhatKitToolProvider>,
) : ViewModel() {
    internal val welcome by lazy { ChatWelcomeManager(viewModelScope, welcomeProvider.get(), id.hashCode()) }

    @AssistedFactory
    interface Factory {
        fun create(id: String): ChatViewModel
    }
    private val _conversationId: Uuid = Uuid.parse(id)
    val conversation: StateFlow<Conversation> = chatService.getConversationFlow(_conversationId)
    internal val agentTask = chatService.observeTask(_conversationId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), null)

    internal data class LinuxSetup(val branch: String, val progress: RootfsInstallProgress? = null, val error: Int? = null)
    private val _linuxSetup = MutableStateFlow<LinuxSetup?>(null)
    internal val linuxSetup = _linuxSetup.asStateFlow()
    private var linuxJob: Job? = null

    internal fun cancelLinuxSetup() = linuxJob?.cancel()

    /** User-confirmed only. Bind the new empty space first so failed downloads retry in the same space. */
    internal fun initializeLinux(task: AgentTask, assistant: Assistant, target: WorkspaceEntity?) {
        fun current() = agentTask.value == task && conversationJob.value?.isActive != true &&
            task.canInitializeLinux(conversation.value, assistant, target)
        if (linuxJob?.isCompleted == false || !current()) return
        _linuxSetup.value = LinuxSetup(task.branch, RootfsInstallProgress(RootfsInstallStage.DOWNLOADING))
        linuxJob = viewModelScope.launch {
            try {
                val space = target ?: withContext(Dispatchers.IO) {
                    workspaceRepository.create("Linux ${Uuid.random().toString().take(8)}")
                }
                settingsStore.update { settings ->
                    val active = settings.assistants.singleOrNull { it.id == assistant.id }
                    check(current() && active == assistant) { "WORKSPACE_CHANGED" }
                    if (target != null) settings else settings.copy(assistants = settings.assistants.map {
                        if (it.id == assistant.id) it.copy(workspaceId = Uuid.parse(space.id)) else it
                    })
                }
                workspaceRepository.initializeLinux(space) {
                    _linuxSetup.value = LinuxSetup(task.branch, it)
                }
                _linuxSetup.value = null
            } catch (cancelled: CancellationException) {
                _linuxSetup.value = null
                throw cancelled
            } catch (error: Exception) {
                val message = when (error.message) {
                    "ROOTFS_NOT_EMPTY", "PROJECT_MISSING" -> R.string.agent_linux_existing
                    "UNSUPPORTED_ABI" -> R.string.agent_linux_unsupported
                    "LINUX_PROBE_FAILED" -> R.string.agent_linux_probe_failed
                    "WORKSPACE_CHANGED" -> R.string.agent_setup_changed
                    else -> R.string.workspace_rootfs_install_failed
                }
                _linuxSetup.value = LinuxSetup(task.branch, error = message)
            }
        }
    }

    internal fun continueAfterSetup(task: heizige.kk.khatkit.app.feature.chat.data.AgentTask, identity: String) {
        if (agentTask.value != task || conversationJob.value?.isActive == true) return
        chatService.resumeAgentTask(_conversationId, task, setupIdentity = identity)
    }

    internal fun controlAgent(task: heizige.kk.khatkit.app.feature.chat.data.AgentTask, stop: Boolean) {
        if (agentTask.value != task || conversation.value.currentMessages
                .lastOrNull { it.role == MessageRole.USER }?.id.toString() != task.branch) return
        if (stop) viewModelScope.launch { chatService.stopGeneration(_conversationId) }
        else chatService.resumeAgentTask(_conversationId, task)
    }
    internal fun amendGoal(branch: String, text: String) {
        viewModelScope.launch {
            if (chatService.amendTask(_conversationId, branch, text) &&
                inputState.textContent.text.toString() == text && inputState.messageContent.isEmpty()) {
                inputState.clearInput()
            }
        }
    }
    // 每次回到会话都从 Room 读取当前状态，避免先闪出缓存里已经结束的运行中任务。
    val cardRuns = cardRunDao.observeForConversation(id, 20)

    /** A task from an unselected message branch must never supply controls to this page. */
    val codingRun: StateFlow<CodingRun?> = conversation.map { current ->
        if (current.groupConfig != null) null
        else current.currentMessages.lastOrNull { it.role == MessageRole.USER }?.id?.toString()
    }.distinctUntilChanged().flatMapLatest { branchId ->
        if (branchId == null) flowOf(null)
        else codingRunRepository.observeForBranch(_conversationId.toString(), branchId).map { run ->
            run?.takeIf { it.hasProjectProgress }?.let { workspaceRepository.rechecked(codingRunRepository, it) }
        }.onStart { emit(null) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), null)

    private fun isSelected(run: CodingRun): Boolean =
        conversation.value.selectsCodingTask(run.binding) && codingRun.value?.id == run.id

    fun stopCodingRun(run: CodingRun) {
        viewModelScope.launch {
            if (isSelected(run)) chatService.stopGeneration(_conversationId)
        }
    }

    private val _codingDetails = MutableStateFlow(CodingRunDetails())
    val codingDetails = _codingDetails.asStateFlow()
    private val _codingCommandLog = MutableStateFlow<WorkspaceCommandRead?>(null)
    val codingCommandLog = _codingCommandLog.asStateFlow()
    private val _codingChangePreview = MutableStateFlow<CodingChangePreview?>(null)
    val codingChangePreview = _codingChangePreview.asStateFlow()
    private val _codingBusy = MutableStateFlow(false)
    val codingBusy = _codingBusy.asStateFlow()
    private val _codingError = MutableStateFlow<String?>(null)
    val codingError = _codingError.asStateFlow()

    fun refreshCodingDetails(run: CodingRun) = codingAction(run, R.string.chat_coding_details_failed) {
        codingRunRepository.refreshVerification(run.id, workspaceRepository)
        val changes = codingChangeRepository.list(run.binding.workspaceId, run.id)
        val commands = workspaceRepository.listCommands(run.binding.workspaceId, run.id)
        if (isSelected(run)) {
            _codingDetails.value = CodingRunDetails(
                run.id, changes, commands,
                _codingDetails.value.takeIf { it.runId == run.id }?.clearedCommandCount,
                changesMissing = run.hasMissingChanges(changes),
            )
        }
    }

    fun clearFinishedCodingCommands(run: CodingRun) =
        codingAction(run, R.string.chat_coding_clear_logs_failed) {
            val count = workspaceRepository.clearFinishedCommands(run.binding.workspaceId)
            codingRunRepository.refreshVerification(run.id, workspaceRepository)
            val commands = workspaceRepository.listCommands(run.binding.workspaceId, run.id)
            if (isSelected(run)) {
                val current = _codingDetails.value.takeIf { it.runId == run.id } ?: CodingRunDetails(run.id)
                _codingDetails.value = current.copy(commands = commands, clearedCommandCount = count)
                if (commands.none { it.id == _codingCommandLog.value?.session?.id }) {
                    _codingCommandLog.value = null
                }
            }
        }

    fun stopCodingCommand(run: CodingRun, sessionId: String) =
        codingAction(run, R.string.chat_coding_log_failed) {
            workspaceRepository.stopCommand(run.binding.workspaceId, run.id, sessionId)
            val commands = workspaceRepository.listCommands(run.binding.workspaceId, run.id)
            if (isSelected(run)) {
                _codingDetails.value = _codingDetails.value.copy(commands = commands)
                _codingCommandLog.value = null
            }
        }

    fun readCodingCommandLog(run: CodingRun, sessionId: String, next: Boolean = false) =
        codingAction(run, R.string.chat_coding_log_failed) {
            val previous = _codingCommandLog.value?.takeIf { it.session.id == sessionId && next }
            val read = workspaceRepository.readCommand(
                run.binding.workspaceId, run.id, sessionId,
                stdoutOffset = previous?.nextStdoutOffset ?: 0,
                stderrOffset = previous?.nextStderrOffset ?: 0,
                maxBytes = 8 * 1024,
            )
            if (isSelected(run)) {
                // Bounded display window; the retained command log is never modified by viewing it.
                _codingCommandLog.value = read.copy(
                    stdout = ((previous?.stdout ?: "") + read.stdout).codingLogWindow(),
                    stderr = ((previous?.stderr ?: "") + read.stderr).codingLogWindow(),
                )
            }
        }

    fun revertCodingChange(run: CodingRun, change: CodingFileChange) =
        codingAction(run, R.string.chat_coding_revert_failed) {
            check(conversationJob.value?.isActive != true &&
                codingRunRepository.get(run.id)?.status?.isInFlight == false)
            if (!isSelected(run)) return@codingAction
            codingChangeRepository.revert(run.binding.workspaceId, run.id, change.id)
            codingRunRepository.refreshVerification(run.id, workspaceRepository)
            val changes = codingChangeRepository.list(run.binding.workspaceId, run.id)
            if (isSelected(run)) {
                val current = _codingDetails.value.takeIf { it.runId == run.id } ?: CodingRunDetails(run.id)
                _codingDetails.value = current.copy(changes = changes)
            }
        }

    fun reviewCodingChange(run: CodingRun, change: CodingFileChange) =
        codingAction(run, R.string.chat_coding_review_failed) {
            val review = codingChangeRepository.review(run.binding.workspaceId, run.id, change.id)
            val before = review.beforeText.orEmpty()
            val after = review.afterText.orEmpty()
            val bounded = review.inline && before.length + after.length <= 32 * 1024 &&
                before.lineSequence().take(2_001).count() + after.lineSequence().take(2_001).count() <= 2_000
            val diff = if (bounded) withContext(Dispatchers.Default) {
                generateUnifiedDiff(before, after, change.path)
            } else null
            val preview = diff?.lineSequence()?.take(121)?.toList().orEmpty()
            if (isSelected(run)) {
                _codingChangePreview.value = CodingChangePreview(
                    run.id, change.id, change.path,
                    diff = preview.take(120).joinToString("\n").take(16 * 1024),
                    limited = !bounded || preview.size > 120 || (diff?.length ?: 0) > 16 * 1024,
                )
            }
        }

    private fun String.codingLogWindow(): String = takeLast(32 * 1024).let {
        if (it.firstOrNull()?.isLowSurrogate() == true) it.drop(1) else it
    }

    fun resumeCodingRun(run: CodingRun) = codingAction(run, R.string.chat_coding_resume_failed) {
        check(conversationJob.value?.isActive != true)
        chatService.resumeCodingRun(_conversationId, run.id)
    }

    private fun codingAction(run: CodingRun, errorResource: Int, action: suspend () -> Unit) =
        viewModelScope.launch {
            if (_codingBusy.value || !isSelected(run)) return@launch
            _codingBusy.value = true
            _codingError.value = null
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (isSelected(run)) _codingError.value = context.getString(errorResource)
            } finally {
                _codingBusy.value = false
            }
        }

    fun focusMessage(messageId: Uuid) {
        val current = conversation.value
        val node = current.getMessageNodeByMessageId(messageId) ?: return
        val index = node.messages.indexOfFirst { it.id == messageId }
        if (index < 0 || node.selectIndex == index) return
        viewModelScope.launch {
            runCatching { chatService.selectMessageNode(current.id, node.id, index) }
        }
    }

    fun switchRole(roleId: Uuid, onReady: (Uuid) -> Unit) = viewModelScope.launch {
        if (settingsStore.settingsFlow.value.assistants.none { it.id == roleId }) return@launch
        val target = selectRoleChat(roleId, conversation.value,
            conversationRepo.getRoleConversationSummaries().first(),
            conversationJobs.value.filterValues { it?.isActive == true }.keys) ?: Uuid.random()
        settingsStore.update { it.copy(assistantId = roleId) }
        onReady(target)
    }

    // 聊天输入状态 - 保存在 ViewModel 中避免 TransactionTooLargeException
    val inputState = ChatInputState()
    private val draftReady = CompletableDeferred<Boolean>()
    private var draftToken: Uuid? = null
    private var savedDraft: heizige.kk.khatkit.app.core.data.model.ChatDraft? = null
    private val incomingDraftGate = heizige.kk.khatkit.app.feature.chat.helper.IncomingDraftGate()

    /** Attachment IO belongs to the conversation, including while model configuration is open. */
    fun importDraft(text: String?, files: List<Uri>) = incomingDraftGate.launchOnce(
        viewModelScope, text, files.map(Uri::toString),
    ) {
        if (draftReady.await()) return@launchOnce
        runCatching { text?.base64Decode() }.getOrNull()?.takeIf(String::isNotEmpty)?.let(inputState::appendText)
        if (files.isEmpty()) return@launchOnce
        try {
            val parts = withContext(Dispatchers.IO) {
                files.mapNotNull { source ->
                    // Copy individually so a failed URI cannot shift MIME metadata onto the next file.
                    val local = filesManager.createChatFilesByContents(listOf(source)).firstOrNull()
                        ?: return@mapNotNull null
                    val mime = runCatching { filesManager.getFileMimeType(local) }.getOrNull()
                    when {
                        mime?.startsWith("image/") == true -> UIMessagePart.Image(local.toString())
                        mime?.startsWith("video/") == true -> UIMessagePart.Video(local.toString())
                        mime?.startsWith("audio/") == true -> UIMessagePart.Audio(local.toString())
                        else -> UIMessagePart.Document(
                            local.toString(), local.lastPathSegment.orEmpty(), mime ?: "application/octet-stream",
                        )
                    }
                }
            }
            inputState.messageContent += parts
            if (parts.size != files.size) Toast.show(context.getString(R.string.chat_shared_attachment_unavailable), true)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Toast.show(context.getString(R.string.chat_shared_attachment_unavailable), true)
        }
    }

    val voiceSession = VoiceSessionManager(viewModelScope, context::getString) {
        chatService.enqueueVoiceMessage(_conversationId, it)
    }

    // 异步任务 (从ChatService获取，响应式)
    val conversationJob: StateFlow<Job?> =
        chatService
            .getGenerationJobStateFlow(_conversationId)
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val processingStatus: StateFlow<String?> =
        chatService
            .getProcessingStatusFlow(_conversationId)

    val conversationJobs = chatService
        .getConversationJobs()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    init {
        // 添加对话引用
        chatService.addConversationReference(_conversationId)

        // 初始化对话
        viewModelScope.launch {
            chatService.initializeConversation(_conversationId)
            val draft = try {
                val session = draftRepository.open(_conversationId)
                draftToken = session.token
                session.draft
            } catch (cancelled: CancellationException) {
                draftReady.complete(false)
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.w(TAG, "Cannot load draft", error)
                null
            }
            if (draft != null && inputState.isEmpty() && !inputState.isEditing()) {
                val editingId = draft.editingMessageId
                val stale = editingId != null && conversation.value.getMessageNodeByMessageId(editingId)
                    ?.messages?.firstOrNull { it.id == editingId }?.parts != draft.editingParts
                inputState.restoreDraft(if (stale) draft.withoutEditing() else draft)
                // A reopened page may inherit a cached draft whose old writer has been superseded.
                // Flush it once even when the restored input remains unchanged.
                draftReady.complete(true)
            } else {
                draftReady.complete(false)
            }
            observeDraft()
        }
        viewModelScope.launch {
            draftRepository.deletedConversations.collect { id ->
                if (id == _conversationId) {
                    inputState.clearInput()
                    savedDraft = inputState.toDraft()
                }
            }
        }
        appScope.launch {
            runCatching { draftRepository.pruneUnsaved(conversationRepo::existsConversationById) }
        }

        // 记住对话ID, 方便下次启动恢复
        context.writeStringPreference("lastConversationId", _conversationId.toString())
    }

    override fun onCleared() {
        voiceSession.stop()
        if (draftReady.isCompleted) {
            val draft = inputState.toDraft()
            draftToken?.let { token ->
                draftRepository.cache(_conversationId, token, draft)
                appScope.launch { runCatching { draftRepository.save(_conversationId, token, draft, close = true) } }
            }
        }
        super.onCleared()
        // 移除对话引用
        chatService.removeConversationReference(_conversationId)
    }

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private suspend fun observeDraft() {
        snapshotFlow { inputState.toDraft() }
            .onEach { draft -> draftToken?.let { draftRepository.cache(_conversationId, it, draft) } }
            .debounce(300).collect { draft ->
            if (draft != savedDraft) {
                try {
                    draftToken?.let {
                        draftRepository.cache(_conversationId, it, draft)
                        draftRepository.save(_conversationId, it, draft)
                    }
                    savedDraft = draft
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    android.util.Log.w(TAG, "Cannot save draft", error)
                }
            }
        }
    }

    fun clearSentDraft() {
        inputState.clearInput()
        val cleared = inputState.toDraft()
        draftToken?.let { token ->
            draftRepository.cache(_conversationId, token, cleared)
            appScope.launch { runCatching { draftRepository.save(_conversationId, token, cleared) } }
        }
    }

    // 用户设置
    val settings: StateFlow<Settings> =
        settingsStore.settingsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, Settings.dummy())

    // 网络搜索(每个助手独立)
    val enableWebSearch = settings.map {
        it.getCurrentAssistant().enableWebSearch
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // 当前模型
    val currentChatModel = settings.map { settings ->
        settings.getCurrentChatModel()
    }.stateIn(viewModelScope, SharingStarted.Lazily, null)

    // 错误状态
    val errors: StateFlow<List<ChatError>> = chatService.errors

    fun dismissError(id: Uuid) = chatService.dismissError(id)

    fun clearAllErrors() = chatService.clearAllErrors()

    val messageQueue = chatService.getMessageQueueFlow(_conversationId)

    fun removeQueuedMessage(id: Uuid) = chatService.removeQueuedMessage(_conversationId, id)

    fun beginEditQueuedMessage(id: Uuid) = chatService.beginEditQueuedMessage(_conversationId, id)

    fun finishEditQueuedMessage(id: Uuid, parts: List<UIMessagePart>?) =
        chatService.finishEditQueuedMessage(_conversationId, id, parts)

    fun resumeMessageQueueManager() = chatService.resumeMessageQueueManager(_conversationId)

    fun sendQueuedMessageNow(id: Uuid) = chatService.sendQueuedMessageNow(_conversationId, id)

    // 生成完成
    val generationDoneFlow: SharedFlow<Uuid> = chatService.generationDoneFlow

    // MCP管理器
    val mcpManager = chatService.mcpManager

    // 更新设置
    fun updateAgents(ids: Set<Uuid>, edit: (Assistant) -> Assistant) {
        viewModelScope.launch {
            settingsStore.update { current ->
                current.copy(assistants = current.assistants.map { if (it.id in ids) edit(it) else it })
            }
        }
    }

    fun updateSettings(newSettings: Settings): Job {
        return viewModelScope.launch {
            val oldSettings = settings.value
            // 检查用户头像是否有变化，如果有则删除旧头像
            checkUserAvatarDelete(oldSettings, newSettings)
            settingsStore.update(newSettings)
        }
    }

    // 检查用户头像删除
    private fun checkUserAvatarDelete(oldSettings: Settings, newSettings: Settings) {
        val oldAvatar = oldSettings.displaySetting.userAvatar
        val newAvatar = newSettings.displaySetting.userAvatar

        if (oldAvatar is Avatar.Image && oldAvatar != newAvatar) {
            filesManager.deleteChatFiles(listOf(oldAvatar.url.toUri()))
        }
    }

    // 设置聊天模型
    fun setChatModel(assistant: Assistant, model: Model) {
        viewModelScope.launch {
            settingsStore.update { settings ->
                settings.copy(
                    assistants = settings.assistants.map {
                        if (it.id == assistant.id) {
                            it.copy(
                                chatModelId = model.id
                            )
                        } else {
                            it
                        }
                    })
            }
        }
    }

    // Update checker
    val updateState = settingsStore.settingsFlow
        .map { settings ->
            !settings.init &&
                settings.displaySetting.updateCheckDisabledUntilEpochMillis <= System.currentTimeMillis()
        }
        .distinctUntilChanged()
        .flatMapLatest { enabled ->
            if (enabled) updateChecker.updateState else flowOf(UiState.Loading)
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
            UiState.Loading,
        )

    /**
     * 处理消息发送
     *
     * @param content 消息内容
     * @param answer 是否触发消息生成，如果为false，则仅添加消息到消息列表中
     */
    fun handleMessageSend(content: List<UIMessagePart>,answer: Boolean = true) {
        if (content.isEmptyInputMessage()) return
        analytics.logEvent("ai_send_message", null)

        chatService.sendMessage(_conversationId, content, answer)
    }

    fun handleMessageEdit(parts: List<UIMessagePart>, messageId: Uuid) {
        if (parts.isEmptyInputMessage()) return
        analytics.logEvent("ai_edit_message", null)

        viewModelScope.launch {
            chatService.editMessage(_conversationId, messageId, parts)
        }
    }

    fun handleCompressContext(additionalPrompt: String, targetTokens: Int, keepRecentMessages: Int) {
        chatService.startContextCompression(
            _conversationId, additionalPrompt, targetTokens, keepRecentMessages,
        ).onFailure {
            chatService.addError(it, _conversationId, title = context.getString(R.string.error_title_compress_conversation))
        }
    }

    suspend fun forkMessage(message: UIMessage): Conversation {
        return chatService.forkConversationAtMessage(_conversationId, message.id)
    }

    suspend fun duplicateConversation(): Conversation = chatService.duplicateConversation(_conversationId)

    fun deleteMessage(message: UIMessage) {
        viewModelScope.launch {
            chatService.deleteMessage(_conversationId, message)
        }
    }

    fun showDeleteBlockedWhileGeneratingError() {
        chatService.addError(
            error = IllegalStateException("请先停止生成再删除消息"),
            conversationId = _conversationId,
            title = context.getString(R.string.error_title_operation)
        )
    }

    fun regenerateAtMessage(
        message: UIMessage,
        regenerateAssistantMsg: Boolean = true
    ) {
        analytics.logEvent("ai_regenerate_at_message", null)
        chatService.regenerateAtMessage(_conversationId, message, regenerateAssistantMsg)
    }

    fun handleToolApproval(
        toolCallId: String,
        approved: Boolean,
        reason: String = "",
        sourceMessage: Uuid? = null,
        sourceBranch: Uuid? = null,
    ) {
        analytics.logEvent("ai_tool_approval", null)
        chatService.handleToolApproval(_conversationId, toolCallId, approved, reason,
            sourceMessage = sourceMessage, sourceBranch = sourceBranch)
    }

    fun handleToolAnswer(
        toolCallId: String,
        answer: String,
        sourceMessage: Uuid? = null,
        sourceBranch: Uuid? = null,
    ) {
        analytics.logEvent("ai_tool_answer", null)
        chatService.handleToolApproval(_conversationId, toolCallId, approved = true, answer = answer,
            sourceMessage = sourceMessage, sourceBranch = sourceBranch)
    }

    fun handleGenerativeUiAction(toolCallId: String, action: String, values: Map<String, Any?>) {
        if (conversationJob.value?.isActive == true) return
        val tool = conversation.value.currentMessages.asSequence()
            .flatMap { it.parts.asSequence() }.filterIsInstance<UIMessagePart.Tool>()
            .firstOrNull {
                it.toolCallId == toolCallId && it.toolName == GENERATIVE_UI_TOOL_NAME && it.isExecuted
            } ?: return
        val message = runCatching {
            val raw = tool.output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
            generativeUiActionMessage(raw, toolCallId, action, values)
        }.getOrNull() ?: return
        handleMessageSend(listOf(UIMessagePart.Text(message)))
    }

    fun retryGenerativeUi(toolCallId: String) {
        if (conversationJob.value?.isActive == true) return
        val tool = conversation.value.currentMessages.asSequence()
            .flatMap { it.parts.asSequence() }.filterIsInstance<UIMessagePart.Tool>()
            .firstOrNull {
                it.toolCallId == toolCallId && it.toolName == GENERATIVE_UI_TOOL_NAME && it.isExecuted
            } ?: return
        val message = runCatching { tool.generativeUiRetryMessage() }.getOrNull() ?: return
        handleMessageSend(listOf(UIMessagePart.Text(message)))
    }

    fun stopGeneration() {
        viewModelScope.launch {
            chatService.stopGeneration(_conversationId)
        }
    }

    fun saveConversationAsync() {
        viewModelScope.launch {
            chatService.saveConversation(_conversationId, conversation.value)
        }
    }

    fun deleteConversation(conversation: Conversation): Job =
        viewModelScope.launch {
            conversationRepo.deleteConversation(conversation)
        }

    fun updatePinnedStatus(conversation: Conversation) {
        viewModelScope.launch {
            chatService.toggleConversationPinned(conversation.id)
        }
    }

    fun moveConversationToAssistant(conversation: Conversation, targetAssistantId: Uuid) {
        viewModelScope.launch {
            chatService.moveConversationToAssistant(conversation.id, targetAssistantId)
            if (conversation.id == _conversationId) {
                settingsStore.updateAssistant(targetAssistantId)
            }
        }
    }

    fun translateMessage(message: UIMessage, targetLanguage: Locale) {
        chatService.translateMessage(_conversationId, message, targetLanguage)
    }

    fun renameConversation(title: String) {
        viewModelScope.launch {
            renameConversationTitle(chatService, conversationRepo, _conversationId, title)
        }
    }

    fun generateTitle(conversation: Conversation, force: Boolean = false) {
        viewModelScope.launch {
            val conversationFull = conversationRepo.getConversationById(conversation.id) ?: return@launch
            chatService.generateTitle(_conversationId, conversationFull, force)
        }
    }

    fun clearTranslationField(messageId: Uuid) {
        chatService.clearTranslationField(_conversationId, messageId)
    }

    fun updateConversation(newConversation: Conversation) {
        chatService.updateConversationState(_conversationId) {
            newConversation
        }
    }

}

/**
 * 聊天顶栏与角色面板共用的会话改名逻辑。
 *
 * 底座必须是**活内存态**：`ChatManager.getConversationFlow()` 的 state 才是 @Singleton
 * 会话的真相，流式生成会持续往里写半截回复。拿 DB 快照 copy 再
 * [ChatManager.saveConversation] 会把内存态整体替换掉 —— 正在生成的那半截回复直接丢。
 *
 * 未加载的会话拿到的是 `Conversation.ofId` 占位（空节点、空标题），不能当底座回写，
 * 回退到 DB 全量会话（`getConversationById` 带 messageNodes）。
 */
internal suspend fun renameConversationTitle(
    chatService: ChatManager,
    conversationRepo: ConversationRepository,
    conversationId: Uuid,
    title: String,
) {
    val trimmed = title.trim()
    if (trimmed.isEmpty()) return
    val live = chatService.getConversationFlow(conversationId).value
        .takeIf { it.id == conversationId && it.messageNodes.isNotEmpty() }
    val base = live ?: conversationRepo.getConversationById(conversationId) ?: return
    if (base.title == trimmed) return
    chatService.saveConversation(conversationId, base.copy(title = trimmed))
}
