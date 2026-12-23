package heizige.kk.khatkit.app.feature.orca

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.feature.orca.data.CliFailure
import heizige.kk.khatkit.app.feature.orca.data.CliInventory
import heizige.kk.khatkit.app.feature.orca.data.OrcaCli
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceTerminalReadiness
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceTerminalTabsState
import heizige.kk.khatkit.app.feature.workspace.toShellStatusLabel
import heizige.kk.khatkit.workspace.WorkspaceShellStatus
import heizige.kk.khatkit.workspace.isAgentExecutable
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiDropdown
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListLeadingStyle
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection

@Composable
internal fun OrcaCliPanel(
    spaces: List<WorkspaceEntity>,
    space: WorkspaceEntity?,
    inventory: CliInventory?,
    tabs: WorkspaceTerminalTabsState?,
    vm: OrcaViewModel,
    onSelect: (String) -> Unit,
) {
    val nav = LocalNavController.current
    if (space == null) {
        MochiListSection {
            MochiListRow(
                title = stringResource(R.string.workspace_page_create), chevron = true,
                onClick = { nav.navigate(Screen.Workspaces) },
            )
        }
        return
    }
    val ready = space.shellStatus == WorkspaceShellStatus.READY.name
    var expanded by remember { mutableStateOf(false) }
    var custom by rememberSaveable(space.id) { mutableStateOf("") }
    var editing by rememberSaveable(space.id) { mutableStateOf(false) }
    var confirm by remember(space.id) { mutableStateOf<OrcaCli?>(null) }
    val terminal = Screen.WorkspaceTerminal(space.id)
    fun launch(executable: String, asChat: Boolean = false) {
        vm.terminals.startAgent(space.root, space.shellCompatibilityMode, executable, asChat)
        nav.navigate(terminal)
    }
    val status = inventory ?: CliInventory(scanning = true)
    val failure = status.failure?.let { stringResource(it.message()) }
    val refresh = stringResource(R.string.orca_page_scan)
    val manage = stringResource(R.string.workspace_page_title)
    MochiListSection(
        footer = when {
            !ready -> null
            tabs?.readiness == WorkspaceTerminalReadiness.Failed -> stringResource(R.string.workspace_terminal_launch_failed)
            else -> stringResource(R.string.orca_page_cli_notice)
        },
    ) {
        MochiListRow(
            title = space.name, subtitle = if (ready) null else space.shellStatus.toShellStatusLabel(),
            onClick = { expanded = true },
            leading = { MochiLucideIcon("folder") },
            trailing = {
                MochiDropdown(
                    expanded = expanded, onExpandedChange = { expanded = it },
                    items = (spaces.map { MochiItem(label = it.name) } + MochiItem(label = manage)).toImmutableList(),
                    selectedIndex = spaces.indexOf(space),
                    onItemClick = { index ->
                        expanded = false
                        val target = spaces.getOrNull(index)
                        if (target == null) nav.navigate(Screen.Workspaces) else onSelect(target.id)
                    },
                    buttonMinHeight = 44.dp, buttonMinWidth = 44.dp,
                    modifier = Modifier.semantics { contentDescription = manage },
                ) { MochiLucideIcon("chevron-down") }
            },
        )
        if (!ready) {
            MochiListRow(
                title = stringResource(when (space.shellStatus) {
                    WorkspaceShellStatus.BROKEN.name -> R.string.workspace_detail_reinstall_rootfs
                    WorkspaceShellStatus.INSTALLING.name -> R.string.workspace_detail_installing
                    else -> R.string.workspace_detail_install_rootfs
                }),
                chevron = true, onClick = { nav.navigate(Screen.WorkspaceDetail(space.id)) },
            )
        } else {
            MochiListRow(
                title = stringResource(R.string.workspace_terminal_title),
                leading = { MochiLucideIcon("terminal") },
                onClick = {
                    tabs?.selectedTabId?.let { vm.terminals.selectTab(space.root, it, asChat = false) }
                    nav.navigate(terminal)
                },
                trailing = {
                    MochiIconButton(
                        onClick = { vm.cli.refresh(space.id) }, enabled = !status.busy, size = 44.dp,
                        modifier = Modifier.semantics { contentDescription = refresh },
                    ) { MochiLucideIcon("refresh-cw") }
                },
            )
            if (status.programs == null) {
                MochiListRow(
                    title = failure ?: stringResource(R.string.orca_page_scanning), loading = status.scanning,
                    value = if (failure != null) refresh else null,
                    enabled = !status.busy, onClick = { vm.cli.refresh(space.id) },
                )
            } else for (cli in OrcaCli.entries) {
                val program = status.programs[cli]
                val running = tabs?.tabs?.lastOrNull { it.agent == cli.executable && !it.finished }
                val installing = status.installing == cli
                val failed = status.failedInstall == cli
                val available = program != null && !program.versionFailed
                val chat = stringResource(R.string.orca_page_chat_with, cli.executable)
                val newSession = stringResource(R.string.orca_page_new_session, cli.executable)
                MochiListRow(
                    title = cli.executable,
                    subtitle = when {
                        installing -> stringResource(R.string.orca_page_installing)
                        failed -> failure
                        program?.versionFailed == true -> stringResource(R.string.orca_page_bad_version)
                        else -> program?.version
                    },
                    value = when {
                        running != null -> stringResource(R.string.orca_page_resume)
                        installing -> null
                        available -> stringResource(R.string.orca_page_start)
                        else -> stringResource(R.string.common_install)
                    },
                    leading = {
                        if (available || running != null) {
                            MochiIconButton(
                                onClick = {
                                    if (running == null) launch(cli.executable, asChat = true)
                                    else {
                                        vm.terminals.selectTab(space.root, running.id, asChat = true)
                                        nav.navigate(terminal)
                                    }
                                },
                                enabled = running != null || tabs?.isCreating != true,
                                modifier = Modifier.semantics { contentDescription = chat }, size = 44.dp,
                            ) { MochiLucideIcon("message-circle") }
                        } else MochiLucideIcon("download")
                    },
                    leadingStyle = MochiListLeadingStyle.Tile,
                    leadingSize = 44.dp,
                    loading = installing,
                    enabled = when {
                        running != null -> true
                        available -> tabs?.isCreating != true
                        else -> status.installing == null
                    },
                    onClick = {
                        when {
                            running != null -> {
                                vm.terminals.selectTab(space.root, running.id, asChat = false)
                                nav.navigate(terminal)
                            }
                            available -> launch(cli.executable)
                            else -> confirm = cli
                        }
                    },
                    trailing = if (program != null && (running != null || !available)) ({
                        MochiIconButton(
                            onClick = { launch(cli.executable) }, size = 44.dp, enabled = tabs?.isCreating != true,
                            modifier = Modifier.semantics { contentDescription = newSession },
                        ) { MochiLucideIcon("plus") }
                    }) else null,
                )
            }
            MochiListRow(
                title = stringResource(R.string.orca_page_custom_cli), chevron = true,
                enabled = tabs?.isCreating != true, onClick = { editing = true },
            )
        }
    }
    if (!ready) return
    val target = confirm
    MochiDialog(
        visible = target != null,
        title = stringResource(R.string.orca_page_install_title, target?.executable.orEmpty()),
        message = stringResource(
            if (target == OrcaCli.Aider) R.string.orca_page_install_python else R.string.orca_page_install_node,
            space.name, target?.packageName.orEmpty(),
        ),
        onDismissRequest = { confirm = null },
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.common_cancel), role = MochiDialogActionRole.Cancel),
            MochiDialogAction(stringResource(R.string.common_install), role = MochiDialogActionRole.Primary) {
                confirm = null
                if (target != null) vm.cli.refresh(space.id, install = target)
            },
        ),
    )
    MochiDialog(
        visible = editing,
        title = stringResource(R.string.orca_page_custom_cli),
        onDismissRequest = { editing = false },
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.common_cancel), role = MochiDialogActionRole.Cancel),
            MochiDialogAction(
                label = stringResource(R.string.orca_page_start), role = MochiDialogActionRole.Primary,
                enabled = isAgentExecutable(custom.trim()) && tabs?.isCreating != true,
                onClick = { editing = false; launch(custom.trim()) },
            ),
        ),
    ) {
        MochiTextField(
            value = custom, onValueChange = { custom = it }, modifier = Modifier.fillMaxWidth(),
            placeholder = stringResource(R.string.orca_page_executable), singleLine = true,
        )
    }
}

private fun CliFailure.message() = when (this) {
    CliFailure.Busy -> R.string.orca_page_busy
    CliFailure.Probe -> R.string.orca_page_probe_failed
    CliFailure.Dependencies -> R.string.orca_page_dependencies_failed
    CliFailure.AptIndex -> R.string.orca_page_apt_index_failed
    CliFailure.AptFetch -> R.string.orca_page_apt_fetch_failed
    CliFailure.AptInstall -> R.string.orca_page_apt_install_failed
    CliFailure.Dns -> R.string.orca_page_dns_failed
    CliFailure.Storage -> R.string.orca_page_storage_failed
    CliFailure.Signature -> R.string.orca_page_signature_failed
    CliFailure.Download -> R.string.orca_page_download_failed
    CliFailure.Timeout -> R.string.orca_page_timeout
    CliFailure.Verification -> R.string.orca_page_verify_failed
}
