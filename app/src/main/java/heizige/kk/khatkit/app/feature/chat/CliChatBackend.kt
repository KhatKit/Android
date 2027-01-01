package heizige.kk.khatkit.app.feature.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.CliChatTarget
import heizige.kk.khatkit.app.LocalKkNavController
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.feature.chat.hooks.ChatInputState
import heizige.kk.khatkit.app.feature.orca.OrcaHistoryViewModel
import heizige.kk.khatkit.app.feature.orca.data.OrcaCli
import heizige.kk.khatkit.app.feature.orca.data.resumeArguments
import heizige.kk.khatkit.app.feature.orca.data.supportsCards
import heizige.kk.khatkit.app.feature.orca.helper.CliModel
import heizige.kk.khatkit.app.feature.orca.helper.CliWriters
import heizige.kk.khatkit.app.feature.orca.helper.cliModels
import heizige.kk.khatkit.app.feature.orca.helper.matchesCli
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceTerminalReadiness
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceTerminalTab
import heizige.kk.khatkit.app.feature.workspace.helper.TerminalChatSession
import heizige.kk.khatkit.app.feature.workspace.helper.TerminalChatState
import heizige.kk.khatkit.app.feature.workspace.helper.TerminalTranscript
import heizige.kk.khatkit.workspace.WorkspaceShellStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.uuid.Uuid

internal fun WorkspaceTerminalTab.cliChatRoute(workspaceId: String): Screen.Chat? {
    val live = chat ?: return null
    return Screen.Chat(
        id = live.conversationId.toString(),
        cli = CliChatTarget(workspaceId, agent ?: return null, live.sessionId.value),
    )
}

/** A transport for ChatPage, not a second conversation screen or a database-backed role. */
internal class CliChatBackend(
    val agent: String,
    val workspace: String,
    val state: TerminalChatState,
    val workspaceId: String = "",
    val sessionId: String? = null,
    val session: TerminalChatSession? = null,
    val structured: heizige.kk.khatkit.app.feature.orca.helper.CliChatSession? = null,
    val notice: Int? = null,
    val resume: (() -> Unit)? = null,
    val terminal: (() -> Unit)? = null,
    val handoff: (() -> Unit)? = null,
    val selected: () -> Boolean = { false },
    val loadModels: suspend (OrcaCli) -> List<CliModel> = { emptyList() },
) {
    val canCompose get() = (session != null || structured != null) && notice == null && !state.needsTerminal

    val inputNotice get() = notice ?: when {
        state.interrupted -> R.string.agent_page_check_input
        state.needsTerminal -> R.string.agent_page_terminal_required
        state.controlFailed -> R.string.agent_control_failed
        state.busy -> null
        state.pendingInput -> R.string.agent_page_pending_input
        !state.ready -> R.string.agent_page_wait_prompt
        state.invalidInput -> R.string.agent_page_input_limit
        else -> null
    }
}

@Composable
internal fun rememberCliBackend(id: Uuid, original: CliChatTarget, vm: OrcaHistoryViewModel, nodeId: Uuid?): CliChatBackend {
    val nav = LocalNavController.current
    val controller = LocalKkNavController.current
    val route = Screen.Chat(id.toString(), nodeId = nodeId?.toString(), cli = original)
    val managed by vm.live.sessions.collectAsStateWithLifecycle()
    val target = remember(id, original, managed[id]) { original.copy(sessionId = original.sessionId ?:
        vm.live.boundSession(original.workspaceId, original.agent, id)) }
    val foreground = controller?.current == route
    val spaces by vm.spaces.collectAsStateWithLifecycle()
    val space = spaces?.find { it.id == target.workspaceId }
    val delivery = androidx.compose.runtime.rememberCoroutineScope()
    var transferFailed by remember(id) { mutableStateOf(false) }
    if (transferFailed) {
        ui.feice.mochi.basic.MochiDialog(visible = true, title = androidx.compose.ui.res.stringResource(R.string.agent_transfer_failed),
            onDismissRequest = { transferFailed = false },
            actions = kotlinx.collections.immutable.persistentListOf(ui.feice.mochi.basic.MochiDialogAction(
                androidx.compose.ui.res.stringResource(R.string.confirm)) { transferFailed = false }))
    }
    val catalog by vm.adapters.releases.collectAsStateWithLifecycle()
    LaunchedEffect(target.workspaceId) {
        if (catalog == null) try { vm.adapters.refresh() }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { /* Archives remain readable offline. */ }
    }
    val structured = managed.values.firstOrNull {
        it.workspace == target.workspaceId && it.agent == target.agent &&
            (it.id == id || target.sessionId != null && it.state.value.session == target.sessionId)
    }
    if (structured != null && space != null) {
        val state by structured.state.collectAsStateWithLifecycle()
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        return CliChatBackend(target.agent, space.name, state.chat, target.workspaceId, structured = structured,
            sessionId = state.session ?: target.sessionId,
            selected = { controller?.current == route && !structured.state.value.exited },
            handoff = if (state.chat.canControl && state.session != null && state.queued.isEmpty() &&
                "profile" in structured.release.manifest.capabilities) ({
                delivery.launch {
                    if (controller?.current != route) return@launch
                    val success = try { vm.terminals.handoff(structured, space.shellCompatibilityMode) }
                    catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (_: Exception) { false }
                    if (controller.current == route) {
                        if (success) nav.navigate(Screen.WorkspaceTerminal(space.id)) else transferFailed = true
                    }
                }
            }) else null,
            notice = if (state.exited) R.string.agent_cli_disconnected else null,
            terminal = if (state.exited) ({
                scope.launch {
                    val release = structured.release
                    val parser = if (!structured.ptyFallback) null else try {
                        if (vm.workspaces.matchesCli(space.id, release.manifest)) vm.adapters.load(release) else null
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) { null }
                    if (controller?.current != route || vm.live.sessions.value[structured.id] !== structured ||
                        vm.adapters.isRevoked(release)) return@launch
                    vm.terminals.startAgent(space.root, space.shellCompatibilityMode, target.agent,
                        parser, release.takeIf { parser != null }) ?: return@launch
                    vm.live.close(structured)
                    nav.navigate(Screen.WorkspaceTerminal(space.id))
                }
            }) else null)
    }
    val sessions by vm.terminals.allSessions.collectAsStateWithLifecycle()
    val tabs = sessions[space?.root]
    val tool = OrcaCli.entries.find { it.executable == target.agent }
    val tab = tabs?.tabs?.find { it.chat?.conversationId == id && it.agent == target.agent }
        ?: target.sessionId?.let { sessionId ->
            tabs?.tabs?.firstOrNull { !it.finished && it.agent == target.agent && it.chat?.sessionId?.value == sessionId }
        }
    val live = tab?.chat
    var opening by remember(id) { mutableStateOf(false) }
    var failed by remember(id) { mutableStateOf(false) }
    val empty = remember(id) { Conversation.ofId(id) }
    // An archived route reads only its exact CLI record. Starting a process requires a user tap.
    val saved by produceState<Conversation?>(null, id, space?.root, live) {
        if (space == null || tool == null || target.sessionId == null || live != null) return@produceState
        val local = vm.live.archive.load(space.id, target.agent, target.sessionId)
        if (local != null) {
            value = empty.copy(title = local.first.title, messageNodes = local.second)
            return@produceState
        }
        val entry = vm.history.read(space.root, tool, sessionId = target.sessionId, limit = 1).singleOrNull()
        value = if (entry == null) empty else empty.copy(
            title = entry.title,
            messageNodes = TerminalTranscript().history(entry.turns),
        )
    }
    LaunchedEffect(opening, tab?.id, tabs?.readiness) {
        if (!opening) return@LaunchedEffect
        if (live != null) opening = false else {
            if (tabs?.readiness != WorkspaceTerminalReadiness.Failed &&
                tabs?.readiness != WorkspaceTerminalReadiness.PluginMissing) delay(15_000)
            opening = false
            failed = true
        }
    }
    if (live == null || space == null) {
        val history = target.sessionId != null
        val release = catalog?.find { it.manifest.id == target.agent &&
            "resume" in it.manifest.capabilities && it.manifest.transport.primary == "stdio" }
        val available = space != null && space.shellStatus == WorkspaceShellStatus.READY.name &&
            tool != null && release != null && !saved?.messageNodes.isNullOrEmpty()
        val notice = when {
            spaces == null || opening || tabs?.isCreating == true -> R.string.workspace_terminal_loading
            space == null || tool == null -> R.string.agent_history_missing
            !history && tabs?.readiness == WorkspaceTerminalReadiness.PluginMissing -> R.string.terminal_install_required
            failed || tabs?.readiness == WorkspaceTerminalReadiness.Failed && !history -> R.string.workspace_terminal_launch_failed
            !history -> R.string.workspace_terminal_exited
            saved == null -> R.string.agent_history_loading
            saved?.messageNodes.isNullOrEmpty() -> R.string.agent_history_missing
            available -> R.string.agent_page_resume
            else -> R.string.agent_history_read_only
        }
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        var authorize by remember(id) { mutableStateOf(false) }
        val restart: ((heizige.kk.khatkit.app.feature.orca.helper.CliCardGrant?) -> Unit)? =
            if (!available || opening || target.sessionId == null) null else ({ grant ->
            if (controller?.current == route && !opening) {
                failed = false
                opening = true
                scope.launch {
                    val entry = vm.history.read(space.root, tool, sessionId = target.sessionId, limit = 1).singleOrNull()
                    if (controller.current == route && entry?.resumeArguments() != null &&
                        !vm.live.writers.reserved(CliWriters.Key(space.root, target.agent, entry.id)) &&
                        release in vm.adapters.releases.value.orEmpty()) {
                        vm.live.start(space.id, space.root, release, id, entry, grant)
                        opening = false
                    } else {
                        opening = false
                        failed = true
                    }
                }
            }
        })
        val cards = release?.manifest?.supportsCards == true
        if (authorize && cards && restart != null && space != null) {
            heizige.kk.khatkit.app.feature.orca.CliCardAccess(vm.live, space.name, target.agent,
                dismiss = { authorize = false }) { grant ->
                authorize = false
                restart(grant)
            }
        }
        val resume: (() -> Unit)? = restart?.let { action -> { if (cards) authorize = true else action(null) } }
        return CliChatBackend(target.agent, space?.name.orEmpty(), TerminalChatState(conversation = saved ?: empty),
            workspaceId = target.workspaceId, sessionId = target.sessionId, notice = notice, resume = resume)
    }
    val state by live.state.collectAsStateWithLifecycle()
    LaunchedEffect(foreground, live, tab.finished) {
        if (!foreground) return@LaunchedEffect
        vm.terminals.selectTab(space.root, tab.id)
        if (!tab.finished) tab.session.updateSize(104, 32)
        live.refresh()
    }
    return CliChatBackend(
        agent = target.agent, workspace = space.name, state = state, workspaceId = target.workspaceId, session = live,
        sessionId = live.sessionId.collectAsStateWithLifecycle().value ?: target.sessionId,
        notice = if (tab.finished) R.string.workspace_terminal_exited else null,
        terminal = {
            if (controller?.current == route) {
                vm.terminals.selectTab(space.root, tab.id)
                nav.navigate(Screen.WorkspaceTerminal(space.id))
            }
        },
        selected = { controller?.current == route && vm.terminals.isChatSelected(space.root, tab.id) },
        loadModels = { vm.workspaces.cliModels(space.id, it, tab.release, vm.adapters) },
    )
}

@Composable
internal fun rememberCliEditor(backend: CliChatBackend): ChatInputState {
    backend.structured?.let { return it.editor }
    val live = backend.session
    val editor = live?.editor ?: remember { ChatInputState() }
    LaunchedEffect(live) {
        if (live != null) snapshotFlow { editor.textContent.text.toString() }.collect {
            if (it != live.state.value.draft) live.edit(it)
        }
    }
    DisposableEffect(live) {
        onDispose {
            val text = editor.textContent.text.toString()
            if (live != null && text != live.state.value.draft && !live.state.value.sending) live.edit(text)
        }
    }
    return editor
}
