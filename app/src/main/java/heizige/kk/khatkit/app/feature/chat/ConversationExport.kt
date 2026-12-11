package heizige.kk.khatkit.app.feature.chat

import ui.feice.mochi.theme.MochiTheme
import androidx.compose.ui.platform.LocalResources
import heizige.kk.khatkit.app.feature.chat.helper.ExportTimeFormatter
import heizige.kk.khatkit.uikit.mochi.KkCard
import heizige.kk.khatkit.uikit.mochi.KkSurface
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.mutableStateListOf
import androidx.navigation3.runtime.NavKey
import heizige.kk.khatkit.uikit.mochi.Toast as KhromiaToast
import heizige.kk.khatkit.app.core.ui.context.Navigator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import heizige.kk.khatkit.app.core.ui.components.charts.ChartCard
import heizige.kk.khatkit.app.core.ui.components.charts.ChartSpec
import heizige.kk.khatkit.app.core.data.ai.tools.ConversationCardFactory
import heizige.kk.khatkit.app.core.ui.theme.KhatKitTheme
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import heizige.kk.khatkit.app.core.util.exportImage
import heizige.kk.khatkit.app.core.util.getActivity
import heizige.kk.khatkit.app.core.util.jsonPrimitiveOrNull
import heizige.kk.khatkit.app.core.util.toLocalString
import java.time.LocalDateTime
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import heizige.kk.khatkit.app.core.ui.icons.utility.book3
import heizige.kk.khatkit.app.core.ui.icons.utility.book5
import heizige.kk.khatkit.app.core.ui.icons.utility.construction
import heizige.kk.khatkit.app.core.ui.icons.social.iosShare
import heizige.kk.khatkit.app.core.ui.icons.social.public
import heizige.kk.khatkit.app.core.ui.icons.utility.search
import heizige.kk.khatkit.app.core.ui.icons.ai.psychology
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import heizige.kk.khatkit.ai.core.MessageRole
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.model.GroupConfig
import heizige.kk.khatkit.app.core.ui.components.message.ChatMessageServerToolStep
import heizige.kk.khatkit.app.core.ui.components.message.MessagePartBlock
import heizige.kk.khatkit.app.core.ui.components.message.ChatMessageMedia
import heizige.kk.khatkit.app.core.ui.components.message.ThinkingStep
import heizige.kk.khatkit.app.core.ui.components.richtext.MarkdownBlock
import heizige.kk.khatkit.app.core.ui.components.ui.AutoAIIcon
import heizige.kk.khatkit.app.core.ui.components.ui.BitmapComposer
import heizige.kk.khatkit.app.core.ui.components.ui.ChainOfThought
import heizige.kk.khatkit.app.core.ui.components.ui.ChainOfThoughtScope
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.context.LocalSettings
import heizige.kk.khatkit.ai.ui.isEmptyUIMessage
import heizige.kk.khatkit.app.core.ui.components.message.groupMessageParts
import heizige.kk.khatkit.app.feature.chat.data.GroupSpeakerIdentity
import heizige.kk.khatkit.app.feature.chat.helper.GroupSpeakerResolver
import heizige.kk.khatkit.app.feature.chat.data.ExportOptions
import heizige.kk.khatkit.app.feature.chat.helper.exportToMarkdown
import heizige.kk.khatkit.app.feature.chat.helper.isGroupConversation
import heizige.kk.khatkit.app.feature.chat.helper.shareFile
import heizige.kk.khatkit.app.feature.chat.helper.writeExportTempFile
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet
import heizige.kk.khatkit.app.core.ui.components.ui.KhatKitShareSheet
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiShareAction
import ui.feice.mochi.basic.MochiSharePreview
import ui.feice.mochi.basic.MochiShareTarget
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection





@Composable
fun ChatExportSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    conversation: Conversation,
    selectedMessages: List<UIMessage>
) {
    val context = LocalContext.current
    val resources = LocalResources.current

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val settings = LocalSettings.current
    val khatKitToolProvider = rememberAppEntryPoint().khatKitToolProvider()
    var exportOptions by remember { mutableStateOf(ExportOptions()) }
    var showOptions by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (!visible) showOptions = false
    }
    val shareText = remember(selectedMessages) {
        selectedMessages.map(UIMessage::toText).filter(String::isNotBlank).joinToString("\n\n")
    }
    val title = conversation.title.ifBlank {
        stringResource(R.string.conversation_export_fallback_title)
    }
    val markdownSuccessMessage = stringResource(R.string.chat_page_export_success, "Markdown")
    val imageSuccessMessage = stringResource(R.string.chat_page_export_success, "Image")
    val copied = stringResource(R.string.copied)
    val noText = stringResource(R.string.no_text_content_to_copy)
    val noShareApp = stringResource(R.string.setting_page_no_share_app)
    val groupExportAction = if (isGroupConversation(conversation)) {
        groupTavernExportAction(
            conversation = conversation,
            selectedMessages = selectedMessages,
            settings = settings,
            onFinished = onDismissRequest,
        )
    } else {
        null
    }

    // The parent keeps this composable mounted when visible changes, so exports continue
    // after Mochi hides its presentation and the selection is cleared by the caller.
    val actions = buildList {
        add(
            MochiShareAction(
                id = "conversation.copy",
                label = stringResource(R.string.copy),
                icon = { tint -> MochiLucideIcon("copy", tint = tint) },
                onClick = {
                    if (shareText.isBlank()) {
                        KhromiaToast.show(noText, isError = true)
                    } else {
                        context.getSystemService(ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText(title, shareText))
                        KhromiaToast.show(copied)
                    }
                },
            )
        )
        add(
            MochiShareAction(
                id = "conversation.markdown",
                label = stringResource(R.string.chat_page_export_markdown),
                subtitle = stringResource(R.string.chat_page_export_markdown_desc),
                icon = { tint -> MochiLucideIcon("file-text", tint = tint) },
                onClick = {
                    exportToMarkdown(context, conversation, selectedMessages, exportOptions)
                    KhromiaToast.show(markdownSuccessMessage)
                },
            )
        )
        add(
            MochiShareAction(
                id = "conversation.image",
                label = stringResource(R.string.chat_page_export_image),
                subtitle = stringResource(R.string.chat_page_export_image_desc),
                icon = { tint -> MochiLucideIcon("image", tint = tint) },
                onClick = {
                    val messages = selectedMessages.toList()
                    val options = exportOptions
                    scope.launch {
                        runCatching {
                            exportToImage(
                                context = context,
                                scope = scope,
                                density = density,
                                conversation = conversation,
                                messages = messages,
                                settings = settings,
                                options = options,
                            )
                        }.onSuccess {
                            KhromiaToast.show(imageSuccessMessage)
                        }.onFailure {
                            it.printStackTrace()
                            KhromiaToast.show(
                                message = resources.getString(R.string.conversation_export_image_failed, it.message),
                                isError = true,
                            )
                        }
                    }
                },
            )
        )
        add(
            MochiShareAction(
                id = "conversation.save-card",
                label = stringResource(R.string.conversation_export_save_as_card),
                subtitle = stringResource(R.string.conversation_export_save_as_card_desc),
                group = 1,
                icon = { tint -> MochiLucideIcon("file-plus", tint = tint) },
                onClick = {
                    val messages = selectedMessages.toList()
                    scope.launch {
                        val generated = ConversationCardFactory.create(title, messages)
                        val ok = khatKitToolProvider.saveGeneratedCard(generated)
                        KhromiaToast.show(
                            if (ok) resources.getString(R.string.conversation_export_saved_as_card, generated.name)
                            else resources.getString(R.string.conversation_export_save_card_failed),
                            isError = !ok,
                        )
                    }
                },
            )
        )
        groupExportAction?.let(::add)
    }.toImmutableList()

    KhatKitShareSheet(
        visible = visible && !showOptions,
        onDismissRequest = onDismissRequest,
        preview = MochiSharePreview(
            title = title,
            subtitle = stringResource(R.string.chat_page_message_count, selectedMessages.size),
            optionsLabel = stringResource(R.string.setting_provider_page_options),
            onOptionsClick = { showOptions = true },
            thumbnail = { MochiLucideIcon("messages-square") },
        ),
        targets = persistentListOf(
            MochiShareTarget(
                id = "conversation.system-share",
                label = stringResource(R.string.share_sheet_share_text),
                icon = { MochiLucideIcon("share-2") },
                onClick = {
                    if (shareText.isBlank()) {
                        KhromiaToast.show(noText, isError = true)
                    } else {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(intent, null))
                        }.onFailure {
                            KhromiaToast.show(noShareApp, isError = true)
                        }
                    }
                },
            )
        ),
        actions = actions,
    )

    // The two requests are mutually exclusive. The leaving surface stops accepting
    // new touches while Mochi presents the options, then closing returns to the preview.
    PrimaryBottomSheet(
        visible = visible && showOptions,
        title = stringResource(R.string.chat_page_export_format),
        imageVector = iosShare,
        onDismiss = { showOptions = false },
    ) {
        MochiListSection {
            MochiListRow(
                title = stringResource(R.string.chat_page_export_include_reasoning),
                trailing = {
                    MochiSwitch(
                        checked = exportOptions.includeReasoning,
                        onCheckedChange = {
                            exportOptions = exportOptions.copy(includeReasoning = it)
                        },
                    )
                },
            )
            MochiListRow(
                title = stringResource(R.string.chat_page_export_image_expand_reasoning),
                enabled = exportOptions.includeReasoning,
                trailing = {
                    MochiSwitch(
                        checked = exportOptions.expandReasoning,
                        onCheckedChange = {
                            exportOptions = exportOptions.copy(expandReasoning = it)
                        },
                        enabled = exportOptions.includeReasoning,
                    )
                },
            )
        }
    }
}

private suspend fun exportToImage(
    context: Context,
    scope: CoroutineScope,
    density: Density,
    conversation: Conversation,
    messages: List<UIMessage>,
    settings: Settings,
    options: ExportOptions = ExportOptions()
) {
    val filename = "chat-export-${LocalDateTime.now().format(ExportTimeFormatter)}.png"
    val composer = BitmapComposer(scope)
    val activity = context.getActivity() ?: error("Failed to get activity")

    val bitmap = composer.composableToBitmap(
        activity = activity,
        width = 540.dp,
        screenDensity = density,
        content = {
            CompositionLocalProvider(LocalSettings provides settings) {
                ExportedChatImage(
                    conversation = conversation,
                    messages = messages,
                    options = options
                )
            }
        }
    )

    try {
        val uri = writeExportTempFile(context, filename) { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 90, fos)
        }

        // Save to gallery
        context.exportImage(activity, bitmap, filename)

        // Share the file
        shareFile(context, uri, "image/png")
    } finally {
        bitmap.recycle()
    }
}

@Composable
private fun ExportedChatImage(
    conversation: Conversation,
    messages: List<UIMessage>,
    options: ExportOptions = ExportOptions()
) {
    val navBackStack = remember { mutableStateListOf<NavKey>() }
    val navigator = Navigator(navBackStack)
    KhatKitTheme(hostNotices = false) {
        CompositionLocalProvider(
            LocalNavController provides navigator,
        ) {
            KkSurface(
                modifier = Modifier.width(540.dp) // like 1080p but with density independence
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = conversation.title,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                            )
                            Text(
                                text = "${LocalDateTime.now().toLocalString()}  rikka-ai.com",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        // Use painterResource for the logo
                        val painter = painterResource(id = R.drawable.ic_launcher_foreground)
                        Image(
                            painter = painter,
                            contentDescription = "Logo",
                            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.size(60.dp)
                        )
                    }

                    // Messages
                    messages.forEachIndexed { index, message ->
                        ExportedChatMessage(
                            message = message,
                            options = options,
                            prevMessage = messages.getOrNull(index - 1),
                            groupConfig = conversation.groupConfig,
                        )
                    }

                    // Watermark
                    Column {
                        Text(
                            text = stringResource(R.string.export_image_warning),
                            style = MochiTheme.textStyles.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        )
                    }
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun ExportedChatMessage(
    message: UIMessage,
    prevMessage: UIMessage? = null,
    options: ExportOptions = ExportOptions(),
    groupConfig: GroupConfig? = null
) {
    val parts = remember(message.parts, options.includeReasoning) {
        if (options.includeReasoning) message.parts else message.parts.filterNot { it is UIMessagePart.Reasoning }
    }
    if (parts.isEmptyUIMessage()) return
    val context = LocalContext.current
    val resources = LocalResources.current
    val settings = LocalSettings.current
    val modelById = remember(settings.providers) {
        settings.providers
            .flatMap { it.models }
            .associateBy { it.id }
    }
    // 导出的模型名与气泡同一口径：消息自己记的 modelId（= 当时实际调用的模型）优先，
    // 缺失时才回落角色的 `GroupRole.modelId`。单聊 `groupConfig` 恒为 null，走的就是
    // `message.modelId` 那一句。
    val model = remember(message.modelId, groupConfig, modelById) {
        val speaker = GroupSpeakerResolver.resolve(message, groupConfig) as? GroupSpeakerIdentity.Group
        val role = speaker?.roleId?.let { roleId -> groupConfig?.roles?.firstOrNull { it.id == roleId } }
        resolveMessageModel(
            messageModelId = message.modelId,
            role = role,
            modelById = modelById,
        )
    }
    // Always show model icon for assistant messages in exported images
    val showModelIcon = message.role == MessageRole.ASSISTANT && prevMessage?.role == MessageRole.USER
    val iconLabel = when {
        model?.modelId?.isNotBlank() == true -> model.modelId
        model?.displayName?.isNotBlank() == true -> model.displayName
        else -> "AI"
    }
    val groupedParts = remember(parts) { parts.groupMessageParts() }
    val messageContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .widthIn(max = (540 * 0.9).dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = if (message.role == MessageRole.USER) Alignment.End else Alignment.Start
        ) {
            groupedParts.forEach { block ->
                when (block) {
                    is MessagePartBlock.ThinkingBlock -> {
                        if (block.steps.isNotEmpty()) {
                            ChainOfThought(
                                steps = block.steps,
                                collapsedVisibleCount = block.steps.size
                            ) { step ->
                                when (step) {
                                    is ThinkingStep.ReasoningStep -> {
                                        ExportedReasoningStep(
                                            reasoning = step.reasoning,
                                            expanded = options.expandReasoning
                                        )
                                    }

                                    is ThinkingStep.ToolStep -> {
                                        ExportedToolStep(
                                            tool = step.tool
                                        )
                                    }

                                    is ThinkingStep.ServerToolStep -> {
                                        ChatMessageServerToolStep(tool = step.tool)
                                    }
                                }
                            }
                        }
                    }

                    is MessagePartBlock.ChartBlock -> {
                        val spec = remember(block.tool.input) { ChartSpec.fromJson(block.tool.inputAsJson()) }
                        spec?.let { ChartCard(spec = it) }
                    }

                    is MessagePartBlock.MediaBlock -> {
                        ChatMessageMedia(parts = block.parts)
                    }

                    is MessagePartBlock.ContentBlock -> {
                        when (val part = block.part) {
                            is UIMessagePart.Text -> {
                                if (part.text.isNotBlank()) {
                                    ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                                        if (message.role == MessageRole.USER) {
                                            KkCard(
                                                shape = MaterialTheme.shapes.medium,
                                            ) {
                                                MarkdownBlock(
                                                    content = part.text,
                                                    modifier = Modifier.padding(8.dp)
                                                )
                                            }
                                        } else if (settings.displaySetting.showAssistantBubble) {
                                            // 与 ChatMessage 同口径，跟随同一个开关：导出预览
                                            // 必须和聊天页长得一样，否则用户会以为导出丢了样式。
                                            KkCard(
                                                shape = MaterialTheme.shapes.medium,
                                                colors = CardDefaults.cardColors(
                                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                                )
                                            ) {
                                                MarkdownBlock(
                                                    content = part.text,
                                                    modifier = Modifier.padding(8.dp)
                                                )
                                            }
                                        } else {
                                            MarkdownBlock(
                                                content = part.text,
                                            )
                                        }
                                    }
                                }
                            }

                            else -> {
                                // Other parts are not rendered in image export for now
                            }
                        }
                    }
                }
            }
        }
    }

    if (showModelIcon) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 8.dp)
        ) {
            AutoAIIcon(
                name = iconLabel,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .size(36.dp)
            )

            Text(
                text = iconLabel,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
    messageContent()
}

@Composable
private fun ChainOfThoughtScope.ExportedReasoningStep(
    reasoning: UIMessagePart.Reasoning,
    expanded: Boolean
) {
    val duration = reasoning.finishedAt?.let { endTime ->
        endTime - reasoning.createdAt
    } ?: (kotlin.time.Clock.System.now() - reasoning.createdAt)

    ControlledChainOfThoughtStep(
        expanded = expanded,
        onExpandedChange = {},
        icon = {
            Icon(
                painter = rememberVectorPainter(psychology),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.secondary
            )
        },
        label = {
            Text(
                text = stringResource(R.string.deep_thinking),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        },
        extra = if (duration > 0.seconds) {
            {
                Text(
                    text = duration.toString(DurationUnit.SECONDS, 1),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        } else {
            null
        },
        contentVisible = expanded,
        content = {
            MarkdownBlock(
                content = reasoning.reasoning,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    )
}

@Composable
private fun ChainOfThoughtScope.ExportedToolStep(
    tool: UIMessagePart.Tool
) {
    val memoryAction = runCatching {
        tool.inputAsJson().jsonObject["action"]?.jsonPrimitiveOrNull?.contentOrNull
    }.getOrNull()
    val title = when (tool.toolName) {
        "memory_tool" -> when (memoryAction) {
            "create" -> stringResource(R.string.chat_message_tool_create_memory)
            "edit" -> stringResource(R.string.chat_message_tool_edit_memory)
            "delete" -> stringResource(R.string.chat_message_tool_delete_memory)
            else -> stringResource(R.string.chat_message_tool_call_generic, tool.toolName)
        }

        "search_web" -> {
            val query = runCatching {
                tool.inputAsJson().jsonObject["query"]?.jsonPrimitiveOrNull?.contentOrNull ?: ""
            }.getOrDefault("")
            stringResource(R.string.chat_message_tool_search_web, query)
        }

        "scrape_web" -> stringResource(R.string.chat_message_tool_scrape_web)
        else -> stringResource(R.string.chat_message_tool_call_generic, tool.toolName)
    }
    ControlledChainOfThoughtStep(
        expanded = true,
        onExpandedChange = {},
        icon = {
            Icon(
                imageVector = when (tool.toolName) {
                    "memory_tool" -> when (memoryAction) {
                        "create", "edit" -> book5
                        "delete" -> book3
                        else -> construction
                    }

                    "search_web" -> search
                    "scrape_web" -> public
                    else -> construction
                },
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.secondary
            )
        },
        label = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        contentVisible = false,
        content = null,
    )
}
