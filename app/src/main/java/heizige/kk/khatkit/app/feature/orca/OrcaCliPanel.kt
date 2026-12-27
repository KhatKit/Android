package heizige.kk.khatkit.app.feature.orca

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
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
import heizige.kk.khatkit.app.CliChatTarget
import heizige.kk.khatkit.app.feature.chat.cliChatRoute
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.feature.orca.data.CliFailure
import heizige.kk.khatkit.app.feature.orca.data.CliRelease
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
    var confirm by remember(space.id) { mutableStateOf<CliRelease?>(null) }
    var stopping by remember(space.id) { mutableStateOf<heizige.kk.khatkit.app.feature.orca.helper.CliChatSession?>(null) }
    val scope = rememberCoroutineScope()
    val releases by vm.installer.adapters.releases.collectAsStateWithLifecycle()
    val jobs by vm.installer.jobs.collectAsStateWithLifecycle()
    val prepared by vm.installer.ready.collectAsStateWithLifecycle()
    val active by vm.live.sessions.collectAsStateWithLifecycle()
    val job = jobs[space.id]
    LaunchedEffect(space.id, ready, releases) {
        if (ready) vm.installer.restore(space.id, releases.orEmpty())
    }
    var catalogFailed by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) {
        catalogFailed = false
        try { vm.installer.adapters.refresh() }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { catalogFailed = true }
    }
    val terminal = Screen.WorkspaceTerminal(space.id)
    fun launch(executable: String) {
        vm.terminals.startAgent(space.root, space.shellCompatibilityMode, executable) ?: return
        nav.navigate(terminal)
    }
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
                    nav.navigate(terminal)
                },
                trailing = {
                    MochiIconButton(
                        onClick = { reload++ }, enabled = job?.running != true, size = 44.dp,
                        modifier = Modifier.semantics { contentDescription = refresh },
                    ) { MochiLucideIcon("refresh-cw") }
                },
            )
        }
        if (catalogFailed || releases?.isEmpty() == true) {
            MochiListRow(title = stringResource(R.string.orca_cli_catalog_error), onClick = { reload++ })
        } else if (releases == null) {
            MochiListRow(title = stringResource(R.string.orca_page_scanning), loading = true)
        } else if (ready || space.shellStatus == WorkspaceShellStatus.DISABLED.name || job?.running == true) {
            for (release in releases.orEmpty()) {
                val cli = release.manifest
                val running = active.values.find { it.workspace == space.id && it.agent == cli.id }
                val pty = tabs?.runningAgent(cli.id)?.takeIf { it.chat != null }
                val installing = job?.release == release && job.running
                val failure = job?.takeIf { it.release == release }?.failure
                val available = ready && (space.id to release.sha256) in prepared
                val stop = stringResource(R.string.stop)
                MochiListRow(
                    title = cli.executable,
                    subtitle = when {
                        installing -> stringResource(R.string.orca_page_installing)
                        failure == CliFailure.Verification -> stringResource(R.string.orca_cli_version, cli.install.version)
                        failure != null -> stringResource(failure.message())
                        else -> cli.install.version
                    },
                    value = when {
                        running != null || pty != null -> stringResource(R.string.orca_page_resume)
                        installing -> null
                        available -> stringResource(R.string.orca_page_start)
                        else -> stringResource(R.string.common_install)
                    },
                    leading = { MochiLucideIcon(if (available) "message-circle" else "download") },
                    leadingStyle = MochiListLeadingStyle.Tile,
                    leadingSize = 44.dp,
                    loading = installing,
                    enabled = job?.running != true && tabs?.isCreating != true,
                    onClick = {
                        when {
                            running != null -> nav.navigate(Screen.Chat(running.id.toString(), cli = CliChatTarget(space.id, cli.id)))
                            pty != null -> pty.cliChatRoute(space.id)?.let { nav.navigate(it) }
                            !available -> confirm = release
                            cli.transport.primary == "stdio" -> {
                                val session = vm.live.start(space.id, space.root, release)
                                nav.navigate(Screen.Chat(session.id.toString(), cli = CliChatTarget(space.id, cli.id)))
                            }
                            else -> scope.launch {
                                val wasm = try { vm.installer.preparePty(space.id, release) ?: return@launch }
                                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                catch (_: Exception) { catalogFailed = true; return@launch }
                                val id = vm.terminals.startAgent(space.root, space.shellCompatibilityMode, cli.id,
                                    wasm, release)
                                if (id != null) nav.navigate(Screen.Chat(id.toString(), cli = CliChatTarget(space.id, cli.id)))
                            }
                        }
                    },
                    trailing = if (running != null) ({
                        MochiIconButton(onClick = { stopping = running }, size = 44.dp,
                            modifier = Modifier.semantics { contentDescription = stop }) { MochiLucideIcon("x") }
                    }) else if (available) ({
                        MochiIconButton(
                            onClick = { if (pty == null) launch(cli.id) else {
                                vm.terminals.selectTab(space.root, pty.id)
                                nav.navigate(terminal)
                            } }, size = 44.dp, enabled = tabs?.isCreating != true,
                            modifier = Modifier.semantics { contentDescription = manage },
                        ) { MochiLucideIcon("terminal") }
                    }) else null,
                )
            }
        }
        if (ready) {
            MochiListRow(
                title = stringResource(R.string.orca_page_custom_cli), chevron = true,
                enabled = tabs?.isCreating != true, onClick = { editing = true },
            )
        }
    }
    val target = confirm
    val stopTarget = stopping
    MochiDialog(
        visible = stopTarget != null, title = stringResource(R.string.stop),
        message = stringResource(R.string.orca_cli_stop, stopTarget?.agent.orEmpty()),
        onDismissRequest = { stopping = null },
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.common_cancel), role = MochiDialogActionRole.Cancel),
            MochiDialogAction(stringResource(R.string.stop), role = MochiDialogActionRole.Primary) {
                stopping = null
                if (stopTarget != null && active[stopTarget.id] === stopTarget) vm.live.close(stopTarget)
            },
        ),
    )
    MochiDialog(
        visible = target != null,
        title = stringResource(R.string.orca_page_install_title, target?.manifest?.id.orEmpty()),
        message = stringResource(R.string.orca_cli_prepare, target?.manifest?.install?.`package`.orEmpty(), space.name),
        onDismissRequest = { confirm = null },
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.common_cancel), role = MochiDialogActionRole.Cancel),
            MochiDialogAction(stringResource(R.string.common_install), role = MochiDialogActionRole.Primary) {
                confirm = null
                if (target != null) vm.installer.install(space.id, target)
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
