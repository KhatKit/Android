package heizige.kk.khatkit.app.core.ui.components.ai

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.ai.mcp.McpServerConfig
import heizige.kk.khatkit.app.core.data.ai.mcp.McpStatus
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import heizige.kk.khatkit.uikit.mochi.KkActivityIndicator
import heizige.kk.khatkit.uikit.mochi.KkSkeletonBlock
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.theme.MochiTheme

/** Content for a Mochi page that already owns its title and vertical scrolling. */
fun LazyListScope.mcpPickerSection(
    assistant: Assistant,
    servers: List<McpServerConfig>,
    onUpdateAssistant: (Assistant) -> Unit,
    emptyContent: @Composable LazyItemScope.() -> Unit,
) {
    val visibleServers = servers.filter { it.commonOptions.enable }
    if (visibleServers.isEmpty()) {
        item(key = "mcp_empty", content = emptyContent)
        return
    }

    fun setServerEnabled(server: McpServerConfig, enabled: Boolean) {
        val selected = assistant.mcpServers.toMutableSet()
        if (enabled) selected.add(server.id) else selected.remove(server.id)
        selected.removeAll { id -> servers.none { it.id == id } }
        onUpdateAssistant(assistant.copy(mcpServers = selected.toSet()))
    }

    mochiListSection(key = "mcp_servers") {
        rows(visibleServers, key = { it.id.toString() }) { server ->
            val mcpManager = rememberAppEntryPoint().mcpManager()
            val status by mcpManager.getStatus(server).collectAsStateWithLifecycle(McpStatus.Idle)
            val checked = server.id in assistant.mcpServers
            val tools = server.commonOptions.tools
            MochiListRow(
                title = server.commonOptions.name,
                subtitle = mcpStatusLabel(status),
                value = if (status == McpStatus.Connected || (status.isRequestPending() && tools.isNotEmpty())) {
                    stringResource(
                        R.string.mcp_picker_tools_count,
                        tools.count { it.enable },
                        tools.size,
                    )
                } else null,
                status = if (status.isRequestPending() && tools.isEmpty()) {
                    { KkSkeletonBlock(Modifier.width(84.dp).height(12.dp)) }
                } else null,
                leading = { McpSectionStatusIcon(status) },
                onClick = { setServerEnabled(server, !checked) },
                trailing = {
                    MochiSwitch(
                        checked = checked,
                        onCheckedChange = { setServerEnabled(server, it) },
                    )
                },
            )
        }
    }
}

@Composable
internal fun mcpStatusLabel(status: McpStatus): String = when (status) {
    McpStatus.Idle -> stringResource(R.string.explore_market_mcp_disconnected)
    McpStatus.Connecting -> stringResource(R.string.explore_market_mcp_connecting)
    McpStatus.Connected -> stringResource(R.string.explore_market_mcp_connected)
    is McpStatus.Reconnecting -> stringResource(
        R.string.mcp_picker_reconnecting,
        status.attempt,
        status.maxAttempts,
    )
    is McpStatus.Error -> stringResource(R.string.mcp_picker_error_detail, status.message)
    McpStatus.NeedsAuthorization -> stringResource(R.string.explore_market_mcp_needs_auth)
    McpStatus.Authorizing -> stringResource(R.string.mcp_picker_authorizing)
}

internal fun McpStatus.isRequestPending(): Boolean =
    this == McpStatus.Connecting || this is McpStatus.Reconnecting || this == McpStatus.Authorizing

@Composable
private fun McpSectionStatusIcon(status: McpStatus) {
    when (status) {
        McpStatus.Connecting,
        is McpStatus.Reconnecting,
        McpStatus.Authorizing -> KkActivityIndicator(size = 20.dp)
        else -> MochiIonicon(
            name = when (status) {
                McpStatus.Idle -> "power"
                McpStatus.Connected -> "server"
                else -> "warning"
            },
            tint = when (status) {
                is McpStatus.Error, McpStatus.NeedsAuthorization -> MochiTheme.colorScheme.error
                else -> MochiTheme.colorScheme.primary
            },
            contentDescription = null,
        )
    }
}
