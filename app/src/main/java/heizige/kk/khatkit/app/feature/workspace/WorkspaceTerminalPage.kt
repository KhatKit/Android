package heizige.kk.khatkit.app.feature.workspace

import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.LocalKkNavController
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.feature.chat.cliChatRoute
import heizige.kk.khatkit.app.feature.workspace.data.*
import heizige.kk.khatkit.terminal.api.TerminalDisplay
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.flowOf
import ui.feice.mochi.basic.*
import ui.feice.mochi.effect.content.MochiCounterText
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiTitleBar
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkspaceTerminalPage(id: String) {
    val vm = hiltViewModel<WorkspaceDetailViewModel, WorkspaceDetailViewModel.Factory>(
        key = "workspace-$id", creationCallback = { it.create(id) },
    )
    val detail by vm.state.collectAsStateWithLifecycle()
    val manager = rememberAppEntryPoint().workspaceTerminalSessionManager()
    val root = detail.workspace?.root
    val compatibility = detail.workspace?.shellCompatibilityMode ?: false
    val flow = remember(root, manager) {
        root?.let(manager::observeWorkspace) ?: flowOf(WorkspaceTerminalTabsState())
    }
    val state by flow.collectAsStateWithLifecycle(initialValue = WorkspaceTerminalTabsState())
    val tab = state.tabs.find { it.id == state.selectedTabId } ?: state.tabs.firstOrNull()
    var closing by remember(root) { mutableStateOf<Long?>(null) }
    var menu by remember(root) { mutableStateOf(false) }
    var sessions by remember(root) { mutableStateOf(false) }
    val nav = LocalNavController.current
    val controller = LocalKkNavController.current
    LifecycleResumeEffect(root, compatibility) {
        root?.let { manager.ensureSession(it, compatibility) }
        onPauseOrDispose { }
    }
    fun openChat() {
        val route = tab?.cliChatRoute(id) ?: return
        val previous = controller?.backStack?.dropLast(1)?.lastOrNull() as? Screen.Chat
        if (previous?.cli?.workspaceId == id && previous.cli.agent == route.cli?.agent &&
            (previous.id == route.id || previous.cli.sessionId != null && previous.cli.sessionId == route.cli?.sessionId)
        ) nav.popBackStack() else nav.navigate(route)
    }
    val newTab = stringResource(R.string.workspace_terminal_new_tab)
    val canCreate = root != null && !state.isCreating
    val missing = state.readiness == WorkspaceTerminalReadiness.PluginMissing
    fun create() {
        if (missing) nav.navigate(Screen.Extensions)
        else root?.let { manager.createTab(it, compatibility) }
    }
    Column(
        Modifier.fillMaxSize().background(MochiDefaults.groupedBackground())
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            // Avoid resizing the PTY on every frame of the IME animation.
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom).union(WindowInsets.imeAnimationTarget)),
    ) {
        MochiTitleBar(
            title = tab?.title ?: stringResource(R.string.workspace_terminal_title),
            subtitle = detail.workspace?.name,
            backgroundProgress = { 0f },
            navigationIcon = { MochiBackButton(onClick = { nav.popBackStack() }) },
            actions = {
                MochiBarGroup(navId = "cli-actions") {
                    val actions = persistentListOf(
                        MochiItem(newTab, enabled = canCreate, onClick = ::create),
                    ).let { items ->
                        if (tab?.chat == null) items else items.add(
                            MochiItem(stringResource(R.string.agent_page_chat_with, tab.agent.orEmpty()), onClick = ::openChat)
                        )
                    }.let { items ->
                        if (tab == null) items else items.add(
                            MochiItem(stringResource(R.string.workspace_terminal_close_tab, tab.number),
                                destructive = true, onClick = { closing = tab.id })
                        )
                    }
                    MochiBarGroupDropdownItem(
                        expanded = menu, onExpandedChange = { menu = it }, items = actions,
                        onItemClick = {}, navId = "more", contentKey = "ellipsis",
                    ) { MochiLucideIcon("ellipsis", contentDescription = stringResource(R.string.more_options)) }
                    val label = stringResource(R.string.terminal_sessions)
                    val tabs = state.tabs.map { other ->
                        MochiItem(other.title ?: stringResource(R.string.workspace_terminal_tab, other.number),
                            onClick = { root?.let { manager.selectTab(it, other.id) } })
                    } + MochiItem(newTab, enabled = canCreate, onClick = ::create)
                    MochiBarGroupDropdownItem(
                        expanded = sessions, onExpandedChange = { sessions = it },
                        items = tabs.toImmutableList(), onItemClick = {},
                        modifier = Modifier.semantics { contentDescription = label },
                        navId = "sessions", contentKey = "tabs",
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            MochiLucideIcon("square")
                            MochiCounterText(text = state.tabs.size.toString(), direction = 0,
                                style = MochiTheme.textStyles.labelSmall)
                        }
                    }
                }
            },
        )
        if (tab != null) {
            key(tab.id) { TerminalContent(tab) }
        } else {
            Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                MochiEmptyState(title = stringResource(when {
                    root == null || state.isCreating || state.readiness == WorkspaceTerminalReadiness.Loading ->
                        R.string.workspace_terminal_loading
                    missing -> R.string.terminal_install_required
                    state.readiness == WorkspaceTerminalReadiness.NotInstalled -> R.string.workspace_terminal_not_installed
                    state.readiness == WorkspaceTerminalReadiness.Failed -> R.string.workspace_terminal_launch_failed
                    else -> R.string.workspace_terminal_no_tabs
                }))
                if (canCreate && state.readiness != WorkspaceTerminalReadiness.Loading) {
                    val setup = state.readiness == WorkspaceTerminalReadiness.NotInstalled
                    MochiButton(onClick = { if (setup) nav.navigate(Screen.WorkspaceDetail(id)) else create() }) {
                        Text(when {
                            missing -> stringResource(R.string.setting_page_extensions)
                            setup -> stringResource(R.string.workspace_page_title)
                            else -> newTab
                        })
                    }
                }
            }
        }
    }
    val target = state.tabs.find { it.id == closing }
    MochiDialog(
        visible = target != null,
        title = stringResource(R.string.workspace_terminal_close_confirm_title, target?.number ?: 0),
        message = stringResource(R.string.workspace_terminal_close_confirm_message),
        onDismissRequest = { closing = null },
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.common_cancel), role = MochiDialogActionRole.Cancel),
            MochiDialogAction(stringResource(R.string.workspace_terminal_close), role = MochiDialogActionRole.Destructive) {
                if (target != null && root != null) manager.closeTab(root, target.id)
                closing = null
            },
        ),
    )
}

@Composable
private fun TerminalContent(tab: WorkspaceTerminalTab) {
    val context = LocalContext.current
    val fontSize = MochiTheme.textStyles.bodySmall.fontSize
    val pixels = with(LocalDensity.current) { fontSize.roundToPx() }
    val colors = MochiTheme.colorScheme
    val foreground = colors.onSurface.toArgb()
    val background = colors.surfaceContainerHigh.toArgb()
    val cursor = colors.primary.toArgb()
    val session = tab.session
    var display by remember { mutableStateOf<TerminalDisplay?>(null) }
    DisposableEffect(session) {
        onDispose {
            display?.let {
                it.keyboard(false)
                session.detach(it.view)
            }
        }
    }
    TerminalControls(tab, display) { modifier ->
        AndroidView(
            modifier = modifier,
            factory = {
                com.termux.view.R.drawable.bind(context)
                val font = ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
                session.attach(it, font, pixels).also { display = it }.view
            },
            update = {
                display?.resizeText(pixels)
                display?.colors(foreground, background, cursor)
            },
        )
    }
}
