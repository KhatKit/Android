package heizige.kk.khatkit.app.core.ui.components.message

import androidx.compose.animation.core.Animatable
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import heizige.kk.khatkit.uikit.mochi.Md3OutlinedTextFieldWithSlots
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import androidx.compose.foundation.layout.PaddingValues
import ui.feice.mochi.basic.MochiButton as MochiRealButton
import ui.feice.mochi.basic.MochiButtonStyle as MochiRealButtonStyle
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.uikit.mochi.KkSheetHeader
import heizige.kk.khatkit.uikit.mochi.KkSheetScaffold
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListDefaults
import heizige.kk.khatkit.app.core.ui.components.richtext.HighlightCodeBlock
import kotlinx.collections.immutable.persistentListOf
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import heizige.kk.khatkit.ai.ui.ToolApprovalState
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.message.tools.ToolUIContext
import heizige.kk.khatkit.app.core.ui.components.message.tools.ToolUIRegistry
import heizige.kk.khatkit.app.core.ui.components.ui.DotLoading
import heizige.kk.khatkit.app.core.ui.components.ui.ToolWaveLoadingIcon
import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton
import heizige.kk.khatkit.app.core.util.JsonInstant
import heizige.kk.khatkit.app.core.util.JsonInstantPretty
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.list.MochiListRow
import heizige.kk.khatkit.app.core.ui.icons.utility.build
import heizige.kk.khatkit.app.core.ui.icons.navigation.close
import heizige.kk.khatkit.app.core.ui.icons.chat.questionAnswer
import heizige.kk.khatkit.uikit.mochi.MochiIconButtonVariant



internal const val ASK_USER_TOOL_NAME = "ask_user"

@Composable
fun ChatMessageServerToolStep(tool: UIMessagePart.ServerTool) {
    val loading = !tool.isFinished
    val activity = remember { Animatable(0f) }
    val toolIcon: @Composable () -> Unit = {
        ToolWaveLoadingIcon(loading = loading, icon = build, activity = activity)
    }
    val title = stringResource(R.string.chat_message_tool_call_generic, tool.toolName)
    var showDetails by rememberSaveable(tool.toolCallId) { mutableStateOf(false) }
    val sheetState = rememberMochiSheetState()

    MochiListRow(title = title, leading = toolIcon, chevron = true, onClick = { showDetails = true })
    ToolDetailsSheet(
        state = sheetState,
        visible = showDetails,
        title = title,
        onDismiss = { showDetails = false },
        scrollable = false,
    ) {
        ServerToolPreview(tool)
    }
}

/** P1-1（上游 8bb488e3a）：工具执行耗时；执行中每 100ms 刷新，没有计时（拒绝/问答/旧消息）返回 null。 */
@Composable
private fun rememberToolDuration(tool: UIMessagePart.Tool, loading: Boolean): kotlin.time.Duration? {
    val startedAt = tool.startedAt
    val finishedAt = tool.finishedAt
    val running = loading && startedAt != null && finishedAt == null
    val now by androidx.compose.runtime.produceState(kotlin.time.Clock.System.now(), running) {
        while (running) {
            value = kotlin.time.Clock.System.now()
            kotlinx.coroutines.delay(100)
        }
    }
    return when {
        startedAt == null -> null
        finishedAt != null -> finishedAt - startedAt
        running -> now - startedAt
        else -> null
    }
}

@Composable
fun ChatMessageToolStep(
    tool: UIMessagePart.Tool,
    loading: Boolean = false,
    onToolApproval: ((toolCallId: String, approved: Boolean, reason: String) -> Unit)? = null,
    onToolAnswer: ((toolCallId: String, answer: String) -> Unit)? = null,
) {
    // ask_user 是交互式问答流程, 不走注册式渲染框架
    if (tool.toolName == ASK_USER_TOOL_NAME) {
        AskUserToolStep(tool = tool, loading = loading, onToolAnswer = onToolAnswer)
        return
    }

    val renderer = remember(tool.toolName) { ToolUIRegistry.resolve(tool.toolName) }
    val arguments = remember(tool.input) { tool.inputAsJson() }
    val content = remember(tool.output) {
        if (tool.isExecuted) {
            runCatching {
                JsonInstant.parseToJsonElement(
                    tool.output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
                )
            }.getOrElse { JsonObject(emptyMap()) }
        } else {
            null
        }
    }
    val context = remember(tool, loading) {
        ToolUIContext(
            tool = tool,
            arguments = arguments,
            content = content,
            loading = loading,
        )
    }

    var showDetails by rememberSaveable(tool.toolCallId) { mutableStateOf(false) }
    var showDenyDialog by remember { mutableStateOf(false) }
    val sheetState = rememberMochiSheetState()
    val isPending = tool.isPending
    val isDenied = tool.approvalState is ToolApprovalState.Denied

    MochiListRow(
        title = renderer.title(context),
        leading = {
            ToolWaveLoadingIcon(loading = loading && !isPending && !isDenied, icon = renderer.icon(context))
        },
        value = when {
            isDenied -> (tool.approvalState as ToolApprovalState.Denied).reason
                .ifBlank { stringResource(R.string.chat_message_tool_denied) }
            else -> rememberToolDuration(tool, loading)?.takeIf { it.inWholeMilliseconds >= 100 }
                ?.toString(kotlin.time.DurationUnit.SECONDS, 1)
        },
        chevron = true,
        onClick = { showDetails = true },
    )

    ToolDetailsSheet(
        state = sheetState,
        visible = showDetails,
        title = renderer.title(context),
        onDismiss = { showDetails = false },
        scrollable = false,
        actions = if (isPending && onToolApproval != null) {
            {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MochiBarButton(
                        text = stringResource(R.string.chat_message_tool_deny),
                        onClick = { showDenyDialog = true },
                        navId = "tool.deny",
                    )
                    MochiBarButton(
                        text = stringResource(R.string.chat_message_tool_approve),
                        onClick = {
                            onToolApproval(tool.toolCallId, true, "")
                            showDetails = false
                        },
                        navId = "tool.approve",
                    )
                }
            }
        } else {
            null
        },
    ) {
        renderer.Preview(context) { showDetails = false }
    }

    if (showDenyDialog && onToolApproval != null) {
        ToolDenyReasonDialog(
            onDismiss = { showDenyDialog = false },
            onConfirm = { reason ->
                showDenyDialog = false
                showDetails = false
                onToolApproval(tool.toolCallId, false, reason)
            }
        )
    }
}

@Composable
private fun ToolDetailsSheet(
    state: MochiSheetState,
    visible: Boolean,
    title: String,
    onDismiss: () -> Unit,
    scrollable: Boolean,
    actions: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    LaunchedEffect(visible) {
        if (visible) state.show() else state.hide()
    }
    MochiSheet(state = state, onDismiss = onDismiss) {
        KkSheetScaffold(
            modifier = Modifier.weight(1f, fill = false),
            header = {
                KkSheetHeader(
                    title = title,
                    actions = actions,
                    onDismiss = onDismiss,
                )
            },
            scrollable = scrollable,
            onDismiss = onDismiss,
        ) {
            content()
        }
    }
}

@Composable
private fun ServerToolPreview(tool: UIMessagePart.ServerTool) {
    val inputLabel = stringResource(R.string.chat_message_tool_call_label, tool.toolName)
    val resultLabel = stringResource(R.string.chat_message_tool_call_result)
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MochiListDefaults.RowPadding),
        flingBehavior = MochiScrollDefaults.flingBehavior(),
    ) {
        tool.input?.let { input ->
            item(key = "input") {
                MochiListSection(header = inputLabel) {
                    HighlightCodeBlock(
                        code = JsonInstantPretty.encodeToString(input),
                        language = "json",
                    )
                }
            }
        }
        tool.output?.let { output ->
            item(key = "output") {
                MochiListSection(header = resultLabel) {
                    HighlightCodeBlock(
                        code = JsonInstantPretty.encodeToString(output),
                        language = "json",
                    )
                }
            }
        }
        if (tool.input == null && tool.output == null && !tool.isFinished) {
            item(key = "loading") {
                MochiListSection(header = resultLabel) {
                    KkLoadingSkeleton(
                        modifier = Modifier.padding(MochiListDefaults.RowPadding),
                        rows = 2,
                        avatar = false,
                        card = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun AskUserToolStep(
    tool: UIMessagePart.Tool,
    loading: Boolean,
    onToolAnswer: ((toolCallId: String, answer: String) -> Unit)?,
) {
    val isPending = tool.isPending

    // Parse questions from arguments
    val questions = remember(tool.input) {
        runCatching {
            tool.inputAsJson().jsonObject["questions"]?.jsonArray?.map { q ->
                val obj = q.jsonObject
                AskUserQuestion(
                    id = obj["id"]?.jsonPrimitive?.contentOrNull ?: "",
                    question = obj["question"]?.jsonPrimitive?.contentOrNull ?: "",
                    options = obj["options"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
                    selectionType = obj["selection_type"]?.jsonPrimitive?.contentOrNull ?: "text"
                )
            } ?: emptyList()
        }.getOrElse { emptyList() }
    }
    val answeredState = tool.approvalState as? ToolApprovalState.Answered
    val answerJson = remember(answeredState?.answer) {
        answeredState?.let { runCatching { JsonInstant.parseToJsonElement(it.answer) }.getOrNull() }
    }

    // Track answers for text/single questions
    val answers = rememberSaveable(tool.toolCallId, saver = mapSaver(
        save = { state: SnapshotStateMap<String, String> -> state.toMap() },
        restore = { saved ->
            mutableStateMapOf<String, String>().apply {
                saved.forEach { (id, value) -> put(id, value as String) }
            }
        },
    )) { mutableStateMapOf<String, String>() }
    // Track selected options for multi questions
    val multiAnswers = rememberSaveable(tool.toolCallId, saver = mapSaver(
        save = { state: SnapshotStateMap<String, Set<String>> -> state.mapValues { ArrayList(it.value) } },
        restore = { saved ->
            mutableStateMapOf<String, Set<String>>().apply {
                saved.forEach { (id, value) -> put(id, (value as List<*>).filterIsInstance<String>().toSet()) }
            }
        },
    )) { mutableStateMapOf<String, Set<String>>() }

    val firstQuestion = questions.firstOrNull()?.question ?: "..."

    var showDetails by rememberSaveable(tool.toolCallId) { mutableStateOf(false) }
    val sheetState = rememberMochiSheetState()

    fun answerPayload(skip: Boolean): String = buildJsonObject {
        if (skip) {
            put("skipped", JsonPrimitive(true))
            put("message", JsonPrimitive("The user chose not to answer these questions. Continue without these answers."))
        }
        put("answers", buildJsonObject {
            questions.forEach { q ->
                val answer = if (skip) {
                    ""
                } else {
                    when (q.selectionType) {
                        "multi" -> (
                            multiAnswers[q.id].orEmpty().toList() +
                                listOfNotNull(answers[q.id]?.takeIf { it.isNotBlank() })
                            ).joinToString(", ")

                        else -> answers[q.id] ?: ""
                    }
                }
                put(q.id, JsonPrimitive(answer))
            }
        })
    }.toString()

    val title = if (questions.size <= 1) firstQuestion else stringResource(
        R.string.chat_message_tool_ask_questions,
        questions.size,
    )
    val leading: @Composable () -> Unit = {
        if (loading) {
            DotLoading(size = 10.dp)
        } else {
            Icon(
                imageVector = questionAnswer,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = LocalContentColor.current.copy(alpha = 0.7f)
            )
        }
    }
    MochiListRow(
        title = title,
        leading = leading,
        chevron = true,
        onClick = { showDetails = true },
    )
    ToolDetailsSheet(
        state = sheetState,
        visible = showDetails,
        title = title,
        onDismiss = { showDetails = false },
        scrollable = true,
    ) {
            // Mochi 表单形态：问题当分组标题，选项走 MochiChip，输入走 MochiTextField，
            // 提交是通栏 Filled 胶囊按钮（和设置页/示例 demo 的表单一致）
            Column(
                verticalArrangement = Arrangement.spacedBy(22.dp),
                // 边距统一由 ChainOfThought 的展开内容容器给，这里不再自己加
                modifier = Modifier.fillMaxWidth()
            ) {
                if (loading && questions.isEmpty()) {
                    KkLoadingSkeleton(rows = 2, avatar = false, card = false)
                }
                questions.forEach { q ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = q.question,
                            style = MochiTheme.textStyles.navTitle,
                            color = MochiTheme.colorScheme.onSurface,
                        )

                        if (isPending && onToolAnswer != null) {
                            if (q.options.isNotEmpty()) {
                                MochiChipGroup(
                                    wrap = true,
                                    contentPadding = PaddingValues(0.dp),
                                    spacing = 8.dp,
                                ) {
                                    q.options.forEach { option ->
                                        val selectedOptions = multiAnswers[q.id] ?: emptySet()
                                        MochiChip(
                                            label = option,
                                            selected = if (q.selectionType == "multi") {
                                                option in selectedOptions
                                            } else {
                                                answers[q.id] == option
                                            },
                                            showCheck = q.selectionType == "multi",
                                            onClick = {
                                                if (q.selectionType == "multi") {
                                                    multiAnswers[q.id] = if (option in selectedOptions) {
                                                        selectedOptions - option
                                                    } else {
                                                        selectedOptions + option
                                                    }
                                                } else {
                                                    answers[q.id] = option
                                                }
                                            },
                                        )
                                    }
                                }
                            }

                            // 选项之外还能补一句自由输入（和芯片同时生效）
                            MochiTextField(
                                value = answers[q.id] ?: "",
                                onValueChange = { answers[q.id] = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = stringResource(R.string.chat_message_tool_answer_hint),
                                singleLine = false,
                                maxLines = 3,
                                clearButton = false,
                            )
                        } else if (answeredState != null) {
                            // 已答：按 Mochi 的「值」处理，次要色、和问题同一基线组
                            val answerText = answerJson?.jsonObject?.get("answers")
                                ?.jsonObject?.get(q.id)?.jsonPrimitive?.contentOrNull
                                ?: answeredState.answer
                            Text(
                                text = answerText.ifBlank {
                                    stringResource(R.string.chat_message_tool_not_answered)
                                },
                                style = MochiTheme.textStyles.body,
                                color = MochiTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // 提交：通栏胶囊，Mochi 表单的主操作形态
                if (isPending && onToolAnswer != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MochiIconButton(
                            onClick = { onToolAnswer(tool.toolCallId, answerPayload(skip = true)) },
                            variant = MochiIconButtonVariant.Tonal,
                        ) {
                            Icon(
                                imageVector = close,
                                contentDescription = stringResource(R.string.chat_message_tool_skip),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        MochiRealButton(
                            onClick = { onToolAnswer(tool.toolCallId, answerPayload(skip = false)) },
                            enabled = questions.all { q ->
                                when (q.selectionType) {
                                    "multi" -> !multiAnswers[q.id].isNullOrEmpty() || !answers[q.id].isNullOrBlank()
                                    else -> !answers[q.id].isNullOrBlank()
                                }
                            },
                            style = MochiRealButtonStyle.Filled,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = stringResource(R.string.chat_message_tool_submit),
                                style = MochiTheme.textStyles.body,
                            )
                        }
                    }
                }
            }
    }
}

private data class AskUserQuestion(
    val id: String,
    val question: String,
    val options: List<String>,
    val selectionType: String = "text", // "text" | "single" | "multi"
)

@Composable
private fun ToolDenyReasonDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }

    // DG1：material3 AlertDialog → MochiDialog（拒绝理由输入作为内容，「拒绝」是危险色按钮）
    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.chat_message_tool_deny_dialog_title),
        actions = persistentListOf(
            MochiDialogAction(
                label = stringResource(android.R.string.cancel),
                role = MochiDialogActionRole.Cancel,
            ),
            MochiDialogAction(
                label = stringResource(R.string.chat_message_tool_deny),
                role = MochiDialogActionRole.Destructive,
                onClick = { onConfirm(reason) },
            ),
        ),
        dismissOnOutsideTap = true,
    ) {
        Md3OutlinedTextFieldWithSlots(
            value = reason,
            onValueChange = { reason = it },
            label = { Text(stringResource(R.string.chat_message_tool_deny_dialog_hint)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = false,
            minLines = 2,
            maxLines = 4,
            shape = MochiTheme.shapes.large
        )
    }
}
