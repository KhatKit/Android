package heizige.kk.khatkit.app.feature.chat

import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.serialization.saved
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.data.files.ChatDraftRepository
import heizige.kk.khatkit.app.core.data.db.fts.MessageSearchResult
import heizige.kk.khatkit.app.core.data.db.fts.MessageSearchSort
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.model.Folder
import heizige.kk.khatkit.app.core.data.model.GroupChat
import heizige.kk.khatkit.app.core.data.repository.ConversationRepository
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.feature.workspace.helper.WorkspaceTerminalSessionManager
import heizige.kk.khatkit.app.core.data.repository.FolderRepository
import heizige.kk.khatkit.app.feature.chat.helper.ChatManager
import heizige.kk.khatkit.app.feature.chat.data.selectRoleChat
import heizige.kk.khatkit.app.feature.chat.data.ChatTab
import heizige.kk.khatkit.app.feature.chat.data.openTab
import heizige.kk.khatkit.app.Screen
import kotlin.uuid.Uuid
import heizige.kk.khatkit.app.feature.chat.data.DrawerMessageSearchState



@HiltViewModel
class ChatDrawerViewModel @Inject constructor(
    private val settingsStore: SettingsRepository,
    private val conversationRepo: ConversationRepository,
    private val terminals: WorkspaceTerminalSessionManager,
    private val chat: ChatManager,
    workspaces: WorkspaceRepository,
    drafts: ChatDraftRepository,
    savedState: SavedStateHandle,
) : ViewModel() {
    private var savedTabs by savedState.saved { emptyList<ChatTab>() }
    private val openTabs = MutableStateFlow(savedTabs)
    internal val tabs = openTabs.asStateFlow()

    init {
        viewModelScope.launch {
            drafts.deletedConversations.collect { id -> closeTab(ChatTab(id.toString())) }
        }
    }

    internal fun visit(tab: ChatTab) = setTabs(openTabs.value.openTab(tab))

    internal fun closeTab(tab: ChatTab) = setTabs(openTabs.value.filterNot(tab::matches))

    private fun setTabs(value: List<ChatTab>) {
        if (openTabs.value == value) return
        savedTabs = value
        openTabs.value = value
    }

    // Unsent chats have no Room row yet. Restore their role before ChatManager initializes them.
    internal suspend fun prepareTab(tab: ChatTab) {
        val role = tab.assistantId?.let(Uuid::parseOrNull) ?: return
        if (tab.cli == null && settingsStore.settingsFlow.value.assistantId != role) {
            settingsStore.updateAssistant(role)
        }
    }

    internal val cliChats = combine(terminals.allSessions, workspaces.listFlow()) { sessions, spaces ->
        spaces.flatMap { space ->
            sessions[space.root]?.tabs.orEmpty().mapNotNull { tab ->
                if (tab.finished || tab.chat == null || tab.agent == null) null
                else CliShortcut(space.id, space.root, space.name, tab.id, tab.number, tab.agent)
            }
        }.sortedByDescending { it.tabId }.take(4)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    internal fun cliRoute(shortcut: CliShortcut): Screen.Chat? = terminals.allSessions.value[shortcut.root]?.tabs
        ?.find { it.id == shortcut.tabId && !it.finished && it.agent == shortcut.agent }
        ?.cliChatRoute(shortcut.workspaceId)

    val jobs = chat.getConversationJobs().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    fun switchRole(roleId: Uuid, current: Conversation?, ready: (Uuid) -> Unit) = viewModelScope.launch {
        if (settingsStore.settingsFlow.value.assistants.none { it.id == roleId }) return@launch
        val id = selectRoleChat(roleId, current, conversationRepo.getRoleConversationSummaries().first(),
            jobs.value.filterValues { it?.isActive == true }.keys) ?: Uuid.random()
        settingsStore.update { it.copy(assistantId = roleId) }
        ready(id)
    }

    fun move(conversation: Conversation, roleId: Uuid, currentId: Uuid?) = viewModelScope.launch {
        chat.moveConversationToAssistant(conversation.id, roleId)
        if (currentId == conversation.id) settingsStore.updateAssistant(roleId)
    }

    private val assistantIdFlow = settingsStore.settingsFlow
        .map { it.assistantId }
        .distinctUntilChanged()

    // 抽屉顶栏搜索关键字（命中当前角色会话的**消息正文**，见 [messageSearch]）
    private val _searchKeyword = MutableStateFlow("")
    val searchKeyword: StateFlow<String> = _searchKeyword.asStateFlow()

    fun updateSearchKeyword(keyword: String) {
        _searchKeyword.value = keyword
    }

    /**
     * 防抖后的关键字：非空白关键字等 [SEARCH_DEBOUNCE_MS] 才往下游发（避免每敲一个键打一次
     * FTS / 一次分页查询），空白关键字**立即**发出——清空搜索框要瞬时恢复原列表，不能等。
     *
     * 用 `flatMapLatest` + `delay` 而不是 Flow 的 `debounce`：新关键字进来会取消上一条内部
     * flow，等价于防抖，且与 `SearchViewModel` 里同一套写法保持一致（那条是 collectLatest
     * + delay），不额外引 `@FlowPreview` 的 API。
     */
    private val debouncedKeyword: StateFlow<String> = _searchKeyword
        .flatMapLatest { keyword ->
            if (keyword.isBlank()) {
                flowOf(keyword)
            } else {
                flow {
                    delay(SEARCH_DEBOUNCE_MS)
                    emit(keyword)
                }
            }
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    /**
     * 抽屉搜索态：关键字非空时检索**当前角色（settings.assistantId）下所有会话的消息正文**，
     * 命中项带会话标题、FTS 片段（`[关键词]` 标记）与时间，由 UI 侧高亮并跳转到 nodeId。
     *
     * 降级（FTS 索引为空 / 没建 / 查询抛错都不能让抽屉崩）：
     * - 消息命中为空 → 回退按会话标题匹配（[DrawerMessageSearchState.titleFallback]）。
     *   这条降级路在 UI 里有**可见的分节标题**（「未在消息正文中找到，以下为标题匹配」）
     *   与可点击的会话行，不是藏在背后的隐式行为。
     * - 两条都空 → 空态，UI 给中性文案（不指引跳去任何页面）。
     *
     * 关键字为空 → 空状态，UI 完全走原来的角色列表 / 会话列表（文件夹、类型筛选都不受影响）。
     *
     * 命中条数上限：[DRAWER_SEARCH_HIT_LIMIT]（与 FTS 查询的 LIMIT 对齐，UI 文案标注「最多 N 条」）。
     */
    val messageSearch: StateFlow<DrawerMessageSearchState> =
        combine(assistantIdFlow, debouncedKeyword) { assistantId, keyword -> assistantId to keyword }
            .distinctUntilChanged()
            .flatMapLatest { (assistantId, keyword) ->
                if (keyword.isBlank()) {
                    flowOf(DrawerMessageSearchState())
                } else {
                    flow {
                        emit(DrawerMessageSearchState(keyword = keyword, searching = true))
                        // FTS 表可能还没建/没索引：searchMessages 抛错也只降级，不冒泡到 UI
                        val hits = runCatching {
                            conversationRepo.searchMessages(
                                keyword = keyword,
                                sort = MessageSearchSort.NEWEST_FIRST,
                                assistantId = assistantId,
                            )
                        }.getOrDefault(emptyList())
                        val fallback =
                            if (hits.isEmpty()) titleMatches(keyword, assistantId) else emptyList()
                        emit(
                            DrawerMessageSearchState(
                                keyword = keyword,
                                searching = false,
                                hits = hits,
                                titleFallback = fallback,
                            )
                        )
                    }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DrawerMessageSearchState())

    /** 降级路：当前角色下标题包含关键字的会话（只在消息正文命中为空时兜底，UI 有可见分节标题）。 */
    private suspend fun titleMatches(keyword: String, assistantId: Uuid): List<Conversation> =
        runCatching {
            conversationRepo.getConversationsOfAssistant(assistantId)
                .first()
                .asSequence()
                .filter { it.title.contains(keyword, ignoreCase = true) }
                .take(MAX_TITLE_FALLBACK)
                .toList()
        }.getOrDefault(emptyList())

    val roleChats = conversationRepo.getRoleConversationSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}

/** 抽屉搜索防抖窗口（毫秒）。 */
private const val SEARCH_DEBOUNCE_MS = 300L

/**
 * 抽屉一次搜索最多返回的消息命中条数。
 *
 * 镜像 `MessageFtsManager` 里 FTS 查询的 `LIMIT 50`：那个文件在 `core/data`，不在本任务
 * scope，所以这里不构成查询的真源，只用来让 UI 文案和实际上限对齐（「最多 N 条」）。
 * 改 `MessageFtsManager` 的 LIMIT 时同步改这里，否则文案会撒谎。
 */
internal const val DRAWER_SEARCH_HIT_LIMIT = 50

/** 降级路最多列出的标题匹配会话数。 */
private const val MAX_TITLE_FALLBACK = 30

internal data class CliShortcut(
    val workspaceId: String, val root: String, val workspaceName: String,
    val tabId: Long, val number: Int, val agent: String,
)
