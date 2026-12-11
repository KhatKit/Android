package heizige.kk.khatkit.app.feature.assistant.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.ai.McpPickerSection
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold

@Composable
fun AssistantMcpPage(id: String) {
    val vm: AssistantDetailViewModel = hiltViewModel<AssistantDetailViewModel, AssistantDetailViewModel.Factory>(key = "assistant-$id", creationCallback = { it.create(id) })
    val assistant by vm.assistant.collectAsStateWithLifecycle()
    val mcpServerConfigs by vm.mcpServerConfigs.collectAsStateWithLifecycle()
    val navController = LocalNavController.current

    MochiLazyCompactTitleScaffold(
        title = stringResource(R.string.assistant_page_tab_mcp),
        navigationIcon = { MochiBackButton(onClick = { navController.popBackStack() }) },
    ) {
        item(key = "mcp_servers") {
            McpPickerSection(
                assistant = assistant,
                servers = mcpServerConfigs,
                onUpdateAssistant = { vm.update(it) },
            )
        }
    }
}
