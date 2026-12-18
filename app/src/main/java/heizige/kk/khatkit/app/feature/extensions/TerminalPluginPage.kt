package heizige.kk.khatkit.app.feature.extensions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.feature.workspace.WorkspaceViewModel
import heizige.kk.khatkit.workspace.WorkspaceShellStatus
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold

/** Reuse workspace PTYs instead of opening an unrelated Android /system/bin/sh. */
@Composable
fun TerminalPluginPage(
    vm: WorkspaceViewModel = hiltViewModel(),
    title: String = stringResource(R.string.extensions_terminal),
    readyScreen: (String) -> Screen = { Screen.WorkspaceTerminal(it) },
) {
    val nav = LocalNavController.current
    val workspaces by vm.workspaces.collectAsStateWithLifecycle()
    val header = stringResource(R.string.workspace_page_title)
    MochiLazyCompactTitleScaffold(
        title = title,
        navigationIcon = { MochiBackButton(onClick = { nav.popBackStack() }) },
    ) {
        if (workspaces.isNotEmpty()) {
            mochiListSection(key = "terminals", header = header) {
                rows(workspaces, key = { it.id }) { workspace ->
                    val ready = workspace.shellStatus == WorkspaceShellStatus.READY.name
                    MochiListRow(
                        title = workspace.name,
                        subtitle = stringResource(when {
                            !ready -> R.string.workspace_terminal_not_installed
                            workspace.shellCompatibilityMode -> R.string.workspace_detail_compatibility_mode
                            else -> R.string.extensions_terminal_description
                        }),
                        leading = { MochiLucideIcon(if (ready) "terminal" else "folder") },
                        chevron = true,
                        onClick = {
                            nav.navigate(if (ready) readyScreen(workspace.id) else Screen.WorkspaceDetail(workspace.id))
                        },
                    )
                }
            }
        }
        item(key = "manage") {
            MochiListSection(footer = stringResource(R.string.terminal_workspace_hint)) {
                MochiListRow(
                    title = stringResource(R.string.workspace_page_create),
                    leading = { MochiLucideIcon("plus") },
                    chevron = true,
                    onClick = { nav.navigate(Screen.Workspaces) },
                )
            }
        }
    }
}
