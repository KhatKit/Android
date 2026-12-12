package heizige.kk.khatkit.app.feature.chat

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.effect.scroll.mochiVelocityBlur
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import heizige.kk.khatkit.app.core.ui.components.ui.KkScrollEdgeExtent
import heizige.kk.khatkit.app.core.ui.components.ui.kkScrollEdgeFade
import heizige.kk.khatkit.uikit.mochi.MochiTooltipIconButton
import heizige.kk.khatkit.uikit.mochi.KkSurface
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.content.MochiBlurVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import ui.feice.mochi.basic.MochiButtonStyle
import androidx.compose.material3.Text
import heizige.kk.khatkit.app.core.util.plus
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalScrollCaptureInProgress
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.ai.core.MessageRole
import heizige.kk.khatkit.ai.provider.Model
import ui.feice.mochi.theme.MochiTheme
import heizige.kk.khatkit.app.core.data.model.GroupRole
import androidx.compose.ui.util.fastCoerceAtLeast
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.datastore.getAssistantById
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.model.MessageNode
import heizige.kk.khatkit.app.feature.chat.data.ChatError
import heizige.kk.khatkit.app.core.ui.components.message.ChatMessage
import heizige.kk.khatkit.app.core.ui.components.message.ChatBubblePadding
import heizige.kk.khatkit.app.core.ui.components.message.ChatBubbleShape
import heizige.kk.khatkit.app.core.ui.components.message.ChatMessageSpeakerBadge
import heizige.kk.khatkit.app.core.ui.components.message.chatMessageTextStyle
import heizige.kk.khatkit.app.core.ui.components.message.chatMessageBubbleColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.font.FontWeight
import heizige.kk.khatkit.app.feature.chat.components.ui.ErrorCardsDisplay
import heizige.kk.khatkit.app.feature.chat.components.ui.ListSelectableItem
import heizige.kk.khatkit.app.core.ui.components.ui.RabbitLoadingIndicator
import heizige.kk.khatkit.app.feature.chat.hooks.ImeLazyListAutoScroller
import heizige.kk.khatkit.app.core.ui.theme.ChatFontProvider
import kotlin.math.roundToInt
import kotlin.uuid.Uuid
import heizige.kk.khatkit.app.core.ui.icons.automation.adsClick
import heizige.kk.khatkit.app.core.ui.icons.utility.check
import heizige.kk.khatkit.app.core.ui.icons.navigation.close
import heizige.kk.khatkit.app.core.ui.icons.navigation.keyboardArrowDown
import heizige.kk.khatkit.app.core.ui.icons.navigation.keyboardArrowUp
import heizige.kk.khatkit.app.core.ui.icons.navigation.keyboardDoubleArrowDown
import heizige.kk.khatkit.app.core.ui.icons.navigation.keyboardDoubleArrowUp
import heizige.kk.khatkit.uikit.mochi.KkFloatingToolbar
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import heizige.kk.khatkit.uikit.mochi.MochiIconButtonVariant
import heizige.kk.khatkit.app.feature.chat.data.GroupSpeakerIdentity
import heizige.kk.khatkit.app.feature.chat.helper.GroupSpeakerResolver
import heizige.kk.khatkit.app.feature.chat.data.isArchivedGroupConversation
import heizige.kk.khatkit.app.feature.chat.helper.ownsTools
import heizige.kk.khatkit.app.RouteActivity



private const val LoadingIndicatorKey = "LoadingIndicator"
private const val ScrollBottomKey = "ScrollBottomKey"

@Composable
private fun ChatLoadingIndicator(processingStatus: String?, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RabbitLoadingIndicator()
        MochiBlurVisibility(visible = processingStatus != null) {
            MochiBlurText(
                text = processingStatus.orEmpty(),
                style = MochiTheme.textStyles.body,
                color = MochiTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun ChatList(
    innerPadding: PaddingValues,
    conversation: Conversation,
    state: LazyListState,
    previewState: LazyListState,
    scrollAnchor: ChatScrollAnchorState,
    loading: Boolean,
    processingStatus: String? = null,
    previewMode: Boolean,
    previewSearchQuery: String = "",
    onPreviewSearchQueryChange: (String) -> Unit = {},
    settings: Settings,
    errors: List<ChatError> = emptyList(),
    onDismissError: (Uuid) -> Unit = {},
    onClearAllErrors: () -> Unit = {},
    onRegenerate: (UIMessage) -> Unit = {},
    onEdit: (UIMessage) -> Unit = {},
    onForkMessage: (UIMessage) -> Unit = {},
    onDelete: (UIMessage) -> Unit = {},
    onUpdateMessage: (MessageNode) -> Unit = {},
    onTranslate: ((UIMessage, java.util.Locale) -> Unit)? = null,
    onClearTranslation: (UIMessage) -> Unit = {},
    onJumpToMessage: (Int) -> Unit = {},
    onToolApproval: ((toolCallId: String, approved: Boolean, reason: String, messageId: Uuid, branchId: Uuid?) -> Unit)? = null,
    onToolAnswer: ((toolCallId: String, answer: String, messageId: Uuid, branchId: Uuid?) -> Unit)? = null,
    /**
     * 旧群聊按类型归档，即使配置缺失也不能修改消息。
     */
    groupChat: Boolean = conversation.isArchivedGroupConversation(),
) {
    MochiBlurCrossfade(targetState = previewMode) { target ->
        if (target) {
            ChatListPreview(
                innerPadding = innerPadding,
                state = previewState,
                conversation = conversation,
                settings = settings,
                searchQuery = previewSearchQuery,
                onSearchQueryChange = onPreviewSearchQueryChange,
                onJumpToMessage = onJumpToMessage,
                groupChat = groupChat,
            )
        } else {
            ChatListNormal(
                innerPadding = innerPadding,
                conversation = conversation,
                state = state,
                scrollAnchor = scrollAnchor,
                loading = loading,
                processingStatus = processingStatus,
                settings = settings,
                errors = errors,
                onDismissError = onDismissError,
                onClearAllErrors = onClearAllErrors,
                onRegenerate = onRegenerate,
                onEdit = onEdit,
                onForkMessage = onForkMessage,
                onDelete = onDelete,
                onUpdateMessage = onUpdateMessage,
                onTranslate = onTranslate,
                onClearTranslation = onClearTranslation,
                onToolApproval = onToolApproval,
                onToolAnswer = onToolAnswer,
                groupChat = groupChat,
            )
        }
    }
}

/**
 * 气泡上显示的模型（模型名 + 模型图标 + 「更多」面板里的模型行）。
 *
 * ## 口径：**消息自己记的调用记录优先**
 *
 * 这个函数回答的是「**这条消息当时是被哪个模型答的**」，不是「这个角色现在该用哪个模型」。
 * 后者是 [resolveGroupTurnModelId]（生成侧）的事。两个问题在群聊里会分叉：
 *
 * - `41642ecd` 之前生成的群聊消息，`message.modelId` 记的是**助手**绑的模型（那时生成侧
 *   只读 `assistant.chatModelId`）；那条消息的真相就是这个助手模型，而当时角色绑定可能
 *   已经是另一个模型。让角色绑定优先就会给这批历史消息**显示一个当时没被调用过的模型**。
 * - `GroupRole.modelId` 是用户可改的：**今天的绑定不等于当初那次调用**。所以它不能反过来
 *   覆盖一条已经记下来的调用记录。
 *
 * 因此判据是：
 *
 * 1. **[messageModelId] 非 null 就用它**，它是生成侧写进去的**实际**调用模型
 *    （`GenerationLoop.kt:465` 写 `modelId = model.id`；流式与非流式两条路都在
 *    `StreamChunkHandler.kt:77` / `:341` 写同一个值；provider failover 走
 *    `GenerationLoop.kt:144` 的 `candidateModel`，记的仍然是真正服务了这次响应的那一个）。
 * 2. **它指向的模型已被删掉，就返回 null**——不拿角色绑定去顶替。我们确知有个模型答过这条
 *    消息、只是叫不出名字；拿今天的绑定填上去等于又造一次同样的假记录。这与单聊
 *    `messageModelId?.let(modelById::get)`「查不到即 null」是同一条口径。
 * 3. **只有 [messageModelId] 为 null 时才回落角色绑定**（兜底，不是主路径）：`model_id`
 *    为 null / 空串 / 不是合法 Uuid / 指向已删模型，四种都返回 null。真的会走到这里的群聊消息
 *    是存在的——`GroupTurnCoordinator.errorNode`（`:368`）造的失败节点带着真实 `roleId` 却
 *    没有 `modelId`，另外还有极老的会话与第三方导入的数据。
 *
 * ## 单聊逐字不变
 *
 * [role] 为 null 时本函数等价于 `messageModelId?.let(modelById::get)`：
 * `messageModelId` 非 null 走第 1 条得 `modelById[messageModelId]`，为 null 则第 3 条的
 * 角色链整体在 null 上求值、结果为 null。单聊 `role` 恒为 null（`ChatList.kt` 的调用点要
 * `speaker?.roleId != null` 才查 `config.roles`），所以单聊与群聊用户消息的结果与 C1 之前
 * 那一句完全相同。
 *
 * 纯函数：不碰 Compose / 数据库，因此可用 JVM 单测钉死（见 `GroupMessageModelTest`）。
 *
 * @param messageModelId 消息自己记的 `modelId`（生成侧写进去的**实际**调用模型）。
 * @param role 这条消息的发言角色；单聊与群聊里的用户消息都是 null。
 * @param modelById `Model.id` → `Model` 的索引。
 */
internal fun resolveMessageModel(
    messageModelId: Uuid?,
    role: GroupRole?,
    modelById: Map<Uuid, Model>,
): Model? {
    // 有据可查的调用记录：查不到就是查不到，不回落角色绑定。
    if (messageModelId != null) return modelById[messageModelId]
    // 完全没有记录时才猜：角色绑定是用户可写的字符串，仍要过空白 / 合法 Uuid / 存在性三关。
    return role?.modelId
        ?.takeIf { it.isNotBlank() }
        ?.let { runCatching { Uuid.parse(it) }.getOrNull() }
        ?.let(modelById::get)
}

/**
 * 滚动条滑块需要的三份读数，收成一份**不可变快照**，供 `derivedStateOf` 缓存。
 *
 * 抽成 data class 而不是三个散值，是为了让 `derivedStateOf` 的相等判定有意义：三个
 * Int/Float 组成一个值对象，滚动期间它只在真正变化时（索引/偏移量真的动了）才产生
 * 新实例，不会因为「每帧重新算了一遍同样的数」而把下游全部叫醒。
 *
 * @param total 列表总条数（下限 1）。
 * @param visible 当前可见条数（下限 1）。
 * @param progress 0f = 顶部，1f = 底部；已到底为 1f、已到顶为 0f。
 */
internal data class ScrollbarMetrics(
    val total: Int,
    val visible: Int,
    val progress: Float,
)

/**
 * 从 [LazyListState] 读出滚动条几何量。**只能在非组合作用域调用**（这里是
 * `derivedStateOf` 的计算体与 draw lambda）——组合期直读 `layoutInfo` /
 * `firstVisibleItemIndex` / `firstVisibleItemScrollOffset` 会触发 lint 的
 * `FrequentlyChangingValue`，且会让整个聊天列表每滚一帧重组一次。
 *
 * 算法与 `d2be1c3f` / `2dd06a06` 落地的版本逐字一致：纯索引比例，首项按像素高度折算
 * 成 0f..1f 的偏移分数，端点由 `canScrollForward` / `canScrollBackward` 强制贴边。
 */
private fun LazyListState.scrollbarMetrics(): ScrollbarMetrics {
    val info = layoutInfo
    val total = info.totalItemsCount.coerceAtLeast(1)
    val visible = info.visibleItemsInfo.size.coerceAtLeast(1)
    val firstIndex = firstVisibleItemIndex
    val firstSize = info.visibleItemsInfo.firstOrNull { it.index == firstIndex }
        ?.size?.coerceAtLeast(1) ?: 1
    val offsetFraction = (firstVisibleItemScrollOffset.toFloat() / firstSize).coerceIn(0f, 1f)
    return ScrollbarMetrics(
        total = total,
        visible = visible,
        progress = resolveScrollbarProgress(
            total = total,
            firstIndex = firstIndex,
            offsetFraction = offsetFraction,
            canScrollForward = canScrollForward,
            canScrollBackward = canScrollBackward,
        ),
    )
}

/**
 * 滑块进度：`(首项索引 + 首项内偏移分数) / (总条数 - 1)`，再由两个端点标志强制贴边。
 *
 * 单独抽成纯函数是为了能在 JVM 单测里逐条钉死这套算术（见 `ChatListScrollbarTest`）——
 * 它决定滑块画在哪，没法靠仪器测试之外的手段验证，只能把公式本身变成可断言的输入输出。
 * 公式逐字取自 `d2be1c3f` 落地的版本，**没有**改成别的口径。
 *
 * @param total 总条数，至少为 1。
 * @param firstIndex 当前首个可见项的索引。
 * @param offsetFraction 首项内部的滚动偏移，占首项高度的比例，已夹在 0f..1f。
 * @param canScrollForward 是否还能继续往下滚（false 表示已到底）。
 * @param canScrollBackward 是否还能往上滚（false 表示已到顶）。
 */
internal fun resolveScrollbarProgress(
    total: Int,
    firstIndex: Int,
    offsetFraction: Float,
    canScrollForward: Boolean,
    canScrollBackward: Boolean,
): Float {
    var progress = if (total > 1) {
        ((firstIndex + offsetFraction) / (total - 1)).coerceIn(0f, 1f)
    } else {
        0f
    }
    if (!canScrollForward) progress = 1f
    if (!canScrollBackward) progress = 0f
    return progress
}

@Composable
private fun ChatListNormal(
    innerPadding: PaddingValues,
    conversation: Conversation,
    state: LazyListState,
    scrollAnchor: ChatScrollAnchorState,
    loading: Boolean,
    processingStatus: String? = null,
    settings: Settings,
    errors: List<ChatError>,
    onDismissError: (Uuid) -> Unit,
    onClearAllErrors: () -> Unit,
    onRegenerate: (UIMessage) -> Unit,
    onEdit: (UIMessage) -> Unit,
    onForkMessage: (UIMessage) -> Unit,
    onDelete: (UIMessage) -> Unit,
    onUpdateMessage: (MessageNode) -> Unit,
    onTranslate: ((UIMessage, java.util.Locale) -> Unit)?,
    onClearTranslation: (UIMessage) -> Unit,
    onToolApproval: ((toolCallId: String, approved: Boolean, reason: String, messageId: Uuid, branchId: Uuid?) -> Unit)? = null,
    onToolAnswer: ((toolCallId: String, answer: String, messageId: Uuid, branchId: Uuid?) -> Unit)? = null,
    groupChat: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val loadingState by rememberUpdatedState(loading)
    var isRecentScroll by remember { mutableStateOf(false) }
    val conversationUpdated by rememberUpdatedState(conversation)
    val density = LocalDensity.current
    // LocalActivity 才是 activity-compose 认可的取法（LocalContext as? Activity 在 ComposeView
    // 或多 Activity 场景下可能拿到非 Activity 上下文）
    val activity = LocalActivity.current as? heizige.kk.khatkit.app.RouteActivity

    DisposableEffect(Unit) {
        val listener: (Boolean) -> Boolean = { isVolumeUp ->
            if (settings.displaySetting.enableVolumeKeyScroll) {
                val bottomPaddingPx = with(density) {
                    innerPadding.calculateBottomPadding().toPx()
                }
                val scrollAmount = (state.layoutInfo.viewportSize.height - bottomPaddingPx) *
                    settings.displaySetting.volumeKeyScrollRatio
                scope.launch { state.scrollBy(if (isVolumeUp) -scrollAmount else scrollAmount) }
                true
            } else false
        }
        activity?.volumeKeyListeners?.add(listener)
        onDispose {
            activity?.volumeKeyListeners?.remove(listener)
        }
    }

    fun List<LazyListItemInfo>.isAtBottom(): Boolean {
        val lastItem = lastOrNull() ?: return false
        if (lastItem.key != ScrollBottomKey) return false
        val inputBarHeight = with(density) { innerPadding.calculateBottomPadding().roundToPx() }
        val inputTop = state.layoutInfo.viewportEndOffset - inputBarHeight
        return lastItem.offset + lastItem.size <= inputTop + 8
    }

    // 聊天选择
    val selectedItems = remember { mutableStateListOf<Uuid>() }
    var selecting by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }

    // 自动跟随键盘滚动
    ImeLazyListAutoScroller(lazyListState = state, canScroll = scrollAnchor::allowsImeScroll)
    val lastNodeMinHeight = scrollAnchor.rememberLastNodeMinHeight(
        listState = state,
        nodes = conversation.messageNodes,
        bottomKey = ScrollBottomKey,
    )

    // 对话大小警告对话框
    val sizeInfo = rememberConversationSizeInfo(conversation)
    var showSizeWarningDialog by rememberSaveable(conversation.id) { mutableStateOf(true) }
    if (sizeInfo.showWarning && showSizeWarningDialog) {
        ConversationSizeWarningDialog(
            sizeInfo = sizeInfo,
            onDismiss = { showSizeWarningDialog = false }
        )
    }

    val assistant = remember(settings.assistants, conversation.assistantId) {
        settings.getAssistantById(conversation.assistantId)
    }
    val assistantById = remember(settings.assistants) {
        settings.assistants.associateBy { it.id }
    }
    val modelById = remember(settings.providers) {
        settings.providers
            .flatMap { it.models }
            .associateBy { it.id }
    }
    val groupConfig = conversation.groupConfig
    val lastMessageIndex = conversation.messageNodes.lastIndex
    // 末条助手消息的 sourceMessage/sourceBranch：branch = 当前会话里最后一条用户消息的 id。
    // 只用于向上传递给 ChatPage → vm.handleToolApproval/handleToolAnswer，
    // 与 pendingApproval() 里的口径保持一致（currentMessages.lastOrNull { USER }?.id）。
    val lastUserBranchId = remember(conversation.messageNodes) {
        conversation.messageNodes.map { it.currentMessage }
            .lastOrNull { it.role == MessageRole.USER }?.id
    }
    val initialMessageIds = remember(conversation.id) {
        conversation.messageNodes.mapTo(mutableSetOf()) { it.id }
    }

    Box(
        modifier = Modifier
            .fillMaxSize(),
    ) {
        // 自动跟随到底部。
        // 旧写法只在「已经贴底」这个事实变成 true 时补一次滚动；流式输出里内容一直在长，
        // 贴底之后立刻又不贴底，flow 不会再发 true，于是整段生成期间列表都不跟随（生成完才落底）。
        // 改成粘性跟随：用户往上滚就脱钩，滚回底部再挂钩；挂钩期间每次布局都重新贴底。
        if (scrollAnchor.followReply) {
            val loadingNow by rememberUpdatedState(loadingState)
            val lastIndexNow by rememberUpdatedState(conversationUpdated.messageNodes.lastIndex)
            var followBottom by remember(state) { mutableStateOf(true) }
            LaunchedEffect(scrollAnchor.scrollRequest) {
                if (scrollAnchor.scrollRequest > 0) followBottom = true
            }
            LaunchedEffect(state, scrollAnchor) {
                snapshotFlow { state.layoutInfo }.collect { info ->
                    val atBottom = info.visibleItemsInfo.isAtBottom()
                    when {
                        atBottom -> followBottom = true
                        state.isScrollInProgress -> followBottom = false
                    }
                    if (loadingNow && followBottom && !atBottom && !state.isScrollInProgress) {
                        state.requestScrollToItem(lastIndexNow + 10)
                    }
                }
            }
        }

        // 判断最近是否滚动
        LaunchedEffect(state.isScrollInProgress) {
            if (state.isScrollInProgress) {
                isRecentScroll = true
                delay(1500)
                isRecentScroll = false
            } else {
                delay(1500)
                isRecentScroll = false
            }
        }

        ChatFontProvider(displaySetting = settings.displaySetting) {
            LazyColumn(
                state = state,
                contentPadding = PaddingValues(16.dp) + innerPadding,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    // 底边从悬浮输入栏顶上 24dp 一直渐隐到屏幕底，
                    // 滚到最新一条时底边是实的。
                    .kkScrollEdgeFade(
                        state = state,
                        top = 0.dp,
                        bottom = innerPadding.calculateBottomPadding() + KkScrollEdgeExtent,
                    )
                    .mochiVelocityBlur(state, enabled = !rememberKkReduceMotion()),
                flingBehavior = MochiScrollDefaults.flingBehavior(),
            ) {
                itemsIndexed(
                    items = conversation.messageNodes,
                    key = { _, item -> item.id },
                    // Message layouts contain very different measurement trees (plain text,
                    // reasoning and tool output). Content types let LazyColumn reuse a compatible
                    // slot while flinging instead of subcomposing an unrelated row.
                    contentType = { _, node -> node.currentMessage.role },
                ) { index, node ->
                    Column(
                        modifier = if (index == lastMessageIndex) Modifier.chatAnchorMinHeight(lastNodeMinHeight) else Modifier,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ListSelectableItem(
                            key = node.id,
                            modifier = if (node.id == scrollAnchor.nodeId) Modifier.chatAnchorMessage(scrollAnchor) else Modifier,
                            onSelectChange = {
                                if (!selectedItems.contains(node.id)) {
                                    selectedItems.add(node.id)
                                } else {
                                    selectedItems.remove(node.id)
                                }
                            },
                            selectedKeys = selectedItems,
                            enabled = selecting,
                        ) {
                            val currentMessage = node.currentMessage
                            // 群聊：这条消息是谁说的由 role_id 决定，不是会话级助手。
                            val groupSpeaker = remember(currentMessage, groupConfig) {
                                GroupSpeakerResolver.resolve(currentMessage, groupConfig)
                            }
                            val speaker = groupSpeaker as? GroupSpeakerIdentity.Group
                            // 群聊切角色必须换助手（头像/名字跟着角色走）；单聊保持会话级助手原样。
                            // 解析口径与发言时挑角色助手一致（`Uuid.parse(role.assistantId)`），
                            // 但这里必须 runCatching：配置里的 assistantId 非法不能让列表崩掉。
                            val messageAssistant = remember(speaker?.assistantId, assistant, assistantById) {
                                val roleAssistantId = speaker?.assistantId
                                    ?.let { runCatching { Uuid.parse(it) }.getOrNull() }
                                    ?.let { assistantById[it] }
                                roleAssistantId ?: assistant
                            }
                            // 群聊气泡显示的模型：这条消息自己记的 modelId（= 当时实际调用的模型）
                            // 优先，缺失时才回落角色的 model_id。单聊 role 恒为 null，走的就是
                            // `message.modelId?.let(modelById::get)`，与 C1 之前一字不差。
                            val messageModel = remember(
                                currentMessage.modelId,
                                speaker?.roleId,
                                groupConfig,
                                modelById,
                            ) {
                                resolveMessageModel(
                                    messageModelId = currentMessage.modelId,
                                    role = speaker?.roleId
                                        ?.let { roleId -> groupConfig?.roles?.firstOrNull { it.id == roleId } },
                                    modelById = modelById,
                                )
                            }
                            ChatMessage(
                                node = node,
                                animateEntry = node.id !in initialMessageIds && currentMessage.role == MessageRole.USER,
                                model = messageModel,
                                assistant = messageAssistant,
                                loading = loading && index == lastMessageIndex,
                                speakerName = speaker?.displayName,
                                speakerBadge = speaker?.badge,
                                speakerBadgeIsError = speaker?.isError == true,
                                groupChat = groupChat,
                                // 群聊下这几个动作既不显示（见 ChatMessage）也不触发，双保险。
                                onRegenerate = {
                                    if (!groupChat) onRegenerate(currentMessage)
                                },
                                onGroupResume = null,
                                onEdit = {
                                    if (!groupChat) {
                                        onEdit(currentMessage)
                                    }
                                },
                                onFork = {
                                    if (!groupChat) onForkMessage(currentMessage)
                                },
                                onDelete = {
                                    if (!groupChat) onDelete(currentMessage)
                                },
                                onShare = {
                                    selecting = true  // 使用 CoroutineScope 延迟状态更新
                                    selectedItems.clear()
                                    selectedItems.addAll(conversation.messageNodes.map { it.id }
                                        .subList(0, conversation.messageNodes.indexOf(node) + 1))
                                },
                                onUpdate = {
                                    if (!groupChat) onUpdateMessage(it)
                                },
                                onTranslate = onTranslate.takeUnless { groupChat },
                                onClearTranslation = { if (!groupChat) onClearTranslation(it) },
                                onToolApproval = if (!groupChat && index == lastMessageIndex && currentMessage.role == MessageRole.ASSISTANT
                                    && conversation.ownsTools(currentMessage, lastUserBranchId)) {
                                    onToolApproval?.let { cb ->
                                        { toolCallId: String, approved: Boolean, reason: String ->
                                            cb(toolCallId, approved, reason, currentMessage.id, lastUserBranchId)
                                        }
                                    }
                                } else null,
                                onToolAnswer = if (!groupChat && index == lastMessageIndex && currentMessage.role == MessageRole.ASSISTANT
                                    && conversation.ownsTools(currentMessage, lastUserBranchId)) {
                                    onToolAnswer?.let { cb ->
                                        { toolCallId: String, answer: String ->
                                            cb(toolCallId, answer, currentMessage.id, lastUserBranchId)
                                        }
                                    }
                                } else null,
                                lastMessage = index == lastMessageIndex,
                            )
                        }
                        if (loading && index == lastMessageIndex) {
                            ChatLoadingIndicator(processingStatus, Modifier.align(Alignment.CenterHorizontally))
                        }
                    }
                }

                if (loading && conversation.messageNodes.isEmpty()) {
                    item(LoadingIndicatorKey) {
                        ChatLoadingIndicator(processingStatus)
                    }
                }

                // 为了能正确滚动到这
                item(ScrollBottomKey) {
                    Spacer(
                        Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // 错误消息卡片
            ErrorCardsDisplay(
                errors = errors,
                onDismissError = onDismissError,
                onClearAllErrors = onClearAllErrors,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(5f)
            )

            // 完成选择
            MochiBlurVisibility(
                visible = selecting,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = -(48).dp),
            ) {
                KkFloatingToolbar(
                    expanded = true,
                ) {
                    MochiTooltipIconButton(
                        text = stringResource(R.string.a11y_clear_selection),
                        style = MochiButtonStyle.Filled,
                        onClick = {
                            selecting = false
                            selectedItems.clear()
                        },
                    ) { Icon(close, null) }
                    MochiTooltipIconButton(
                        text = if (selectedItems.isEmpty()) stringResource(R.string.a11y_select_all) else stringResource(R.string.a11y_deselect_all),
                        style = MochiButtonStyle.Filled,
                        onClick = {
                            if (selectedItems.isNotEmpty()) selectedItems.clear()
                            else selectedItems.addAll(conversation.messageNodes.map { it.id })
                        },
                    ) { Icon(adsClick, null) }
                    MochiTooltipIconButton(
                        text = stringResource(R.string.confirm),
                        style = MochiButtonStyle.Filled,
                        onClick = {
                            selecting = false
                            if (conversation.messageNodes.any { it.id in selectedItems }) showExportSheet = true
                        },
                    ) { Icon(check, null) }
                }
            }

            // 导出对话框
            ChatExportSheet(
                visible = showExportSheet,
                onDismissRequest = {
                    showExportSheet = false
                    selectedItems.clear()
                },
                conversation = conversation,
                selectedMessages = conversation.messageNodes.filter { it.id in selectedItems }
                    .map { it.currentMessage }
            )

            val captureProgress = LocalScrollCaptureInProgress.current

            // 消息快速跳转
            MessageJumper(
                show = isRecentScroll && !state.isScrollInProgress && settings.displaySetting.showMessageJumper && !captureProgress,
                onLeft = settings.displaySetting.messageJumperOnLeft,
                scope = scope,
                state = state
            )

        }
    }
}

/**
 * 提取包含搜索词的文本片段，确保匹配词在开头可见
 */
private fun extractMatchingSnippet(
    text: String,
    query: String
): String {
    if (query.isBlank()) {
        return text
    }

    val matchIndex = text.indexOf(query, ignoreCase = true)
    if (matchIndex == -1) {
        return text
    }

    // 直接从匹配词开始显示，确保匹配词在最前面
    val snippet = text.substring(matchIndex)

    // 只在前面有内容时添加省略号
    return if (matchIndex > 0) {
        "...$snippet"
    } else {
        snippet
    }
}

private fun buildHighlightedText(
    text: String,
    query: String,
    highlightColor: Color,
    highlightContentColor: Color,
): AnnotatedString {
    if (query.isBlank()) {
        return AnnotatedString(text)
    }

    return buildAnnotatedString {
        var startIndex = 0
        var index = text.indexOf(query, startIndex, ignoreCase = true)

        while (index >= 0) {
            // 添加高亮前的文本
            append(text.substring(startIndex, index))

            // 添加高亮文本
            withStyle(
                style = SpanStyle(
                    background = highlightColor,
                    color = highlightContentColor
                )
            ) {
                append(text.substring(index, index + query.length))
            }

            startIndex = index + query.length
            index = text.indexOf(query, startIndex, ignoreCase = true)
        }

        // 添加剩余文本
        if (startIndex < text.length) {
            append(text.substring(startIndex))
        }
    }
}

@Composable
private fun ChatListPreview(
    innerPadding: PaddingValues,
    state: LazyListState,
    conversation: Conversation,
    settings: Settings,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onJumpToMessage: (Int) -> Unit,
    /**
     * 与 [ChatList] 一致，保留旧群聊的发言者显示。
     */
    groupChat: Boolean = conversation.isArchivedGroupConversation(),
) {
    val groupConfig = conversation.groupConfig
    // 过滤消息，同时保留原始 index 避免后续 O(n) indexOf 查找
    // 对话地图可能包含数千条消息；文本提取和过滤放到后台，避免每个流式 chunk 阻塞滚动和搜索输入。
    val filteredMessages by produceState(
        initialValue = emptyList<Pair<Int, MessageNode>>(),
        key1 = conversation.messageNodes,
        key2 = searchQuery,
    ) {
        value = withContext(Dispatchers.Default) {
            if (searchQuery.isBlank()) {
                conversation.messageNodes.mapIndexed { index, node -> index to node }
            } else {
                conversation.messageNodes.mapIndexed { index, node -> index to node }
                    .filter { (_, node) ->
                        node.currentMessage.toText().contains(searchQuery, ignoreCase = true)
                    }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        // 消息预览
        LazyColumn(
            contentPadding = PaddingValues(16.dp) + innerPadding,
            state = state,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .mochiVelocityBlur(state, enabled = !rememberKkReduceMotion()),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        ) {
            itemsIndexed(
                items = filteredMessages,
                key = { _, item -> item.second.id },
                contentType = { _, item -> item.second.currentMessage.role },
            ) { _, (originalIndex, node) ->
                val message = node.currentMessage
                val isUser = message.role == heizige.kk.khatkit.ai.core.MessageRole.USER
                // 群聊：预览片段必须带说话者，否则搜出来的三段话长得一模一样，谁说的完全分不出来。
                // 口径与气泡层共用同一个解析器（`GroupSpeakerResolver.resolve`），单聊恒为 null。
                val speaker = remember(message, groupConfig, groupChat) {
                    if (groupChat) {
                        GroupSpeakerResolver.resolve(message, groupConfig) as? GroupSpeakerIdentity.Group
                    } else {
                        null
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (!isUser) Modifier.padding(end = 24.dp) else Modifier
                        ),
                    horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
                ) {
                    // 说话者与徽章沿用气泡层同一套（群聊才显示），单聊不额外占位。
                    speaker?.let { who ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
                        ) {
                            Text(
                                text = who.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            who.badge?.let { badge ->
                                ChatMessageSpeakerBadge(text = badge, isError = who.isError)
                            }
                        }
                    }
                    // 仍只显示命中位置起的一行片段（与改动前一致），只是字体、气泡圆角与内边距、
                    // 底色和透明度改用聊天页气泡那一套；点按照旧跳到原消息。
                    val highlightColor = MaterialTheme.colorScheme.tertiaryContainer
                    val highlightContentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    val highlightedText = remember(searchQuery, message, highlightColor, highlightContentColor) {
                        buildHighlightedText(
                            text = extractMatchingSnippet(
                                text = message.toText().trim().ifBlank { "[...]" },
                                query = searchQuery,
                            ),
                            query = searchQuery,
                            highlightColor = highlightColor,
                            highlightContentColor = highlightContentColor,
                        )
                    }
                    KkSurface(
                        onClick = { onJumpToMessage(originalIndex) },
                        shape = ChatBubbleShape,
                        color = chatMessageBubbleColor(message.role, settings.displaySetting),
                    ) {
                        Column(modifier = Modifier.padding(ChatBubblePadding)) {
                            Text(
                                text = highlightedText,
                                style = chatMessageTextStyle(settings.displaySetting),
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

@Composable
private fun BoxScope.MessageJumper(
    show: Boolean,
    onLeft: Boolean,
    scope: CoroutineScope,
    state: LazyListState
) {
    MochiBlurVisibility(
        visible = show,
        modifier = Modifier.align(if (onLeft) Alignment.CenterStart else Alignment.CenterEnd),
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MochiIconButton(
                onClick = {
                    scope.launch {
                        state.scrollToItem(0)
                    }
                },
                modifier = Modifier.size(44.dp),
                variant = MochiIconButtonVariant.Tonal,
            ) {
                Icon(
                    imageVector = keyboardDoubleArrowUp,
                    contentDescription = stringResource(R.string.chat_page_scroll_to_top),
                )
            }
            MochiIconButton(
                onClick = {
                    scope.launch {
                        state.animateScrollToItem(
                            (state.firstVisibleItemIndex - 1).fastCoerceAtLeast(
                                0
                            )
                        )
                    }
                },
                modifier = Modifier.size(44.dp),
                variant = MochiIconButtonVariant.Tonal,
            ) {
                Icon(
                    imageVector = keyboardArrowUp,
                    contentDescription = stringResource(R.string.chat_page_scroll_previous),
                )
            }
            MochiIconButton(
                onClick = {
                    scope.launch {
                        state.animateScrollToItem(state.firstVisibleItemIndex + 1)
                    }
                },
                modifier = Modifier.size(44.dp),
                variant = MochiIconButtonVariant.Tonal,
            ) {
                Icon(
                    imageVector = keyboardArrowDown,
                    contentDescription = stringResource(R.string.chat_page_scroll_next),
                )
            }
            MochiIconButton(
                onClick = {
                    scope.launch {
                        state.scrollToItem(state.layoutInfo.totalItemsCount - 1)
                    }
                },
                modifier = Modifier.size(44.dp),
                variant = MochiIconButtonVariant.Tonal,
            ) {
                Icon(
                    imageVector = keyboardDoubleArrowDown,
                    contentDescription = stringResource(R.string.chat_page_scroll_to_bottom),
                )
            }
        }
    }
}
