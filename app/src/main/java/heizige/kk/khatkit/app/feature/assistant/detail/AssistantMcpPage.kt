package heizige.kk.khatkit.app.feature.assistant.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.ui.components.ai.mcpPickerSection
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiLucideIcon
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
        mcpPickerSection(
            assistant = assistant,
            servers = mcpServerConfigs,
            onUpdateAssistant = { vm.update(it) },
        ) {
            Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                MochiEmptyState(
                    title = stringResource(
                        if (mcpServerConfigs.isEmpty()) R.string.setting_mcp_page_no_mcp_servers_found
                        else R.string.assistant_page_mcp_none_enabled,
                    ),
                    icon = { MochiLucideIcon("server") },
                    action = {
                        MochiButton(
                            onClick = { navController.navigate(Screen.SettingMcp) },
                            style = MochiButtonStyle.Tonal,
                        ) { Text(stringResource(R.string.explore_market_manage_mcp)) }
                    },
                )
            }
        }
    }
}
