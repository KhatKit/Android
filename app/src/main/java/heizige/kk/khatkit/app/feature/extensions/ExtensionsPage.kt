package heizige.kk.khatkit.app.feature.extensions

import androidx.compose.foundation.lazy.rememberLazyListState
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import heizige.kk.khatkit.app.core.data.terminal.TerminalPluginInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.icons.automation.bolt
import heizige.kk.khatkit.app.core.ui.icons.utility.book4
import heizige.kk.khatkit.app.core.ui.icons.utility.extension
import heizige.kk.khatkit.app.core.ui.icons.files.folder
import heizige.kk.khatkit.app.core.ui.icons.utility.edit
import heizige.kk.khatkit.app.core.ui.icons.utility.terminal
import heizige.kk.khatkit.app.core.ui.components.ui.CardGroup
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import heizige.kk.khatkit.uikit.mochi.KkSwitch
import heizige.kk.khatkit.card.CardStrings
import heizige.kk.khatkit.app.core.util.plus
import heizige.kk.khatkit.app.core.ui.shell.MochiSettingsPageScaffold
import heizige.kk.khatkit.ssh.api.SshPluginInfo
import heizige.kk.khatkit.hub.LoadedCard
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole

@Composable
fun ExtensionsPage(vm: ExtensionsViewModel = hiltViewModel()) {
    val navController = LocalNavController.current
    val sshPlugin by vm.sshPlugin.collectAsStateWithLifecycle()
    val terminalPlugin by vm.terminalPlugin.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle()
    var selectedCard by remember { mutableStateOf<LoadedCard?>(null) }
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()

    // 从插件页返回时重读安装状态：插件页里可以卸载，回到本页要立刻变回「安装」。
    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }

    val barListState = rememberLazyListState()
    MochiSettingsPageScaffold(
        scrollEdgeProgress = MochiScrollEdgeDefaults.progress(barListState),
        title = stringResource(R.string.extensions_page_title),
    ) { innerPadding ->
        LazyColumn(
            state = barListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = innerPadding + PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        ) {
            item {
                CardGroup(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    title = { Text(stringResource(R.string.extensions_page_section_extensions)) },
                ) {
                    item(
                        onClick = { navController.navigate(Screen.ExploreMarket) },
                        chevron = true,
                        leadingContent = { Icon(extension, null) },
                        headlineContent = { Text(stringResource(R.string.ai_extensions_add)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.QuickMessages) },
                        trailingContent = {
                            ExtensionEditButton(stringResource(R.string.extensions_edit_quick_messages)) {
                                navController.navigate(Screen.QuickMessages)
                            }
                        },
                        chevron = true,
                        leadingContent = { Icon(bolt, null) },
                        headlineContent = { Text(stringResource(R.string.assistant_page_quick_messages)) },
                        supportingContent = { Text(stringResource(R.string.extensions_page_quick_messages_desc)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.Prompts) },
                        trailingContent = {
                            ExtensionEditButton(stringResource(R.string.extensions_edit_prompts)) { navController.navigate(Screen.Prompts) }
                        },
                        chevron = true,
                        leadingContent = { Icon(book4, null) },
                        headlineContent = { Text(stringResource(R.string.extensions_page_prompts)) },
                        supportingContent = { Text(stringResource(R.string.extensions_page_prompts_desc)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.Skills) },
                        trailingContent = {
                            ExtensionEditButton(stringResource(R.string.extensions_edit_skills)) { navController.navigate(Screen.Skills) }
                        },
                        chevron = true,
                        leadingContent = { Icon(extension, null) },
                        headlineContent = { Text(stringResource(R.string.extensions_page_agent_skills)) },
                        supportingContent = { Text(stringResource(R.string.extensions_page_agent_skills_desc)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.Workspaces) },
                        trailingContent = {
                            ExtensionEditButton(stringResource(R.string.extensions_edit_workspace)) { navController.navigate(Screen.Workspaces) }
                        },
                        chevron = true,
                        leadingContent = { Icon(folder, null) },
                        headlineContent = { Text(stringResource(R.string.extensions_page_workspace)) },
                        supportingContent = { Text(stringResource(R.string.extensions_page_workspace_desc)) },
                    )
                }
            }
            item {
                // 插件和卡片是两套东西：插件从 Hub 下载原生包（kind=dependency），装好才有入口。
                CardGroup(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    title = { Text(stringResource(R.string.extensions_plugins)) },
                ) {
                    item(
                        onClick = {
                            if (terminalPlugin != null) navController.navigate(Screen.Plugin(TerminalPluginInfo.ID))
                            else if (!busy) vm.installTerminal()
                        },
                        chevron = terminalPlugin != null,
                        trailingContent = terminalPlugin?.let {
                            {
                                ExtensionEditButton(stringResource(R.string.extensions_edit_terminal_plugin)) {
                                    navController.navigate(Screen.Plugin(TerminalPluginInfo.ID))
                                }
                            }
                        },
                        leadingContent = { Icon(terminal, null) },
                        headlineContent = { Text(stringResource(R.string.extensions_terminal)) },
                        supportingContent = {
                            Text(if (terminalPlugin != null) stringResource(R.string.extensions_installed_version_desc, terminalPlugin?.version ?: "", stringResource(R.string.extensions_terminal_description)) else stringResource(R.string.extensions_install_from_server_desc, stringResource(R.string.extensions_terminal_description)))
                        },
                    )
                    val installedVersion = sshPlugin?.version
                    item(
                        onClick = {
                            if (installedVersion != null) {
                                navController.navigate(Screen.Plugin(SshPluginInfo.ID))
                            } else if (!busy) {
                                vm.install()
                            }
                        },
                        chevron = installedVersion != null,
                        trailingContent = installedVersion?.let {
                            {
                                ExtensionEditButton(stringResource(R.string.extensions_edit_ssh_plugin)) {
                                    navController.navigate(Screen.Plugin(SshPluginInfo.ID))
                                }
                            }
                        },
                        leadingContent = { Icon(extension, null) },
                        headlineContent = { Text(SshPluginInfo.displayName(LocalContext.current)) },
                        supportingContent = {
                            Text(
                                if (installedVersion != null) {
                                    stringResource(R.string.extensions_installed_version_desc, installedVersion, stringResource(R.string.extensions_ssh))
                                } else {
                                    stringResource(R.string.extensions_install_from_server_desc, stringResource(R.string.extensions_ssh))
                                },
                            )
                        },
                    )
                }
            }
            if (cards.isNotEmpty()) {
                item {
                    CardGroup(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        title = { Text(stringResource(R.string.extensions_card_features)) },
                    ) {
                        cards.forEach { card ->
                            val strings = CardStrings(card.manifest, listOf("zh-CN", "en"))
                            val title = strings.name
                                .ifBlank { card.manifest.name }
                            item(
                                onClick = { selectedCard = card },
                                trailingContent = {
                                    ExtensionEditButton(stringResource(R.string.extensions_edit_named, title)) {
                                        selectedCard = card
                                    }
                                },
                                leadingContent = { Icon(extension, null) },
                                headlineContent = { Text(title) },
                                supportingContent = {
                                    Text(
                                        stringResource(
                                            if (card.manifest.supportsAi()) R.string.extensions_installed_ai_card
                                            else R.string.extensions_installed_manual_card,
                                            card.manifest.version,
                                        ),
                                    )
                                },
                                chevron = true,
                            )
                        }
                    }
                }
            }
            message?.let { text ->
                item {
                    Text(
                        text = text,
                        modifier = Modifier.padding(horizontal = 16.dp),
                        style = ui.feice.mochi.theme.MochiTheme.textStyles.footnote,
                        color = ui.feice.mochi.theme.MochiTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    selectedCard?.let { card ->
        MochiDialog(
            visible = true,
            onDismissRequest = { selectedCard = null },
            title = CardStrings(card.manifest, listOf("zh-CN", "en")).name.ifBlank { card.manifest.name },
            message = CardStrings(card.manifest, listOf("zh-CN", "en")).description + "\n" +
                stringResource(R.string.explore_market_uninstall_message, card.manifest.name, card.manifest.version),
            actions = persistentListOf(
                MochiDialogAction(label = stringResource(R.string.explore_market_cancel), role = MochiDialogActionRole.Cancel),
                MochiDialogAction(
                    label = stringResource(R.string.explore_market_uninstall),
                    role = MochiDialogActionRole.Destructive,
                    onClick = { selectedCard = null; vm.uninstallCard(card.manifest.name) },
                ),
            ),
        )
    }
}

@Composable
private fun ExtensionEditButton(
    label: String,
    onClick: () -> Unit,
) {
    MochiIconButton(
        onClick = onClick,
        modifier = Modifier.size(36.dp),
    ) {
        Icon(edit, contentDescription = label)
    }
}
