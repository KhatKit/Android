package heizige.kk.khatkit.app.core.ui.components.ai.mcp

import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import heizige.kk.khatkit.uikit.mochi.Md3OutlinedTextFieldWithSlots
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.ai.mcp.McpCommonOptions
import heizige.kk.khatkit.app.core.data.ai.mcp.McpServerConfig
import heizige.kk.khatkit.app.core.data.ai.mcp.McpTool
import heizige.kk.khatkit.uikit.mochi.KkOptionSwitch
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet // 项目内转发，按风格分流：Miuix 走 MochiPrimaryBottomSheet
import heizige.kk.khatkit.app.core.ui.components.ui.Tag
import heizige.kk.khatkit.app.core.ui.components.ui.TagType
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import heizige.kk.khatkit.app.core.ui.icons.files.download
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListDisclosure
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection

@Composable
internal fun McpToolsConfigure(config: McpServerConfig, update: (McpServerConfig) -> Unit) {
    val mcpManager = rememberAppEntryPoint().mcpManager()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SectionSpacing),
        horizontalAlignment = Alignment.CenterHorizontally,
        flingBehavior = MochiScrollDefaults.flingBehavior(),
    ) {
        if (mcpManager.getClient(config) == null) {
            item { MochiListSection { MochiListRow(title = stringResource(R.string.setting_mcp_page_tools_unavailable_message)) } }
        }
        items(config.commonOptions.tools, key = { it.name }) { tool ->
            McpToolCard(
                tool = tool,
                onEnableChange = { newVal ->
                    update(
                        config.clone(
                            commonOptions =
                                config.commonOptions.copy(
                                    tools =
                                        config.commonOptions.tools.map {
                                            if (tool.name == it.name) {
                                                it.copy(enable = newVal)
                                            } else {
                                                it
                                            }
                                        }
                                )
                        )
                    )
                },
                onNeedsApprovalChange = { newVal ->
                    update(
                        config.clone(
                            commonOptions =
                                config.commonOptions.copy(
                                    tools =
                                        config.commonOptions.tools.map {
                                            if (tool.name == it.name) {
                                                it.copy(needsApproval = newVal)
                                            } else {
                                                it
                                            }
                                        }
                                )
                        )
                    )
                },
            )
        }
    }
}

@Composable
internal fun McpToolCard(tool: McpTool, onEnableChange: (Boolean) -> Unit, onNeedsApprovalChange: (Boolean) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    MochiListSection {
        MochiListDisclosure(title = tool.name, expanded = expanded, onExpandedChange = { expanded = it }) {
            Column(modifier = Modifier.padding(MochiListDefaults.RowPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!tool.description.isNullOrBlank()) {
                    Text(
                        text = tool.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    )
                }
                // 参数标签
                tool.inputSchema
                    ?.let { it as? InputSchema.Obj }
                    ?.let { schema ->
                        if (schema.properties.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                schema.properties.forEach { (key, _) ->
                                    Tag(type = if (schema.required?.contains(key) == true) TagType.INFO else TagType.DEFAULT) {
                                        Text(text = key, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
            }
        }
        MochiListRow(
            title = stringResource(R.string.setting_mcp_page_needs_approval),
            trailing = { KkOptionSwitch(checked = tool.needsApproval, onCheckedChange = onNeedsApprovalChange) },
        )
        MochiListRow(
            title = stringResource(R.string.setting_mcp_enabled),
            trailing = { KkOptionSwitch(checked = tool.enable, onCheckedChange = onEnableChange) },
        )
    }
}

internal fun isValidMcpName(name: String): Boolean {
    return name.isEmpty() || name.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }
}

internal fun parseMcpServersFromJson(json: String): List<McpServerConfig> {
    val root = Json.parseToJsonElement(json).jsonObject
    val mcpServers = root["mcpServers"]?.jsonObject ?: return emptyList()
    return mcpServers.entries.mapNotNull { (name, element) ->
        val obj = element.jsonObject
        val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: "streamable_http"
        val url = obj["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
        val headers = obj["headers"]?.jsonObject?.entries?.map { (k, v) ->
            k to (v.jsonPrimitive.contentOrNull ?: "")
        } ?: emptyList()
        val commonOptions = McpCommonOptions(name = name, headers = headers)
        when (type) {
            "sse" -> McpServerConfig.SseTransportServer(commonOptions = commonOptions, url = url)
            else -> McpServerConfig.StreamableHTTPServer(commonOptions = commonOptions, url = url)
        }
    }
}

@Composable
internal fun McpImportModal(onDismiss: () -> Unit, onImport: (List<McpServerConfig>) -> Unit) {
    var jsonText by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val noValidConfigMsg = stringResource(R.string.setting_mcp_page_import_no_valid_config)
    val parseErrorMsg = stringResource(R.string.setting_mcp_page_import_parse_error)

    PrimaryBottomSheet(
        visible = true,
        title = stringResource(R.string.setting_mcp_page_import_title),
        imageVector = download,
        confirmText = stringResource(R.string.setting_mcp_page_import_confirm),
        onConfirm = {
            try {
                val configs = parseMcpServersFromJson(jsonText.trim())
                if (configs.isEmpty()) {
                    errorMessage = noValidConfigMsg
                } else {
                    onImport(configs)
                }
            } catch (e: Exception) {
                errorMessage = parseErrorMsg.format(e.message ?: "")
            }
        },
        onDismiss = onDismiss,
    ) { _ ->
        MochiListSection(footer = errorMessage ?: stringResource(R.string.setting_mcp_page_import_desc)) {
            Column(Modifier.padding(MochiListDefaults.RowPadding)) {
                Md3OutlinedTextFieldWithSlots(
                    value = jsonText,
                    onValueChange = {
                        jsonText = it
                        errorMessage = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 8,
                    placeholder = { Text(stringResource(R.string.setting_mcp_json_example)) },
                    isError = errorMessage != null,
                    shape = MochiTheme.shapes.large,
                )
            }
        }
    }
}
