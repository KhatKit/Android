package heizige.kk.khatkit.app.core.ui.components.message

import heizige.kk.khatkit.uikit.mochi.MochiTextButton
import heizige.kk.khatkit.uikit.mochi.rememberKkHaptics
import heizige.kk.khatkit.uikit.mochi.KkSurface
import heizige.kk.khatkit.uikit.mochi.MochiHorizontalDivider
import ui.feice.mochi.effect.content.MochiBlurVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import ui.feice.mochi.shape.MochiRoundedRectangle
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import heizige.kk.khatkit.app.feature.genui.GenerativeUiCard
import heizige.kk.khatkit.app.feature.genui.data.GENERATIVE_UI_TOOL_NAME
import androidx.compose.runtime.LaunchedEffect
import ui.feice.mochi.basic.rememberMochiSheetState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import heizige.kk.khatkit.app.core.ui.components.charts.ChartCard
import heizige.kk.khatkit.app.core.ui.components.charts.ChartSpec
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import heizige.kk.khatkit.uikit.mochi.StreamingTextHistory
import heizige.kk.khatkit.uikit.mochi.rememberStreamingTextHistory
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextStyle
import heizige.kk.khatkit.app.core.data.datastore.DisplaySetting
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastForEachIndexed
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import heizige.kk.khatkit.ai.core.MessageRole
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessageAnnotation
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.ai.ui.isEmptyUIMessage
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.model.AssistantAffectScope
import heizige.kk.khatkit.app.core.data.model.MessageNode
import heizige.kk.khatkit.app.core.data.model.replaceRegexes
import heizige.kk.khatkit.app.core.ui.components.richtext.MarkdownBlock
import heizige.kk.khatkit.app.core.ui.components.richtext.buildMarkdownPreviewHtml
import heizige.kk.khatkit.app.core.ui.components.webview.WebViewContentCache
import heizige.kk.khatkit.app.core.ui.components.ui.ChainOfThought
import heizige.kk.khatkit.app.core.ui.components.ui.ExpandedContentPadding
import heizige.kk.khatkit.app.core.ui.components.ui.Favicon
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.context.LocalSettings
import heizige.kk.khatkit.app.core.ui.theme.LocalChatFontFamily
import heizige.kk.khatkit.app.core.ui.theme.rememberChatFontFamily
import heizige.kk.khatkit.app.core.ui.theme.extendColors
import heizige.kk.khatkit.app.core.util.JsonInstant
import heizige.kk.khatkit.app.core.util.openUrl
import heizige.kk.khatkit.app.core.util.urlDecode
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import heizige.kk.khatkit.uikit.mochi.kkAnimateContentSize
import heizige.kk.khatkit.uikit.mochi.LocalKkContentSizeOwner
import heizige.kk.khatkit.uikit.mochi.KkMotionSpecs
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import ui.feice.mochi.effect.content.mochiAnimateHeight
import ui.feice.mochi.list.MochiListDefaults



@Composable
fun ChatMessage(
    node: MessageNode,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    model: Model? = null,
    assistant: Assistant? = null,
    lastMessage: Boolean = false,
    animateEntry: Boolean = false,
    onFork: () -> Unit,
    onRegenerate: () -> Unit,
    /**
     * 群聊「失败续跑」入口（C1）。非 null 时由 [ChatMessageActionButtons] 渲染续跑按钮；
     * 单聊与「非失败节点」恒为 null。判定由调用方用 `GroupRetryEntry.canResume` 给出，
     * 不在这里另立一套。它同样落到 `ChatManager.regenerateAtMessage`，但只在失败角色的
     * 错误节点上开放，因此能复用同一 `round_id` 且跳过已提交 turn（见 [groupChat] KDoc）。
     */
    onGroupResume: (() -> Unit)? = null,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onUpdate: (MessageNode) -> Unit,
    onTranslate: ((UIMessage, Locale) -> Unit)? = null,
    onClearTranslation: (UIMessage) -> Unit = {},
    onToolApproval: ((toolCallId: String, approved: Boolean, reason: String) -> Unit)? = null,
    onToolAnswer: ((toolCallId: String, answer: String) -> Unit)? = null,
    /**
     * 说话者名字（群聊里是角色名，由 `GroupSpeakerResolver` 算出）。null = 不显示，
     * 单聊路径保持原样：两个既有调用点（`ChatList` / `AssistantPromptPage`）不传就是旧行为。
     */
    speakerName: String? = null,
    /** 性质徽章文本（议长 / 投票小结 / 错误）。null = 不显示。 */
    speakerBadge: String? = null,
    /** [speakerBadge] 是否是错误节点——错误徽章染成 error 色，一眼能挑出来。 */
    speakerBadgeIsError: Boolean = false,
    /**
     * 群聊会话。true 时关掉「重新生成 / 删除 / 创建分支」。判定口径由调用方用
     * `isGroupConversation(conversation)` 给出，不在这里另立一套。
     *
     * 前两个（`ChatManager.regenerateAtMessage` / `deleteMessage`）不群聊感知，会让群运行日志
     * 的账面和实际轮次错位：顶掉或删掉一条角色发言后，运行日志里那一轮仍声称该角色已提交，
     * 续跑就会跳过没人再发言的角色。
     *
     * 群聊**不是完全没有重试**：失败角色的错误节点上另有一个收窄的「失败续跑」入口
     * （`onGroupResume`，判定见 `GroupRetryEntry.canResume`）。它触发的仍是同一个
     * `ChatManager.regenerateAtMessage`，但只在「失败角色的错误节点且是全轮最后一个节点」
     * 上开放，因此复用同一 `round_id` 且跳过已提交 turn，不会顶掉已提交角色、账面对得上。
     *
     * 「创建分支」（`forkConversationAtMessage`）的**理由不一样**，别顺着上一句一起理解。
     * fork 对源会话只读——`createForkConversation` 造出新 id 后只 `saveConversation(新 id)`，
     * 一个字都不回写源会话，它**破坏不了群运行日志的账面**。真实问题是静默换会话类型：
     * `createForkConversation` 既不复制 `group_config` 也不复制 `type`，产物是一条把群聊
     * 内容摊平的**单聊**会话（角色名、议长小结、轮次账目全丢），而调用点只拿到新会话 id
     * 就直接 `navigateToChatPage` 跳过去，界面没有任何提示说明「这不是群聊分支」。
     * HTTP 侧那道门禁拒的是同一件事、用同一句口径，见
     * `GroupConversationOperationGuard.ConversationOperation.Fork`。
     */
    groupChat: Boolean = false,
) {
    val message = node.messages[node.selectIndex]
    val settings = LocalSettings.current.displaySetting
    val textStyle = chatMessageTextStyle(settings)
    var showActionsSheet by remember { mutableStateOf(false) }
    var showSelectCopySheet by remember { mutableStateOf(false) }
    val navController = LocalNavController.current
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val reduceMotion = rememberKkReduceMotion()
    val streamingHistory = rememberStreamingTextHistory(message.id.toString())
    // Tool rounds reuse the message and may already have a finishedAt from an earlier step.
    // The displayed-text history, rather than that timestamp, prevents replaying old text.
    val streaming = loading && message.role == MessageRole.ASSISTANT
    val entrance = if (message.role == MessageRole.USER) {
        outgoingMessageEntrance(message.id, animateEntry)
    } else {
        Modifier
    }

    // 身份行。C1 之前这层完全不存在：群聊里 3 个角色 + 议长 + 投票小结 + 错误节点
    // 复用同一个气泡后长得一模一样。现在只剩「说话者名字 / 性质徽章」这一档
    // （`speakerName` / `speakerBadge`，单聊下均为 null 时不占位）。
    //
    // ⚠️ 气泡旁的头像（用户侧头像列 + 助手侧 AI 图标列）已按需求**整列删除**：
    // AI 头像只在顶栏保留一处，用户头像不出现在消息流里。删除的是渲染路径本身，
    // 不是把它们隐藏 —— 隐藏会留下 28dp 的空列与 `spacedBy(8.dp)` 的空隙，气泡起始
    // 位置会整体缩进。两侧外壳因此都退化成「单列 Column」，气泡贴到页面边距起画。
    //
    // 持久化字段 `displaySetting.showUserAvatar` / `showModelIcon` **保留不动**
    // （旧数据与导入导出不破坏），只是不再有消费方；对应开关行已从双风格设置页删除。

    // 两侧共用正文渲染；操作栏单独放在气泡外，避免参与正文卡片的裁切和高度动画。
    val messageBody: @Composable () -> Unit = {
        ProvideTextStyle(textStyle) {
            val partsContent: @Composable () -> Unit = {
                key(message.id) {
                    MessagePartsBlock(
                        assistant = assistant,
                        quoteSender = speakerName?.takeIf { it.isNotBlank() },
                        role = message.role,
                        parts = message.parts,
                        annotations = message.annotations,
                        loading = streaming,
                        streamingHistory = streamingHistory,
                        model = model,
                        onToolApproval = onToolApproval,
                        onToolAnswer = onToolAnswer,
                    )
                }
            }
            if (message.role == MessageRole.USER) {
                KkSurface(
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .then(entrance)
                        .mochiAnimateHeight(shape = ChatBubbleShape, enabled = !reduceMotion),
                    shape = ChatBubbleShape,
                    color = chatMessageBubbleColor(MessageRole.USER, settings),
                    onClick = onEdit.takeUnless { groupChat },
                ) {
                    CompositionLocalProvider(LocalKkContentSizeOwner provides true) {
                        // 相册贴近气泡边缘，正文自己补足 14/9dp 的文字内缩。
                        Column(Modifier.padding(4.dp)) { partsContent() }
                    }
                }
            } else {
                partsContent()
            }

            message.translation?.let { translation ->
                CollapsibleTranslationText(
                    content = translation,
                    onClickCitation = {}
                )
            }
        }
    }

    // Keep controls outside the resizing/blurred message surface. Their hit regions must
    // follow the footer's actual layout, including while the last text batch settles.
    val messageFooter: @Composable () -> Unit = {
        val showActions = if (lastMessage) {
            !loading
        } else {
            message.parts.isEmptyUIMessage().not()
        }

        MochiBlurVisibility(visible = showActions) {
            Column {
                val previewText = remember(message.parts, message.role, assistant?.regexes) {
                    message.toText().replaceRegexes(
                        assistant = assistant,
                        scope = if (message.role == MessageRole.USER) {
                            AssistantAffectScope.USER
                        } else {
                            AssistantAffectScope.ASSISTANT
                        },
                        visual = true,
                    )
                }
                ChatMessageActionButtons(
                    message = message,
                    previewText = previewText,
                    onRegenerate = onRegenerate,
                    onGroupResume = onGroupResume,
                    node = node,
                    onUpdate = onUpdate,
                    onEdit = onEdit,
                    onSelectAndCopy = { showSelectCopySheet = true },
                    onOpenActionSheet = {
                        showActionsSheet = true
                    },
                    onTranslate = onTranslate,
                    onClearTranslation = onClearTranslation,
                    groupChat = groupChat,
                )
            }
        }

        EditedFilesList(
            parts = message.parts,
            assistant = assistant,
        )

        ProvideTextStyle(textStyle) {
            ChatMessageNerdLine(message = message)
        }
    }

    if (message.role == MessageRole.USER) {
        // 用户侧：只留一列右对齐的正文（原先的「气泡 + 右侧头像列」横排已删）。
        // 不再套 Row，因此没有 `spacedBy(8.dp)` 的列间距、也没有 28dp 头像列，
        // 气泡直接从页面右侧内边距起画（与改动前相比整体右移 36dp = 28 + 8）。
        Column(
            modifier = modifier
                .fillMaxWidth()
                // iMessage / Mochi 示例的做法：自己发的气泡左侧留白，长消息也不铺满整行
                .padding(start = 48.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // 昵称行保留：原先它与头像共用一个开关（showUserAvatarLine），开关随「删消息头像」
            // 一并删掉后这里改成无条件显示 —— 与默认开启时逐像素一致，不新增设置项。
            // 字号/字重沿用助手侧名字槽那套（脚注 + 半粗），否则两行名字一眼就能看出大小差。
            // 单聊不显示「我」的名字：名字只有在多角色（群聊）里才有辨识意义
            if (groupChat) {
                Text(
                    text = settings.userNickname.ifEmpty { stringResource(R.string.user_default_name) },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            messageBody()
            messageFooter()
        }
    } else {
        // 助手侧：只留一列正文（原先「AI 图标占左列 + 正文在右列」的横排已删）。
        // 名字 / 性质徽章仍压在气泡上方，口径见 [assistantMessageLabel]；
        // 头像只在顶栏保留一处，消息流里不再出现，气泡因此左移到页面左边距。
        Column(
            modifier = modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // 名字 + 性质徽章：群聊是角色名，单聊是助手名 / 模型名，口径见此处。
            val label = assistantMessageLabel(
                speakerName = speakerName,
                model = model,
                // 模型已被删除时 modelId 查不到模型，用节点上记的模型名快照兜底
                modelNameFallback = node.snapshotDisplayName(message.id),
                assistant = assistant,
            )
            // 单聊不显示助手名 / 模型名（同上：只在群聊里有意义），错误徽章照旧显示
            if (groupChat && (label != null || speakerBadge != null)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    label?.let { name ->
                        Text(
                            text = name,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    speakerBadge?.let { badge ->
                        ChatMessageSpeakerBadge(text = badge, isError = speakerBadgeIsError)
                    }
                }
            }
            // 整条助手消息共用一张卡：思考链 / 正文 / 询问表单都落在这层背景里。
            // 开启按段落分泡时交给正文块分别绘制；关闭助手气泡时保持裸排版。
            if (settings.showAssistantBubble && !settings.splitAssistantBubbleByParagraph) {
                CompositionLocalProvider(
                    LocalAssistantCard provides true,
                    LocalKkContentSizeOwner provides true,
                ) {
                    KkSurface(
                        modifier = Modifier.mochiAnimateHeight(
                            shape = AssistantMessageShape,
                            enabled = !reduceMotion,
                        ),
                        // 整条消息一个大圆角（Mochi 列表卡 26dp），里面所有行都不带圆角
                        shape = AssistantMessageShape,
                        color = chatMessageBubbleColor(MessageRole.ASSISTANT, settings),
                    ) {
                        Column(modifier = Modifier.padding(AssistantMessagePadding)) {
                            messageBody()
                        }
                    }
                }
            } else {
                messageBody()
            }
            messageFooter()
        }
    }

    // U7b-6：宿主已改 MochiSheet，state 由这里持有，去 if 门控。
    val actionsSheet = rememberMochiSheetState()
    LaunchedEffect(showActionsSheet) { if (showActionsSheet) actionsSheet.show() else actionsSheet.hide() }
    ChatMessageActionsSheet(
            sheetState = actionsSheet,
            message = message,
            onEdit = onEdit,
            onDelete = onDelete,
            onShare = onShare,
            onFork = onFork,
            model = model,
            groupChat = groupChat,
            onSelectAndCopy = {
                showSelectCopySheet = true
            },
            onWebViewPreview = {
                val textContent = message.parts
                    .filterIsInstance<UIMessagePart.Text>()
                    .joinToString("\n\n") { it.text }
                    .trim()
                if (textContent.isNotBlank()) {
                    val htmlContent = buildMarkdownPreviewHtml(
                        context = context,
                        markdown = textContent,
                        colorScheme = colorScheme
                    )
                    val contentId = WebViewContentCache.store(context.cacheDir, htmlContent)
                    navController.navigate(Screen.WebView(contentId = contentId))
                }
            },
            onDismissRequest = {
                showActionsSheet = false
            }
        )

    // U7b-6：宿主已改 MochiSheet，state 由这里持有。
    val copySheet = rememberMochiSheetState()
    LaunchedEffect(showSelectCopySheet) { if (showSelectCopySheet) copySheet.show() else copySheet.hide() }
    ChatMessageCopySheet(
            sheetState = copySheet,
            message = message,
            onDismissRequest = {
                showSelectCopySheet = false
            }
        )
}

@OptIn(FlowPreview::class)
@Composable
private fun MessagePartsBlock(
    assistant: Assistant?,
    quoteSender: String?,
    role: MessageRole,
    model: Model?,
    parts: List<UIMessagePart>,
    annotations: List<UIMessageAnnotation>,
    loading: Boolean,
    streamingHistory: StreamingTextHistory,
    onToolApproval: ((toolCallId: String, approved: Boolean, reason: String) -> Unit)? = null,
    onToolAnswer: ((toolCallId: String, answer: String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val insideAssistantCard = LocalAssistantCard.current
    val contentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)

    // 消息输出HapticFeedback
    val haptics = rememberKkHaptics()
    val settings = LocalSettings.current
    val partsState by rememberUpdatedState(parts)
    var settlingStream by remember { mutableStateOf(loading) }
    LaunchedEffect(loading) {
        if (loading) {
            settlingStream = true
        } else if (settlingStream) {
            // 最后一批字先落定，再注册可选择文本，避免重新挂载打断飞入。
            delay(KkMotionSpecs.StreamingTextDurationMs * 2L)
            settlingStream = false
        }
    }

    val handleClickCitation: (String) -> Unit = remember {
        handler@{ citationId ->
            partsState.forEach { part ->
                if (part is UIMessagePart.Tool && part.toolName == "search_web" && part.isExecuted) {
                    val outputText = part.output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
                    val items =
                        runCatching { JsonInstant.parseToJsonElement(outputText).jsonObject["items"]?.jsonArray }.getOrNull()
                            ?: return@forEach
                    items.forEach { item ->
                        val id = item.jsonObject["id"]?.jsonPrimitive?.content ?: return@forEach
                        val url = item.jsonObject["url"]?.jsonPrimitive?.content ?: return@forEach
                        if (citationId == id) {
                            context.openUrl(url)
                            return@handler
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(settings.displaySetting) {
        snapshotFlow { partsState }
            .debounce(50.milliseconds)
            .collect { parts ->
                if (parts.isNotEmpty() && loading && settings.displaySetting.enableMessageGenerationHapticEffect) {
                    haptics.tick()
                }
            }
    }

    // Render parts in original order (group thinking/tool as chain-of-thought)
    val groupedParts = remember(parts) { parts.groupMessageParts() }
    val visibleThinkingContent = remember { mutableStateMapOf<Int, Boolean>() }
    // One boundary per assistant message; collapsed headers alone do not separate body content.
    val dividerBefore = if (role == MessageRole.ASSISTANT) {
        groupedParts.indices.firstOrNull { index ->
            val thinking = groupedParts.getOrNull(index - 1) as? MessagePartBlock.ThinkingBlock
            thinking?.steps?.isNotEmpty() == true && visibleThinkingContent[index - 1] == true &&
                when (val block = groupedParts[index]) {
                    is MessagePartBlock.MediaBlock -> block.parts.isNotEmpty()
                    is MessagePartBlock.ContentBlock -> when (val part = block.part) {
                        is UIMessagePart.Text -> part.text.replaceRegexes(
                            assistant = assistant,
                            scope = AssistantAffectScope.ASSISTANT,
                            visual = true,
                        ).isNotBlank()
                        is UIMessagePart.Audio, is UIMessagePart.Document -> true
                        is UIMessagePart.Tool -> part.toolName == GENERATIVE_UI_TOOL_NAME
                        else -> false
                    }
                    else -> false
                }
        }
    } else null
    // 思考链 / 工具链 / 正文各段之间统一留 8dp：原来在「整条消息一张卡」的形态里它们是贴着的
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    groupedParts.fastForEachIndexed { blockIndex, block ->
        if (blockIndex == dividerBefore) {
            MochiHorizontalDivider(
                modifier = Modifier.padding(
                    horizontal = when {
                        insideAssistantCard -> 16.dp
                        settings.displaySetting.showAssistantBubble -> 14.dp // ChatBubblePadding.
                        else -> 0.dp
                    },
                ),
                thickness = 1.dp,
            )
        }
        when (block) {
            is MessagePartBlock.ChartBlock -> key(block.index) {
                val spec = remember(block.tool.input) { ChartSpec.fromJson(block.tool.inputAsJson()) }
                spec?.let { ChartCard(spec = it) }
            }
            is MessagePartBlock.ThinkingBlock -> {
                if (block.steps.isNotEmpty()) {
                    // 整条链共用一个背景卡：推理 / 工具调用 / 询问用户都套在这张卡里，
                    // 行自己的底块变透明（optionRowBackground），只靠时间线和行距分层。
                    ChainOfThought(
                        steps = block.steps,
                        onContentVisibilityChange = { visibleThinkingContent[blockIndex] = it },
                        // 共享卡里展开内容四周等距，首个思考项与卡片边缘也共用同一内缩。
                        expandedContentPadding = if (insideAssistantCard) {
                            PaddingValues(12.dp)
                        } else {
                            ExpandedContentPadding
                        },
                        // 不要左侧竖线：卡片底 + 行内分隔线就够分层了
                        showTimeline = false,
                        optionRowBackground = Color.Transparent,
                        showRowDivider = true,
                        cardColors = CardDefaults.cardColors(
                            containerColor = if (insideAssistantCard) {
                                Color.Transparent
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                                    .copy(alpha = settings.displaySetting.bubbleOpacity)
                            },
                        ),
                    ) { step ->
                        when (step) {
                            is ThinkingStep.ReasoningStep -> {
                                key(step.reasoning.createdAt) {
                                    ChatMessageReasoningStep(
                                        reasoning = step.reasoning,
                                        model = model,
                                        assistant = assistant,
                                    )
                                }
                            }

                            is ThinkingStep.ToolStep -> {
                                key(step.tool.toolCallId.ifBlank { step.hashCode().toString() }) {
                                    ChatMessageToolStep(
                                        tool = step.tool,
                                        loading = loading && !step.tool.isExecuted,
                                        onToolApproval = onToolApproval,
                                        onToolAnswer = onToolAnswer,
                                    )
                                }
                            }

                            is ThinkingStep.ServerToolStep -> {
                                key(step.tool.toolCallId.ifBlank { step.hashCode().toString() }) {
                                    ChatMessageServerToolStep(tool = step.tool)
                                }
                            }
                        }
                    }
                }
            }

            is MessagePartBlock.MediaBlock -> key(block.index) {
                ChatMessageMedia(parts = block.parts)
            }

            is MessagePartBlock.ContentBlock -> key(block.index) {
                when (val part = block.part) {
                    is UIMessagePart.Tool -> {
                        if (part.toolName == GENERATIVE_UI_TOOL_NAME) {
                            GenerativeUiCard(part)
                        }
                    }
                    is UIMessagePart.Text -> {
                        val content = remember(part.text, role, assistant?.regexes) {
                            part.text.replaceRegexes(
                                assistant = assistant,
                                scope = if (role == MessageRole.USER) {
                                    AssistantAffectScope.USER
                                } else {
                                    AssistantAffectScope.ASSISTANT
                                },
                                visual = true,
                            )
                        }
                        val textContent = @Composable {
                            if (role == MessageRole.USER) {
                                Column(Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) {
                                    MarkdownBlock(
                                        content = content,
                                        onClickCitation = handleClickCitation,
                                    )
                                }
                            } else if (settings.displaySetting.showAssistantBubble && !insideAssistantCard) {
                                val splitByParagraph = settings.displaySetting.splitAssistantBubbleByParagraph
                                val paragraphs = remember(content, splitByParagraph) {
                                    if (splitByParagraph) splitMarkdownParagraphs(content) else listOf(content)
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    paragraphs.forEachIndexed { index, paragraph ->
                                        KkSurface(
                                            modifier = Modifier.kkAnimateContentSize(),
                                            shape = ChatBubbleShape,
                                            color = chatMessageBubbleColor(role, settings.displaySetting),
                                        ) {
                                            Column(modifier = Modifier.padding(ChatBubblePadding)) {
                                                MarkdownBlock(
                                                    content = paragraph,
                                                    onClickCitation = handleClickCitation,
                                                    animateStreamingTail = (loading || settlingStream) && index == paragraphs.lastIndex,
                                                    streamingHistory = streamingHistory,
                                                    streamingKey = "${block.index}:$index",
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                MarkdownBlock(
                                    content = content,
                                    onClickCitation = handleClickCitation,
                                    modifier = Modifier.kkAnimateContentSize(),
                                    animateStreamingTail = loading || settlingStream,
                                    streamingHistory = streamingHistory,
                                    streamingKey = "${block.index}:0",
                                )
                            }
                        }

                        // 流式生成期间不启用 SelectionContainer：Markdown 在不断重渲染，
                        // 内部可选择的 Text 会频繁注册/注销，与 Compose 选择工具栏在绘制阶段
                        // 对 selectable 列表的排序产生并发修改，导致 ConcurrentModificationException。
                        // 生成结束后内容稳定，再启用文本选择。
                        if (loading || settlingStream) {
                            textContent()
                        } else {
                            ChatMessageSelectionContainer(
                                sender = if (role == MessageRole.USER) {
                                    stringResource(R.string.chat_input_quote_me)
                                } else {
                                    quoteSender ?: assistant?.name?.takeIf { it.isNotBlank() }
                                        ?: stringResource(R.string.assistant_page_default_assistant)
                                },
                            ) {
                                textContent()
                            }
                        }
                    }

                    is UIMessagePart.Audio -> {
                        ChatMessageAttachment(
                            title = stringResource(R.string.audio),
                            icon = "musical-notes",
                            onClick = { openMessageAttachment(context, part.url, "audio/*") },
                        )
                    }

                    is UIMessagePart.Document -> {
                        ChatMessageAttachment(
                            title = part.fileName,
                            icon = "document-text",
                            onClick = { openMessageAttachment(context, part.url, part.mime) },
                        )
                    }

                    else -> {
                        // Skip unknown part types (e.g., deprecated ToolCall, ToolResult, Search)
                    }
                }
            }
        }
    }
    }

    // Annotations (always rendered at the end)
    if (annotations.isNotEmpty()) {
        Column(
            modifier = Modifier.kkAnimateContentSize(),
        ) {
            var expand by remember { mutableStateOf(false) }
            if (expand) {
                ProvideTextStyle(
                    MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.extendColors.gray8.copy(alpha = 0.65f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    color = contentColor.copy(alpha = 0.2f),
                                    size = Size(width = 10f, height = size.height),
                                )
                            }
                            .padding(start = 16.dp)
                            .padding(4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        annotations.fastForEachIndexed { index, annotation ->
                            when (annotation) {
                                is UIMessageAnnotation.UrlCitation -> {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Favicon(annotation.url, modifier = Modifier.size(20.dp))
                                        Text(
                                            text = buildAnnotatedString {
                                                append("${index + 1}. ")
                                                withLink(LinkAnnotation.Url(annotation.url)) {
                                                    append(annotation.title.urlDecode())
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            MochiTextButton(
                onClick = {
                    expand = !expand
                },
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.citations_count, annotations.size))
            }
        }
    }
}

/**
 * 身份行右侧那枚小徽章：议长裁决 / 投票小结 / 错误。
 *
 * 刻意做得比正文更轻——脚注字号、小圆角、低饱和底色——一眼能看出这条消息是什么性质，
 * 但不能喧宾夺主。错误用 error 色，因为它是唯一需要人立刻处理的性质。
 */
@Composable
internal fun ChatMessageSpeakerBadge(text: String, isError: Boolean) {
    KkSurface(
        shape = MochiRoundedRectangle(6.dp),
        color = if (isError) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

// 消息气泡度量（用户 / 助手两侧共用）：Mochi 连续曲率圆角 18dp + 横 14 / 纵 9 内边距，
// 取自 Mochi 示例的 DemoChatBubble。
internal val ChatBubbleShape = MochiRoundedRectangle(18.dp)

/** 助手整条消息的共享卡：Mochi 列表卡的大圆角，卡里所有行都不再各自做圆角。 */
internal val AssistantMessageShape = MochiRoundedRectangle(ui.feice.mochi.list.MochiListDefaults.SectionCorner)
internal val ChatBubblePadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
internal val AssistantMessagePadding = PaddingValues(MochiListDefaults.TextRowPadding)

/** 正常聊天与搜索消息共用字体、字号及行高，避免切换搜索后退回界面默认字体。 */
@Composable
internal fun chatMessageTextStyle(display: DisplaySetting): TextStyle {
    val base = LocalTextStyle.current
    val family = LocalChatFontFamily.current ?: rememberChatFontFamily(display)
    return base.copy(
        fontSize = base.fontSize * display.fontSizeRatio,
        lineHeight = base.lineHeight * display.fontSizeRatio,
        fontFamily = family,
    )
}

@Composable
internal fun chatMessageBubbleColor(role: MessageRole, display: DisplaySetting): Color {
    val colors = MaterialTheme.colorScheme
    val color = if (role == MessageRole.USER) colors.primaryContainer else colors.surfaceContainerHigh
    return color.copy(alpha = display.bubbleOpacity)
}

/**
 * 助手消息是否已经整体包进一张共享卡片（思考链 + 正文 + 询问表单共用一张卡）。
 * 为 true 时内层正文不再自画气泡，ChainOfThought 也不再画自己的底色。
 */
internal val LocalAssistantCard = androidx.compose.runtime.staticCompositionLocalOf { false }
