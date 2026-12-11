package heizige.kk.khatkit.app.core.ui.components.ai.mcp

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import heizige.kk.khatkit.uikit.mochi.Md3OutlinedTextFieldWithSlots
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.ai.mcp.McpServerConfig
import heizige.kk.khatkit.app.core.ui.icons.utility.add
import heizige.kk.khatkit.app.core.ui.icons.utility.visibility
import heizige.kk.khatkit.app.core.ui.icons.utility.visibilityOff
import androidx.compose.foundation.layout.padding
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiListTextFieldRow
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.Text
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
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
        verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SectionSpacing),
    ) {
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
        MochiListSection(
            header = stringResource(R.string.setting_mcp_page_custom_headers),
            footer = stringResource(R.string.setting_mcp_page_custom_headers_desc),
        ) {
            MochiListRow(
                title = stringResource(R.string.setting_mcp_page_add_header),
                leading = { Icon(add, contentDescription = null) },
                onClick = {
                    update(config.clone(commonOptions = config.commonOptions.copy(headers = config.commonOptions.headers + ("" to ""))))
                },
            )
        }
        config.commonOptions.headers.forEachIndexed { index, header ->
            var headerName by remember(header.first) { mutableStateOf(header.first) }
            var headerValue by remember(header.second) { mutableStateOf(header.second) }
            var headerValueVisible by rememberSaveable { mutableStateOf(false) }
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
                    Md3OutlinedTextFieldWithSlots(
                        value = headerValue,
                        onValueChange = {
                            headerValue = it
                            val headers = config.commonOptions.headers.toMutableList()
                            headers[index] = headers[index].first to it.trim()
                            update(config.clone(commonOptions = config.commonOptions.copy(headers = headers)))
                        },
                        label = { Text(stringResource(R.string.setting_mcp_page_header_value)) },
                        placeholder = { Text(stringResource(R.string.setting_mcp_page_header_value_placeholder)) },
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = if (headerValueVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            MochiIconButton(onClick = { headerValueVisible = !headerValueVisible }) {
                                Icon(
                                    if (headerValueVisible) visibilityOff else visibility,
                                    contentDescription = stringResource(R.string.setting_mcp_page_header_value),
                                )
                            }
                        },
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
