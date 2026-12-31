package heizige.kk.khatkit.app.core.data.repository

import android.database.sqlite.SQLiteBlobTooBigException
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.util.Log
import heizige.kk.khatkit.app.AppScope
import heizige.kk.khatkit.app.core.util.replaceLoneSurrogates
import heizige.kk.khatkit.app.core.util.splitSqliteMergedSurrogates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.map
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.app.core.data.db.AppDatabase
import heizige.kk.khatkit.app.core.data.db.fts.MessageFtsManager
import heizige.kk.khatkit.app.core.data.db.fts.MessageSearchSort
import heizige.kk.khatkit.app.core.data.db.fts.MessageSearchMode
import heizige.kk.khatkit.app.core.data.db.dao.ConversationDAO
import heizige.kk.khatkit.app.core.data.db.dao.MessageNodeDAO
import heizige.kk.khatkit.app.core.data.db.entity.ConversationEntity
import heizige.kk.khatkit.app.core.data.db.entity.MessageNodeEntity
import heizige.kk.khatkit.app.core.data.files.FilesManager
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.model.GroupChat
import heizige.kk.khatkit.app.core.data.model.MessageAnchor
import heizige.kk.khatkit.app.core.data.model.MessageNode
import heizige.kk.khatkit.app.core.data.model.locateMessage
import heizige.kk.khatkit.app.core.util.JsonInstant
import java.time.Instant
import kotlin.uuid.Uuid

/**
 * 会话数据的唯一入口。
 *
 * **搜索词的转义收敛在这一层**：本类里每一条把 `titleKeyword` 交给 `ConversationDAO` 搜索查询
 * 的路径（`searchConversationsOfAssistantPage` / `searchConversations` /
 * `searchConversationsPaging` / `searchConversationsOfAssistant` /
 * `searchConversationsOfAssistantPaging`）都先过
 * [escapeConversationLikePattern]，因为那些 DAO 查询的 `ESCAPE` 子句要求入参是**已转义片段**。
 * 调用方（抽屉 `ChatDrawerViewModel`、HTTP API `ConversationRoutes`）传进来的都是**原始用户
 * 输入**，谁也不许自己转 —— 两边都转就成二次转义（`a%b` → `a~~~%b`，搜索结果直接错）。
 * 因此新增搜索入口时，**先在本类里过一遍转义函数**再调 DAO。
 */
class ConversationRepository(
    private val conversationDAO: ConversationDAO,
    private val messageNodeDAO: MessageNodeDAO,
    private val database: AppDatabase,
    private val filesManager: FilesManager,
    private val messageFtsManager: MessageFtsManager,
    private val forgetTeam: suspend (Uuid) -> Unit = {},
    private val appScope: AppScope = AppScope(),
    private val discardLocalData: suspend (Uuid) -> Unit = {},
) {
    private val rebuildIndexMutex = Mutex()

    companion object {
        private const val TAG = "ConversationRepository"
        private const val SAVE_NODES_BATCH_SIZE = 32
        private const val PAGE_SIZE = 20
        private const val INITIAL_LOAD_SIZE = 40
    }

    suspend fun hasFileReference(fileUrl: String): Boolean =
        messageNodeDAO.hasFileReference(JsonInstant.encodeToString(fileUrl))

    suspend fun countConversationsByAssistant(): Map<Uuid, Int> =
        conversationDAO.countByAssistant().mapNotNull { row ->
            runCatching { Uuid.parse(row.assistantId) }.getOrNull()?.let { it to row.count }
        }.toMap()

    fun getRoleConversationSummaries(): Flow<List<Conversation>> =
        conversationDAO.getRoleConversationSummaries().map { rows -> rows.map(::conversationSummaryToConversation) }

    suspend fun searchRoleHistory(
        roleId: Uuid,
        query: String,
        from: java.time.LocalDate? = null,
        until: java.time.LocalDate? = null,
        limit: Int = 20,
    ): List<RoleHistoryHit> {
        require(from == null || until == null || !from.isAfter(until))
        val words = query.trim().split(Regex("\\s+")).filter(String::isNotBlank)
        val hits = mutableListOf<RoleHistoryHit>()
        for (summary in getRoleConversationSummaries().first().filter { it.includesRole(roleId) }) {
            val conversation = getConversationById(summary.id) ?: continue
            for (message in conversation.messagesVisibleToRole(roleId).asReversed()) {
                val date = java.time.LocalDate.parse(message.createdAt.date.toString())
                if (from != null && date < from || until != null && date > until) continue
                val text = redactMemoryCredentials(message.toText())
                if (text.isNotBlank() && words.all { text.contains(it, ignoreCase = true) }) {
                    hits += RoleHistoryHit(conversation.id.toString(), message.id.toString(),
                        redactMemoryCredentials(conversation.title), date.toString(), text.take(2_000))
                    if (hits.size >= limit.coerceIn(1, 50)) return hits
                }
            }
        }
        return hits
    }

    suspend fun recentRoleWork(roleId: Uuid, currentConversationId: Uuid?): String {
        val since = java.time.Instant.now().minusSeconds(48 * 3_600)
        val rows = mutableListOf<String>()
        for (summary in getRoleConversationSummaries().first().filter { it.id != currentConversationId && it.includesRole(roleId) }) {
            if (summary.updateAt < since) continue
            val conversation = getConversationById(summary.id) ?: continue
            val roleIds = conversation.groupConfig?.roles?.filter { it.assistantId == roleId.toString() }?.map { it.id }
            val message = conversation.messagesVisibleToRole(roleId).lastOrNull {
                it.role == heizige.kk.khatkit.ai.core.MessageRole.ASSISTANT &&
                    (roleIds == null || it.roleId in roleIds) && it.toText().isNotBlank()
            } ?: continue
            val at = java.time.LocalDateTime.parse(message.createdAt.toString())
                .atZone(java.time.ZoneId.systemDefault()).toInstant()
            if (at < since) continue
            rows += "- $at chat:${summary.id} ${redactMemoryCredentials(summary.title).take(60)}: ${redactMemoryCredentials(message.toText()).take(160)}"
            if (rows.size >= 10) break
        }
        return rows.joinToString("\n").take(RoleMemoryRepository.RECENT_BUDGET)
    }

    suspend fun getRecentConversations(assistantId: Uuid, limit: Int = 10): List<Conversation> {
        return conversationDAO.getRecentConversationsOfAssistant(
            assistantId = assistantId.toString(),
            limit = limit
        ).map { entity ->
            val nodes = loadMessageNodes(entity.id)
            conversationEntityToConversation(entity, nodes)
        }
    }

    fun getConversationsOfAssistant(assistantId: Uuid): Flow<List<Conversation>> {
        return conversationDAO
            .getConversationsOfAssistant(assistantId.toString())
            .map { flow ->
                flow.map { entity ->
                    // 列表视图不需要完整的 nodes，使用空列表
                    conversationEntityToConversation(entity, emptyList())
                }
            }
    }

    fun getConversationsOfAssistantPaging(assistantId: Uuid): Flow<PagingData<Conversation>> = Pager(
        config = PagingConfig(
            pageSize = PAGE_SIZE,
            initialLoadSize = INITIAL_LOAD_SIZE,
            enablePlaceholders = false
        ),
        pagingSourceFactory = { conversationDAO.getConversationsOfAssistantPaging(assistantId.toString()) }
    ).flow.map { pagingData ->
        pagingData.map { entity ->
            conversationSummaryToConversation(entity)
        }
    }

    fun getUnfiledConversationsOfAssistantPaging(assistantId: Uuid, type: String = ""): Flow<PagingData<Conversation>> = Pager(
        config = PagingConfig(
            pageSize = PAGE_SIZE,
            initialLoadSize = INITIAL_LOAD_SIZE,
            enablePlaceholders = false
        ),
        pagingSourceFactory = {
            conversationDAO.getUnfiledConversationsOfAssistantByType(assistantId.toString(), type)
        }
    ).flow.map { pagingData ->
        pagingData.map { entity ->
            conversationSummaryToConversation(entity)
        }
    }

    fun getConversationsOfFolderPaging(folderId: Uuid): Flow<PagingData<Conversation>> = Pager(
        config = PagingConfig(
            pageSize = PAGE_SIZE,
            initialLoadSize = INITIAL_LOAD_SIZE,
            enablePlaceholders = false
        ),
        pagingSourceFactory = { conversationDAO.getConversationsOfFolderPaging(folderId.toString()) }
    ).flow.map { pagingData ->
        pagingData.map { entity ->
            conversationSummaryToConversation(entity)
        }
    }

    suspend fun getConversationsOfAssistantPage(
        assistantId: Uuid,
        offset: Int,
        limit: Int,
    ): ConversationPageResult {
        val pagingSource = conversationDAO.getConversationsOfAssistantPaging(assistantId.toString())
        return try {
            when (
                val result = pagingSource.load(
                    // 必须用 Append 而不是 Refresh：Room 的
                    // `androidx.room.paging.util.RoomPagingUtil.getOffset(params, key, itemCount)`
                    // 对 Refresh 会做「刷新窗口夹取」——`offset >= itemCount - loadSize` 时
                    // 静默夹到 `max(0, itemCount - loadSize)`，于是翻页返回与上一页重叠的行；
                    // 对 Append 恒为 `key`（即 offset），正是 offset 分页需要的语义。
                    PagingSource.LoadParams.Append(
                        key = offset,
                        loadSize = limit,
                        placeholdersEnabled = false
                    )
                )
            ) {
                is PagingSource.LoadResult.Page -> ConversationPageResult(
                    items = result.data.map { entity ->
                        conversationSummaryToConversation(entity)
                    },
                    nextOffset = result.nextKey
                )

                is PagingSource.LoadResult.Error -> throw result.throwable
                is PagingSource.LoadResult.Invalid -> ConversationPageResult(emptyList(), null)
            }
        } finally {
            pagingSource.invalidate()
        }
    }

    suspend fun searchConversationsOfAssistantPage(
        assistantId: Uuid,
        titleKeyword: String,
        offset: Int,
        limit: Int,
    ): ConversationPageResult {
        val pagingSource = conversationDAO.searchConversationsOfAssistantPaging(
            assistantId = assistantId.toString(),
            searchText = escapeConversationLikePattern(titleKeyword)
        )
        return try {
            when (
                val result = pagingSource.load(
                    // 必须用 Append 而不是 Refresh：Room 的
                    // `androidx.room.paging.util.RoomPagingUtil.getOffset(params, key, itemCount)`
                    // 对 Refresh 会做「刷新窗口夹取」——`offset >= itemCount - loadSize` 时
                    // 静默夹到 `max(0, itemCount - loadSize)`，于是翻页返回与上一页重叠的行；
                    // 对 Append 恒为 `key`（即 offset），正是 offset 分页需要的语义。
                    PagingSource.LoadParams.Append(
                        key = offset,
                        loadSize = limit,
                        placeholdersEnabled = false
                    )
                )
            ) {
                is PagingSource.LoadResult.Page -> ConversationPageResult(
                    items = result.data.map { entity ->
                        conversationSummaryToConversation(entity)
                    },
                    nextOffset = result.nextKey
                )

                is PagingSource.LoadResult.Error -> throw result.throwable
                is PagingSource.LoadResult.Invalid -> ConversationPageResult(emptyList(), null)
            }
        } finally {
            pagingSource.invalidate()
        }
    }

    suspend fun getUnfiledConversationsOfAssistantPage(
        assistantId: Uuid,
        offset: Int,
        limit: Int,
    ): ConversationPageResult = loadConversationPage(
        conversationDAO.getUnfiledConversationsOfAssistantPaging(assistantId.toString()),
        offset,
        limit,
    )

    suspend fun getConversationsOfFolderPage(
        folderId: Uuid,
        offset: Int,
        limit: Int,
    ): ConversationPageResult = loadConversationPage(
        conversationDAO.getConversationsOfFolderPaging(folderId.toString()),
        offset,
        limit,
    )

    private suspend fun loadConversationPage(
        pagingSource: PagingSource<Int, LightConversationEntity>,
        offset: Int,
        limit: Int,
    ): ConversationPageResult {
        return try {
            when (
                val result = pagingSource.load(
                    // 必须用 Append 而不是 Refresh：Room 的
                    // `androidx.room.paging.util.RoomPagingUtil.getOffset(params, key, itemCount)`
                    // 对 Refresh 会做「刷新窗口夹取」——`offset >= itemCount - loadSize` 时
                    // 静默夹到 `max(0, itemCount - loadSize)`，于是翻页返回与上一页重叠的行；
                    // 对 Append 恒为 `key`（即 offset），正是 offset 分页需要的语义。
                    PagingSource.LoadParams.Append(
                        key = offset,
                        loadSize = limit,
                        placeholdersEnabled = false
                    )
                )
            ) {
                is PagingSource.LoadResult.Page -> ConversationPageResult(
                    items = result.data.map { entity ->
                        conversationSummaryToConversation(entity)
                    },
                    nextOffset = result.nextKey
                )

                is PagingSource.LoadResult.Error -> throw result.throwable
                is PagingSource.LoadResult.Invalid -> ConversationPageResult(emptyList(), null)
            }
        } finally {
            pagingSource.invalidate()
        }
    }

    fun searchConversations(titleKeyword: String): Flow<List<Conversation>> {
        return conversationDAO
            .searchConversations(escapeConversationLikePattern(titleKeyword))
            .map { flow ->
                flow.map { entity ->
                    conversationEntityToConversation(entity, emptyList())
                }
            }
    }

    fun searchConversationsPaging(titleKeyword: String): Flow<PagingData<Conversation>> = Pager(
        config = PagingConfig(
            pageSize = PAGE_SIZE,
            initialLoadSize = INITIAL_LOAD_SIZE,
            enablePlaceholders = false
        ),
        pagingSourceFactory = {
            conversationDAO.searchConversationsPaging(escapeConversationLikePattern(titleKeyword))
        }
    ).flow.map { pagingData ->
        pagingData.map { entity ->
            conversationSummaryToConversation(entity)
        }
    }

    fun searchConversationsOfAssistant(assistantId: Uuid, titleKeyword: String): Flow<List<Conversation>> {
        return conversationDAO
            .searchConversationsOfAssistant(
                assistantId.toString(),
                escapeConversationLikePattern(titleKeyword)
            )
            .map { flow ->
                flow.map { entity ->
                    conversationEntityToConversation(entity, emptyList())
                }
            }
    }

    /**
     * 按助手 + 标题关键字分页搜索会话。
     *
     * [type] 透传给 DAO 的同一条 SQL（空串 = 不筛），与 [getUnfiledConversationsOfAssistantPaging]
     * 语义一致：类型筛选在 DB 层一次完成，调用方不需要（也不应该）再对 PagingData 做内存过滤。
     * 默认值 `''` 保证旧调用点（单聊列表、不筛类型）一行不改。
     */
    fun searchConversationsOfAssistantPaging(
        assistantId: Uuid,
        titleKeyword: String,
        type: String = "",
    ): Flow<PagingData<Conversation>> =
        Pager(
            config = PagingConfig(
                pageSize = PAGE_SIZE,
                initialLoadSize = INITIAL_LOAD_SIZE,
                enablePlaceholders = false
            ),
            pagingSourceFactory = {
                conversationDAO.searchConversationsOfAssistantByType(
                    assistantId = assistantId.toString(),
                    searchText = escapeConversationLikePattern(titleKeyword),
                    type = type
                )
            }
        ).flow.map { pagingData ->
            pagingData.map { entity ->
                conversationSummaryToConversation(entity)
            }
        }

    suspend fun getConversationById(uuid: Uuid): Conversation? {
        val entity = conversationDAO.getConversationById(uuid.toString())
        return if (entity != null) {
            val nodes = loadMessageNodes(entity.id)
            conversationEntityToConversation(entity, nodes)
        } else null
    }

    suspend fun existsConversationById(uuid: Uuid): Boolean {
        return conversationDAO.existsById(uuid.toString())
    }

    suspend fun countConversations(): Int {
        return conversationDAO.countAll()
    }

    suspend fun insertConversation(conversation: Conversation) {
        database.withTransaction {
            conversationDAO.insert(
                conversationToConversationEntity(conversation)
            )
            saveMessageNodes(conversation.id.toString(), conversation.messageNodes)
        }
        withIndexRecovery(Unit) { messageFtsManager.indexConversation(conversation) }
    }

    suspend fun updateConversation(conversation: Conversation) {
        database.withTransaction {
            conversationDAO.update(
                conversationToConversationEntity(conversation)
            )
            // 删除旧的节点，插入新的节点
            messageNodeDAO.deleteByConversation(conversation.id.toString())
            saveMessageNodes(conversation.id.toString(), conversation.messageNodes)
        }
        withIndexRecovery(Unit) { messageFtsManager.indexConversation(conversation) }
    }

    suspend fun deleteConversation(conversation: Conversation) {
        // 获取完整的 Conversation（包含 messageNodes）以正确清理文件
        val fullConversation = if (conversation.messageNodes.isEmpty()) {
            getConversationById(conversation.id) ?: conversation
        } else {
            conversation
        }
        forgetTeam(conversation.id)
        withIndexRecovery(Unit) { messageFtsManager.deleteConversation(conversation.id.toString()) }
        database.withTransaction {
            // message_node 会通过 CASCADE 自动删除
            conversationDAO.delete(
                conversationToConversationEntity(conversation)
            )
        }
        withContext(NonCancellable) {
            try {
                filesManager.deleteChatFiles(fullConversation.files)
            } finally {
                discardLocalData(conversation.id)
            }
        }
    }

    suspend fun findMessageAnchor(messageId: String): MessageAnchor? {
        val parsedId = runCatching { Uuid.parse(messageId) }.getOrNull() ?: return null
        return messageNodeDAO.findNodesMentioning(messageId).firstNotNullOfOrNull { entity ->
            val messages = runCatching {
                JsonInstant.decodeFromString<List<UIMessage>>(entity.messages)
            }.getOrNull() ?: return@firstNotNullOfOrNull null
            locateMessage(
                conversationId = Uuid.parse(entity.conversationId),
                node = MessageNode(id = Uuid.parse(entity.id), messages = messages, selectIndex = entity.selectIndex),
                messageId = parsedId,
            )
        }
    }

    suspend fun searchMessages(
        keyword: String,
        sort: MessageSearchSort = MessageSearchSort.RELEVANCE,
        assistantId: Uuid? = null,
        mode: MessageSearchMode = MessageSearchMode.KEYWORDS,
    ) = withIndexRecovery(emptyList()) {
        messageFtsManager.search(keyword, sort, assistantId?.toString(), mode)
    }

    /**
     * 消息索引只是搜索用的派生数据，出错不能连累会话的保存和删除。
     * 索引报 SQLITE_CORRUPT 且主库完好时，重置索引表、在后台重建全部索引，本次操作返回 [fallback]；
     * 主库本身损坏则原样抛出。
     */
    private suspend fun <T> withIndexRecovery(fallback: T, block: suspend () -> T): T = try {
        block()
    } catch (e: SQLiteDatabaseCorruptException) {
        Log.e(TAG, "withIndexRecovery: message index operation hit corruption", e)
        // 删表和安排重建要一起做完：调用方（比如被 collectLatest 取消的搜索）若在两者之间被取消，
        // 索引表已经清空又不会再报错，搜索就一直是空的
        val recovered = withContext(NonCancellable) {
            messageFtsManager.resetIfOnlyIndexCorrupt().also { reset ->
                if (reset) {
                    appScope.launch {
                        runCatching { rebuildAllIndexes() }.onFailure {
                            if (it is CancellationException) throw it
                            Log.e(TAG, "withIndexRecovery: rebuilding message index failed", it)
                        }
                    }
                }
            }
        }
        if (!recovered) throw e
        fallback
    }

    suspend fun rebuildAllIndexes(onProgress: (current: Int, total: Int) -> Unit = { _, _ -> }) =
        rebuildIndexMutex.withLock {
            messageFtsManager.deleteAll()
            val allIds = conversationDAO.getAllIds()
            val total = allIds.size
            allIds.forEachIndexed { index, id ->
                // 读会话和写索引放进同一个事务：事务持有写锁，并发的保存只能整个排在它之前或之后，
                // 不会在读出旧消息之后、写索引之前插进来，被这里用旧内容覆盖掉新索引
                database.withTransaction {
                    val entity = conversationDAO.getConversationById(id) ?: return@withTransaction
                    val nodes = loadMessageNodes(entity.id)
                    messageFtsManager.indexConversation(conversationEntityToConversation(entity, nodes))
                }
                onProgress(index + 1, total)
            }
        }

    suspend fun deleteConversationOfAssistant(assistantId: Uuid) {
        getConversationsOfAssistant(assistantId).first().forEach { conversation ->
            deleteConversation(conversation)
        }
    }

    fun conversationToConversationEntity(conversation: Conversation): ConversationEntity {
        require(conversation.messageNodes.none { it.messages.any { message -> message.hasBase64Part() } })
        return ConversationEntity(
            id = conversation.id.toString(),
            title = conversation.title,
            nodes = "[]",  // nodes 现在存储在单独的表中
            createAt = conversation.createAt.toEpochMilli(),
            updateAt = conversation.updateAt.toEpochMilli(),
            assistantId = conversation.assistantId.toString(),
            chatSuggestions = JsonInstant.encodeToString(conversation.chatSuggestions).replaceLoneSurrogates(),
            isPinned = conversation.isPinned,
            customSystemPrompt = conversation.customSystemPrompt ?: "",
            modeInjectionIds = JsonInstant.encodeToString(conversation.modeInjectionIds),
            lorebookIds = JsonInstant.encodeToString(conversation.lorebookIds),
            workspaceCwd = conversation.workspaceCwd ?: "",
            folderId = conversation.folderId?.toString() ?: "",
            type = conversation.type,
            groupConfig = conversation.groupConfig?.let { GroupChat.encodeConfig(it).replaceLoneSurrogates() }.orEmpty(),
            groupCards = conversation.groupCards?.let { GroupChat.encodeRoleCards(it).replaceLoneSurrogates() }.orEmpty(),
        )
    }

    fun conversationEntityToConversation(
        conversationEntity: ConversationEntity,
        messageNodes: List<MessageNode>
    ): Conversation {
        return Conversation(
            id = Uuid.parse(conversationEntity.id),
            title = conversationEntity.title,
            messageNodes = messageNodes.filter { it.messages.isNotEmpty() },
            createAt = Instant.ofEpochMilli(conversationEntity.createAt),
            updateAt = Instant.ofEpochMilli(conversationEntity.updateAt),
            assistantId = Uuid.parse(conversationEntity.assistantId),
            chatSuggestions = JsonInstant.decodeFromString(conversationEntity.chatSuggestions),
            isPinned = conversationEntity.isPinned,
            customSystemPrompt = conversationEntity.customSystemPrompt.ifEmpty { null },
            modeInjectionIds = JsonInstant.decodeFromString(conversationEntity.modeInjectionIds),
            lorebookIds = JsonInstant.decodeFromString(conversationEntity.lorebookIds),
            workspaceCwd = conversationEntity.workspaceCwd.ifEmpty { null },
            folderId = conversationEntity.folderId.ifEmpty { null }?.let { Uuid.parse(it) },
            type = conversationEntity.type.ifBlank { GroupChat.TYPE_DIRECT },
            groupConfig = GroupChat.decodeConfig(conversationEntity.groupConfig),
            groupCards = GroupChat.decodeRoleCards(conversationEntity.groupCards),
        )
    }

    fun getPinnedConversations(): Flow<List<Conversation>> {
        return conversationDAO
            .getPinnedConversations()
            .map { flow ->
                flow.map { entity ->
                    conversationEntityToConversation(entity, emptyList())
                }
            }
    }

    suspend fun updatePinStatus(conversationId: Uuid, isPinned: Boolean) {
        conversationDAO.updatePinStatus(
            id = conversationId.toString(),
            isPinned = isPinned,
        )
    }

    suspend fun updateConversationAssistant(conversationId: Uuid, assistantId: Uuid) {
        conversationDAO.updateAssistantId(conversationId.toString(), assistantId.toString())
    }

    /**
     * 单列更新会话的文件夹归属，folderId 为 null 表示移出文件夹（未归类）。
     */
    suspend fun updateConversationFolderId(conversationId: Uuid, folderId: Uuid?) {
        conversationDAO.updateFolderId(
            id = conversationId.toString(),
            folderId = folderId?.toString() ?: ""
        )
    }

    /**
     * 抽屉列表用的轻量投影 → [Conversation]。
     *
     * **刻意不读 `group_cards`**（[LightConversationEntity] 与那 7 条手写列名列表里都没有
     * 这一列）：抽屉一行不显示角色卡，把可能很大的 persona blob 拉进每一行只是白付内存与
     * 带宽。代价是这里产出的 [Conversation] 的 `groupCards` 恒为 `null`——这不会把已落库的
     * 卡片抹掉，因为抽屉侧的写操作（置顶 / 移助手 / 移文件夹）全是**单列 UPDATE**
     * （`ConversationDAO.updatePinStatus` / `updateAssistantId` / `updateFolderId`），
     * 重生成标题也先用 `getConversationById` 取回完整会话，没有任何一条路径会拿这份轻量对象
     * 去整行覆盖。
     */
    private fun conversationSummaryToConversation(entity: LightConversationEntity): Conversation {
        return Conversation(
            id = Uuid.parse(entity.id),
            assistantId = Uuid.parse(entity.assistantId),
            title = entity.title,
            isPinned = entity.isPinned,
            createAt = Instant.ofEpochMilli(entity.createAt),
            updateAt = Instant.ofEpochMilli(entity.updateAt),
            messageNodes = emptyList(),
            folderId = entity.folderId.ifEmpty { null }?.let { Uuid.parse(it) },
            type = entity.type.ifBlank { GroupChat.TYPE_DIRECT },
            groupConfig = GroupChat.decodeConfig(entity.groupConfig),
        )
    }

    private suspend fun loadMessageNodes(conversationId: String): List<MessageNode> {
        return database.withTransaction {
            val nodes = mutableListOf<MessageNode>()
            var offset = 0
            val pageSize = 64
            while (true) {
                val page = try {
                    messageNodeDAO.getNodesOfConversationPaged(conversationId, pageSize, offset)
                } catch (e: SQLiteBlobTooBigException) {
                    e.printStackTrace()
                    offset += pageSize
                    continue
                } catch (e: IllegalStateException) {
                    e.printStackTrace()
                    offset += pageSize
                    continue
                }
                if (page.isEmpty()) break
                page.forEach { entity ->
                    val messages = decodeNodeMessages(entity) ?: return@forEach
                    val nodeId = Uuid.parse(entity.id)
                    nodes.add(
                        MessageNode(
                            id = nodeId,
                            messages = messages,
                            selectIndex = entity.selectIndex,
                        )
                    )
                }
                offset += page.size
            }
            nodes
        }
    }

    private fun decodeNodeMessages(entity: MessageNodeEntity): List<UIMessage>? {
        try {
            return JsonInstant.decodeFromString<List<UIMessage>>(entity.messages)
        } catch (e: SerializationException) {
            // 旧版本写入的落单代理字符可能吞掉了 JSON 里的引号或反斜杠，先尝试还原
            val repaired = entity.messages.splitSqliteMergedSurrogates()
            if (repaired != entity.messages) {
                try {
                    return JsonInstant.decodeFromString<List<UIMessage>>(repaired).also {
                        Log.w(TAG, "decodeNodeMessages: repaired node ${entity.id}", e)
                    }
                } catch (_: SerializationException) {
                }
            }
            Log.e(TAG, "decodeNodeMessages: skip broken node ${entity.id}", e)
            return null
        }
    }

    private suspend fun saveMessageNodes(conversationId: String, nodes: List<MessageNode>) {
        // 分批序列化和写入：长对话整份 JSON 可能有几十 MB，不能一次全部放在内存里
        nodes.asSequence().withIndex().chunked(SAVE_NODES_BATCH_SIZE).forEach { batch ->
            messageNodeDAO.insertAll(
                batch.map { (index, node) ->
                    MessageNodeEntity(
                        id = node.id.toString(),
                        conversationId = conversationId,
                        nodeIndex = index,
                        messages = JsonInstant.encodeToString(node.messages).replaceLoneSurrogates(),
                        selectIndex = node.selectIndex
                    )
                }
            )
        }
    }
}

/**
 * 轻量级的会话查询结果，不包含 nodes 和 suggestions 字段。
 *
 * 同样**不含 `group_cards`**：抽屉列表不显示角色卡，`persona` 可能有整段系统提示词那么长，
 * 把它拉进每一行只是白付内存与带宽。抽屉侧的全部写操作都是单列 UPDATE，不会用这份投影
 * 整行覆盖会话行（见 [conversationSummaryToConversation] 的说明）。
 */
data class LightConversationEntity(
    val id: String,
    val assistantId: String,
    val title: String,
    val isPinned: Boolean,
    val createAt: Long,
    val updateAt: Long,
    val folderId: String = "",
    val type: String = GroupChat.TYPE_DIRECT,
    val groupConfig: String = "",
)

data class ConversationPageResult(
    val items: List<Conversation>,
    val nextOffset: Int?,
)
