package heizige.kk.khatkit.app.feature.orca

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.CliChatTarget
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.feature.chat.cliChatRoute
import heizige.kk.khatkit.app.feature.orca.data.CliFailure
import heizige.kk.khatkit.app.feature.orca.data.CliRelease
import heizige.kk.khatkit.app.feature.orca.data.OrcaCli
import heizige.kk.khatkit.app.feature.orca.data.selectedWorkspace
import heizige.kk.khatkit.app.feature.orca.data.supportsCards
import heizige.kk.khatkit.app.feature.orca.helper.CliChatSession
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceTerminalReadiness
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceTerminalTabsState
import heizige.kk.khatkit.app.feature.workspace.toShellStatusLabel
import heizige.kk.khatkit.workspace.WorkspaceShellStatus
import heizige.kk.khatkit.workspace.isAgentExecutable
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListDisclosure
import ui.feice.mochi.list.MochiListPickerRow
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.theme.MochiDefaults

@Composable
internal fun cliDisplayName(id: String): String = when (OrcaCli.entries.find { it.executable == id }) {
    OrcaCli.Codex -> stringResource(R.string.agent_cli_codex)
    OrcaCli.Claude -> stringResource(R.string.agent_cli_claude)
    OrcaCli.OpenCode -> stringResource(R.string.agent_cli_opencode)
    OrcaCli.Gemini -> stringResource(R.string.agent_cli_gemini)
    OrcaCli.Aider -> stringResource(R.string.agent_cli_aider)
    null -> id
}

@Composable
internal fun ExternalCliPicker(onDismiss: () -> Unit, vm: CliWorkspaceViewModel = hiltViewModel()) {
    val spaces by vm.spaces.collectAsStateWithLifecycle()
    val terminals by vm.terminals.allSessions.collectAsStateWithLifecycle()
    var selectedId by rememberSaveable { mutableStateOf(vm.cli.lastWorkspaceId) }
    val space = selectedWorkspace(spaces, selectedId)
    LaunchedEffect(space?.id) {
        if (space != null) {
            selectedId = space.id
            vm.cli.lastWorkspaceId = space.id
        }
    }
    val sections = cliSectionsForWorkspace(
        spaces, space, terminals[space?.root], vm,
        onSelect = { selectedId = it }, dismissPicker = onDismiss,
    )
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(MochiDefaults.SectionSpacing),
        flingBehavior = MochiScrollDefaults.flingBehavior(),
        content = sections,
    )
}

// Keep catalog refresh, launches and dialogs outside recycled list items.
@Composable
internal fun cliSectionsForWorkspace(
    spaces: List<WorkspaceEntity>,
    space: WorkspaceEntity?,
    tabs: WorkspaceTerminalTabsState?,
    vm: CliWorkspaceViewModel,
    onSelect: (String) -> Unit,
    dismissPicker: (() -> Unit)? = null,
    newProjectTab: Boolean = false,
): LazyListScope.() -> Unit {
    val nav = LocalNavController.current
    fun open(screen: Screen) {
        dismissPicker?.invoke()
        if (newProjectTab && screen is Screen.Chat) nav.clearAndNavigate(screen) else nav.navigate(screen)
    }
    if (space == null) {
        return {
            item(key = "workspace") {
                MochiListSection(header = stringResource(R.string.workspace_page_title)) {
                    MochiListRow(
                        title = stringResource(R.string.workspace_page_create), chevron = true,
                        onClick = { open(Screen.Workspaces) },
                    )
                }
            }
        }
    }
    val ready = space.shellStatus == WorkspaceShellStatus.READY.name
    var advanced by rememberSaveable { mutableStateOf(false) }
    var custom by rememberSaveable(space.id) { mutableStateOf("") }
    var editing by rememberSaveable(space.id) { mutableStateOf(false) }
    var confirm by remember(space.id) { mutableStateOf<CliRelease?>(null) }
    var stopping by remember(space.id) { mutableStateOf<CliChatSession?>(null) }
    val scope = key(space.id) { rememberCoroutineScope() }
    var preparing by remember(space.id) { mutableStateOf<String?>(null) }
    val releases by vm.installer.adapters.releases.collectAsStateWithLifecycle()
    val jobs by vm.installer.jobs.collectAsStateWithLifecycle()
    val prepared by vm.installer.ready.collectAsStateWithLifecycle()
    val active by vm.live.sessions.collectAsStateWithLifecycle()
    val job = jobs[space.id]
    LaunchedEffect(space.id, ready, releases) {
        if (ready) vm.installer.restore(space.id, releases.orEmpty())
    }
    var catalogFailed by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) {
        catalogFailed = false
        refreshing = true
        try { vm.installer.adapters.refresh() }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { catalogFailed = true }
        finally { refreshing = false }
    }
    val terminal = Screen.WorkspaceTerminal(space.id)
    fun launch(executable: String) {
        vm.terminals.startAgent(space.root, space.shellCompatibilityMode, executable) ?: return
        open(terminal)
    }
    val busy = job?.running == true || tabs?.isCreating == true || preparing != null
    var authorize by remember(space.id) { mutableStateOf<CliRelease?>(null) }
    authorize?.let { release ->
        CliCardAccess(vm.live, space.name, release.manifest.id, dismiss = { authorize = null }) { grant ->
            if (authorize == release && release in vm.installer.adapters.releases.value.orEmpty() && !busy) {
                authorize = null
                val session = vm.live.start(space.id, space.root, release, grant = grant)
                open(Screen.Chat(session.id.toString(), cli = CliChatTarget(space.id, release.manifest.id)))
            }
        }
    }
    val programs: @Composable () -> Unit = {
        if (catalogFailed || releases?.isEmpty() == true) {
            MochiListRow(title = stringResource(R.string.agent_cli_catalog_error), onClick = { reload++ })
        } else if (releases == null) {
            MochiListRow(title = stringResource(R.string.agent_page_scanning), loading = true)
        } else {
            for (release in releases.orEmpty()) {
                val cli = release.manifest
                // Explicit project "+" always allocates a new process. Other pickers still resume.
                val sessions = if (newProjectTab) emptyList() else active.values.filter {
                    it.workspace == space.id && it.agent == cli.id
                }
                val running = sessions.firstOrNull()
                val pty = if (newProjectTab) null else tabs?.runningAgent(cli.id)?.takeIf { it.chat != null }
                val installing = job?.release == release && job.running
                val failure = job?.takeIf { it.release == release }?.failure
                val available = ready && (space.id to release.sha256) in prepared
                val name = cliDisplayName(cli.id)
                @Composable
                fun sessionName(index: Int) = if (sessions.size < 2) name
                    else stringResource(R.string.chat_drawer_tab_label, name, index + 1)
                MochiListRow(
                    title = sessionName(0),
                    subtitle = when {
                        installing -> stringResource(R.string.agent_page_installing)
                        failure == CliFailure.Verification -> stringResource(R.string.agent_cli_version, cli.install.version)
                        failure != null -> stringResource(failure.message())
                        else -> cli.install.version
                    },
                    value = when {
                        running != null || pty != null -> stringResource(R.string.agent_page_resume)
                        installing || preparing == cli.id -> null
                        available -> stringResource(R.string.agent_page_start)
                        else -> stringResource(R.string.common_install)
                    },
                    loading = installing || preparing == cli.id,
                    enabled = !busy,
                    onClick = {
                        when {
                            running != null -> open(Screen.Chat(running.id.toString(), cli = CliChatTarget(space.id, cli.id)))
                            pty != null -> pty.cliChatRoute(space.id)?.let(::open)
                            !available -> confirm = release
                            cli.supportsCards -> authorize = release
                            cli.transport.primary == "stdio" -> {
                                val session = vm.live.start(space.id, space.root, release)
                                open(Screen.Chat(session.id.toString(), cli = CliChatTarget(space.id, cli.id)))
                            }
                            else -> scope.launch {
                                if (preparing != null) return@launch
                                preparing = cli.id
                                val wasm = try { vm.installer.preparePty(space.id, release) ?: return@launch }
                                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                catch (_: Exception) { catalogFailed = true; return@launch }
                                finally { preparing = null }
                                val id = vm.terminals.startAgent(space.root, space.shellCompatibilityMode, cli.id,
                                    wasm, release)
                                if (id != null) open(Screen.Chat(id.toString(), cli = CliChatTarget(space.id, cli.id)))
                            }
                        }
                    },
                    trailing = if (dismissPicker != null) null else if (running != null) ({
                        MochiIconButton(onClick = { stopping = running }, size = 44.dp, enabled = !busy) {
                            MochiLucideIcon("square", contentDescription = stringResource(R.string.agent_page_stop_cli, sessionName(0)))
                        }
                    }) else if (available) ({
                        MochiIconButton(
                            onClick = { if (pty == null) launch(cli.id) else {
                                vm.terminals.selectTab(space.root, pty.id)
                                open(terminal)
                            } }, size = 44.dp, enabled = !busy,
                        ) {
                            MochiLucideIcon("terminal", contentDescription = stringResource(R.string.agent_page_open_terminal, name))
                        }
                    }) else null,
                )
                // Closing a drawer tab doesn't stop its process. Keep every parallel session
                // reachable from the workspace, including those no longer represented by a drawer tab.
                for (index in 1 until sessions.size) {
                    val session = sessions[index]
                    val label = sessionName(index)
                    MochiListRow(
                        title = label, value = stringResource(R.string.agent_page_resume), enabled = !busy,
                        onClick = { open(Screen.Chat(session.id.toString(), cli = CliChatTarget(space.id, cli.id))) },
                        trailing = if (dismissPicker != null) null else ({
                            MochiIconButton(onClick = { stopping = session }, size = 44.dp, enabled = !busy) {
                                MochiLucideIcon("square", contentDescription = stringResource(R.string.agent_page_stop_cli, label))
                            }
                        }),
                    )
                }
            }
        }
    }
    val target = confirm
    val stopTarget = stopping
    MochiDialog(
        visible = stopTarget != null, title = stringResource(R.string.stop),
        message = stringResource(R.string.agent_cli_stop, cliDisplayName(stopTarget?.agent.orEmpty())),
        onDismissRequest = { stopping = null },
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.common_cancel), role = MochiDialogActionRole.Cancel),
            MochiDialogAction(stringResource(R.string.stop), role = MochiDialogActionRole.Destructive) {
                stopping = null
                if (stopTarget != null && active[stopTarget.id] === stopTarget) vm.live.close(stopTarget)
            },
        ),
    )
    MochiDialog(
        visible = target != null,
        title = stringResource(R.string.agent_page_install_title, cliDisplayName(target?.manifest?.id.orEmpty())),
        message = stringResource(
            R.string.agent_cli_prepare, target?.manifest?.install?.`package`.orEmpty(),
            target?.manifest?.install?.version.orEmpty(), space.name,
        ),
        onDismissRequest = { confirm = null },
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.common_cancel), role = MochiDialogActionRole.Cancel),
            MochiDialogAction(stringResource(R.string.common_install), role = MochiDialogActionRole.Primary) {
                confirm = null
                if (target != null && target in releases.orEmpty()) vm.installer.install(space.id, target)
            },
        ),
    )
    MochiDialog(
        visible = editing,
        title = stringResource(R.string.agent_page_custom_cli),
        onDismissRequest = { editing = false },
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.common_cancel), role = MochiDialogActionRole.Cancel),
            MochiDialogAction(
                label = stringResource(R.string.agent_page_start), role = MochiDialogActionRole.Primary,
                enabled = isAgentExecutable(custom.trim()) && tabs?.isCreating != true,
                onClick = { editing = false; launch(custom.trim()) },
            ),
        ),
    ) {
        MochiTextField(
            value = custom, onValueChange = { custom = it }, modifier = Modifier.fillMaxWidth(),
            placeholder = stringResource(R.string.agent_page_executable), singleLine = true,
        )
    }
    return {
        val missing = tabs?.readiness == WorkspaceTerminalReadiness.PluginMissing
        if (!newProjectTab || !ready || missing || tabs?.readiness == WorkspaceTerminalReadiness.Failed) item(key = "workspace") {
            MochiListSection(
                footer = if (tabs?.readiness == WorkspaceTerminalReadiness.Failed)
                    stringResource(R.string.workspace_terminal_launch_failed) else null,
            ) {
                if (!newProjectTab) MochiListPickerRow(
                    title = stringResource(R.string.agent_page_current_workspace),
                    options = spaces.map { it.name }.toImmutableList(),
                    selectedIndex = spaces.indexOf(space),
                    onSelect = { onSelect(spaces[it].id) },
                )
                if (!ready) {
                    MochiListRow(
                        title = stringResource(when (space.shellStatus) {
                            WorkspaceShellStatus.BROKEN.name -> R.string.workspace_detail_reinstall_rootfs
                            WorkspaceShellStatus.INSTALLING.name -> R.string.workspace_detail_installing
                            else -> R.string.workspace_detail_install_rootfs
                        }),
                        subtitle = space.shellStatus.toShellStatusLabel(),
                        chevron = true, onClick = { open(Screen.WorkspaceDetail(space.id)) },
                    )
                } else if (missing) {
                    MochiListRow(title = stringResource(R.string.terminal_install_required),
                        chevron = true, onClick = { open(Screen.Extensions) })
                } else if (dismissPicker == null) {
                    MochiListRow(
                        title = stringResource(R.string.chat_welcome_open_terminal),
                        chevron = true, onClick = { open(terminal) },
                    )
                }
                if (dismissPicker == null) {
                    MochiListRow(
                        title = stringResource(R.string.workspace_manage),
                        chevron = true, onClick = { open(Screen.Workspaces) },
                    )
                }
            }
        }
        if (ready || space.shellStatus == WorkspaceShellStatus.DISABLED.name || job?.running == true) {
            item(key = "cli") {
                MochiListSection(
                    header = if (dismissPicker == null || newProjectTab) stringResource(R.string.agent_page_external_cli) else null,
                    footer = stringResource(R.string.agent_page_cli_notice),
                ) { programs() }
            }
        }
        if (dismissPicker == null) {
            item(key = "advanced") {
                MochiListSection {
                    MochiListDisclosure(
                        title = stringResource(R.string.setting_provider_page_advanced_settings),
                        expanded = advanced, onExpandedChange = { advanced = it },
                    ) {
                        MochiListRow(
                            title = stringResource(R.string.agent_page_scan),
                            enabled = !refreshing && !busy, loading = refreshing, onClick = { reload++ },
                        )
                        if (ready) MochiListRow(
                            title = stringResource(R.string.agent_page_custom_cli),
                            subtitle = stringResource(R.string.agent_page_custom_hint),
                            enabled = !busy, onClick = { editing = true },
                        )
                    }
                }
            }
        }
    }
}

private fun CliFailure.message() = when (this) {
    CliFailure.Busy -> R.string.agent_page_busy
    CliFailure.Probe -> R.string.agent_page_probe_failed
    CliFailure.Dependencies -> R.string.agent_page_dependencies_failed
    CliFailure.AptIndex -> R.string.agent_page_apt_index_failed
    CliFailure.AptFetch -> R.string.agent_page_apt_fetch_failed
    CliFailure.AptInstall -> R.string.agent_page_apt_install_failed
    CliFailure.Dns -> R.string.agent_page_dns_failed
    CliFailure.Storage -> R.string.agent_page_storage_failed
    CliFailure.Signature -> R.string.agent_page_signature_failed
    CliFailure.Download -> R.string.agent_page_download_failed
    CliFailure.Timeout -> R.string.agent_page_timeout
    CliFailure.Verification -> R.string.agent_page_verify_failed
}
