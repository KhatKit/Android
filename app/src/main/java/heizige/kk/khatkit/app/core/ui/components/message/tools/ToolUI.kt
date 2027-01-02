package heizige.kk.khatkit.app.core.ui.components.message.tools

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionHeader
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.contentOrNull
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.common.http.jsonObjectOrNull
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.ai.tools.DEVICE_FILE_LIST
import heizige.kk.khatkit.app.core.data.ai.tools.DEVICE_FILE_READ
import heizige.kk.khatkit.app.core.data.ai.tools.DEVICE_FILE_WRITE
import heizige.kk.khatkit.app.core.data.ai.tools.DEVICE_FILE_SEARCH
import heizige.kk.khatkit.app.core.data.ai.tools.DEVICE_FILE_MOVE
import heizige.kk.khatkit.app.core.data.ai.tools.DEVICE_FILE_DELETE
import heizige.kk.khatkit.app.core.data.ai.tools.DEVICE_FILE_RESTORE
import heizige.kk.khatkit.app.core.data.ai.tools.REQUEST_PROJECT_SETUP
import heizige.kk.khatkit.app.core.ui.components.richtext.HighlightCodeBlock
import heizige.kk.khatkit.app.core.ui.components.richtext.ZoomableAsyncImage
import heizige.kk.khatkit.app.core.util.JsonInstant
import heizige.kk.khatkit.app.core.util.JsonInstantPretty
import heizige.kk.khatkit.app.core.util.jsonPrimitiveOrNull
import heizige.kk.khatkit.app.core.ui.icons.utility.build
import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton

/**
 * 工具调用的渲染上下文, 预解析好工具入参与输出, 避免各渲染器重复解析
 */
data class ToolUIContext(
    val tool: UIMessagePart.Tool,
    /** 工具入参 ([UIMessagePart.Tool.input] 的 JSON 解析结果) */
    val arguments: JsonElement,
    /** 输出文本部件解析出的 JSON, 工具未执行时为 null */
    val content: JsonElement?,
    /** 该工具调用是否在生成中 */
    val loading: Boolean,
)

/**
 * 单个工具的 UI 渲染器
 *
 * 在 [ToolUIRegistry] 注册后, 聊天消息中对应的工具调用将使用该渲染器展示;
 * 未注册的工具 fallback 到接口的默认实现 (通用标题/图标 + JSON 详情)
 */
interface ToolUIRenderer {
    /** 渲染器对应的工具名 */
    val toolName: String

    /** 折叠步骤的图标 */
    @Composable
    fun icon(context: ToolUIContext): ImageVector = build

    /** 折叠步骤的标题 */
    @Composable
    fun title(context: ToolUIContext): String =
        stringResource(R.string.chat_message_tool_call_generic, context.tool.toolName)

    /** 步骤展开时是否显示内联摘要 */
    fun hasSummary(context: ToolUIContext): Boolean = false

    /** 步骤展开时的内联摘要 */
    @Composable
    fun Summary(context: ToolUIContext) {
    }

    /** 点击步骤后的详情, 渲染在 BottomSheet 内 */
    @Composable
    fun Preview(context: ToolUIContext, onDismissRequest: () -> Unit) {
        DefaultToolPreview(context = context)
    }
}

/** 未注册工具使用的默认渲染器, 全部行为来自 [ToolUIRenderer] 的默认实现 */
private object DefaultToolUIRenderer : ToolUIRenderer {
    override val toolName: String get() = ""
    @Composable
    override fun title(context: ToolUIContext): String = when {
        context.tool.toolName == REQUEST_PROJECT_SETUP -> stringResource(R.string.agent_setup_requested)
        context.tool.isPending && context.tool.toolName == "verify_root_access" -> stringResource(R.string.agent_root_confirm)
        context.tool.isPending && context.tool.toolName in setOf("run_script", "wasm_run") &&
            context.arguments.jsonObjectOrNull?.get("device_action") != null -> stringResource(
                R.string.agent_script_navigation_confirm,
                context.arguments.jsonObjectOrNull?.get("device_action")?.jsonPrimitiveOrNull?.content.orEmpty().take(24),
            )
        context.tool.isPending && context.tool.toolName == "run_script" -> stringResource(R.string.agent_script_confirm)
        context.tool.isPending && context.tool.toolName == "save_as_tool" -> stringResource(R.string.agent_local_save_confirm)
        context.tool.isPending && context.tool.toolName == "manage_local_tool" -> stringResource(R.string.agent_local_manage_confirm)
        context.tool.isPending && context.tool.toolName.startsWith("local__") -> stringResource(R.string.agent_local_run_confirm)
        else -> super.title(context)
    }
}

private class DeviceFileToolUI(override val toolName: String) : ToolUIRenderer {
    @Composable
    override fun title(context: ToolUIContext): String = stringResource(
        when {
            toolName == DEVICE_FILE_SEARCH -> R.string.agent_folder_search
            toolName == DEVICE_FILE_WRITE -> R.string.agent_folder_write
            toolName == DEVICE_FILE_MOVE -> R.string.agent_folder_move
            toolName == DEVICE_FILE_DELETE -> R.string.agent_folder_delete
            toolName == DEVICE_FILE_RESTORE -> R.string.agent_folder_restore
            toolName == DEVICE_FILE_LIST && context.tool.isPending -> R.string.device_file_list_approve
            toolName == DEVICE_FILE_READ && context.tool.isPending -> R.string.device_file_read_approve
            toolName == DEVICE_FILE_LIST -> R.string.device_file_list_title
            else -> R.string.device_file_read_title
        }
    )
}

/**
 * 工具 UI 渲染器注册表, 为新工具定制渲染时在 [renderers] 中注册即可
 */
object ToolUIRegistry {
    private val renderers: Map<String, ToolUIRenderer> = listOf(
        MemoryToolUI,
        SubagentTeamToolUI,
        SearchWebToolUI,
        ScrapeWebToolUI,
        GetTimeInfoToolUI,
        ClipboardToolUI,
        TextToSpeechToolUI,
        GetScreenTimeToolUI,
        PhoneUseToolUI,
        CalendarQueryToolUI,
        CalendarCreateToolUI,
        ChartDisplayToolUI,
        UseSkillToolUI,
        RecentChatsToolUI,
        ConversationSearchToolUI,
        EditFileToolUI,
        ReadFileToolUI,
        DeviceFileToolUI(DEVICE_FILE_LIST),
        DeviceFileToolUI(DEVICE_FILE_READ),
        DeviceFileToolUI(DEVICE_FILE_SEARCH),
        DeviceFileToolUI(DEVICE_FILE_WRITE),
        DeviceFileToolUI(DEVICE_FILE_MOVE),
        DeviceFileToolUI(DEVICE_FILE_DELETE),
        DeviceFileToolUI(DEVICE_FILE_RESTORE),
        WriteFileToolUI,
        ShellToolUI,
    ).associateBy { it.toolName }

    /** 查找工具对应的渲染器, 未注册时返回默认渲染器 */
    fun resolve(toolName: String): ToolUIRenderer = renderers[toolName] ?: DefaultToolUIRenderer
}

internal fun JsonElement?.getStringContent(key: String): String? =
    this?.jsonObjectOrNull?.get(key)?.jsonPrimitiveOrNull?.contentOrNull

/**
 * 默认工具详情: 入参与输出的 JSON 高亮展示
 *
 * @param headerActions 标题栏右侧的附加操作区
 */
@Composable
fun DefaultToolPreview(
    context: ToolUIContext,
    headerActions: (@Composable () -> Unit)? = null,
) {
    val output = remember(context.tool.output) {
        context.tool.output.filter { it is UIMessagePart.Text || it is UIMessagePart.Image }
    }
    val resultLabel = stringResource(R.string.chat_message_tool_call_result)
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = MochiListDefaults.RowPadding),
        verticalArrangement = Arrangement.spacedBy(MochiListDefaults.RowPadding),
        flingBehavior = MochiScrollDefaults.flingBehavior(),
    ) {
        item(key = "arguments") {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    MochiListSectionHeader(
                        text = stringResource(R.string.chat_message_tool_call_label, context.tool.toolName),
                        modifier = Modifier.weight(1f),
                    )
                    headerActions?.invoke()
                }
                HighlightCodeBlock(
                    code = remember(context.arguments) { JsonInstantPretty.encodeToString(context.arguments) },
                    language = "json",
                )
            }
        }
        if (context.loading && context.tool.output.isEmpty() && !context.tool.isPending) {
            item(key = "loading") {
                MochiListSection(header = resultLabel) {
                    KkLoadingSkeleton(
                        modifier = Modifier.padding(MochiListDefaults.RowPadding),
                        rows = 3, avatar = false, card = false,
                    )
                }
            }
        }
        itemsIndexed(output, key = { index, _ -> "result-$index" }) { index, part ->
            Column {
                if (index == 0) MochiListSectionHeader(resultLabel)
                when (part) {
                    is UIMessagePart.Text -> {
                        val json = remember(part.text) {
                            runCatching {
                                JsonInstantPretty.encodeToString(JsonInstant.parseToJsonElement(part.text))
                            }.getOrNull()
                        }
                        HighlightCodeBlock(
                            code = json ?: part.text,
                            language = if (json == null) "text" else "json",
                        )
                    }
                    is UIMessagePart.Image -> MochiListCard {
                        ZoomableAsyncImage(
                            model = part.url,
                            contentDescription = null,
                            modifier = Modifier.fillMaxWidth().padding(MochiListDefaults.RowPadding),
                        )
                    }
                    else -> Unit
                }
            }
        }
    }
}
