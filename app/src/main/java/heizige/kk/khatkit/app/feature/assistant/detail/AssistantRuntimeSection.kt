package heizige.kk.khatkit.app.feature.assistant.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.ai.provider.ModelAbility
import heizige.kk.khatkit.app.BuildConfig
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.ai.tools.AgentLibraries
import heizige.kk.khatkit.app.core.data.ai.tools.local.LocalToolOption
import heizige.kk.khatkit.app.core.data.ai.tools.workspaceState
import heizige.kk.khatkit.app.core.data.datastore.findModelById
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection

internal fun luaStatusResource(status: String) = when (status) {
    "ready" -> R.string.agent_runtime_loaded
    "cached_verified" -> R.string.agent_lua_verified
    "cached_unverified" -> R.string.agent_lua_cached
    "not_installed" -> R.string.agent_lua_missing
    "abi_unsupported" -> R.string.agent_lua_abi
    "api_mismatch" -> R.string.agent_lua_version
    "verification_failed" -> R.string.agent_lua_invalid
    else -> R.string.setting_package_page_unknown
}

internal fun shellStatusResource(status: String) = when (status) {
    "unbound" -> R.string.agent_workspace_unbound
    "missing" -> R.string.agent_workspace_missing
    "disabled" -> R.string.workspace_detail_shell_disabled
    "installing" -> R.string.workspace_detail_shell_installing
    "ready" -> R.string.workspace_detail_shell_ready
    "broken" -> R.string.workspace_detail_shell_broken
    else -> R.string.setting_package_page_unknown
}

@Composable
internal fun AssistantRuntimeSection(vm: AssistantDetailViewModel, assistant: Assistant, libraries: AgentLibraries) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val workspaces by vm.workspaces.collectAsStateWithLifecycle()
    val nav = LocalNavController.current
    val id = assistant.id.toString()
    val model = settings.findModelById(assistant.chatModelId ?: settings.chatModelId)
    val workspace = assistant.workspaceId?.let { bound -> workspaces.find { it.id == bound.toString() } }
    val shell = workspaceState(assistant.workspaceId != null, workspace)
    val shellLabel = stringResource(shellStatusResource(shell))
    MochiListSection(header = stringResource(R.string.agent_runtime_title)) {
        MochiListRow(
            title = stringResource(R.string.assistant_page_chat_model),
            subtitle = if (model == null) stringResource(R.string.chat_page_configure_model_first)
                else stringResource(if (ModelAbility.TOOL in model.abilities) R.string.agent_model_tools
                    else R.string.agent_model_no_tools, model.displayName),
            onClick = { nav.navigate(Screen.AssistantBasic(id)) }, chevron = true,
        )
        MochiListRow(
            title = stringResource(R.string.assistant_page_local_tools_javascript_engine_title),
            subtitle = stringResource(if (LocalToolOption.JavascriptEngine in assistant.localTools)
                R.string.agent_js_enabled else R.string.agent_js_disabled),
            onClick = { nav.navigate(Screen.AssistantLocalTool(id)) }, chevron = true,
        )
        MochiListRow(
            title = stringResource(R.string.agent_runtime_native),
            subtitle = stringResource(when (libraries.nativeEngine) {
                "available" -> R.string.agent_runtime_loaded
                "unavailable" -> R.string.agent_runtime_unavailable
                else -> R.string.setting_package_page_unknown
            }),
        )
        MochiListRow(
            title = stringResource(R.string.extensions_page_workspace),
            subtitle = if (workspace == null) shellLabel else workspace.name,
            onClick = { nav.navigate(Screen.AssistantBasic(id)) }, chevron = true,
        )
        if (workspace != null) MochiListRow(
            title = stringResource(R.string.workspace_detail_shell_status),
            subtitle = shellLabel,
            onClick = { nav.navigate(Screen.WorkspaceDetail(workspace.id)) }, chevron = true,
        )
        if (BuildConfig.KHATKIT_AGENT_MOONBIT) MochiListRow(
            title = stringResource(R.string.agent_moonbit_compiler),
            subtitle = stringResource(if (shell == "ready") R.string.agent_moonbit_check
                else R.string.agent_moonbit_requires_shell),
        )
    }
}
