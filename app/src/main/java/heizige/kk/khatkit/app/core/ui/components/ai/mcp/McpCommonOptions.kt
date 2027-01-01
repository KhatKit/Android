package heizige.kk.khatkit.app.core.ui.components.ai.mcp

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.ai.mcp.McpServerConfig
import androidx.compose.foundation.layout.padding
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiListTextFieldRow
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection

@Composable
internal fun McpCommonOptionsConfigure(config: McpServerConfig, update: (McpServerConfig) -> Unit) {
    val nameInvalid = !isValidMcpName(config.commonOptions.name)
    val transportTypes = listOf(stringResource(R.string.setting_mcp_http), stringResource(R.string.setting_mcp_sse)).toImmutableList()
    val currentTypeIndex = if (config is McpServerConfig.StreamableHTTPServer) 0 else 1
    val url =
        when (config) {
            is McpServerConfig.SseTransportServer -> config.url
            is McpServerConfig.StreamableHTTPServer -> config.url
        }
    val headers = config.commonOptions.headers
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        flingBehavior = MochiScrollDefaults.flingBehavior(),
        verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SectionSpacing),
    ) {
        item(key = "identity") {
            MochiListSection(footer = if (nameInvalid) stringResource(R.string.setting_mcp_page_name_invalid) else null) {
                MochiListRow(
                    title = stringResource(R.string.setting_mcp_page_enable),
                    trailing = {
                        MochiSwitch(
                            checked = config.commonOptions.enable,
                            onCheckedChange = { update(config.clone(commonOptions = config.commonOptions.copy(enable = it))) },
                        )
                    },
                )
                MochiListTextFieldRow(
                    value = config.commonOptions.name,
                    onValueChange = { update(config.clone(commonOptions = config.commonOptions.copy(name = it))) },
                    label = stringResource(R.string.setting_mcp_page_name),
                    placeholder = stringResource(R.string.setting_mcp_page_name_placeholder),
                )
            }
        }
        item(key = "transport") {
            MochiListSection(header = stringResource(R.string.setting_mcp_page_transport_type)) {
                Column(Modifier.padding(MochiListDefaults.RowPadding)) {
                    MochiSegmentedControl(
                        selectedIndex = currentTypeIndex,
                        items = transportTypes,
                        onSelect = { index ->
                            if (index != currentTypeIndex) {
                                update(
                                    if (index == 0)
                                        McpServerConfig.StreamableHTTPServer(id = config.id, commonOptions = config.commonOptions, url = url)
                                    else McpServerConfig.SseTransportServer(id = config.id, commonOptions = config.commonOptions, url = url)
                                )
                            }
                        },
                    )
                }
            }
        }
        item(key = "url") {
            MochiListSection(
                header = stringResource(R.string.setting_mcp_page_server_url),
                footer =
                    stringResource(
                        if (config is McpServerConfig.SseTransportServer) R.string.setting_mcp_page_sse_url_desc
                        else R.string.setting_mcp_page_streamable_http_url_desc
                    ),
            ) {
                MochiListTextFieldRow(
                    value = url,
                    onValueChange = {
                        update(
                            when (config) {
                                is McpServerConfig.SseTransportServer -> config.copy(url = it)
                                is McpServerConfig.StreamableHTTPServer -> config.copy(url = it)
                            }
                        )
                    },
                    label = stringResource(R.string.setting_mcp_page_url_label),
                    placeholder =
                        stringResource(
                            if (config is McpServerConfig.SseTransportServer) R.string.setting_mcp_page_sse_url_placeholder
                            else R.string.setting_mcp_page_streamable_http_url_placeholder
                        ),
                )
            }
        }
        item(key = "add-header") {
            MochiListSection(
                header = stringResource(R.string.setting_mcp_page_custom_headers),
                footer = stringResource(R.string.setting_mcp_page_custom_headers_desc),
            ) {
                MochiListRow(
                    title = stringResource(R.string.setting_mcp_page_add_header),
                    onClick = {
                        update(config.clone(commonOptions = config.commonOptions.copy(headers = config.commonOptions.headers + ("" to ""))))
                    },
                )
            }
        }
        // Header values stay in the edit model. Never put them in lazy keys or saved state.
        // Reset reveal state when a deletion shifts the next field into the same index.
        itemsIndexed(headers, key = { index, _ -> "header:${headers.size}:$index" }) { index, header ->
            var headerName by remember(header.first) { mutableStateOf(header.first) }
            var headerValue by remember(header.second) { mutableStateOf(header.second) }
            MochiListSection {
                MochiListTextFieldRow(
                    value = headerName,
                    onValueChange = {
                        headerName = it
                        val headers = config.commonOptions.headers.toMutableList()
                        headers[index] = it.trim() to headers[index].second
                        update(config.clone(commonOptions = config.commonOptions.copy(headers = headers)))
                    },
                    label = stringResource(R.string.setting_mcp_page_header_name),
                    placeholder = stringResource(R.string.setting_mcp_page_header_name_placeholder),
                )
                Column(Modifier.padding(MochiListDefaults.RowPadding)) {
                    MochiTextField(
                        value = headerValue,
                        onValueChange = {
                            headerValue = it
                            val headers = config.commonOptions.headers.toMutableList()
                            headers[index] = headers[index].first to it.trim()
                            update(config.clone(commonOptions = config.commonOptions.copy(headers = headers)))
                        },
                        supportingText = stringResource(R.string.setting_mcp_page_header_value),
                        placeholder = stringResource(R.string.setting_mcp_page_header_value_placeholder),
                        modifier = Modifier.fillMaxWidth(),
                        secure = true,
                        clearButton = false,
                    )
                }
                MochiListRow(
                    title = stringResource(R.string.setting_mcp_page_delete_header),
                    destructive = true,
                    onClick = {
                        val headers = config.commonOptions.headers.toMutableList().apply { removeAt(index) }
                        update(config.clone(commonOptions = config.commonOptions.copy(headers = headers)))
                    },
                )
            }
        }
    }
}
