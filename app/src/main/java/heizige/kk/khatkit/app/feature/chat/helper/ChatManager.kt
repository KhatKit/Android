package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.app.feature.chat.data.AgentExecutionJournal
import heizige.kk.khatkit.app.feature.chat.data.AgentTask
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import heizige.kk.khatkit.app.core.data.ai.GenerationStopReason
import kotlinx.coroutines.flow.distinctUntilChanged

import android.app.Application
import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.core.net.toUri
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.completeWith
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import heizige.kk.khatkit.ai.ui.StreamChunk
import heizige.kk.khatkit.ai.ui.StreamChunkHandler
import heizige.kk.khatkit.ai.core.MessageRole
import heizige.kk.khatkit.ai.core.ReasoningLevel
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.ModelAbility
import heizige.kk.khatkit.ai.provider.ProviderManager
import heizige.kk.khatkit.ai.provider.TextGenerationParams
import heizige.kk.khatkit.ai.registry.ModelRegistry
import heizige.kk.khatkit.ai.ui.ToolApprovalState
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.ai.ui.canResumeToolExecution
import heizige.kk.khatkit.ai.ui.isEmptyInputMessage
import heizige.kk.khatkit.common.android.Logging
import heizige.kk.khatkit.app.AppScope
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.ai.GenerationChunk
import heizige.kk.khatkit.app.core.data.ai.ModelTaskType
import heizige.kk.khatkit.app.core.data.ai.TaskRoutes
import heizige.kk.khatkit.app.core.data.ai.GenerationLoop
import heizige.kk.khatkit.app.core.data.ai.CodingActivation
import heizige.kk.khatkit.app.core.data.ai.requiresBoundApproval
import heizige.kk.khatkit.app.core.data.ai.hasPartialCodingBatch
import heizige.kk.khatkit.app.core.data.ai.TranslationHandler
import heizige.kk.khatkit.app.core.data.ai.mcp.McpManager
import heizige.kk.khatkit.app.feature.chat.helper.ChatToolFactory
import heizige.kk.khatkit.app.core.data.ai.transformers.Base64ImageToLocalFileTransformer
import heizige.kk.khatkit.app.core.data.ai.transformers.DocumentAsPromptTransformer
import heizige.kk.khatkit.app.core.data.ai.transformers.OcrTransformer
import heizige.kk.khatkit.app.core.data.ai.transformers.PlaceholderTransformer
import heizige.kk.khatkit.app.core.data.ai.transformers.PromptInjectionTransformer
import heizige.kk.khatkit.app.core.data.ai.transformers.RegexOutputTransformer
import heizige.kk.khatkit.app.core.data.ai.transformers.TemplateTransformer
import heizige.kk.khatkit.app.core.data.ai.transformers.ThinkTagTransformer
import heizige.kk.khatkit.app.core.data.ai.transformers.TimeReminderTransformer
import heizige.kk.khatkit.app.core.data.ai.tavern.TavernMacroTransformer
import heizige.kk.khatkit.app.core.data.ai.transformers.WorkspaceReminderTransformer
import heizige.kk.khatkit.app.core.data.ai.tools.projectIdentity
import heizige.kk.khatkit.app.core.data.event.AppEvent
import heizige.kk.khatkit.app.core.data.event.AppEventBus
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.data.datastore.findModelById
import heizige.kk.khatkit.app.core.data.datastore.findProvider
import heizige.kk.khatkit.app.core.data.datastore.getAssistantById
import heizige.kk.khatkit.app.core.data.datastore.getCurrentAssistant
import heizige.kk.khatkit.app.core.data.db.dao.GroupRunDAO
import heizige.kk.khatkit.app.core.data.db.entity.GroupRunEntity
import heizige.kk.khatkit.app.core.data.files.FilesManager
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.model.GroupChat
import heizige.kk.khatkit.app.core.data.model.GroupConfig
import heizige.kk.khatkit.app.core.data.model.RoundBudget
import heizige.kk.khatkit.app.core.data.model.RoundPlan
import heizige.kk.khatkit.app.core.data.model.SpeakerStep
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.model.AssistantAffectScope
import heizige.kk.khatkit.app.core.data.model.MessageNode
import heizige.kk.khatkit.app.core.data.model.fillModelSnapshots
import heizige.kk.khatkit.app.core.data.model.localFileUrls
import heizige.kk.khatkit.app.core.data.model.replaceRegexes
import heizige.kk.khatkit.app.core.data.model.toMessageNode
import heizige.kk.khatkit.app.core.data.repository.ConversationRepository
import heizige.kk.khatkit.app.core.data.repository.FolderRepository
import heizige.kk.khatkit.app.core.data.repository.GroupMemorySpacePolicy
import heizige.kk.khatkit.app.core.data.repository.MemoryExtractor
import heizige.kk.khatkit.app.core.data.repository.MemoryRepository
import heizige.kk.khatkit.app.core.data.repository.messagesVisibleToRole
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.core.network.BadRequestException
import heizige.kk.khatkit.app.core.network.NotFoundException
import heizige.kk.khatkit.app.core.util.applyPlaceholders
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.uuid.Uuid
import heizige.kk.khatkit.app.feature.chat.helper.GroupPerspectiveTransformer
import heizige.kk.khatkit.app.feature.chat.data.LEGACY_GROUP_ARCHIVE_MESSAGE
import heizige.kk.khatkit.app.feature.chat.data.MessageQueueState
import heizige.kk.khatkit.app.feature.chat.data.QueuedMessage
import heizige.kk.khatkit.app.feature.chat.helper.SummaryViewerScope
import heizige.kk.khatkit.app.feature.chat.data.requireActiveRoleConversation
import heizige.kk.khatkit.app.feature.chat.data.resolveGroupTurnModelId
import heizige.kk.khatkit.app.feature.chat.data.isArchivedGroupConversation
import heizige.kk.khatkit.app.feature.chat.data.ChatError
import heizige.kk.khatkit.app.feature.chat.data.ChatErrorSolution
import heizige.kk.khatkit.app.feature.chat.data.CodingRun
import heizige.kk.khatkit.app.feature.chat.data.CodingRunBinding
import heizige.kk.khatkit.app.feature.chat.data.CodingRunStatus
import heizige.kk.khatkit.app.feature.chat.ChatGenerationForegroundService
import heizige.kk.khatkit.app.core.data.ai.tools.CardChatGateway
import heizige.kk.khatkit.app.core.data.model.ModelSnapshot
import heizige.kk.khatkit.app.core.data.repository.RoleMemoryRepository



private const val TAG = "ChatManager"

/**
 * 单个群聊角色的墙钟上限。超时后本轮按 `TIMEOUT` 收尾（只写运行日志，不写未生成的消息）。
 *
 * 只包住「一次角色发言」，不包住整轮：一轮要串行跑完所有角色，每位角色各自计时。
 */
private const val GROUP_ROUND_STEP_TIMEOUT_MS = 15 * 60 * 1000L

/**
 * [abandonDanglingGroupRuns] **每批**读多少行悬挂轮次。
 *
 * 这是**分页大小**，不是「一次最多判死这么多条」——该函数会循环读到清空为止。
 * 正常情况下悬挂行是 0 或 1 条（一轮一条 `group_runs`），所以这一页绰绰有余。
 *
 * ⚠️ 与 `handleMessageComplete` 里 `memoryRepository.searchMemories(limit = 8)` 的那个 8
 * **无关**，两者只是碰巧同值。
 */
private const val ABANDON_BATCH_SIZE = 8

/**
 * [abandonDanglingGroupRuns] 单次调用最多循环几批，即最多判死 `8 × 64 = 512` 行。
 *
 * 硬上限存在的唯一理由是**保证收敛**：静态堆积（进程被杀 / 取消未收尾）每批必然等量减少，
 * 循环一定会在读空时结束；只有「同一会话在本函数执行期间又抢占成功一轮」（残留旧 job
 * 走到 `takeGroupTurn`）才让行数不单调减少，此时没有上限就会自旋。撞上限的残余会在下一次
 * 发消息时再被扫掉（每轮至少净减 [ABANDON_BATCH_SIZE] 行）。
 */
private const val ABANDON_MAX_BATCHES = 64

/**
 * 只取 [GroupRunDAO] 一个依赖的窄入口，避免为一个 DAO 去动 `core/di` 下别人的文件。
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface GroupRunDaoEntryPoint {
    fun groupRunDAO(): GroupRunDAO
}

internal fun backgroundTextGenerationParams(
    model: Model,
    conversationId: Uuid,
    reasoningLevel: ReasoningLevel = ReasoningLevel.AUTO,
): TextGenerationParams = TextGenerationParams(
    model = model,
    reasoningLevel = reasoningLevel,
    customHeaders = model.customHeaders,
    customBody = model.customBodies,
    sessionId = conversationId.toString(),
)

/**
 * 后台「生成完成」通知的标题：这一轮**实际**由谁答的。
 *
 * 公式逐字取自 `d61eefde`「feat(notification): 通知标题改为模型名或助手名」，
 * 那条 commit 的原话是「与消息列表中头像区域的名称显示逻辑保持一致」——
 * 气泡侧那段逻辑在 `ChatMessageAvatar.kt:86-131`：助手开了 `useAssistantAvatar` 就显示
 * 助手名，否则显示模型 `displayName`。本函数是它的纯函数版，抽出来是为了能在 JVM 单测里
 * 钉死（见 `ChatManagerNotificationSenderNameTest`）。
 *
 * ## 为什么必须是「这一轮的」助手/模型，而不是会话级的
 *
 * 群聊一轮里每个角色的 `assistant_id` / `model_id` 都可能不同（契约 `roles[]` 的最小
 * schema 就含模型绑定）。会话级的助手/模型只描述「这个群属于谁」，不描述「这条回复是谁
 * 写的」。若通知标题用会话级值，用户在后台收到通知看到的是**没答这条消息**的模型名 ——
 * 群聊里三个角色各用一个模型时，标题会永远显示同一个名字。
 *
 * 因此调用点必须在群聊分支重算完 `assistant` / `model` **之后**才求这个值。
 *
 * @param assistant 这一轮实际使用的助手（群聊下是**发言角色**的助手）。
 * @param model 这一轮实际调用的模型（群聊下由 `resolveGroupTurnModelId` 选出的那个）。
 * @param defaultAssistantName 助手名为空时的兜底文案（由调用方注入，KDoc 引用它的
 *   资源字符串，纯函数不碰 `Context`）。
 */
internal fun resolveNotificationSenderName(
    assistant: Assistant,
    model: Model,
    defaultAssistantName: String,
): String = if (assistant.useAssistantAvatar) {
    assistant.name.ifEmpty { defaultAssistantName }
} else {
    model.displayName
}

private val forkTitleSuffixRegex = Regex("""\((\d+)\)$""")

// 压缩成功后会替换原消息，连接中断或触及输出上限时绝不能保存半截摘要。
internal suspend fun Flow<StreamChunk>.completeSummary(model: Model): String? {
    val handler = StreamChunkHandler(model)
    var reply = UIMessage(role = MessageRole.ASSISTANT, parts = emptyList(), modelId = model.id)
    var reason: String? = null
    collect { chunk ->
        if (chunk is StreamChunk.Finish) reason = chunk.finishReason
        reply = handler.handle(listOf(reply), chunk).single()
    }
    return when (reason?.lowercase()) {
        "stop", "completed", "end_turn", "stop_sequence" -> reply.toText().trim().ifEmpty { null }
        else -> null
    }
}

internal fun forkConversationTitle(sourceTitle: String, existingTitles: Set<String>): String {
    // 源标题已带 (N) 后缀时递增序号，避免多次 fork 后叠加成 xxx(1)(1)(1)
    val suffix = forkTitleSuffixRegex.find(sourceTitle)
    val baseTitle = suffix?.let { sourceTitle.removeRange(it.range) } ?: sourceTitle
    val start = suffix?.groupValues?.get(1)?.toIntOrNull()?.plus(1) ?: 1
    return generateSequence(start) { it + 1 }
        .map { "$baseTitle($it)" }
        .first { it !in existingTitles }
}

internal fun createForkConversation(
    source: Conversation,
    messageNodes: List<MessageNode>,
    existingTitles: Set<String> = emptySet(),
): Conversation = Conversation(
    id = Uuid.random(),
    assistantId = source.assistantId,
    title = forkConversationTitle(source.title, existingTitles),
    messageNodes = messageNodes,
    customSystemPrompt = source.customSystemPrompt,
    modeInjectionIds = source.modeInjectionIds,
    lorebookIds = source.lorebookIds,
    workspaceCwd = source.workspaceCwd,
    folderId = source.folderId,
)

internal fun forkMessageNodes(
    nodes: List<MessageNode>,
    copyPart: (UIMessagePart) -> UIMessagePart,
): List<MessageNode> = nodes.map { node ->
    val snapshots = mutableMapOf<String, heizige.kk.khatkit.app.core.data.model.ModelSnapshot>()
    val messages = node.messages.map { message ->
        val id = Uuid.random()
        node.snapshotFor(message.id)?.let { snapshots[id.toString()] = it }
        message.copy(id = id, parts = message.parts.map { part ->
            if (part is UIMessagePart.Tool && !part.isExecuted) {
                val notice = "原对话中的工具调用未完成，未在副本执行"
                part.copy(approvalState = ToolApprovalState.Denied(notice), output = listOf(UIMessagePart.Text(notice)))
            } else copyPart(part)
        })
    }
    node.copy(id = Uuid.random(), messages = messages, modelSnapshots = snapshots)
}

/** Shared order for a single chat. Group perspective precedes this and task facts follow it. */
internal fun chatInputTransformers(
    placeholders: PlaceholderTransformer,
    ocr: OcrTransformer,
    template: TemplateTransformer,
    workspace: WorkspaceRepository,
) = listOf(
    TavernMacroTransformer, TimeReminderTransformer, PromptInjectionTransformer,
    placeholders, DocumentAsPromptTransformer, ocr, template, WorkspaceReminderTransformer(workspace),
)

internal fun chatOutputTransformers(images: Base64ImageToLocalFileTransformer) =
    listOf(ThinkTagTransformer, images, RegexOutputTransformer)

internal fun toolApprovalResponse(approved: Boolean, reason: String, answer: String? = null) = when {
    answer != null -> ToolApprovalState.Answered(answer)
    approved -> ToolApprovalState.Approved
    else -> ToolApprovalState.Denied(reason)
}

class ChatManager(
    private val context: Application,
    private val appScope: AppScope,
    private val appEventBus: AppEventBus,
    private val settingsStore: SettingsRepository,
    private val conversationRepo: ConversationRepository,
    private val memoryRepository: MemoryRepository,
    private val memoryExtractor: MemoryExtractor,
    private val generationLoop: GenerationLoop,
    private val translationHandler: TranslationHandler,
    private val templateTransformer: TemplateTransformer,
    private val providerManager: ProviderManager,
    private val chatToolFactory: ChatToolFactory,
    val mcpManager: McpManager,
    private val filesManager: FilesManager,
    private val workspaceRepository: WorkspaceRepository,
    private val folderRepository: FolderRepository,
    private val placeholderTransformer: PlaceholderTransformer,
    private val ocrTransformer: OcrTransformer,
    private val base64ImageToLocalFileTransformer: Base64ImageToLocalFileTransformer,
    /**
     * 单个群聊角色发言的墙钟上限（毫秒）。
     *
     * 默认值 = [GROUP_ROUND_STEP_TIMEOUT_MS]（15 分钟），与 C1-06 之前 `withTimeout` 里写死的
     * 那个常量**逐字同值**，所以生产装配（`AppHiltModule.provideChatManager` 用命名实参、
     * 不传这项）下行为与改前完全一致。存在的唯一理由是给真机测试一个**可注入**的超时，
     * 让契约「取消/超时不得写入未生成的消息」的超时半条不用等 15 分钟就能被断言。
     */
    private val groupRoundStepTimeoutMs: Long = GROUP_ROUND_STEP_TIMEOUT_MS,
    private val roleMemoryRepository: heizige.kk.khatkit.app.core.data.repository.RoleMemoryRepository? = null,
    private val codingRunManager: CodingRunManager? = null,
) : heizige.kk.khatkit.app.core.data.ai.tools.CardChatGateway {

    override fun deliverCardMessage(
        conversationId: kotlin.uuid.Uuid,
        content: List<heizige.kk.khatkit.ai.ui.UIMessagePart>,
        answer: Boolean,
    ) {
        sendMessage(conversationId, content, answer)
    }

    /**
     * 群聊轮次运行日志（`group_runs`）读写。
     *
     * `ChatManager` 是由 `core/di/AppHiltModule.provideChatManager` **手工装配**的（不是 `@Inject`
     * 构造；那个方法原来叫 `provideChatService`，返回的却是 `ChatManager`，已按产物改名），
     * 而那个文件不在本包可改范围内，所以这里用 Hilt 的 `@EntryPoint` 取已有的单例 provider
     * （`RepositoryHiltModule.provideGroupRunDAO`）。若之后允许改 DI，应改回构造注入。
     */
    private val groupRunDAO: GroupRunDAO by lazy {
        EntryPointAccessors.fromApplication(context, GroupRunDaoEntryPoint::class.java).groupRunDAO()
    }
    /**
     * 群聊轮次的**非权威**进程内镜像，只回答一件事：「本进程此刻是否正在驱动某个群的一轮」。
     *
     * 权威状态全在 `group_runs`（run token / `committed_role_ids` / `spent_tokens` / `status`），
     * 每次判定都重新读库，所以进程被杀后这里自然清空而数据库仍能判定「这轮已跑过」并从
     * 失败角色续跑。C1 之前的 `PendingGroupTurn`（纯内存 `ArrayDeque` + 内存 `spent`）已删除：
     * 待发言角色每次都由 `plan - committedRoleIds` 现算，从根上消除「内存态与库不一致导致重复发言」。
     *
     * key 是 `conversationId`，**不同群互不阻塞**（没有全局锁，房间自带的 per-conversation 串行
     * 之外不再引入任何共享可变状态），也不共享任何 prompt buffer。
     */
    private val groupRunsInFlight = ConcurrentHashMap<Uuid, InFlightGroupRun>()

    private val inputTransformers = chatInputTransformers(
        placeholderTransformer, ocrTransformer, templateTransformer, workspaceRepository,
    )
    private val outputTransformers = chatOutputTransformers(base64ImageToLocalFileTransformer)

    private val sessionManager = ConversationSessionManager(
        scope = appScope,
        createInitialConversation = { id ->
            Conversation.ofId(id, assistantId = settingsStore.settingsFlow.value.getCurrentAssistant().id)
        },
        onGenerationFinished = ::onSessionGenerationFinished,
    )

    // 错误状态
    private val _errors = MutableStateFlow<List<ChatError>>(emptyList())
    val errors: StateFlow<List<ChatError>> = _errors.asStateFlow()

    fun addError(
        error: Throwable,
        conversationId: Uuid? = null,
        title: String? = null,
        solution: ChatErrorSolution? = null,
    ) {
        if (error is CancellationException) return
        _errors.update {
            it + ChatError(title = title, error = error, conversationId = conversationId, solution = solution)
        }
    }

    fun dismissError(id: Uuid) {
        _errors.update { list -> list.filter { it.id != id } }
    }

    fun clearAllErrors() {
        _errors.value = emptyList()
    }

    // 生成完成流
    private val _generationDoneFlow = MutableSharedFlow<Uuid>()
    val generationDoneFlow: SharedFlow<Uuid> = _generationDoneFlow.asSharedFlow()

    fun cleanup() = runCatching { sessionManager.cleanup() }

    private fun onSessionGenerationFinished(session: ConversationRuntimeManager, cause: Throwable?) {
        // SYNC-F4（上游 281c9525a）：取消只来自「停止」（那时已自行 pause）或删除会话，
        // 这里再 pause 会盖掉用户停止后立刻发送时恢复出来的队列；真正的失败仍要暂停队列。
        if (cause != null && cause !is kotlinx.coroutines.CancellationException) session.messageQueue.pause()
        if (session.state.value.hasActivePendingTools()) {
            session.messageQueue.failReplyWaiters(context.getString(R.string.chat_page_voice_tool_approval))
        }
        appScope.launch { dispatchNextQueuedMessage(session.id) }
    }

    // 保留 UI/Web 的入口，生命周期和状态查询统一交给 SessionManager。
    fun addConversationReference(conversationId: Uuid) {
        sessionManager.acquire(conversationId)
    }

    fun removeConversationReference(conversationId: Uuid) {
        sessionManager.release(conversationId)
    }

    fun getConversationFlow(conversationId: Uuid): StateFlow<Conversation> =
        sessionManager.getConversationFlow(conversationId)

    fun getGenerationJobStateFlow(conversationId: Uuid): Flow<Job?> =
        sessionManager.getGenerationJobStateFlow(conversationId)

    fun getProcessingStatusFlow(conversationId: Uuid): StateFlow<String?> =
        sessionManager.getProcessingStatusFlow(conversationId)

    fun getConversationJobs(): Flow<Map<Uuid, Job?>> = sessionManager.getConversationJobs()

    private val taskRevision = MutableStateFlow(0L)
    private val activeTasks = java.util.concurrent.ConcurrentHashMap<Uuid, AgentTaskManager>()

    internal suspend fun amendTask(id: Uuid, branch: String, text: String): Boolean {
        val manager = activeTasks[id] ?: return false
        return withContext(Dispatchers.IO) {
            val session = sessionManager.get(id) ?: return@withContext false
            val chat = session.state.value
            if (session.getJob()?.isActive != true || chat.groupConfig != null || chat.hasActivePendingTools() ||
                chat.currentMessages.lastOrNull { it.role == MessageRole.USER }?.id.toString() != branch ||
                activeTasks[id] !== manager) return@withContext false
            manager.amend(branch, text)
        }
    }
    private fun journal(id: Uuid, assistant: Uuid): AgentExecutionJournal {
        val owner = heizige.kk.khatkit.app.core.data.ai.tools.AgentDevicePolicy(context, assistant).localOwner()
        return AgentExecutionJournal(context.filesDir.resolve("agent-tasks/$id/$owner"))
    }

    internal fun observeTask(id: Uuid): Flow<AgentTask?> = getConversationFlow(id).map { chat ->
        chat.assistantId to chat.currentMessages.lastOrNull { it.role == MessageRole.USER }?.id
    }.distinctUntilChanged().combine(taskRevision) { (assistant, branch), _ ->
        if (branch == null) null else withContext(Dispatchers.IO) {
            journal(id, assistant).read(branch.toString())
        }
    }

    // Looking at the panel must not create runtime sessions for historical chats.
    internal fun activeConversation(id: Uuid): StateFlow<Conversation>? = sessionManager.get(id)?.state

    private fun launchGenerationJob(
        conversationId: Uuid,
        keepAliveInBackground: Boolean = true,
        block: suspend () -> Unit,
    ): Job {
        if (!keepAliveInBackground) return appScope.launch(start = CoroutineStart.LAZY) { block() }

        return appScope.launch(start = CoroutineStart.LAZY) {
            val generationId = Uuid.random()
            val foregroundStarted = ChatGenerationForegroundService.acquire(
                context = context,
                generationId = generationId,
                conversationId = conversationId,
            )
            try {
                block()
            } finally {
                if (foregroundStarted) {
                    ChatGenerationForegroundService.release(context, generationId)
                }
            }
        }
    }

    // ---- 初始化对话 ----

    private suspend fun loadConversation(id: Uuid): Conversation? {
        val saved = conversationRepo.getConversationById(id) ?: return null
        if (codingRunManager == null || saved.groupConfig != null || !saved.hasActivePendingTools()) return saved
        val branch = saved.currentMessages.lastOrNull { it.role == MessageRole.USER }?.id ?: return saved
        val run = codingRunManager.repository.latestForBranch(id.toString(), branch.toString()) ?: return saved
        val assistant = settingsStore.settingsFlowRaw.first().getAssistantById(saved.assistantId)
        if (assistant?.workspaceId?.toString() != run.binding.workspaceId) return saved
        val restored = saved.restoreDeniedBatch(run)
        if (restored !== saved) conversationRepo.updateConversation(restored)
        return restored
    }

    suspend fun initializeConversation(conversationId: Uuid) {
        sessionManager.withSession(conversationId) { session ->
            session.initialize {
                loadConversation(conversationId) ?: run {
                    // 新建对话, 并添加预设消息
                    val currentSettings = settingsStore.settingsFlowRaw.first()
                    val assistant = currentSettings.getCurrentAssistant()
                    Conversation.ofId(
                        id = conversationId,
                        assistantId = assistant.id,
                        messages = heizige.kk.khatkit.app.core.data.ai.tavern.tavernSeedNodes(assistant),
                        newConversation = true,
                    )
                }
            }
            settingsStore.updateAssistant(session.state.value.assistantId)
        }
    }

    /** Independent agent conversations must not race to change the globally selected assistant. */
    internal suspend fun startAgentTask(assistantId: Uuid, task: String): Uuid {
        require(task.isNotBlank())
        val assistant = requireNotNull(settingsStore.settingsFlowRaw.first().getAssistantById(assistantId))
        val id = Uuid.random()
        sessionManager.withSession(id) { session ->
            session.initialize {
                Conversation.ofId(
                    id = id,
                    assistantId = assistant.id,
                    messages = heizige.kk.khatkit.app.core.data.ai.tavern.tavernSeedNodes(assistant),
                    newConversation = true,
                )
            }
            sendMessage(id, listOf(UIMessagePart.Text(task)))
        }
        return id
    }

    // ---- 发送消息 ----

    fun getMessageQueueFlow(conversationId: Uuid): StateFlow<MessageQueueState> =
        sessionManager.getMessageQueueFlow(conversationId)

    fun removeQueuedMessage(conversationId: Uuid, messageId: Uuid) {
        sessionManager.get(conversationId)?.messageQueue?.remove(messageId)?.let(::cleanupQueuedAttachments)
        dispatchNextQueuedMessage(conversationId)
    }

    fun beginEditQueuedMessage(conversationId: Uuid, messageId: Uuid): QueuedMessage? =
        sessionManager.get(conversationId)?.messageQueue?.beginEdit(messageId)

    fun finishEditQueuedMessage(
        conversationId: Uuid,
        messageId: Uuid,
        parts: List<UIMessagePart>? = null
    ) {
        sessionManager.get(conversationId)?.messageQueue?.finishEdit(messageId, parts)
            ?.let(::cleanupQueuedAttachments)
        dispatchNextQueuedMessage(conversationId)
    }

    private fun cleanupQueuedAttachments(previous: QueuedMessage) {
        val candidates = previous.parts.localFileUrls()
        if (candidates.isEmpty()) return
        appScope.launch {
            try {
                // 未打开的会话及未选中的分支也可能引用同一附件。
                val persistedReferences =
                    candidates.filter { conversationRepo.hasFileReference(it) }.toSet()
                // 数据库查询挂起期间队列可能已推进，删除前重新读取内存引用。
                val currentSessions = sessionManager.snapshot()
                val unusedFiles = unreferencedQueuedAttachmentUrls(
                    previous = previous,
                    conversations = currentSessions.map { it.state.value },
                    pendingMessages = currentSessions.flatMap {
                        it.messageQueue.state.value.messages + listOfNotNull(it.submittingMessage)
                    },
                ) - persistedReferences
                if (unusedFiles.isNotEmpty()) {
                    filesManager.deleteChatFiles(unusedFiles.map { it.toUri() })
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // 无法确认引用时保留文件，避免误删。
                Log.w(TAG, "Failed to clean queued attachments", e)
            }
        }
    }

    fun resumeMessageQueueManager(conversationId: Uuid) {
        sessionManager.get(conversationId)?.messageQueue?.resume()
        dispatchNextQueuedMessage(conversationId)
    }

    /**
     * 立即发送队列里的某条消息：先插到队首，再马上发出去。
     *
     * 当前回合仍在生成（或停在工具审批上）时按「停止」的语义中断它，否则新消息
     * 只能排在本回合之后 —— 那就不叫立即发送了。中断会把队列置为暂停，这里恢复一次，
     * 让其余待发送消息在之后照常续发。
     */
    fun sendQueuedMessageNow(conversationId: Uuid, messageId: Uuid) {
        val session = sessionManager.get(conversationId) ?: return
        val idle = synchronized(session) {
            if (session.messageQueue.promote(messageId) == null) return
            if (session.getJob() != null || session.state.value.hasActivePendingTools()) return@synchronized false
            session.messageQueue.resume()
            dispatchNextQueuedMessage(conversationId)
            true
        }
        if (idle) return
        appScope.launch {
            stopGeneration(conversationId)
            sessionManager.get(conversationId)?.messageQueue?.resume()
            dispatchNextQueuedMessage(conversationId)
        }
    }

    fun sendMessage(conversationId: Uuid, content: List<UIMessagePart>, answer: Boolean = true) {
        if (content.isEmptyInputMessage()) return
        val session = sessionManager.getOrCreate(conversationId)
        if (session.state.value.isArchivedGroupConversation()) {
            addError(IllegalStateException(LEGACY_GROUP_ARCHIVE_MESSAGE), conversationId)
            return
        }
        synchronized(session) {
            if (session.messageQueue.state.value.messages.isEmpty()) session.messageQueue.resume()
            session.messageQueue.enqueue(content, answer)
            dispatchNextQueuedMessage(conversationId)
        }
    }

    /** Enqueue immediately; the result belongs to this item even after edits or later turns. */
    fun enqueueVoiceMessage(conversationId: Uuid, text: String): Deferred<String?> {
        val session = sessionManager.getOrCreate(conversationId)
        val reply = CompletableDeferred<String?>()
        synchronized(session) {
            requireActiveRoleConversation(session.state.value)
            check(text.isNotBlank()) { context.getString(R.string.chat_page_voice_empty) }
            check(!session.messageQueue.state.value.paused || session.messageQueue.state.value.messages.isEmpty()) {
                context.getString(R.string.chat_page_voice_resume_queue)
            }
            check(!session.state.value.hasActivePendingTools()) { context.getString(R.string.chat_page_voice_tools_before_resume) }
            if (session.messageQueue.state.value.messages.isEmpty()) session.messageQueue.resume()
            session.messageQueue.enqueue(listOf(UIMessagePart.Text(text)), reply = reply)
            dispatchNextQueuedMessage(conversationId)
        }
        return reply
    }

    private fun dispatchNextQueuedMessage(conversationId: Uuid): Job? {
        val session = sessionManager.get(conversationId) ?: return null
        synchronized(session) {
            // A pending tool approval is still part of the current turn.
            if (session.getJob() != null || session.state.value.hasActivePendingTools()) return null
            val next = session.messageQueue.takeNext() ?: return null
            session.submittingMessage = next
            return sendQueuedMessage(session, next)
        }
    }

    private fun sendQueuedMessage(session: ConversationRuntimeManager, queued: QueuedMessage): Job {
        val conversationId = session.id
        val content = queued.parts
        val answer = queued.answer
        val job = launchGenerationJob(
            conversationId = conversationId,
            keepAliveInBackground = answer,
        ) {
            try {
                finishInterruptedPendingTools(conversationId)

                val currentConversation = session.state.value
                requireActiveRoleConversation(currentConversation)
                val settings = settingsStore.settingsFlow.first()
                val assistant = settings.getAssistantById(currentConversation.assistantId)
                    ?: settings.getCurrentAssistant()
                val processedContent = preprocessUserInputParts(content, assistant)

                // 添加消息到列表
                val mentionText = processedContent.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
                val mentions = currentConversation.groupConfig
                    ?.let { GroupChat.parseMentions(mentionText, it.roles) }
                    .orEmpty()
                if (isGroupConversation(currentConversation)) abandonDanglingGroupRuns(conversationId)
                val newConversation = currentConversation.copy(
                    messageNodes = currentConversation.messageNodes + UIMessage(
                        role = MessageRole.USER,
                        parts = processedContent,
                        mentionRoleIds = mentions,
                    ).toMessageNode(),
                )
                saveConversation(conversationId, newConversation)
                session.submittingMessage = null

                // 开始补全
                if (answer) {
                    handleMessageComplete(conversationId)
                }

                queued.reply?.completeWith(runCatching {
                    val conversation = session.state.value
                    val messages = conversation.currentMessages
                    check(!session.messageQueue.state.value.paused) { context.getString(R.string.chat_page_voice_generation_failed) }
                    check(!conversation.hasActivePendingTools()) {
                        context.getString(R.string.chat_page_voice_tool_approval)
                    }
                    val previousIds = currentConversation.currentMessages.map { it.id }.toSet()
                    messages.filter { it.id !in previousIds && it.role == MessageRole.ASSISTANT }
                        .joinToString("\n") { it.toText() }
                })
                // Voice owns playback, including when its observer has already left the page.
                // The ordinary autoplay collector must not read a late voice reply again.
                if (queued.reply == null) _generationDoneFlow.emit(conversationId)
            } catch (e: Exception) {
                queued.reply?.completeExceptionally(e)
                e.printStackTrace()
                if (e is CancellationException) throw e
                session.messageQueue.pause()
                addError(e, conversationId, title = context.getString(R.string.error_title_send_message))
            }
        }
        job.invokeOnCompletion { cause ->
            if (cause != null) queued.reply?.completeExceptionally(cause)
            synchronized(session) {
                if (session.submittingMessage?.id == queued.id) session.submittingMessage = null
            }
        }
        session.setJob(job)
        return job
    }

    private fun preprocessUserInputParts(parts: List<UIMessagePart>, assistant: Assistant): List<UIMessagePart> {
        return parts.map { part ->
            when (part) {
                is UIMessagePart.Image -> {
                    // 旧会话/第三方导入可能仍保存 content://，模型编码器只能读取本地文件；
                    // 发送前复制到应用私有上传目录，避免图片在 UI 可见但请求体为空。
                    val url = part.url
                    if (url.startsWith("content://")) {
                        filesManager.createChatFilesByContents(listOf(url.toUri())).firstOrNull()
                            ?.let { part.copy(url = it.toString()) }
                            ?: part
                    } else part
                }
                is UIMessagePart.Text -> {
                    part.copy(
                        text = part.text.replaceRegexes(
                            assistant = assistant,
                            scope = AssistantAffectScope.USER,
                            visual = false
                        )
                    )
                }

                else -> part
            }
        }
    }

    // ---- 重新生成消息 ----

    fun regenerateAtMessage(
        conversationId: Uuid,
        message: UIMessage,
        regenerateAssistantMsg: Boolean = true
    ) = synchronized(sessionManager.getOrCreate(conversationId)) {
        val session = sessionManager.getOrCreate(conversationId)
        val previousJob = session.getJob()

        val job = launchGenerationJob(
            conversationId = conversationId,
            keepAliveInBackground = message.role == MessageRole.USER || regenerateAssistantMsg,
        ) {
            try {
                previousJob?.join()
                val conversation = session.state.value
                requireActiveRoleConversation(conversation)

                if (message.role == MessageRole.USER) {
                    // 如果是用户消息，则截止到当前消息
                    val node = conversation.getMessageNodeByMessage(message)
                    val indexAt = conversation.messageNodes.indexOf(node)
                    val newConversation = conversation.copy(
                        messageNodes = conversation.messageNodes.subList(0, indexAt + 1)
                    )
                    saveConversation(conversationId, newConversation)
                    handleMessageComplete(conversationId)
                } else {
                    if (regenerateAssistantMsg) {
                        val node = conversation.getMessageNodeByMessage(message)
                        val nodeIndex = conversation.messageNodes.indexOf(node)
                        handleMessageComplete(conversationId, messageRange = 0..<nodeIndex)
                    } else {
                        saveConversation(conversationId, conversation)
                    }
                }

                _generationDoneFlow.emit(conversationId)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                session.messageQueue.pause()
                addError(e, conversationId, title = context.getString(R.string.error_title_regenerate_message))
            }
        }

        session.setJob(job)
    }

    // ---- 处理工具调用审批 ----

    fun handleToolApproval(
        conversationId: Uuid,
        toolCallId: String,
        approved: Boolean,
        reason: String = "",
        answer: String? = null,
        sourceMessage: Uuid? = null,
        sourceBranch: Uuid? = null,
    ) = synchronized(sessionManager.getOrCreate(conversationId)) {
        val session = sessionManager.getOrCreate(conversationId)
        val previousJob = session.getJob()

        val snapshot = session.state.value
        val target = snapshot.pendingApproval(toolCallId, sourceMessage, sourceBranch) ?: return@synchronized
        val hasOtherPendingTools = snapshot.messageNodes.last().currentMessage.getTools()
            .any { it.isPending && it.toolCallId != toolCallId }

        val job = launchGenerationJob(
            conversationId = conversationId,
            keepAliveInBackground = !hasOtherPendingTools,
        ) {
            try {
                afterPreviousGeneration(previousJob) {
                    val conversation = session.state.value
                    requireActiveRoleConversation(conversation)
                    val newApprovalState = toolApprovalResponse(approved, reason, answer)

                    val updatedConversation = conversation.resolveApproval(target, newApprovalState)
                        ?: return@afterPreviousGeneration
                    if (newApprovalState is ToolApprovalState.Denied && conversation.groupConfig == null &&
                        target.branch != null) {
                        val run = codingRunManager?.repository?.latestForBranch(conversationId.toString(), target.branch.toString())
                        if (run != null || target.tool.toolName.requiresBoundApproval()) {
                            if (run != null) check(conversation.selectsCodingTask(run.binding))
                            session.messageQueue.pause()
                            heizige.kk.khatkit.app.core.data.ai.AgentApprovals.pending.cancel(conversationId.toString())
                            val message = updatedConversation.messageNodes.last().currentMessage
                            if (run != null) checkNotNull(codingRunManager).cancelBatch(run.id, message)
                            val stopped = withContext(Dispatchers.IO) {
                                journal(conversationId, conversation.assistantId).denyBatch(target.branch.toString(), message, run?.id)
                            }
                            taskRevision.update { it + 1 }
                            if (session.state.value == conversation) {
                                saveConversation(conversationId, updatedConversation.updateCurrentMessages(
                                    updatedConversation.currentMessages.dropLast(1) + stopped
                                ))
                            }
                            _generationDoneFlow.emit(conversationId)
                            return@afterPreviousGeneration
                        }
                    }
                    saveConversation(conversationId, updatedConversation)

                    // Check if there are still pending tools
                    val hasPendingTools = updatedConversation.messageNodes.last().currentMessage.getTools().any { it.isPending }

                    // Only continue generation when all pending tools are handled
                    if (!hasPendingTools) {
                        handleMessageComplete(conversationId)
                    }

                    _generationDoneFlow.emit(conversationId)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                session.messageQueue.pause()
                addError(e, conversationId, title = context.getString(R.string.error_title_tool_approval))
            }
        }

        session.setJob(job, cancelPrevious = false)
    }

    // ---- 处理消息补全 ----

    private suspend fun handleMessageComplete(
        conversationId: Uuid,
        messageRange: ClosedRange<Int>? = null,
        requestedResume: AgentTask? = null,
        setupIdentity: String? = null,
    ) {
        val settings = settingsStore.settingsFlow.first()
        val initialConversation = getConversationFlow(conversationId).value
        requireActiveRoleConversation(initialConversation)
        var waitingForWorkspace = false
        var assistant = settings.getAssistantById(initialConversation.assistantId)
            ?: settings.getCurrentAssistant()
        var groupStep: SpeakerStep? = null
        // 本次生成所属那一轮的 run token，在**发起模型调用之前**从抢占结果里捕获。
        // 它是提交阶段唯一可信的「这份产出属于哪一轮」凭据：判死路径（cancelActiveGroupRun /
        // abandonDanglingGroupRuns）会把 groupRunsInFlight 一起清掉，事后再反查只会查到
        // 新轮的令牌，恰好把残留 job 放行。
        var groupRunToken: String? = null
        var codingRun: CodingRun? = null
        val undeliveredCheckpoint = java.util.concurrent.atomic.AtomicReference<List<UIMessage>?>(null)
        var lastTurnCheckpoint = kotlin.time.TimeSource.Monotonic.markNow()
        val deliveredMessages = java.util.concurrent.atomic.AtomicReference<List<UIMessage>?>(null)
        var model = TaskRoutes.resolve(settings, ModelTaskType.CHAT, assistant.chatModelId)

        // 群聊分支会在下面把 `assistant` / `model` 换成**本轮发言角色**的那一套，所以这里
        // 是 `var` 且在群聊分支里重算一次。单聊走不到那个分支，值与 C1 之前逐字相同。
        var senderName = resolveNotificationSenderName(
            assistant = assistant,
            model = model,
            defaultAssistantName = context.getString(R.string.assistant_page_default_assistant),
        )
        // 这个局部量唯一的消费点是下面群聊分支**之前**的「工具不可用」告警（`:694`），它与
        // 同一处的 `model` 同为会话级，两者自洽。真正决定「本轮要不要下发外部搜索工具」的是
        // `chatToolFactory.createTools(...)` 内部按传入的 (assistant, model) 再算一次
        // （`ChatToolFactory.kt:151`），而那个调用点在群聊分支**之后**，拿的是本轮真实的模型 ——
        // 所以工具下发本身没有这个错位问题，不需要跟着改。
        val useExternalWebSearch = shouldUseExternalWebSearch(assistant, model)

        runCatching {
            val resumeTask = if (setupIdentity != null) withContext(Dispatchers.IO) {
                val previous = requireNotNull(requestedResume)
                val workspaceId = requireNotNull(assistant.workspaceId).toString()
                require(assistant.id == initialConversation.assistantId && ModelAbility.TOOL in model.abilities)
                val next = previous.afterProjectSetup(initialConversation, workspaceId)
                workspaceRepository.requireCodingEnvironment(workspaceId, CodingRunManager.cwd(initialConversation.workspaceCwd))
                require(workspaceRepository.getById(workspaceId)?.projectIdentity() == setupIdentity &&
                    getConversationFlow(conversationId).value == initialConversation &&
                    settingsStore.settingsFlow.value.getAssistantById(assistant.id)?.workspaceId == assistant.workspaceId &&
                    codingRunManager?.repository?.latestForBranch(conversationId.toString(), previous.branch) == null)
                journal(conversationId, assistant.id).save(previous, next)
                taskRevision.update { it + 1 }
                next
            } else requestedResume
            if (resumeTask != null) {
                require(initialConversation.groupConfig == null && !initialConversation.hasActivePendingTools() &&
                    initialConversation.assistantId == assistant.id &&
                    initialConversation.currentMessages.lastOrNull { it.role == MessageRole.USER }?.id.toString() == resumeTask.branch &&
                    resumeTask.project == "${assistant.workspaceId}:${initialConversation.workspaceCwd}" &&
                    resumeTask.canResume
                ) { context.getString(R.string.chat_coding_resume_failed) }
            }

            // reset suggestions
            updateConversation(conversationId, initialConversation.copy(chatSuggestions = emptyList()))

            // memory tool
            if (!model.abilities.contains(ModelAbility.TOOL)) {
                if (useExternalWebSearch || mcpManager.getAllAvailableTools().isNotEmpty()) {
                    addError(
                        IllegalStateException(context.getString(R.string.tools_warning)),
                        conversationId,
                        title = context.getString(R.string.error_title_tool_unavailable)
                    )
                }
            }

            // check invalid messages
            checkInvalidMessages(conversationId)
            val conversation = getConversationFlow(conversationId).value
            val groupConfig = conversation.groupConfig
            val groupEntry = if (groupConfig != null) takeGroupTurn(conversation, groupConfig) else null
            // 群聊但本轮没有可执行的发言者（已完成 / 被并发拒绝 / 预算已停 / 全员已提交）：
            // 绝不能退化成「不过滤的普通生成」，否则当前视角会收到别人的发言。
            if (groupEntry is GroupTurnEntry.Idle) {
                Logging.log(TAG, "handleMessageComplete: group round idle, skip generation")
                return
            }
            groupStep = (groupEntry as? GroupTurnEntry.Speak)?.step
            groupRunToken = (groupEntry as? GroupTurnEntry.Speak)?.runToken
            val step = groupStep
            if (step != null && groupConfig != null) {
                assistant = settings.getAssistantById(Uuid.parse(step.role.assistantId))
                    ?: error("Group role configuration no longer exists")
                // C1-02：模型选型与气泡显示同一口径——角色自己的 `model_id` 优先，绑不上
                // （空串 / 非法 Uuid / 模型已删）才回落助手 `chatModelId`，那正是 C1 之前
                // 那一行传的值，路由与预算行为一字未变。判定本身在纯函数里（见
                // resolveGroupTurnModelId），单聊走不到这个分支。
                model = TaskRoutes.resolve(
                    settings = settings,
                    task = ModelTaskType.CHAT,
                    preferredId = resolveGroupTurnModelId(
                        role = step.role,
                        assistantChatModelId = assistant.chatModelId,
                        isKnownModel = { settings.findModelById(it) != null },
                    ),
                )
                // 后台通知标题必须跟着本轮走：上面刚把 assistant / model 换成发言角色那一套，
                // 这里就得按新值重算，否则通知标题显示的是一个**没答这条消息**的模型名
                // （或助手名）。公式见 resolveNotificationSenderName，与气泡头像区同一口径。
                senderName = resolveNotificationSenderName(
                    assistant = assistant,
                    model = model,
                    defaultAssistantName = context.getString(R.string.assistant_page_default_assistant),
                )
                // C1-M：只为本轮发言角色建空间（契约「首次发言懒创建」），不再一次建全部
                // 角色——没开口的角色不该在库里留下空间。未发言角色的空间由其第一次
                // 发言时的同一处代码创建。
                GroupMemorySpacePolicy.spacesToProvision(
                    conversationId = conversationId.toString(),
                    speakingRoleId = step.role.id,
                ).forEach { spaceId ->
                    memoryRepository.ensureSpace(spaceId, step.role.name)
                }
            }

            // 契约「工具调用、检索与记忆注入均使用同一 viewer 过滤结果」：
            // 这一份可见集合是 prompt 组装、工具 systemPrompt、记忆检索 query 的**唯一**来源。
            val viewerMessages = if (step != null && groupConfig != null) {
                GroupTurnCoordinator.viewerMessages(groupConfig, conversation.currentMessages, step)
            } else {
                null
            }

            val generationMessages = conversation.currentMessages.let {
                if (messageRange != null) it.subList(messageRange.start, messageRange.endInclusive + 1) else it
            }
            if (groupConfig == null) {
                val lastUser = generationMessages.indexOfLast { it.role == MessageRole.USER }
                val branch = generationMessages.getOrNull(lastUser)?.id
                require(generationMessages.drop(lastUser + 1).all {
                    it.getTools().isEmpty() || conversation.ownsTools(it, branch)
                }) { "Tool history belongs to another user variant" }
            }
            val userMessage = generationMessages.lastOrNull { it.role == MessageRole.USER }
            val previous = if (groupConfig == null && userMessage != null) {
                codingRunManager?.repository?.latestForBranch(conversationId.toString(), userMessage.id.toString())
            } else null
            val binding = if (groupConfig == null && assistant.workspaceId != null && userMessage != null) {
                CodingRunBinding(
                    conversationId = conversationId.toString(),
                    branchId = userMessage.id.toString(),
                    assistantId = assistant.id.toString(),
                    workspaceId = assistant.workspaceId.toString(),
                    cwd = CodingRunManager.cwd(conversation.workspaceCwd),
                )
            } else null
            suspend fun prepareProject(): CodingRun {
                val project = checkNotNull(codingRunManager).prepare(
                    checkNotNull(binding),
                    checkNotNull(userMessage).toText().ifBlank { "Continue the user's attached coding request" },
                )
                return checkNotNull(project) { "Coding task workspace is not ready" }.also { codingRun = it }
            }
            // Only a continuation already owns a run. For a new branch wait for a project tool,
            // before any approval, claim or execution, not merely a configured workspace.
            if (previous != null) {
                previous.requireMatchingBinding(requireNotNull(binding))
                prepareProject()
            }
            val run = codingRun
            val task = userMessage?.takeIf { groupConfig == null }?.let { user ->
                withContext(Dispatchers.IO) {
                    AgentTaskManager(journal(conversationId, assistant.id), user.id.toString(), user.toText(),
                        "${assistant.workspaceId}:${conversation.workspaceCwd}", run?.id) {
                        taskRevision.update { it + 1 }
                    }
                }
            }
            if (task != null) {
                activeTasks[conversationId] = task
                kotlinx.coroutines.currentCoroutineContext()[Job]?.invokeOnCompletion {
                    activeTasks.remove(conversationId, task)
                }
            }
            if (run != null && codingRunManager != null) {
                codingRunManager.reconcileSavedResults(run.id, generationMessages.savedToolsForBranch(run.binding.branchId))
            }

            // Tool construction and memory retrieval are independent IO-heavy stages. Start them
            // together so card/MCP/skill discovery does not add a full extra round-trip before
            // the first model request.
            val memoryScope = when {
                step != null -> GroupChat.memorySpaceId(conversationId.toString(), step.role.id)
                assistant.useGlobalMemory -> MemoryRepository.GLOBAL_MEMORY_ID
                else -> assistant.id.toString()
            }
            val memoryQuery = viewerMessages?.let(GroupTurnCoordinator::memoryQuery)
                ?: conversation.currentMessages
                    .takeLast(6)
                    .filter { it.role == MessageRole.USER }
                    .joinToString("\n") { it.toText() }
                    .takeLast(4_000)
            suspend fun toolsFor(runId: String?, candidate: Model): List<Tool> {
                val base = chatToolFactory.createTools(
                    settings = settings,
                    assistant = assistant,
                    model = candidate,
                    workspaceCwd = conversation.workspaceCwd,
                    conversationId = conversationId,
                    groupMemory = step?.let { GroupMemoryScope(conversationId.toString(), it.role.id) },
                    codingRunId = runId,
                )
                if (task == null) return base
                val tools = if (step == null && groupConfig == null && ModelAbility.TOOL in candidate.abilities) {
                    base + chatToolFactory.privateTools(assistant, conversation.workspaceCwd) {
                        task.latestTrial(generationMessages, it)
                    }
                } else base
                if (runId == null || codingRunManager == null) return tools + task.planTool
                // A checklist and the first file operation can arrive in one batch, even across
                // an approval pause. Accept that checklist but advertise only coding_update_plan.
                return tools + task.planTool.copy(execute = { input ->
                    val result = task.planTool.execute(input)
                    codingRunManager.repository.updatePlan(runId, task.codingSteps())
                    result
                })
            }
            val toolsAndMemories = coroutineScope {
                val toolsDeferred = async(Dispatchers.IO) {
                    runCatching { toolsFor(run?.id, model) }
                }
                val memoriesDeferred = async(Dispatchers.IO) {
                    if (roleMemoryRepository != null) emptyList()
                    else memoryRepository.searchMemories(
                        assistantId = memoryScope,
                        query = memoryQuery,
                        limit = 8,
                    ).let { found ->
                        if (step != null && viewerMessages != null) {
                            GroupTurnCoordinator.memoriesForViewer(
                                viewerRoleId = step.role.id,
                                viewerMessageIds = viewerMessages.mapTo(mutableSetOf()) { it.id.toString() },
                                memories = found,
                            )
                        } else {
                            found
                        }
                    }
                }
                toolsDeferred.await() to memoriesDeferred.await()
            }
            val createdTools = toolsAndMemories.first.getOrElse { error ->
                if (error is InvalidMcpServerNamesException) {
                    sessionManager.get(conversationId)?.messageQueue?.pause()
                    if (run != null && codingRunManager != null) {
                        codingRunManager.interrupt(run.id, CodingRunStatus.FAILED, "tool_configuration_invalid")
                    }
                    addError(
                        error = IllegalStateException(
                            context.getString(
                                R.string.error_mcp_invalid_server_name,
                                error.names.joinToString(", "),
                            )
                        ),
                        conversationId = conversationId,
                    )
                    return
                }
                throw error
            }.let { created ->
                // 工具的 systemPrompt 拿到的是「本视角可见消息」而不是完整历史：契约禁止
                // UI 层隐藏但仍发送，而 GenerationLoop 的 tool.systemPrompt(model, messages)
                // 用的是未过滤的形参，所以过滤必须由这里（生成管线的调用点）注入。
                if (step != null && groupConfig != null) {
                    viewerScopedTools(created, groupConfig, step)
                } else {
                    created
                }
            }
            val memories = toolsAndMemories.second

            // start generating
            val session = sessionManager.getOrCreate(conversationId)
            if (resumeTask != null) {
                check(task != null && session.state.value == conversation) { context.getString(R.string.chat_coding_resume_failed) }
            }
            if (task != null && run == null) withContext(Dispatchers.IO) { task.begin(resumeTask) }
            var continuing = resumeTask != null
            val generationFlow = generationLoop.generateText(
                settings = settings,
                model = model,
                processingStatus = session.processingStatus,
                messages = generationMessages,
                assistant = assistant,
                conversationId = conversationId,
                conversationSystemPrompt = conversation.customSystemPrompt,
                conversationModeInjectionIds = conversation.modeInjectionIds,
                conversationLorebookIds = conversation.lorebookIds,
                workspaceCwd = conversation.workspaceCwd,
                memories = memories,
                inputTransformers = buildList {
                    val groupConfig = conversation.groupConfig
                    if (step != null && groupConfig != null) {
                        add(
                            GroupPerspectiveTransformer(
                                config = groupConfig,
                                viewerId = step.role.id,
                                predecessorId = step.predecessorId,
                                chairRound = step.chairRound,
                            ),
                        )
                    }
                    addAll(inputTransformers)
                    if (groupConfig == null) chatToolFactory.environment(assistant)?.let { add(it) }
                    if (run != null && codingRunManager != null) {
                        add(codingRunManager.transformer(run.id))
                    }
                },
                outputTransformers = outputTransformers,
                tools = createdTools,
                refreshDeviceTools = if (groupConfig == null && step == null) {
                    { candidate -> withContext(Dispatchers.IO) { toolsFor(codingRun?.id, candidate) } }
                } else null,
                codingTask = run != null,
                activateCoding = if (run == null && binding != null && codingRunManager != null && task != null) {
                    { candidate ->
                        val project = prepareProject()
                        withContext(Dispatchers.IO) {
                            task.bindCodingRun(project.id)
                            val steps = task.codingSteps()
                            if (steps.isNotEmpty()) codingRunManager.repository.updatePlan(project.id, steps)
                            CodingActivation(toolsFor(project.id, candidate), codingRunManager.transformer(project.id))
                        }
                    }
                } else null,
                repairStopped = {
                    val active = codingRun
                    active != null && requireNotNull(codingRunManager).repairStopped(active.id, it)
                },
                chargeRequest = if (binding != null && codingRunManager != null) {
                    { tokens, complete -> codingRunManager.repository.chargeRequest(checkNotNull(codingRun).id, tokens, complete) }
                } else null,
                // Compression and title generation issue separate, unmetered requests.
                onAutoCompress = if (step == null && run?.verification?.repair?.budgeted != true) {
                    { currentMessages ->
                        autoCompressMessagesIfNeeded(conversationId, currentMessages, model)
                    }
                } else {
                    null
                },
                blocksRetry = { task?.blocksRetry(it) == true },
                approvalIdentity = task?.let { it::approvalIdentity },
                recordCardRun = { callId, runId -> task?.attachCardRun(callId, runId) },
                onToolStarting = { tool ->
                    val run = codingRun
                    if (task?.claim(tool) == false) false
                    else if (run != null && codingRunManager != null) codingRunManager.claim(run.id, tool) else true
                },
                savedResult = { task?.result(it) },
                amendments = {
                    val updates = task?.instructions().orEmpty()
                    if (continuing) {
                        continuing = false
                        updates + "Continue the unfinished task from its saved results. Do not repeat completed actions. Update the checklist."
                    } else updates
                },
                hasNewGoal = { task?.hasNewGoal() == true },
                onCheckpoint = { snapshot ->
                    val run = codingRun
                    val elapsed = lastTurnCheckpoint.elapsedNow().inWholeSeconds >= 30
                    val calls = snapshot.lastOrNull()?.getTools().orEmpty()
                    if (calls.isNotEmpty()) task?.checkpoint(calls.any { it.isPending })
                    if (run != null || elapsed || calls.isNotEmpty()) {
                        undeliveredCheckpoint.set(snapshot)
                        // Persist directly: flowOn may still be delivering older streaming frames.
                        // Updating live UI state here would let those frames roll it back.
                        val checkpoint = getConversationFlow(conversationId).value
                            .updateCurrentMessages(snapshot).fillModelSnapshots(settings)
                        try {
                            if (conversationRepo.existsConversationById(conversationId)) {
                                conversationRepo.updateConversation(checkpoint)
                            } else {
                                conversationRepo.insertConversation(checkpoint)
                            }
                            lastTurnCheckpoint = kotlin.time.TimeSource.Monotonic.markNow()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            if (run != null || calls.isNotEmpty()) throw error
                            android.util.Log.w(TAG, "Cannot save turn checkpoint", error)
                        }
                        if (deliveredMessages.get() == snapshot) {
                            undeliveredCheckpoint.compareAndSet(snapshot, null)
                        }
                    }
                },
                onToolFinished = { tool ->
                    val run = codingRun
                    if (run != null && codingRunManager != null) codingRunManager.record(run.id, tool)
                },
                onResultIndexed = { task?.finish(it) },
                onStopped = { reason ->
                    waitingForWorkspace = reason == GenerationStopReason.WORKSPACE_REQUIRED
                    val run = codingRun
                    val taskState = task?.stop(when (reason) {
                        GenerationStopReason.FINISHED -> "finished"
                        GenerationStopReason.WAITING_APPROVAL -> "waiting"
                        GenerationStopReason.WORKSPACE_REQUIRED -> WAITING_WORKSPACE
                        else -> "paused"
                    })
                    if (run == null && taskState in setOf("paused", "unknown", WAITING_WORKSPACE)) {
                        session.messageQueue.pause()
                    }
                    if (run != null && codingRunManager != null) {
                        val waitingForUser = (undeliveredCheckpoint.get()
                            ?: getConversationFlow(conversationId).value.currentMessages)
                            .lastOrNull()?.getTools()?.any {
                                it.isPending && (it.toolName.contains("ask_user") || it.toolName.contains("question"))
                            } == true
                        val finalStatus = codingRunManager.stopped(run.id, reason, waitingForUser)
                        if (finalStatus == CodingRunStatus.PAUSED || finalStatus == CodingRunStatus.INTERRUPTED) {
                            session.messageQueue.pause()
                        }
                    }
                },
                onContextOverflow = if (binding != null && run?.verification?.repair?.budgeted != true && settings.enableAutoCompress) {
                    compress@{ currentMessages ->
                        if (codingRun == null) return@compress currentMessages
                        val candidate = getConversationFlow(conversationId).value.updateCurrentMessages(currentMessages)
                        session.processingStatus.value = context.getString(R.string.chat_page_compressing)
                        try {
                            compressConversation(
                                conversationId, candidate,
                                additionalPrompt = "Preserve coding progress, unresolved errors and verification results. " +
                                    "Durable task facts will be injected separately.",
                                targetTokens = 2_000,
                                keepRecentMessages = 4,
                            ).getOrThrow()
                            getConversationFlow(conversationId).value.currentMessages
                        } finally {
                            session.processingStatus.value = null
                        }
                    }
                } else null,
            ).onCompletion { completionCause ->
                if (completionCause != null) withContext(NonCancellable + Dispatchers.IO) {
                    task?.stop(if (completionCause is CancellationException) "paused" else "failed")
                }
                // Cancellation can discard buffered frames after their effects were persisted.
                // Bring the session up to its last undelivered checkpoint before the final save.
                undeliveredCheckpoint.get()?.let { snapshot ->
                    session.updateConversation(
                        getConversationFlow(conversationId).value.updateCurrentMessages(snapshot),
                    )
                }
                // 可能被取消了，或者意外结束，兜底更新
                val updatedConversation = session.finishGeneration { conversation ->
                    saveConversation(conversationId, conversation)
                }

                if (completionCause == null && step == null && !waitingForWorkspace) {
                    recordCompletedRoleTurn(updatedConversation, assistant,
                        allowExtraction = run?.verification?.repair?.budgeted != true)
                }

                // 生成结束：取消 Live Update 通知，后台时发送完成通知
                appEventBus.emit(
                    AppEvent.ChatGenerationEnded(
                        conversationId = conversationId,
                        senderName = senderName,
                        contentPreview = updatedConversation.currentMessages.lastOrNull()
                            ?.toText()?.take(50)?.trim() ?: "",
                    )
                )
            }
            val consume: suspend () -> Unit = {
                generationFlow.collect { chunk ->
                    when (chunk) {
                        is GenerationChunk.Messages -> {
                            val updatedConversation = getConversationFlow(conversationId).value
                                .updateCurrentMessages(chunk.messages)
                            updateConversation(conversationId, updatedConversation)
                            deliveredMessages.set(chunk.messages)
                            undeliveredCheckpoint.get()?.takeIf { it == chunk.messages }?.let {
                                undeliveredCheckpoint.compareAndSet(it, null)
                            }

                            // 通知等边缘副作用由 ChatNotificationManager 消费；
                            // tryEmit 不挂起，事件丢失只影响单次通知更新，不能反压生成链
                            chunk.messages.lastOrNull()?.let { lastMessage ->
                                appEventBus.tryEmit(
                                    AppEvent.ChatGenerationUpdate(conversationId, lastMessage, senderName)
                                )
                            }
                        }
                    }
                }
            }
            if (step != null) {
                // 群聊角色发言有墙钟上限：超时抛 TimeoutCancellationException，
                // 由下面的 onFailure 落成 STATUS_TIMEOUT，轮次不会无限悬挂。
                withTimeout(groupRoundStepTimeoutMs) { consume() }
            } else {
                consume()
            }
        }.onFailure {
            val run = codingRun
            if (run != null && codingRunManager != null) {
                withContext(NonCancellable) {
                    codingRunManager.interrupt(
                        run.id,
                        if (it is CancellationException) CodingRunStatus.CANCELLED else CodingRunStatus.FAILED,
                        if (it is CancellationException) "generation_cancelled" else "generation_failed",
                    )
                }
            }
            // 兜底取消 Live Update 通知（生成开始前失败时 onCompletion 不会执行）
            appEventBus.tryEmit(AppEvent.ChatGenerationEnded(conversationId, senderName, null))
            val step = groupStep
            if (step != null && it is TimeoutCancellationException) {
                // 超时不是用户取消：外层协程仍然存活，可以安全地把运行日志写成 TIMEOUT。
                failGroupTurn(conversationId, step, groupRunToken, errorDetailOf(it), timedOut = true)
            } else if (step != null && it !is CancellationException) {
                // 单角色失败：写错误节点 + FAILED/role_failed，轮次保持可续跑。
                failGroupTurn(conversationId, step, groupRunToken, errorDetailOf(it), timedOut = false)
            }
            if (it is CancellationException) throw it
            sessionManager.get(conversationId)?.messageQueue?.pause()

            it.printStackTrace()
            addError(
                if (it is OutOfMemoryError) IllegalStateException(
                    context.getString(R.string.error_generation_out_of_memory), it,
                ) else it,
                conversationId,
                title = context.getString(R.string.error_title_generation),
            )
            Logging.log(TAG, "handleMessageComplete: $it")
            Logging.log(TAG, it.stackTraceToString())
        }.onSuccess {
            val step = groupStep
            if (step == null) {
                if (waitingForWorkspace) return@onSuccess
                if (codingRun?.verification?.repair?.budgeted == true) return@onSuccess
                var finalConversation = getConversationFlow(conversationId).value
                autoCompressIfNeeded(conversationId, finalConversation, model)
                finalConversation = getConversationFlow(conversationId).value
                sessionManager.launchWithSession(conversationId) {
                    generateTitle(conversationId, finalConversation)
                }
                return@onSuccess
            }
            val conversation = getConversationFlow(conversationId).value
            val config = conversation.groupConfig ?: return@onSuccess
            val plan = GroupTurnCoordinator.roundPlanFor(config, conversation.currentMessages)
                ?: return@onSuccess
            val advance = commitGroupTurn(conversationId, step, groupRunToken, plan, config)
            // Role attribution and run ownership become authoritative only after commit.
            if (advance != null && advance !is GroupTurnCoordinator.Advance.Halted) {
                recordCompletedRoleTurn(getConversationFlow(conversationId).value, assistant, step.role.id)
            }
            when (advance) {
                // `commitGroupTurn` 返回 null 的**唯一**形状是 `produced == null`（空产出）。
                // 那条路里 `failGroupTurn` 会在**归属成立**时自己清镜像，所以这里的兜底
                // 只为「`failGroupTurn` 提前 return」而存在：`groupConfig` 已被改成单聊、
                // `roundPlanFor` 算不出轮次、或归属判据拒收（判死之后残留的旧 job）。
                //
                // 前两种提前 return 与本 job 的令牌仍然吻合，清掉是对的；**第三种不对**：
                // 那时镜像里装的是同会话**新轮**的令牌，无条件 remove 会抹掉它 ——
                // 新轮于是再也 `cancelActiveGroupRun` 不掉、`takeGroupTurn` 拿不到
                // `expectedRunToken`，整轮卡死。
                //
                // 所以这里必须**按令牌比对**再清：令牌是本次生成在 `takeGroupTurn` 里
                // 捕获的「这份产出属于哪一轮」凭据，只在镜像装的确实是本轮时才清。
                // 这样既保住「`produced == null` 时靠这一行兜底清镜像」的既有行为
                // （镜像装的正是本轮令牌时照清），又不再误伤新轮。
                null -> clearGroupRunMirrorIfMine(conversationId, groupRunToken)

                is GroupTurnCoordinator.Advance.More -> {
                    // 还有角色没发言：续跑下一位。已提交角色在库里，pendingSpeakers 会跳过。
                    handleMessageComplete(conversationId)
                    return@onSuccess
                }

                is GroupTurnCoordinator.Advance.BudgetStopped -> {
                    // 预算用尽：spent/limit/skippedRoleIds/reason 四项已在运行日志里。
                    groupRunsInFlight.remove(conversationId)
                }

                is GroupTurnCoordinator.Advance.Finished -> {
                    completeGroupRound(conversationId, config, plan, advance.state)
                }

                is GroupTurnCoordinator.Advance.Halted -> {
                    // 轮次已终态，或这份产出不属于本轮（判死之后残留的旧 job）：
                    // 不推进、不落库，也**不碰 groupRunsInFlight** —— 进程内镜像早已由判死
                    // 那条路径清掉，这里再 remove 会顺手抹掉同会话正在跑的新一轮的镜像，
                    // 让那一轮再也取消不掉、也续不下去。
                    Logging.log(TAG, "group turn halted: ${advance.detail}")
                }
            }
            val finalConversation = getConversationFlow(conversationId).value
            sessionManager.launchWithSession(conversationId) {
                generateTitle(conversationId, finalConversation)
            }
        }
    }

    /**
     * 单聊回复完成后，根据本次请求的实际上下文占用自动压缩历史。
     *
     * 压缩模型与聊天模型分离；自动压缩失败只记录错误，不暂停消息队列，也不影响已经完成的回复。
     * 群聊由轮次协调器管理，避免把某个角色的上下文误压成整个群聊的摘要。
     */
    private suspend fun autoCompressIfNeeded(
        conversationId: Uuid,
        conversation: Conversation,
        chatModel: Model,
    ) {
        val settings = settingsStore.settingsFlow.value
        if (!settings.enableAutoCompress) return
        val latestAssistant = conversation.currentMessages.asReversed()
            .firstOrNull { it.role == MessageRole.ASSISTANT }
            ?: return
        val contextTokens = latestAssistant.contextTokens() ?: return
        val contextLength = ModelRegistry.MODEL_CONTEXT_LENGTH
            .getData(chatModel.modelId)
            ?.takeIf { it > 0 }
            ?: return
        if (contextTokens < contextLength * settings.autoCompressThreshold) return
        // 至少留出当前回复和最近几轮，避免压缩后马上丢失刚刚的交互上下文。
        val keepRecentMessages = 16
        if (conversation.currentMessages.size <= keepRecentMessages + 1) return

        val targetTokens = (contextLength * 0.2f).toInt().coerceAtLeast(2_000)
        val session = sessionManager.getOrCreate(conversationId)
        session.processingStatus.value = context.getString(R.string.chat_page_compressing)
        try {
            compressConversation(
                conversationId = conversationId,
                conversation = conversation,
                additionalPrompt = "",
                targetTokens = targetTokens,
                keepRecentMessages = keepRecentMessages,
            ).onFailure { error ->
                if (error !is CancellationException) {
                    Logging.log(TAG, "auto compression failed: ${error.message}")
                    addError(
                        error = error,
                        conversationId = conversationId,
                        title = context.getString(R.string.error_title_compress_conversation),
                    )
                }
            }
        } finally {
            session.processingStatus.value = null
        }
    }

    private suspend fun autoCompressMessagesIfNeeded(
        conversationId: Uuid,
        messages: List<UIMessage>,
        chatModel: Model,
    ): List<UIMessage> {
        val beforeConversation = getConversationFlow(conversationId).value
        val before = beforeConversation.currentMessages
        // GenerationLoop 的工具结果刚刚发出，使用回调携带的消息构造候选状态，
        // 避免 collector 尚未把这一帧写回 session 时漏掉最新 usage。
        val candidate = beforeConversation.updateCurrentMessages(messages)
        autoCompressIfNeeded(conversationId, candidate, chatModel)
        val after = getConversationFlow(conversationId).value.currentMessages
        return if (after != before) after else messages
    }

    private suspend fun recordCompletedRoleTurn(
        conversation: Conversation,
        assistant: Assistant,
        groupRoleId: String? = null,
        allowExtraction: Boolean = true,
    ) {
        if (!assistant.enableMemory) return
        val visible = if (groupRoleId != null) {
            val config = conversation.groupConfig ?: return
            GroupChat.buildContext(groupRoleId, conversation.currentMessages, config)
        } else conversation.currentMessages
        val last = visible.lastOrNull {
            it.role == MessageRole.ASSISTANT && (groupRoleId == null || it.roleId == groupRoleId)
        } ?: return
        if (last.toText().isBlank() || last.getTools().any { it.isPending }) return
        runCatching {
            val user = visible.lastOrNull { it.role == MessageRole.USER }
            roleMemoryRepository?.appendTurn(assistant.id, conversation.id, last.id,
                "USER: ${user?.toText().orEmpty().take(400)} | ASSISTANT: ${last.toText().take(700)}")
        }.onFailure { error ->
            if (error is CancellationException) throw error
            Logging.log(TAG, "Memory journal write failed: ${error.javaClass.simpleName}")
        }
        if (!allowExtraction || !assistant.autoExtractMemory) return
        val spaceId = when {
            groupRoleId != null -> GroupChat.memorySpaceId(conversation.id.toString(), groupRoleId)
            assistant.useGlobalMemory && roleMemoryRepository == null -> MemoryRepository.GLOBAL_MEMORY_ID
            else -> assistant.id.toString()
        }
        appScope.launch {
            runCatching {
                memoryExtractor.extractFromTurn(
                    spaceId = spaceId,
                    messages = visible.takeLast(MemoryExtractor.MAX_EXTRACT_WINDOW),
                    roleId = groupRoleId,
                    settings = settingsStore.settingsFlow.first(),
                    existingMemory = roleMemoryRepository?.read(assistant.id)?.content.orEmpty(),
                    onFact = roleMemoryRepository?.let { repository ->
                        { fact -> repository.remember(assistant.id, fact.content, fact.replaces) }
                    },
                )
            }.onFailure { if (it is CancellationException) throw it }
        }
    }

    // ---- 检查无效消息 ----

    private suspend fun checkInvalidMessages(conversationId: Uuid) {
        val conversation = getConversationFlow(conversationId).value
        var messagesNodes = conversation.messageNodes
        val tail = messagesNodes.lastOrNull()?.currentMessage
        // Crash between the result index and the conversation checkpoint: restore only matching
        // claims. Never infer permission to execute the unclaimed remainder of an old batch.
        if (conversation.groupConfig == null && tail != null && tail.getTools().any { !it.isExecuted }) {
            val branchId = conversation.currentMessages.lastOrNull { it.role == MessageRole.USER }?.id
            if (branchId != null && conversation.ownsTools(tail, branchId)) {
                val restored = withContext(Dispatchers.IO) {
                    journal(conversationId, conversation.assistantId).restore(branchId.toString(), tail.parts)
                }
                if (restored != null) {
                    val node = messagesNodes.last()
                    messagesNodes = messagesNodes.dropLast(1) + node.copy(messages = node.messages.toMutableList().apply {
                        set(node.selectIndex, tail.copy(parts = restored))
                    })
                }
            }
        }
        val partial = if (tail?.toolBranchId != null && tail.hasPartialCodingBatch() && conversation.groupConfig == null) {
            codingRunManager?.repository?.latestForBranch(conversationId.toString(), tail.toolBranchId.toString())
                ?.takeIf { conversation.selectsCodingTask(it.binding) && it.ownsPartialBatch(tail) }
        } else null
        check(getConversationFlow(conversationId).value == conversation) { "Conversation changed during recovery" }

        // 移除无效 tool (未执行的 Tool)
        var branch: Uuid? = null
        messagesNodes = messagesNodes.mapIndexed { _, node ->
            if (node.role == MessageRole.USER) branch = node.currentMessage.id
            if (conversation.groupConfig == null && !conversation.ownsTools(node.currentMessage, branch)) {
                return@mapIndexed node
            }
            // Check for Tool type with non-executed tools
            val hasPendingTools = node.currentMessage.getTools().any { !it.isExecuted }

            if (hasPendingTools) {
                if (partial != null && node.currentMessage.id == tail?.id) return@mapIndexed node
                // Keep messages that are ready to resume, such as approved/denied/answered tools.
                val hasResumableTool = node.currentMessage.getTools().any {
                    it.isPending || it.canResumeExecution
                }
                if (hasResumableTool) {
                    return@mapIndexed node
                }

                // If all tools are executed, it's valid
                val allToolsExecuted = node.currentMessage.getTools().all { it.isExecuted }
                if (allToolsExecuted && node.currentMessage.getTools().isNotEmpty()) {
                    return@mapIndexed node
                }

                // Remove messages that still have unresolved tool approvals.
                return@mapIndexed node.copy(
                    messages = node.messages.filter { it.id != node.currentMessage.id },
                    selectIndex = node.selectIndex - 1
                )
            }
            node
        }

        // 更新index
        messagesNodes = messagesNodes.map { node ->
            if (node.messages.isNotEmpty() && node.selectIndex !in node.messages.indices) {
                node.copy(selectIndex = 0)
            } else {
                node
            }
        }

        // 移除无效消息
        messagesNodes = messagesNodes.filter { it.messages.isNotEmpty() }

        updateConversation(conversationId, conversation.copy(messageNodes = messagesNodes))
    }

    private fun cancelToolByUser(tool: UIMessagePart.Tool): UIMessagePart.Tool {
        return tool.copy(
            output = listOf(
                UIMessagePart.Text(
                    """{"status":"cancelled","error":"Generation cancelled by user before tool execution completed."}"""
                )
            ),
            // P1-1：执行到一半被停止的工具，耗时算到取消为止
            finishedAt = tool.finishedAt ?: tool.startedAt?.let { kotlin.time.Clock.System.now() },
        )
    }

    private suspend fun finishInterruptedPendingTools(conversationId: Uuid) {
        val currentConversation = getConversationFlow(conversationId).value
        val updated = currentConversation.finishActiveTools(::cancelToolByUser)
        if (updated !== currentConversation) saveConversation(conversationId, updated)
    }

    // ---- 生成标题 ----

    /**
     * 按最近若干条消息生成会话标题。
     *
     * ⚠️ 契约要求「上下文过滤必须发生在 prompt 组装层」，所以这里**不能**直接送
     * `conversation.currentMessages`：`generateTitle` 除长按菜单外，还在**每一轮群聊结束时
     * 自动跑**（`handleMessageComplete` 的 `onSuccess` 末尾），于是群里跑完一轮，其他角色最近
     * 4 条发言就进了 TITLE 模型。口径见 [SummaryViewerScope]。
     *
     * 单聊路径逐字不变：[SummaryViewerScope.messages] 对非群聊原样返回 `currentMessages`，
     * 后面的 `takeLast(4)` 与拼装完全一致。
     */
    suspend fun generateTitle(
        conversationId: Uuid,
        conversation: Conversation,
        force: Boolean = false
    ) = withContext(Dispatchers.IO) {
        val shouldGenerate = when {
            force -> true
            conversation.title.isBlank() -> true
            else -> false
        }
        if (!shouldGenerate) return@withContext

        runCatching {
            val settings = settingsStore.settingsFlow.first()
            val model = runCatching { TaskRoutes.resolve(settings, ModelTaskType.TITLE) }.getOrNull()
                ?: return@runCatching
            val provider = model.findProvider(settings.providers) ?: return@runCatching

            val providerHandler = providerManager.getProviderByType(provider)
            val result = providerHandler.generateText(
                providerSetting = provider,
                messages = listOf(
                    UIMessage.user(
                        prompt = settings.titlePrompt.applyPlaceholders(
                            "locale" to Locale.getDefault().displayName,
                            "content" to SummaryViewerScope.messages(conversation)
                                .takeLast(4).joinToString("\n\n") { it.summaryAsText(maxLength = 500) })
                    ),
                ),
                params = backgroundTextGenerationParams(model, conversationId, settings.fastModelReasoningLevel),
            )

            // 生成完，conversation可能不是最新了，因此需要重新获取
            conversationRepo.getConversationById(conversation.id)?.let {
                saveConversation(
                    conversationId,
                    it.copy(title = result.message.toText().trim())
                )
            }
        }.onFailure {
            it.printStackTrace()
            addError(
                error = it,
                conversationId = conversationId,
                title = context.getString(R.string.error_title_generate_title),
                solution = ChatErrorSolution.CheckFastModelSettings,
            )
        }
    }

    // ---- 压缩对话历史 ----

    /**
     * 把较早的消息压成摘要，保留最近 [keepRecentMessages] 条。
     *
     * ⚠️ 契约要求过滤发生在 prompt 组装层。压缩送的是**全量** `currentMessages` 给 SUMMARY
     * 模型，而它在群聊上今天**不可从 UI 触发**（压缩对话框只在 `ChatPage.kt`，
     * `GroupChatPage.kt` 里 `compress` 出现 0 次），属潜伏漏洞；一旦 UI 接线就是真泄漏。
     * 所以这里与 [generateTitle] 接同一份过滤（[SummaryViewerScope]），不等 UI 接线。
     *
     * ⚠️ 被替换掉的是 `messagesToKeep`（压缩窗口以外的那些原样保留），而摘要文本只由
     * `messagesToCompress` 生成 —— 也就是说**过滤后的可见集合用于生成摘要**，落库时
     * `messagesToKeep` 仍来自完整 `currentMessages`。这是有意的：库存消息保持完整，
     * 不落第二套消息库（契约硬约束）。单聊路径逐字不变。
     */
    fun startContextCompression(
        conversationId: Uuid,
        additionalPrompt: String,
        targetTokens: Int,
        keepRecentMessages: Int,
    ): Result<Unit> = runCatching {
        val session = sessionManager.getOrCreate(conversationId)
        synchronized(session) {
            check(session.getJob() == null) { context.getString(R.string.chat_page_compress_blocked_generating) }
            val job = launchGenerationJob(conversationId) {
                session.processingStatus.value = context.getString(R.string.chat_page_compressing)
                try {
                    compressConversation(
                        conversationId, session.state.value, additionalPrompt, targetTokens, keepRecentMessages,
                    ).getOrThrow()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    addError(error, conversationId, title = context.getString(R.string.error_title_compress_conversation))
                } finally {
                    session.processingStatus.value = null
                }
            }
            session.setJob(job)
        }
    }

    suspend fun compressConversation(
        conversationId: Uuid,
        conversation: Conversation,
        additionalPrompt: String,
        targetTokens: Int,
        keepRecentMessages: Int = 32
    ): Result<Unit> = runCatching {
        requireActiveRoleConversation(conversation)
        val settings = settingsStore.settingsFlow.first()
        val model = TaskRoutes.resolve(settings, ModelTaskType.SUMMARY)
        val provider = model.findProvider(settings.providers)
            ?: throw IllegalStateException("Provider not found")

        val providerHandler = providerManager.getProviderByType(provider)

        val maxMessagesPerChunk = 256
        val allMessages = conversation.currentMessages

        // Split messages into those to compress and those to keep
        val messagesToCompress: List<UIMessage>
        val messagesToKeep: List<UIMessage>

        if (keepRecentMessages > 0 && allMessages.size > keepRecentMessages) {
            messagesToCompress = allMessages.dropLast(keepRecentMessages)
            messagesToKeep = allMessages.takeLast(keepRecentMessages)
        } else if (keepRecentMessages > 0) {
            // Not enough messages to compress while keeping recent ones
            throw IllegalStateException(context.getString(R.string.chat_page_compress_not_enough_messages))
        } else {
            messagesToCompress = allMessages
            messagesToKeep = emptyList()
        }

        /**
         * 真正**送进 SUMMARY 模型**的那一份：压缩窗口 ∩ viewer 可见集合。
         *
         * 切分与落库仍按完整 `allMessages` 走（`messagesToKeep` 原样保留），过滤只作用于发给
         * 模型的副本 —— 库存消息保持完整，不落第二套消息库。单聊下 [SummaryViewerScope.messages]
         * 原样返回 `currentMessages`，于是这里等于恒等映射，整条路径逐字不变。
         */
        val visibleMessageIds = SummaryViewerScope.messages(conversation)
            .mapTo(mutableSetOf()) { it.id }
        val compressScope = messagesToCompress.filter { it.id in visibleMessageIds }
        if (compressScope.isEmpty() && messagesToCompress.isNotEmpty()) {
            // viewer 在压缩窗口里一条都看不到：发空内容会让模型凭空编一段摘要，再拿它替换掉
            // 真实历史。宁可失败，也不让用户丢消息。
            throw IllegalStateException("No visible message to compress under the current group viewer scope")
        }

        // Flush durable facts before replacing the only full context with a summary.
        if (roleMemoryRepository != null) {
            val roleIds = conversation.groupConfig?.roles?.mapNotNull {
                runCatching { Uuid.parse(it.assistantId) }.getOrNull()
            }?.distinct() ?: listOf(conversation.assistantId)
            val compressedIds = messagesToCompress.mapTo(hashSetOf()) { it.id }
            for (roleId in roleIds) {
                val memoryRole = settings.getAssistantById(roleId)?.takeIf { it.enableMemory } ?: continue
                val visible = conversation.messagesVisibleToRole(roleId).filter { it.id in compressedIds }
                roleMemoryRepository.archiveBeforeCompression(roleId, conversationId, visible)
                for (window in visible.chunked(MemoryExtractor.MAX_EXTRACT_WINDOW)) {
                    memoryExtractor.extractFromTurn(
                        spaceId = roleId.toString(),
                        messages = window,
                        settings = settings,
                        existingMemory = roleMemoryRepository.read(memoryRole.id).content,
                        onFact = { roleMemoryRepository.remember(memoryRole.id, it.content, it.replaces) },
                    )
                }
            }
        }

        fun splitMessages(messages: List<UIMessage>): List<List<UIMessage>> {
            if (messages.size <= maxMessagesPerChunk) return listOf(messages)
            val mid = messages.size / 2
            val left = splitMessages(messages.subList(0, mid))
            val right = splitMessages(messages.subList(mid, messages.size))
            return left + right
        }

        suspend fun compressMessages(messages: List<UIMessage>): String {
            val contentToCompress = messages.joinToString("\n\n") { it.summaryAsText(maxLength = 2000) }
            val prompt = settings.compressPrompt.applyPlaceholders(
                "content" to contentToCompress,
                "target_tokens" to targetTokens.toString(),
                "additional_context" to if (additionalPrompt.isNotBlank()) {
                    "Additional instructions from user: $additionalPrompt"
                } else "",
                "locale" to Locale.getDefault().displayName
            )

            return withTimeoutOrNull(10 * 60_000L) {
                providerHandler.streamText(
                    providerSetting = provider,
                    messages = listOf(UIMessage.user(prompt)),
                    params = backgroundTextGenerationParams(model, conversationId),
                ).completeSummary(model)
            } ?: throw java.io.IOException(context.getString(R.string.chat_page_compress_incomplete))
        }

        val compressedSummaries = coroutineScope {
            splitMessages(compressScope)
                .map { chunk -> async { compressMessages(chunk) } }
                .awaitAll()
        }

        val codingBranchId = if (conversation.groupConfig == null && codingRunManager != null) {
            val originalUser = allMessages.lastOrNull { it.role == MessageRole.USER }?.id?.toString()
            val run = originalUser?.let {
                codingRunManager.repository.latestForBranch(conversationId.toString(), it)
            }
            run?.binding?.branchId?.let { Uuid.parse(it) }
                ?.takeIf { id -> messagesToKeep.none { it.id == id } }
        } else null

        // Create new conversation with compressed history as multiple user messages + kept messages
        val newMessageNodes = buildList {
            compressedSummaries.forEachIndexed { index, summary ->
                val message = UIMessage.user(summary).copy(isSynthetic = codingBranchId != null)
                add(
                    (if (codingBranchId != null && index == compressedSummaries.lastIndex) {
                        message.copy(id = codingBranchId)
                    } else message).toMessageNode()
                )
            }
            addAll(messagesToKeep.map { it.toMessageNode() })
        }
        val newConversation = conversation.copy(
            messageNodes = newMessageNodes,
            chatSuggestions = emptyList(),
        )

        saveConversation(conversationId, newConversation)
    }

    // ---- 对话状态更新 ----

    private fun updateConversation(conversationId: Uuid, conversation: Conversation) {
        if (conversation.id != conversationId) return
        val session = sessionManager.getOrCreate(conversationId)
        checkFilesDelete(conversation, session.state.value)
        session.updateConversation(conversation)
    }

    fun updateConversationState(conversationId: Uuid, update: (Conversation) -> Conversation) {
        val current = getConversationFlow(conversationId).value
        updateConversation(conversationId, update(current))
    }

    private suspend fun updateConversationMetadata(
        conversationId: Uuid,
        update: (Conversation) -> Conversation,
        persist: suspend (Conversation) -> Unit,
    ) {
        sessionManager.withSession(conversationId) { session ->
            session.initialize {
                loadConversation(conversationId)
                    ?: throw NotFoundException("Conversation not found")
            }
            session.updateMetadata(update, persist)
        }
    }

    suspend fun toggleConversationPinned(conversationId: Uuid) {
        updateConversationMetadata(
            conversationId = conversationId,
            update = { it.copy(isPinned = !it.isPinned) },
            persist = { conversationRepo.updatePinStatus(conversationId, it.isPinned) },
        )
    }

    suspend fun moveConversationToAssistant(conversationId: Uuid, assistantId: Uuid) {
        updateConversationMetadata(
            conversationId = conversationId,
            // 文件夹属于助手，移动后清除原助手的文件夹归属。
            update = { it.copy(assistantId = assistantId, folderId = null) },
            persist = { conversationRepo.updateConversationAssistant(conversationId, it.assistantId) },
        )
    }

    /**
     * 移动会话到文件夹（folderId 为 null 表示移出到未归类）。
     *
     * 若该会话当前有活跃 session（正在查看或后台生成），先同步内存态再落库：
     * 否则仅改数据库 folder_id，而内存里那份 Conversation 仍是旧 folderId，
     * 后续任意 saveConversation(id, state.value) 会用整对象把 folder_id 覆盖回旧值，导致移动丢失。
     * 先改内存可确保这段窗口内的整对象保存也带上新 folderId。
     */
    suspend fun moveConversationToFolder(conversationId: Uuid, folderId: Uuid?) {
        if (sessionManager.get(conversationId) != null) {
            updateConversationState(conversationId) { it.copy(folderId = folderId) }
        }
        conversationRepo.updateConversationFolderId(conversationId, folderId)
    }

    /**
     * 文件夹内是否存在正在生成回复的会话。
     * 仅活跃 session 可能在生成；内存态 folderId 为权威（移动会先同步内存态）。
     */
    fun hasGeneratingConversationInFolder(folderId: Uuid): Boolean {
        return sessionManager.snapshot().any { it.isGenerating && it.state.value.folderId == folderId }
    }

    /**
     * 删除文件夹（folder_id 归属会被清空，会话本身保留）。
     *
     * 先把内存中归属该文件夹的活跃 session folderId 置空，再删库：
     * 否则 clearFolder 只改了数据库，而活跃 session 内存态仍指向该文件夹，
     * 后续整对象保存会写回一个已被删除的 folder_id，导致会话在列表中悬空。
     */
    suspend fun deleteFolder(folderId: Uuid) {
        sessionManager.snapshot()
            .filter { it.state.value.folderId == folderId }
            .forEach { updateConversationState(it.id) { c -> c.copy(folderId = null) } }
        folderRepository.deleteFolder(folderId)
    }

    private fun checkFilesDelete(newConversation: Conversation, oldConversation: Conversation) {
        val session = sessionManager.get(newConversation.id)
        val queuedFiles = (session?.messageQueue?.state?.value?.messages.orEmpty() +
                listOfNotNull(session?.submittingMessage))
            .flatMap { it.parts }.localFileUrls().map { it.toUri() }
        val newFiles = newConversation.files + queuedFiles
        val oldFiles = oldConversation.files
        val deletedFiles = oldFiles.filter { file ->
            newFiles.none { it == file }
        }
        if (deletedFiles.isNotEmpty()) {
            filesManager.deleteChatFiles(deletedFiles)
            Log.w(TAG, "checkFilesDelete: $deletedFiles")
        }
    }

    suspend fun saveConversation(conversationId: Uuid, conversation: Conversation) {
        val exists = conversationRepo.existsConversationById(conversation.id)
        if (!exists && conversation.title.isBlank() && conversation.messageNodes.isEmpty()) {
            return // 新会话且为空时不保存
        }

        // MSG-1（对齐上游 4a7a39c47）：落库前给还没有模型名快照的消息补一份，
        // 模型以后被删也还能显示"由谁生成"。旧消息在会话下次保存时自动补齐。
        val updatedConversation = conversation.fillModelSnapshots(settingsStore.settingsFlow.value)
        updateConversation(conversationId, updatedConversation)

        if (!exists) {
            conversationRepo.insertConversation(updatedConversation)
        } else {
            conversationRepo.updateConversation(updatedConversation)
        }

        // 删除消息或切换分支也可能解除工具审批阻塞，保存成功后重新检查队列。
        // 调度器仍会检查当前生成任务、待审批工具、暂停状态及编辑占位。
        dispatchNextQueuedMessage(conversationId)
    }

    // ---- 翻译消息 ----

    fun translateMessage(
        conversationId: Uuid,
        message: UIMessage,
        targetLanguage: Locale
    ) {
        appScope.launch(Dispatchers.IO) {
            try {
                if (getConversationFlow(conversationId).value.isArchivedGroupConversation()) {
                    addError(IllegalStateException(LEGACY_GROUP_ARCHIVE_MESSAGE), conversationId)
                    return@launch
                }
                val settings = settingsStore.settingsFlow.first()

                val messageText = message.parts.filterIsInstance<UIMessagePart.Text>()
                    .joinToString("\n\n") { it.text }
                    .trim()

                if (messageText.isBlank()) return@launch

                // Set loading state for translation
                val loadingText = context.getString(R.string.translating)
                updateTranslationField(conversationId, message.id, loadingText)

                translationHandler.translateText(
                    settings = settings,
                    sourceText = messageText,
                    targetLanguage = targetLanguage
                ) { translatedText ->
                    // Update translation field in real-time
                    updateTranslationField(conversationId, message.id, translatedText)
                }.collect { /* Final translation already handled in onStreamUpdate */ }

                // Save the conversation after translation is complete
                saveConversation(conversationId, getConversationFlow(conversationId).value)
            } catch (e: Exception) {
                // Clear translation field on error
                clearTranslationField(conversationId, message.id)
                addError(e, conversationId, title = context.getString(R.string.error_title_translate_message))
            }
        }
    }

    private fun updateTranslationField(
        conversationId: Uuid,
        messageId: Uuid,
        translationText: String
    ) {
        val currentConversation = getConversationFlow(conversationId).value
        val updatedNodes = currentConversation.messageNodes.map { node ->
            if (node.messages.any { it.id == messageId }) {
                val updatedMessages = node.messages.map { msg ->
                    if (msg.id == messageId) {
                        msg.copy(translation = translationText)
                    } else {
                        msg
                    }
                }
                node.copy(messages = updatedMessages)
            } else {
                node
            }
        }

        updateConversation(conversationId, currentConversation.copy(messageNodes = updatedNodes))
    }

    // ---- 消息操作 ----

    suspend fun editMessage(
        conversationId: Uuid,
        messageId: Uuid,
        parts: List<UIMessagePart>
    ) {
        if (parts.isEmptyInputMessage()) return

        val currentConversation = getConversationFlow(conversationId).value
        requireActiveRoleConversation(currentConversation)
        val settings = settingsStore.settingsFlow.first()
        val assistant = settings.getAssistantById(currentConversation.assistantId)
            ?: settings.getCurrentAssistant()
        val processedParts = preprocessUserInputParts(parts, assistant)
        var edited = false

        val updatedNodes = currentConversation.messageNodes.map { node ->
            if (!node.messages.any { it.id == messageId }) {
                return@map node
            }
            edited = true

            // 编辑的是原消息的内容，来源仍是生成它的模型：新版本继承 modelId 与模型名快照
            val original = node.messages.first { it.id == messageId }
            val newMessage = UIMessage(
                role = node.role,
                parts = processedParts,
                modelId = original.modelId,
            )
            val inherited = node.snapshotFor(original.id)
            node.copy(
                messages = node.messages + newMessage,
                selectIndex = node.messages.size,
                modelSnapshots = if (inherited == null) {
                    node.modelSnapshots
                } else {
                    node.modelSnapshots + (newMessage.id.toString() to inherited)
                },
            )
        }

        if (!edited) return

        saveConversation(conversationId, currentConversation.copy(messageNodes = updatedNodes))
    }

    private val forkMutex = Mutex()

    suspend fun forkConversationAtMessage(
        conversationId: Uuid,
        messageId: Uuid
    ): Conversation {
        val currentConversation = getConversationFlow(conversationId).value
        requireActiveRoleConversation(currentConversation)
        val targetNodeIndex = currentConversation.messageNodes.indexOfFirst { node ->
            node.messages.any { it.id == messageId }
        }
        if (targetNodeIndex == -1) {
            throw NotFoundException("Message not found")
        }
        return saveFork(currentConversation, currentConversation.messageNodes.take(targetNodeIndex + 1))
    }

    suspend fun duplicateConversation(conversationId: Uuid): Conversation {
        val session = sessionManager.get(conversationId)
        require(session?.generationJob?.value == null && session?.processingStatus?.value == null) { "对话正在处理，请稍后复制" }
        val source = session?.state?.value?.takeIf { it.messageNodes.isNotEmpty() }
            ?: conversationRepo.getConversationById(conversationId)
            ?: throw NotFoundException("Conversation not found")
        requireActiveRoleConversation(source)
        require(source.messageNodes.isNotEmpty()) { "没有可复制的消息" }
        return saveFork(source, source.messageNodes)
    }

    private suspend fun saveFork(source: Conversation, nodes: List<MessageNode>): Conversation = withContext(Dispatchers.IO) {
        forkMutex.withLock {
            val existingTitles = conversationRepo.getConversationsOfAssistant(source.assistantId).first()
                .mapTo(mutableSetOf()) { it.title }
            val copiedNodes = forkMessageNodes(nodes) { part -> part.copyWithForkedFileUrl() }
            val fork = createForkConversation(source, copiedNodes, existingTitles)
            saveConversation(fork.id, fork)
            fork
        }
    }

    suspend fun selectMessageNode(
        conversationId: Uuid,
        nodeId: Uuid,
        selectIndex: Int
    ) {
        val currentConversation = getConversationFlow(conversationId).value
        requireActiveRoleConversation(currentConversation)
        val targetNode = currentConversation.messageNodes.firstOrNull { it.id == nodeId }
            ?: throw NotFoundException("Message node not found")

        if (selectIndex !in targetNode.messages.indices) {
            throw BadRequestException("Invalid selectIndex")
        }

        if (targetNode.selectIndex == selectIndex) {
            return
        }

        val updatedNodes = currentConversation.messageNodes.map { node ->
            if (node.id == nodeId) {
                node.copy(selectIndex = selectIndex)
            } else {
                node
            }
        }

        saveConversation(conversationId, currentConversation.copy(messageNodes = updatedNodes))
    }

    suspend fun deleteMessage(
        conversationId: Uuid,
        messageId: Uuid,
        failIfMissing: Boolean = true,
    ) {
        val currentConversation = getConversationFlow(conversationId).value
        requireActiveRoleConversation(currentConversation)
        val updatedConversation = buildConversationAfterMessageDelete(currentConversation, messageId)

        if (updatedConversation == null) {
            if (failIfMissing) {
                throw NotFoundException("Message not found")
            }
            return
        }

        saveConversation(conversationId, updatedConversation)
    }

    suspend fun deleteMessage(
        conversationId: Uuid,
        message: UIMessage,
    ) {
        deleteMessage(conversationId, message.id, failIfMissing = false)
    }

    private fun buildConversationAfterMessageDelete(
        conversation: Conversation,
        messageId: Uuid,
    ): Conversation? {
        val targetNodeIndex = conversation.messageNodes.indexOfFirst { node ->
            node.messages.any { it.id == messageId }
        }
        if (targetNodeIndex == -1) {
            return null
        }

        val updatedNodes = conversation.messageNodes.mapIndexedNotNull { index, node ->
            if (index != targetNodeIndex) {
                return@mapIndexedNotNull node
            }

            val nextMessages = node.messages.filterNot { it.id == messageId }
            if (nextMessages.isEmpty()) {
                return@mapIndexedNotNull null
            }

            val nextSelectIndex = node.selectIndex.coerceAtMost(nextMessages.lastIndex)
            node.copy(
                messages = nextMessages,
                selectIndex = nextSelectIndex,
            )
        }

        return conversation.copy(messageNodes = updatedNodes)
    }

    private fun UIMessagePart.copyWithForkedFileUrl(): UIMessagePart {
        fun copyLocalFileIfNeeded(url: String): String {
            if (!url.startsWith("file:")) return url
            val copied = filesManager.createChatFilesByContents(listOf(url.toUri())).firstOrNull()
            return copied?.toString() ?: url
        }

        return when (this) {
            is UIMessagePart.Image -> copy(url = copyLocalFileIfNeeded(url))
            is UIMessagePart.Document -> copy(url = copyLocalFileIfNeeded(url))
            is UIMessagePart.Video -> copy(url = copyLocalFileIfNeeded(url))
            is UIMessagePart.Audio -> copy(url = copyLocalFileIfNeeded(url))
            is UIMessagePart.Tool -> copy(output = output.map { it.copyWithForkedFileUrl() })
            else -> this
        }
    }

    fun clearTranslationField(conversationId: Uuid, messageId: Uuid) {
        val currentConversation = getConversationFlow(conversationId).value
        val updatedNodes = currentConversation.messageNodes.map { node ->
            if (node.messages.any { it.id == messageId }) {
                val updatedMessages = node.messages.map { msg ->
                    if (msg.id == messageId) {
                        msg.copy(translation = null)
                    } else {
                        msg
                    }
                }
                node.copy(messages = updatedMessages)
            } else {
                node
            }
        }

        updateConversation(conversationId, currentConversation.copy(messageNodes = updatedNodes))
    }

    /**
     * 轮次准入：**落库成功之后**才可能返回 [GroupTurnEntry.Speak]，也就是「run token 必须持久化
     * 后才可执行」（契约硬约束）。
     *
     * 返回 [GroupTurnEntry.Idle] 表示这一轮**不允许**再发起模型调用（已完成 / 并发被拒 /
     * 预算已停 / 全员已提交 / 触发消息不是用户消息）：调用方必须放弃生成，绝不能退化成
     * 「不过滤的普通生成」，否则当前视角会收到别人的发言。
     */
    private suspend fun takeGroupTurn(
        conversation: Conversation,
        config: GroupConfig,
    ): GroupTurnEntry {
        val conversationId = conversation.id
        val key = conversationId.toString()
        // 触发消息固定为最后一条 USER 消息，所以整轮期间 roundId 稳定，重试必然落回同一轮。
        val plan = GroupTurnCoordinator.roundPlanFor(config, conversation.currentMessages)
            ?: return GroupTurnEntry.Idle

        // 平票裁决（TIE_CHAIR）是同一轮里的额外一步：run token 已在库，不必再 claim。
        val inFlight = groupRunsInFlight[conversationId]
        inFlight?.forcedStep?.let { forced ->
            val running = groupRunDAO.findByRound(key, plan.roundId)
            if (running != null &&
                running.runToken == inFlight.runToken &&
                !GroupRunEntity.isTerminal(running.status)
            ) {
                groupRunsInFlight[conversationId] = InFlightGroupRun(runToken = inFlight.runToken)
                return GroupTurnEntry.Speak(forced, inFlight.runToken)
            }
            groupRunsInFlight.remove(conversationId)
        }

        var existing = groupRunDAO.findByRound(key, plan.roundId)?.let(GroupTurnCoordinator::fromEntity)
        if (existing != null &&
            !roundOutputPresent(conversation.currentMessages, plan.roundId, existing.committedRoleIds)
        ) {
            // 运行日志说这一轮跑过，但会话里已经没有这些角色的产出（用户删除/切分支/重新生成）：
            // committed 集合已失效，删掉这行按新轮次重跑，否则会留下「跳过了一个谁都没发言的角色」的空洞。
            groupRunDAO.deleteByRound(key, plan.roundId)
            existing = null
        }

        val active = groupRunsInFlight[conversationId]?.runToken
        val claim = GroupTurnCoordinator.claimRound(
            conversationId = key,
            plan = plan,
            tokenLimit = config.tokenBudgetPerRound,
            existing = existing,
            // 只有「本进程正在驱动这一轮」才允许当续跑，重复触发无法伪装成续跑。
            expectedRunToken = active?.takeIf { it == existing?.runToken },
            activeRunToken = active,
            newRunToken = Uuid.random().toString(),
            now = System.currentTimeMillis(),
        )
        val state = when (claim) {
            is GroupTurnCoordinator.Claim.Acquired -> {
                if (!persistClaim(claim.state, claim.freshRow)) {
                    // 并发抢占失败（主键冲突）：库里已有别的实例的运行日志，本进程不得驱动这一轮。
                    return GroupTurnEntry.Idle
                }
                claim.state
            }

            is GroupTurnCoordinator.Claim.Continued -> {
                persistRoundState(claim.state)
                claim.state
            }

            is GroupTurnCoordinator.Claim.Rejected -> {
                claim.state?.let { persistRoundState(it) }
                Logging.log(TAG, "group round rejected: ${claim.code} round=${plan.roundId}")
                return GroupTurnEntry.Idle
            }
        }

        val pending = GroupChat.pendingSpeakers(plan.plan, state.committedRoleIds.toSet())
        if (pending.isEmpty()) {
            // 全员已提交（典型：全员发言后带着待审批工具重新进入）：本轮已跑完，不重复发言。
            persistRoundState(GroupTurnCoordinator.completeRound(state, System.currentTimeMillis()))
            groupRunsInFlight.remove(conversationId)
            return GroupTurnEntry.Idle
        }
        // 续跑时先按本轮累计判定：预算已用尽就别浪费一次模型调用，直接把剩余角色记为未运行。
        val stop = GroupChat.budgetDecision(
            spent = state.spentTokens,
            limit = state.tokenLimit,
            remainingRoleIds = pending.map { it.role.id },
        )
        if (stop is RoundBudget.Stop) {
            persistRoundState(
                state.copy(
                    status = GroupRunEntity.STATUS_BUDGET_STOPPED,
                    reason = stop.reason,
                    skippedRoleIds = stop.skippedRoleIds,
                    spentTokens = stop.spent,
                    tokenLimit = stop.limit,
                    endedAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis(),
                )
            )
            groupRunsInFlight.remove(conversationId)
            return GroupTurnEntry.Idle
        }
        groupRunsInFlight[conversationId] = InFlightGroupRun(runToken = state.runToken)
        return GroupTurnEntry.Speak(pending.first(), state.runToken)
    }

    /**
     * 抢占落库。`freshRow` 走 `insert`（主键冲突抛 `SQLiteConstraintException`），
     * **catch 必须在事务外**——所以这里直接调 `insert`，不走 `upsertRun`。
     */
    private suspend fun persistClaim(
        state: GroupTurnCoordinator.RoundState,
        freshRow: Boolean,
    ): Boolean {
        if (freshRow) {
            return try {
                groupRunDAO.insert(GroupTurnCoordinator.toEntity(state))
                true
            } catch (e: SQLiteException) {
                Log.w(TAG, "group round already claimed: ${state.roundId}", e)
                false
            }
        }
        groupRunDAO.updateStatus(
            conversationId = state.conversationId,
            roundId = state.roundId,
            status = state.status,
            errorMessage = state.errorMessage,
            updatedAt = state.updatedAt,
        )
        persistRoundState(state)
        return true
    }

    /** 运行日志落库：已用/上限/未运行角色/原因始终写，`ended_at` 只在终态写。 */
    private suspend fun persistRoundState(state: GroupTurnCoordinator.RoundState) {
        val key = state.conversationId
        val now = state.updatedAt
        groupRunDAO.updateBudget(
            conversationId = key,
            roundId = state.roundId,
            spent = state.spentTokens,
            tokenLimit = state.tokenLimit,
            skippedRoleIds = state.skippedRoleIds,
            reason = state.reason,
            status = state.status,
            updatedAt = now,
        )
        groupRunDAO.updateCommittedRoles(key, state.roundId, state.committedRoleIds, now)
        if (GroupRunEntity.isTerminal(state.status)) {
            groupRunDAO.finish(
                conversationId = key,
                roundId = state.roundId,
                status = state.status,
                endedAt = state.endedAt ?: now,
                errorMessage = state.errorMessage,
                updatedAt = now,
            )
        }
    }

    /**
     * 一次发言成功后的提交：给产出打上 `role_id` / `round_id` / `turn_kind`，把角色追加进
     * `committed_role_ids`，再按 **prompt + completion** 累加本轮已用并判停。
     *
     * ⚠️ **归属判定必须排在任何副作用之前。** 盖戳（[stampGroupTurn] 会
     * `saveConversation`）是一次不可逆的写，而 `plan` 是 `onSuccess` 里**当场现算**的：
     * 用户取消一轮、或用户发新消息把上一轮判死之后，仍在飞的旧 job 跑完时，
     * 触发消息已经变了，现算出来的 `plan.roundId` 属于**新轮**。
     * 原实现是「先盖戳 → 再 `findByRound`」，于是旧产出先被写进新轮，再由
     * `findByRound` 为空 return null 收场 —— 那是巧合式的安全（而且只在「新轮还没被
     * 抢占」那一个窗口里成立；新轮一旦被抢占，`findByRound` 返回的是**新轮自己**那一行，
     * `advance` 就会把上一轮的角色追加进新轮的 `committed_role_ids`）。
     * 现在改成：先按 run token 判归属（[GroupTurnCoordinator.checkCommitAdmission]），
     * 不属于本轮就返回 [GroupTurnCoordinator.Advance.Halted]，**一个副作用都不做**。
     *
     * 生死判定在 [GroupTurnCoordinator.advance] 里（终态 state 不推进）；这里只管归属。
     *
     * [runToken] 是本次生成在 [takeGroupTurn] 里拿到的令牌；传 null（理论上不可达：
     * `step` 非空即蕴含 `GroupTurnEntry.Speak`）时内核按「血缘不明」拒收。
     */
    private suspend fun commitGroupTurn(
        conversationId: Uuid,
        step: SpeakerStep,
        runToken: String?,
        plan: RoundPlan,
        config: GroupConfig,
    ): GroupTurnCoordinator.Advance? {
        val key = conversationId.toString()
        val admission = GroupTurnCoordinator.checkCommitAdmission(
            jobRunToken = runToken,
            row = groupRunDAO.findByRound(key, plan.roundId)?.let(GroupTurnCoordinator::fromEntity),
            stampRoundId = plan.roundId,
        )
        if (admission is GroupTurnCoordinator.CommitAdmission.Denied) {
            return GroupTurnCoordinator.Advance.Halted(admission.row, admission.detail)
        }
        val committedTo = (admission as GroupTurnCoordinator.CommitAdmission.Admitted).row
        val produced = stampGroupTurn(conversationId, step, plan.roundId)
        if (produced == null) {
            // 一个 token 都没产出（空助手消息已被丢弃）：不算提交，本轮按失败收尾，
            // 下次触发同一 round_id 时这个角色还会被轮到。
            failGroupTurn(conversationId, step, runToken, "本轮没有产出内容", timedOut = false)
            return null
        }
        val advance = GroupTurnCoordinator.advance(
            state = committedTo,
            finishedRoleId = step.role.id,
            usage = GroupTurnCoordinator.usageOf(produced) ?: (0 to 0),
            plan = plan,
            tokenLimit = config.tokenBudgetPerRound,
            now = System.currentTimeMillis(),
        )
        val advanced = when (advance) {
            is GroupTurnCoordinator.Advance.More -> advance.state
            is GroupTurnCoordinator.Advance.BudgetStopped -> advance.state
            is GroupTurnCoordinator.Advance.Finished -> advance.state
            // 轮次已是终态：不落库，把「不推进」原样交回调用方。
            is GroupTurnCoordinator.Advance.Halted -> return advance
        }
        persistRoundState(advanced)
        return advance
    }

    /** 给本次产出的助手消息盖上群聊三元组；找不到未署名助手消息时返回 null。 */
    private suspend fun stampGroupTurn(
        conversationId: Uuid,
        step: SpeakerStep,
        roundId: String,
    ): UIMessage? {
        val conversation = getConversationFlow(conversationId).value
        val nodes = conversation.messageNodes
        var nodeIndex = -1
        var messageIndex = -1
        loop@ for (i in nodes.indices.reversed()) {
            val messages = nodes[i].messages
            for (j in messages.indices.reversed()) {
                val message = messages[j]
                if (message.role == MessageRole.ASSISTANT &&
                    message.roleId == null &&
                    message.roundId == null
                ) {
                    nodeIndex = i
                    messageIndex = j
                    break@loop
                }
            }
        }
        if (nodeIndex < 0) return null
        val node = nodes[nodeIndex]
        val stamped = node.messages[messageIndex].copy(
            roleId = step.role.id,
            roundId = roundId,
            turnKind = GroupTurnCoordinator.turnKindOf(step),
        )
        val newNodes = nodes.toMutableList()
        newNodes[nodeIndex] = node.copy(
            messages = node.messages.toMutableList().also { it[messageIndex] = stamped },
        )
        saveConversation(conversationId, conversation.copy(messageNodes = newNodes))
        return stamped
    }

    /** 全员发言完成后的收尾：pipeline/roundtable 直接完成，vote 计票。 */
    private suspend fun completeGroupRound(
        conversationId: Uuid,
        config: GroupConfig,
        plan: RoundPlan,
        state: GroupTurnCoordinator.RoundState,
    ) {
        val now = System.currentTimeMillis()
        if (config.mode != GroupChat.MODE_VOTE) {
            persistRoundState(GroupTurnCoordinator.completeRound(state, now))
            groupRunsInFlight.remove(conversationId)
            return
        }
        val conversation = getConversationFlow(conversationId).value
        val roundMessages = GroupTurnCoordinator.roundMessages(conversation.currentMessages)
        val chairRoleId = GroupTurnCoordinator.chairRoleIdOf(config)
        val resolution = GroupTurnCoordinator.resolveVote(
            state = state,
            config = config,
            plan = plan,
            roundMessages = roundMessages,
            // 议长裁决过就只数它自己那一票，保证收敛，不会二次平票。
            chairAlreadyDecided = chairRoleId != null &&
                GroupTurnCoordinator.chairAlreadyDecided(roundMessages, chairRoleId),
            now = now,
        )
        when (resolution) {
            is GroupTurnCoordinator.VoteResolution.Decided -> {
                appendGroupMessages(conversationId, listOf(resolution.summary))
                persistRoundState(resolution.state)
                dropTieBreakScaffolding(conversationId)
                groupRunsInFlight.remove(conversationId)
            }

            is GroupTurnCoordinator.VoteResolution.NeedsChairTieBreak -> {
                // TIE_CHAIR：裁决指令挂进本轮，议长以 chairRound 视角（看得见全部票）再跑一轮。
                appendGroupMessages(conversationId, listOf(resolution.instruction))
                groupRunsInFlight[conversationId] = InFlightGroupRun(
                    runToken = state.runToken,
                    forcedStep = SpeakerStep(
                        role = config.roles.first { it.id == resolution.chairRoleId },
                        chairRound = true,
                    ),
                )
                handleMessageComplete(conversationId)
            }

            is GroupTurnCoordinator.VoteResolution.Undecided -> {
                // 只有 Decided 才写摘要；未决只留错误节点 + 运行日志，不伪造结论。
                appendGroupMessages(conversationId, listOf(voteFailureNode(plan.roundId, resolution.detail)))
                persistRoundState(resolution.state)
                dropTieBreakScaffolding(conversationId)
                groupRunsInFlight.remove(conversationId)
            }
        }
    }

    /**
     * 单角色失败 / 超时：写一条 `turn_kind = error` 的节点（**只记错误，不伪造助手回复正文**），
     * 运行日志落 FAILED/TIMEOUT；已完成角色留在 `committed_role_ids` 里，所以轮次仍可续跑。
     *
     * ⚠️ **归属与生死判定必须排在任何副作用之前。** 本函数里的 `plan` 与
     * [commitGroupTurn] 拿到的一样是**当场现算**的（[GroupTurnCoordinator.roundPlanFor] 取最后一条
     * USER 消息）：用户发新消息把上一轮判死之后（[abandonDanglingGroupRuns] 不取消任何 job），
     * 残留的旧生成任务超时或报错时仍会走到这里，而现算出来的 `plan.roundId` 属于**新轮**。
     * 往下就是四个不可逆动作：写错误节点（`roundId` 取的是现算 plan 的轮次）、
     * 落运行日志终态（把那一轮写成 FAILED/TIMEOUT）、回收平票脚手架（**全会话范围**地删
     * `turn_kind = chair` 的 SYSTEM 指令）、清进程内镜像（同会话里那一份可能是**新轮**的令牌）。
     * 所以现在先判归属与生死（[GroupTurnCoordinator.checkFailureAdmission]，与提交路共用身份判据），
     * 不属于本轮、或那一轮已经终态就返回，**一个副作用都不做**。
     *
     * [runToken] 是本次生成在 [takeGroupTurn] 里拿到的令牌（与提交路同一个来源）；传 null
     * （理论上不可达：`step` 非空即蕴含 `GroupTurnEntry.Speak`）时内核按「血缘不明」拒收。
     *
     * 回收平票脚手架与 [completeGroupRound] 同序、且**不可省**：本函数也是一条轮次终态出口
     * （落终态 + 清进程内镜像，之后再没有代码路径会为这一轮调 [completeGroupRound]）。
     * 议长裁决那一轮失败时指令已经挂进会话了，不回收它就永久留着 ——
     * 它是 `role = SYSTEM` + `isSynthetic`，`GroupChat.visibleMessages` 对 SYSTEM / 合成消息
     * 一律放行，于是之后每一轮的所有角色都会读到那段「本轮投票出现平票，由你裁决」。
     */
    private suspend fun failGroupTurn(
        conversationId: Uuid,
        step: SpeakerStep?,
        runToken: String?,
        detail: String,
        timedOut: Boolean,
    ) {
        val conversation = getConversationFlow(conversationId).value
        val config = conversation.groupConfig ?: return
        val plan = GroupTurnCoordinator.roundPlanFor(config, conversation.currentMessages) ?: return
        val failedRoleId = step?.role?.id ?: return
        val admission = GroupTurnCoordinator.checkFailureAdmission(
            jobRunToken = runToken,
            row = groupRunDAO.findByRound(conversationId.toString(), plan.roundId)
                ?.let(GroupTurnCoordinator::fromEntity),
            targetRoundId = plan.roundId,
        )
        if (admission is GroupTurnCoordinator.CommitAdmission.Denied) {
            // 判死之后残留的旧 job：这一轮的账已经被判死那条路径结清了，落到下面就是往
            // （可能）新轮里塞一条错误节点、把（可能）新轮写成 FAILED/TIMEOUT、删掉
            // （可能）新轮的平票指令、并抹掉同会话正在跑的新一轮的进程内镜像。
            // 只留运行日志，**不碰 groupRunsInFlight** —— 那里面装的可能是新轮的令牌。
            Logging.log(TAG, "group turn failure ignored: ${admission.detail}")
            return
        }
        val state = (admission as GroupTurnCoordinator.CommitAdmission.Admitted).row
        val remaining = GroupChat.pendingSpeakers(plan.plan, state.committedRoleIds.toSet())
            .map { it.role.id }
            .filter { it != failedRoleId }
        val now = System.currentTimeMillis()
        val failed = if (timedOut) {
            GroupTurnCoordinator.timeoutRound(state, detail, now)
        } else {
            GroupTurnCoordinator.fail(state, failedRoleId, remaining, detail, now)
        }
        appendGroupMessages(
            conversationId,
            listOf(GroupTurnCoordinator.errorNode(state, config, failedRoleId, detail)),
        )
        persistRoundState(failed)
        dropTieBreakScaffolding(conversationId)
        groupRunsInFlight.remove(conversationId)
    }

    /**
     * 只在进程内镜像装的**确实是本次生成那一轮**时才清它。
     *
     * [ConcurrentHashMap.remove] 的两参重载是原子的「值相等才删」，正好把「无条件清」
     * 换成「按令牌清」：
     * - 镜像装的是本轮令牌 → 删掉，既有兜底行为逐字不变（`produced == null` 时
     *   `failGroupTurn` 提前 return 的那些形状仍然清得掉）。
     * - 镜像装的是同会话**新轮**的令牌 → 不删。新轮于是仍能 `cancelActiveGroupRun`
     *   （它第一行就是 `remove(conversationId)?.runToken ?: return`），也仍能在
     *   `takeGroupTurn` 里拿到 `activeRunToken` / `expectedRunToken` 续跑。
     *
     * 令牌传 null（理论上不可达：`step != null` 即蕴含 `GroupTurnEntry.Speak`，其 `runToken`
     * 非空）时**不清** —— 血缘不明就分不清镜像是谁的，按契约宁可不删：新轮被误伤会整轮卡死，
     * 而留下一个陈旧镜像只是让 `takeGroupTurn` 的 `expectedRunToken` 失配一次
     * （claim 会按新轮照常抢占，行为与单测 `resuming …` 一致）。
     */
    private fun clearGroupRunMirrorIfMine(conversationId: Uuid, runToken: String?) {
        val mine = runToken ?: return
        groupRunsInFlight.remove(conversationId, InFlightGroupRun(runToken = mine))
    }

    /**
     * 用户取消：只把运行日志写成 CANCELLED，不写任何未生成的消息。
     *
     * 回收平票脚手架与 [failGroupTurn] 同序、且**不可省**：本函数也是一条轮次终态出口。
     * [stopGeneration] 在 jobs 非空时会先 `join` 完所有生成任务才走到这里，jobs 为空时本就
     * 没有生成在飞，所以落完 CANCELLED 之后**再没有代码路径会为这一轮调 [completeGroupRound]**
     * （它全仓只有一个调用点，在 `onSuccess` 里）。议长裁决那一步被用户掐掉时，
     * 指令已经挂进会话了，不回收它就永久留着 ——
     * 它是 `role = SYSTEM` + `isSynthetic`，`GroupChat.visibleMessages` 对 SYSTEM / 合成消息
     * 一律放行，于是之后每一轮的所有角色都会读到那段「本轮投票出现平票，由你裁决」。
     */
    private suspend fun cancelActiveGroupRun(conversationId: Uuid) {
        val token = groupRunsInFlight.remove(conversationId)?.runToken ?: return
        val entity = groupRunDAO.getByRunToken(token) ?: return
        if (entity.conversationId != conversationId.toString()) return
        if (GroupRunEntity.isTerminal(entity.status)) return
        persistRoundState(
            GroupTurnCoordinator.cancelRound(
                GroupTurnCoordinator.fromEntity(entity),
                System.currentTimeMillis(),
            )
        )
        dropTieBreakScaffolding(conversationId)
    }

    /**
     * 用户发了新消息：上一轮若还挂在 RUNNING（进程被杀 / 异常中断 / 取消未收尾），按「用户放弃」
     * 收尾，保证任何群聊轮次都不会永久悬挂、也不会被下一轮挪用预算。
     *
     * 回收平票脚手架与 [failGroupTurn] 同序、且**不可省**：本函数也是一条轮次终态出口。
     * 它在存新 USER 消息**之前**调用，所以判死之后触发消息就变了，
     * [GroupTurnCoordinator.roundPlanFor] 派生出的 `roundId` 已是新轮，被判死那一轮再也回不来；
     * 残留的旧生成任务就算跑完，`onSuccess` 里现算的 plan 也是新轮，`commitGroupTurn`
     * 的 `findByRound` 查不到 → 不会走到 [completeGroupRound]。
     * 于是议长裁决那一步被这条路径掐掉时，指令已经挂进会话了，不回收它就永久留着 ——
     * 它是 `role = SYSTEM` + `isSynthetic`，`GroupChat.visibleMessages` 对 SYSTEM / 合成消息
     * 一律放行，于是之后每一轮的所有角色都会读到那段「本轮投票出现平票，由你裁决」。
     *
     * ## 「任何群聊轮次都不会永久悬挂」与读批大小的关系
     *
     * 契约那句断言要求的是**清空**，不是「处理掉一部分」。所以这里**分批循环读到清空**
     * （[ABANDON_BATCH_SIZE] 只是分页大小，`ABANDON_MAX_BATCHES` 只是收敛上限），
     * 早期那版把 `limit = 8` 直接当成「最多判死 8 条」，于是第 9 条起永远停在 `RUNNING`
     * 占位 —— 与上面那句断言正面冲突。
     *
     * 残留区间的诚实说明：只有当同一个会话**在本函数执行期间**又抢占成功一轮
     * （残留旧 job 走到 `takeGroupTurn`）时，行数才不单调减少，循环才会撞上
     * [ABANDON_MAX_BATCHES] 上限并留下残余。静态堆积（进程被杀等）每批必然等量减少，
     * 一次调用即清空；真要堆积到 512 行以上，前提是那一刻有 512 轮同时在飞。
     */
    private suspend fun abandonDanglingGroupRuns(conversationId: Uuid) {
        groupRunsInFlight.remove(conversationId)
        val now = System.currentTimeMillis()
        val key = conversationId.toString()
        var batch = danglingGroupRunBatch(key)
        var batches = 0
        while (batch.isNotEmpty() && batches < ABANDON_MAX_BATCHES) {
            batch.forEach { entity ->
                // 分批循环期间这一行可能已被别的路径收尾，而 `terminal()` 不判终态
                // （它无条件覆盖 status），盲目写下去会把别人的终态抹成 CANCELLED。
                // 所以判死前重新读一次，只处理仍然非终态的行。
                val current = groupRunDAO.findByRound(key, entity.roundId) ?: return@forEach
                if (GroupRunEntity.isTerminal(current.status)) return@forEach
                persistRoundState(GroupTurnCoordinator.cancelRound(GroupTurnCoordinator.fromEntity(current), now))
            }
            batches++
            // 少于一批 = 剩下的已不足一页，下次必然读空，循环到此为止。
            if (batch.size < ABANDON_BATCH_SIZE) break
            batch = danglingGroupRunBatch(key)
        }
        dropTieBreakScaffolding(conversationId)
    }

    /** 会话里仍挂着的 `RUNNING` 行，一页。 */
    private suspend fun danglingGroupRunBatch(conversationId: String): List<GroupRunEntity> =
        groupRunDAO.listByConversationAndStatus(
            conversationId = conversationId,
            status = GroupRunEntity.STATUS_RUNNING,
            limit = ABANDON_BATCH_SIZE,
        )

    private suspend fun appendGroupMessages(conversationId: Uuid, messages: List<UIMessage>) {
        if (messages.isEmpty()) return
        val conversation = getConversationFlow(conversationId).value
        saveConversation(
            conversationId,
            conversation.copy(messageNodes = conversation.messageNodes + messages.map { it.toMessageNode() }),
        )
    }

    /** 回收平票裁决脚手架：它是给议长看的提示，不属于对话内容。 */
    private suspend fun dropTieBreakScaffolding(conversationId: Uuid) {
        val conversation = getConversationFlow(conversationId).value
        val nodes = GroupTurnCoordinator.withoutTieBreakInstruction(conversation.messageNodes)
        if (nodes == conversation.messageNodes) return
        saveConversation(conversationId, conversation.copy(messageNodes = nodes))
    }

    private fun voteFailureNode(roundId: String, detail: String): UIMessage = UIMessage(
        role = MessageRole.ASSISTANT,
        parts = listOf(UIMessagePart.Text("[投票] 本轮未能得出结论：$detail")),
        roleId = GroupChat.SUMMARY_ID,
        roundId = roundId,
        turnKind = GroupChat.TURN_ERROR,
    )

    /** 运行日志里的错误摘要：类名 + 消息，避免只留一句没有线索的话。 */
    private fun errorDetailOf(error: Throwable): String {
        val type = error::class.simpleName ?: "Error"
        val message = error.message?.take(200).orEmpty()
        return if (message.isBlank()) type else "$type: $message"
    }

    // 停止当前会话生成任务（不清理会话缓存）
    suspend fun stopGeneration(conversationId: Uuid) {
        heizige.kk.khatkit.app.core.data.ai.AgentApprovals.pending.cancel(conversationId.toString())
        val session = sessionManager.get(conversationId)
        val jobs = if (session == null) {
            emptyList()
        } else {
            synchronized(session) {
                session.messageQueue.pause()
                session.cancelJobs()
            }
        }
        jobs.forEach { it.join() }
        val manager = codingRunManager
        if (manager != null) {
            val branch = getConversationFlow(conversationId).value.currentMessages
                .lastOrNull { it.role == MessageRole.USER }?.id?.toString()
            val runId = branch?.let {
                manager.repository.latestForBranch(conversationId.toString(), it)?.id
            }
            if (runId != null) manager.interrupt(runId, CodingRunStatus.CANCELLED, "user_stopped")
        }
        // 等待用户回答时，生成 Job 已经自然结束，但会话里仍保留 pending
        // 工具。立即发送也会走这里；必须把这类提问收尾，否则调度器会一直
        // 把会话视为当前回合未结束，队首消息永远不会派发。
        finishInterruptedPendingTools(conversationId)
        cancelActiveGroupRun(conversationId)
    }

    internal fun resumeAgentTask(id: Uuid, task: AgentTask, setupIdentity: String? = null) {
        val session = sessionManager.getOrCreate(id)
        synchronized(session) {
            if (session.getJob()?.isActive == true) return
            val job = launchGenerationJob(id) {
                handleMessageComplete(id, requestedResume = task, setupIdentity = setupIdentity)
            }
            session.setJob(job, cancelPrevious = false)
        }
    }

    fun resumeCodingRun(conversationId: Uuid, runId: String) =
        synchronized(sessionManager.getOrCreate(conversationId)) {
            val session = sessionManager.getOrCreate(conversationId)
            if (session.getJob()?.isActive == true) return@synchronized
            val job = launchGenerationJob(conversationId) {
                try {
                    val manager = requireNotNull(codingRunManager) { "Coding tasks are unavailable" }
                    val run = requireNotNull(manager.repository.get(runId)) { "Coding task is missing" }
                    val conversation = session.state.value
                    val branch = conversation.currentMessages.lastOrNull { it.role == MessageRole.USER }?.id
                    require(run.binding.conversationId == conversationId.toString() &&
                        run.binding.branchId == branch?.toString()) { "Coding task belongs to another message branch" }
                    require(run.status.canResume) { "Coding task cannot resume" }
                    val assistant = settingsStore.settingsFlow.value.getAssistantById(conversation.assistantId)
                    require(conversation.groupConfig == null && assistant != null &&
                        assistant.id.toString() == run.binding.assistantId &&
                        assistant.workspaceId?.toString() == run.binding.workspaceId &&
                        CodingRunManager.cwd(conversation.workspaceCwd) == run.binding.cwd) {
                        "Coding task belongs to a different assistant, workspace or project directory"
                    }
                    val restored = conversation.restoreDeniedBatch(run)
                    if (restored !== conversation) {
                        session.messageQueue.pause()
                        check(session.state.value == conversation) { "Coding task branch changed during recovery" }
                        saveConversation(conversationId, restored)
                    }
                    require(!restored.hasActivePendingTools()) {
                        "Answer the pending tool approval before resuming"
                    }
                    handleMessageComplete(conversationId)
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    addError(error, conversationId, title = context.getString(R.string.error_title_generation))
                }
            }
            session.setJob(job, cancelPrevious = false)
        }
}

/**
 * 群聊轮次的**非权威**进程内镜像（内容）。
 *
 * 只有 [runToken] 与「本轮内的额外一步（平票裁决）」是进程内状态；权威的
 * `committed_role_ids` / `spent_tokens` / `status` 每次都重新读 `group_runs`。
 */
private data class InFlightGroupRun(
    val runToken: String,
    /** `TIE_CHAIR` 平票裁决这类同一轮内的额外一步；null = 按 `plan - committed` 现算下一位。 */
    val forcedStep: SpeakerStep? = null,
)

/** 轮次准入结果。 */
private sealed interface GroupTurnEntry {
    /** 落库成功，可以发起模型调用。 */
    data class Speak(val step: SpeakerStep, val runToken: String) : GroupTurnEntry

    /** 本轮不允许再发起模型调用，调用方必须放弃生成。 */
    data object Idle : GroupTurnEntry
}

/**
 * 工具的 `systemPrompt` 与模型上下文、记忆检索 query 共用同一份 viewer 过滤结果。
 *
 * 契约明写「工具调用、检索与记忆注入均使用同一 viewer 过滤结果，禁止 UI 层隐藏但仍发送」。
 * `GenerationLoop.generateInternal` 里 `tool.systemPrompt(model, messages)` 用的是**调用方传入的
 * 完整历史**（`core/data/ai/GenerationLoop.kt` 归别的包所有，不能改），所以过滤必须在
 * ChatManager 这个调用点注入：把每个工具的 `systemPrompt` 包一层，先按当前 viewer 裁剪再交给它。
 *
 * 模型自身看到的上下文由 `GroupPerspectiveTransformer`（inputTransformers）保证，二者口径相同、
 * 重复过滤幂等。记忆检索 query 与检索结果过滤见 `GroupTurnCoordinator.memoryQuery` /
 * `memoriesForViewer`。
 */
internal fun viewerScopedTools(
    tools: List<Tool>,
    config: GroupConfig,
    step: SpeakerStep,
): List<Tool> = tools.map { viewerScopedTool(it, config, step) }

internal fun viewerScopedTool(tool: Tool, config: GroupConfig, step: SpeakerStep): Tool {
    val delegate = tool.systemPrompt
    return tool.copy(
        systemPrompt = { model, messages ->
            delegate(model, GroupTurnCoordinator.viewerMessages(config, messages, step))
        },
    )
}

/**
 * 群聊会话判定：`group_config` 非空**且** `type == GROUP` 才算群聊。
 *
 * 与轮次内核同一口径（`GroupTurnCoordinator.roundPlanFor` 只在群聊轮次里被调用）。
 * 两个条件缺一不可：老数据可能残留 `group_config` 却已被改回单聊，这时绝不能让
 * [abandonDanglingGroupRuns] 去动运行日志——否则一次普通单聊发言会误伤同 id 的群聊行。
 */
internal fun isGroupConversation(conversation: Conversation): Boolean =
    conversation.groupConfig != null && conversation.type == GroupChat.TYPE_GROUP

/**
 * 运行日志声称已提交的角色，其产出是否还在会话里。
 *
 * 不在（用户删除消息、切分支、重新生成）说明 `committed_role_ids` 已失效，必须重新抢占这一轮，
 * 否则续跑会跳过一个谁都没发言的角色。
 */
internal fun roundOutputPresent(
    messages: List<UIMessage>,
    roundId: String,
    committedRoleIds: List<String>,
): Boolean {
    if (committedRoleIds.isEmpty()) return true
    return messages.any { message ->
        message.role == MessageRole.ASSISTANT &&
            message.roundId == roundId &&
            message.roleId in committedRoleIds &&
            message.turnKind != GroupChat.TURN_ERROR
    }
}
