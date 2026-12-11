package heizige.kk.khatkit.app.core.ui.components.message

import heizige.kk.khatkit.uikit.mochi.KkCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetContent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.rememberMochiSheetState
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.toJavaLocalDateTime
import heizige.kk.khatkit.ai.core.MessageRole
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.model.MessageNode
import heizige.kk.khatkit.app.core.ui.components.ui.RikkaConfirmDialog
import heizige.kk.khatkit.app.core.ui.context.LocalSettings
import heizige.kk.khatkit.app.core.ui.context.LocalTTSState
import heizige.kk.khatkit.app.core.util.copyMessageToClipboard
import heizige.kk.khatkit.app.core.util.extractQuotedContentAsText
import heizige.kk.khatkit.app.core.util.removeBracketedContent
import heizige.kk.khatkit.app.core.util.toLocalString
import heizige.kk.khatkit.app.core.util.toMessageTimeString
import java.util.Locale
import heizige.kk.khatkit.app.core.ui.icons.automation.conversionPath
import heizige.kk.khatkit.app.core.ui.icons.utility.delete
import heizige.kk.khatkit.app.core.ui.icons.utility.edit
import heizige.kk.khatkit.app.core.ui.icons.utility.highlightAlt
import heizige.kk.khatkit.app.core.ui.icons.social.share
import heizige.kk.khatkit.app.core.ui.icons.utility.web
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

@Composable
fun ColumnScope.ChatMessageActionButtons(
    message: UIMessage,
    node: MessageNode,
    /**
     * 分支切换的唯一入口是 [ChatMessageBranchSelector]，本函数里只有它在写 `selectIndex`
     * （全仓检索确认：`ChatMessage.kt` 的 `onUpdate` 也只透传到这里，没有第二条路径）。
     *
     * 群聊下它被 [groupChat] 关掉，于是 [onUpdate] 在群聊路径上不会调用；
     * 单聊仍由 [ChatMessage] 透传节点更新回调。
     */
    onUpdate: (MessageNode) -> Unit,
    onRegenerate: () -> Unit,
    /**
     * 群聊「失败续跑」入口（C1）。非 null 时在群聊里额外渲染一个续跑按钮。
     *
     * 只有**失败角色的错误节点且是全轮最后一个节点**才会非 null（判定见
     * `GroupRetryEntry.canResume`）。它走的是同一个 `ChatManager.regenerateAtMessage`，
     * 但触发点被收窄到错误节点，所以能复用同一 `round_id` 并跳过已提交 turn，不会出现
     * 「重新生成」那种把已提交角色的发言顶掉、账面对不上的问题（见 `ChatMessage.groupChat`
     * 与 `GroupRetryEntry` 的 KDoc）。
     */
    onGroupResume: (() -> Unit)? = null,
    onEdit: () -> Unit,
    onSelectAndCopy: () -> Unit,
    onOpenActionSheet: () -> Unit,
    previewText: String = message.toText(),
    onTranslate: ((UIMessage, Locale) -> Unit)? = null,
    onClearTranslation: (UIMessage) -> Unit = {},
    /**
     * 群聊会话：关掉「重新生成」与「分支切换」。
     *
     * 「重新生成」打到 `ChatManager.regenerateAtMessage`，不是群聊感知的，会让群运行日志的
     * 账面和实际轮次错位（重跑一轮却仍标着上一轮已提交）。
     *
     * 「分支切换」（[ChatMessageBranchSelector]）同样关掉：群聊的轮次进度记在 `group_runs`
     * 的 `committed_role_ids` / `last_user_message_id` 里，而切分支换掉的是某个节点上
     * **另一条候选消息的内容**，不改这两张账面。结果就是「账面说某角色已提交、界面上那条
     * 发言却是另一个版本」，续跑还会跳过没人再发言的角色。与重新生成/删除/创建分支同级。
     */
    groupChat: Boolean = false,
) {
    val context = LocalContext.current
    val settings = LocalSettings.current
    var showTranslateDialog by remember { mutableStateOf(false) }
    var showRegenerateConfirm by remember { mutableStateOf(false) }
    val tts = if (message.role == MessageRole.ASSISTANT) LocalTTSState.current else null
    val isSpeaking = tts?.isSpeaking?.collectAsState()?.value == true
    val isTtsAvailable = tts?.isAvailable?.collectAsState()?.value == true
    val copyMessage: () -> Unit = { context.copyMessageToClipboard(message) }
    val regenerateMessage: () -> Unit = {
        if (message.role == MessageRole.USER) {
            showRegenerateConfirm = true
        } else {
            onRegenerate()
        }
    }
    val toggleSpeech: () -> Unit = {
        if (isSpeaking) {
            tts?.stop()
        } else {
            var textToSpeak = message.toText()
            if (settings.displaySetting.ttsOnlyReadQuoted) {
                textToSpeak = textToSpeak.extractQuotedContentAsText() ?: textToSpeak
            }
            if (settings.displaySetting.ttsOnlyReadOutsideBrackets) {
                textToSpeak = textToSpeak.removeBracketedContent() ?: textToSpeak
            }
            tts?.speak(textToSpeak)
        }
    }
    val openTranslation: () -> Unit = { showTranslateDialog = true }

    // Both entry points share their callbacks and state. In particular, the user's regenerate
    // confirmation and the group retry callback must not be bypassed by the context menu.
    val contextItems = buildList {
        add(
            MochiItem(
                label = stringResource(R.string.copy),
                icon = { MochiLucideIcon("copy", tint = it) },
                onClick = copyMessage,
            )
        )
        add(
            MochiItem(
                label = stringResource(R.string.select_and_copy),
                icon = { MochiLucideIcon("text-cursor-input", tint = it) },
                onClick = onSelectAndCopy,
            )
        )
        if (!groupChat) {
            add(
                MochiItem(
                    label = stringResource(R.string.edit),
                    icon = { MochiLucideIcon("pencil", tint = it) },
                    onClick = onEdit,
                )
            )
            add(
                MochiItem(
                    label = stringResource(R.string.regenerate),
                    icon = { MochiLucideIcon("refresh-cw", tint = it) },
                    onClick = regenerateMessage,
                )
            )
        }
        onGroupResume?.let { resume ->
            add(
                MochiItem(
                    label = stringResource(R.string.chat_page_voice_retry),
                    icon = { MochiLucideIcon("refresh-cw", tint = it) },
                    onClick = resume,
                )
            )
        }
        if (message.role == MessageRole.ASSISTANT) {
            add(
                MochiItem(
                    label = stringResource(if (isSpeaking) R.string.stop else R.string.tts),
                    icon = { MochiLucideIcon(if (isSpeaking) "circle-stop" else "volume-2", tint = it) },
                    enabled = isTtsAvailable,
                    onClick = toggleSpeech,
                )
            )
            if (onTranslate != null) {
                add(
                    MochiItem(
                        label = stringResource(R.string.translate),
                        icon = { MochiLucideIcon("languages", tint = it) },
                        onClick = openTranslation,
                    )
                )
            }
        }
        // The full sheet retains share, branch creation, WebView preview and the existing
        // deletion workflow. Do not duplicate those destructive or multi-step flows here.
        add(
            MochiItem(
                label = stringResource(R.string.more_options),
                icon = { MochiLucideIcon("ellipsis", tint = it) },
                divider = true,
                onClick = onOpenActionSheet,
            )
        )
    }.toImmutableList()

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        val actionIconColor = MochiTheme.colorScheme.onSurfaceVariant
        val actionButtonColors = MochiButtonDefaults.colors(MochiButtonStyle.Text).copy(
            content = actionIconColor,
            disabledContent = actionIconColor.copy(alpha = MochiDefaults.DisabledAlpha),
        )

        MochiIconButton(
            onClick = copyMessage,
            style = MochiButtonStyle.Text,
            colors = actionButtonColors,
            size = 44.dp,
        ) {
            MochiLucideIcon(
                name = "copy",
                contentDescription = stringResource(R.string.copy),
                size = 18.dp,
            )
        }

        if (!groupChat) {
            MochiIconButton(
                onClick = regenerateMessage,
                style = MochiButtonStyle.Text,
                colors = actionButtonColors,
                size = 44.dp,
            ) {
                MochiLucideIcon(
                    name = "refresh-cw",
                    contentDescription = stringResource(R.string.regenerate),
                    size = 18.dp,
                )
            }
        }

        // 群聊「失败续跑」：与单聊「重新生成」是**不同意图**。单聊那个对任意可重建的
        // 助手消息都成立；群聊这个只允许指向失败角色的错误节点（`GroupRetryEntry.canResume`
        // 已把条件收窄），点击后仍走 `regenerateAtMessage`，靠同一 `round_id` + 已提交角色
        // 过滤实现「跳过已提交 turn 的续跑」。单聊路径 `onGroupResume` 恒为 null，不渲染。
        if (onGroupResume != null) {
            MochiIconButton(
                onClick = onGroupResume,
                style = MochiButtonStyle.Text,
                colors = actionButtonColors,
                size = 44.dp,
            ) {
                MochiLucideIcon(
                    name = "refresh-cw",
                    contentDescription = stringResource(R.string.chat_page_voice_retry),
                    size = 18.dp,
                )
            }
        }

        if (message.role == MessageRole.ASSISTANT) {
            MochiIconButton(
                onClick = toggleSpeech,
                enabled = isTtsAvailable,
                style = MochiButtonStyle.Text,
                colors = actionButtonColors,
                size = 44.dp,
            ) {
                MochiBlurCrossfade(isSpeaking) { speaking ->
                    MochiLucideIcon(
                        name = if (speaking) "circle-stop" else "volume-2",
                        contentDescription = stringResource(if (speaking) R.string.stop else R.string.tts),
                        size = 18.dp,
                    )
                }
            }

            // Translation button
            if (onTranslate != null) {
                MochiIconButton(
                    onClick = openTranslation,
                    style = MochiButtonStyle.Text,
                    colors = actionButtonColors,
                    size = 44.dp,
                ) {
                    MochiLucideIcon(
                        name = "languages",
                        contentDescription = stringResource(R.string.translate),
                        size = 18.dp,
                    )
                }
            }
        }

        ChatMessageContextMenu(
            message = message,
            previewText = previewText,
            items = contextItems,
            colors = actionButtonColors,
            onMore = onOpenActionSheet,
        )

        if (!groupChat) {
            ChatMessageBranchSelector(
                node = node,
                onUpdate = onUpdate,
            )
        }

        if (settings.displaySetting.showDateTimeInMessage) {
            Text(
                text = message.createdAt.toJavaLocalDateTime().toMessageTimeString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                maxLines = 1,
            )
        }
    }

    // Translation dialog
    // U7b-6：state 由这里持有；onTranslate 快照成局部非空值，去门控后内容不再解引用可空参数。
    val translateAction = onTranslate
    val translateSheet = rememberMochiSheetState()
    LaunchedEffect(showTranslateDialog, translateAction) {
        if (showTranslateDialog && translateAction != null) translateSheet.show() else translateSheet.hide()
    }
    LanguageSelectionDialog(
        sheetState = translateSheet,
        onLanguageSelected = { language ->
            showTranslateDialog = false
            translateAction?.invoke(message, language)
        },
            onClearTranslation = {
                showTranslateDialog = false
                onClearTranslation(message)
            },
            onDismissRequest = {
                showTranslateDialog = false
            },
        )

    // Regenerate confirmation dialog
    RikkaConfirmDialog(
        show = showRegenerateConfirm,
        title = stringResource(R.string.regenerate),
        confirmText = stringResource(R.string.confirm),
        dismissText = stringResource(R.string.cancel),
        onConfirm = {
            showRegenerateConfirm = false
            onRegenerate()
        },
        onDismiss = { showRegenerateConfirm = false },
        text = { Text(stringResource(R.string.regenerate_confirm_message)) }
    )
}

@Composable
fun ChatMessageActionsSheet(
    sheetState: MochiSheetState,
    message: UIMessage,
    model: Model?,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onFork: () -> Unit,
    onSelectAndCopy: () -> Unit,
    onWebViewPreview: () -> Unit,
    onDismissRequest: () -> Unit,
    /**
     * 群聊会话：关掉「创建分支」与「删除」。前者打到 `forkConversationAtMessage`、后者打到
     * `deleteMessage`，都不是群聊感知的：删掉一条角色发言后，运行日志里那一轮仍声称该角色
     * 已提交，续跑就会跳过没人再发言的角色。
     *
     * 群聊消息在此组件中全部只读，包括用户提问；「编辑」与上面的变更动作一同关闭。
     * 与消息菜单、归档群聊调用方的 `!groupChat` 门禁保持一致。
     */
    groupChat: Boolean = false,
) {
    // U7b-6：直连 MochiSheet（state 由调用方持有）；原来内容里的 dismiss() 统一走 onDismissRequest()。
    MochiSheet(state = sheetState, onDismiss = onDismissRequest) {
        MochiSheetHeader(title = stringResource(R.string.more_options))
        MochiSheetContent(
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Select and Copy
            KkCard(
                onClick = {
                    onDismissRequest()
                    onSelectAndCopy()
                },
                shape = MaterialTheme.shapes.medium
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth()
                ) {
                    Icon(
                        imageVector = highlightAlt,
                        contentDescription = null,
                        modifier = Modifier.padding(4.dp)
                    )
                    Text(
                        text = stringResource(R.string.select_and_copy),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }

            // WebView Preview (only show if message has text content)
            val hasTextContent = message.parts.filterIsInstance<UIMessagePart.Text>()
                .any { it.text.isNotBlank() }

            if (hasTextContent) {
                KkCard(
                    onClick = {
                        onDismissRequest()
                        onWebViewPreview()
                    },
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .padding(16.dp)
                            .fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = web,
                            contentDescription = null,
                            modifier = Modifier.padding(4.dp)
                        )
                        Text(
                            text = stringResource(R.string.render_with_webview),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }

            // Archived group messages remain read-only.
            if (!groupChat) {
                KkCard(
                    onClick = {
                        onDismissRequest()
                        onEdit()
                    },
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .padding(16.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = edit,
                            contentDescription = null,
                            modifier = Modifier.padding(4.dp)
                        )
                        Text(
                            text = stringResource(R.string.edit),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }

            // Share
            KkCard(
                onClick = {
                    onDismissRequest()
                    onShare()
                },
                shape = MaterialTheme.shapes.medium,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth()
                ) {
                    Icon(
                        imageVector = share,
                        contentDescription = null,
                        modifier = Modifier.padding(4.dp)
                    )
                    Text(
                        text = stringResource(R.string.share),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }

            // Create a Fork（群聊下不显示，见 groupChat）
            if (!groupChat) {
                KkCard(
                    onClick = {
                        onDismissRequest()
                        onFork()
                    },
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .padding(16.dp)
                            .fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = conversionPath,
                            contentDescription = null,
                            modifier = Modifier.padding(4.dp)
                        )
                        Text(
                            text = stringResource(R.string.create_fork),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }

            // Delete（群聊下不显示，见 groupChat）
            if (!groupChat) {
                KkCard(
                    onClick = {
                        onDismissRequest()
                        onDelete()
                    },
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .padding(16.dp)
                            .fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = delete,
                            contentDescription = null,
                            modifier = Modifier.padding(4.dp)
                        )
                        Text(
                            text = stringResource(R.string.delete),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }

            // Message Info
            ProvideTextStyle(MaterialTheme.typography.labelSmall) {
                Text(message.createdAt.toJavaLocalDateTime().toLocalString())
                if (model != null) {
                    Text(model.displayName)
                }
            }
        }
    }
}
