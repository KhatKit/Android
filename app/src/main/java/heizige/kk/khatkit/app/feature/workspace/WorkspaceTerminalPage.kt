package heizige.kk.khatkit.app.feature.workspace

import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.shape.MochiRoundedRectangle
import heizige.kk.khatkit.uikit.mochi.MochiTextButton
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import heizige.kk.khatkit.uikit.mochi.KkSurface
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import heizige.kk.khatkit.app.core.ui.components.ui.AppDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Icon
import heizige.kk.khatkit.app.core.ui.icons.navigation.close
import heizige.kk.khatkit.app.core.ui.icons.utility.add
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import heizige.kk.khatkit.app.LocalKkNavController
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.feature.chat.TerminalChatPage
import heizige.kk.khatkit.app.feature.orca.helper.cliModels
import ui.feice.mochi.icons.MochiLucideIcon
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.termux.terminal.TerminalSession
import com.termux.view.TerminalView
import kotlinx.coroutines.flow.flowOf
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.nav.BackButton
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.theme.ColorMode
import heizige.kk.khatkit.app.core.ui.theme.KhatKitTheme
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import heizige.kk.khatkit.app.feature.workspace.helper.WorkspaceTerminalSessionManager
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceTerminalReadiness
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceTerminalTab
import heizige.kk.khatkit.app.feature.workspace.data.WorkspaceTerminalTabsState
import heizige.kk.khatkit.app.feature.workspace.helper.WorkspaceTerminalViewClient
import ui.feice.mochi.theme.MochiTheme

@Composable
fun WorkspaceTerminalPage(id: String) {
    val vm: WorkspaceDetailViewModel = hiltViewModel<WorkspaceDetailViewModel, WorkspaceDetailViewModel.Factory>(
        key = "workspace-$id",
        creationCallback = { it.create(id) },
    )
    val state by vm.state.collectAsStateWithLifecycle()
    val sessionManager: WorkspaceTerminalSessionManager = rememberAppEntryPoint().workspaceTerminalSessionManager()
    val root = state.workspace?.root
    val terminalStateFlow = remember(root, sessionManager) {
        root?.let(sessionManager::observeWorkspace) ?: flowOf(WorkspaceTerminalTabsState())
    }
    val terminalState by terminalStateFlow.collectAsStateWithLifecycle(
        initialValue = WorkspaceTerminalTabsState(),
    )
    var pendingCloseTabId by remember(root) { mutableStateOf<Long?>(null) }

    val shellCompatibilityMode = state.workspace?.shellCompatibilityMode ?: false
    LaunchedEffect(root, shellCompatibilityMode) {
        root?.let { sessionManager.ensureSession(it, shellCompatibilityMode) }
    }

    val keyboard = LocalSoftwareKeyboardController.current
    DisposableEffect(root) { onDispose { keyboard?.hide() } }
    val active = terminalState.tabs.find { it.id == terminalState.selectedTabId }
    if (root != null && active?.showChat == true && active.chat != null) {
        val navigator = LocalKkNavController.current
        val workspaces = rememberAppEntryPoint().workspaceRepository()
        key(active.id) {
            // No TerminalView is attached while chatting. Restore a stable, wide viewport for
            // the CLI so that its status and selected model do not wrap into neighbouring cells.
            LaunchedEffect(active.id) {
                if (!active.finished) active.session.updateSize(104, 32)
            }
            TerminalChatPage(
                chat = active.chat,
                loadModels = { cli -> workspaces.cliModels(id, cli) },
                agent = active.agent.orEmpty(),
                finished = active.finished,
                workspace = state.workspace?.name.orEmpty(),
                onTerminal = { sessionManager.selectTab(root, active.id, asChat = false) },
                stillSelected = {
                    navigator?.current == Screen.WorkspaceTerminal(id) && sessionManager.isChatSelected(root, active.id)
                },
            )
        }
        return
    }

    KhatKitTheme(colorMode = ColorMode.DARK) {
        Scaffold { innerPadding ->
            WorkspaceTerminalContent(
                root = root,
                state = terminalState,
                contentPadding = innerPadding,
                onCreateTab = { root?.let { sessionManager.createTab(it, shellCompatibilityMode) } },
                onChat = { tabId ->
                    keyboard?.hide()
                    root?.let { sessionManager.selectTab(it, tabId, asChat = true) }
                },
                onSelectTab = { tabId ->
                    root?.let { sessionManager.selectTab(it, tabId) }
                },
                onCloseTab = { tabId ->
                    pendingCloseTabId = tabId
                },
            )
        }

        val pendingCloseTab = terminalState.tabs.firstOrNull { it.id == pendingCloseTabId }
        if (pendingCloseTab != null) {
            AppDialog(
                onDismissRequest = { pendingCloseTabId = null },
                title = {
                    Text(
                        stringResource(
                            R.string.workspace_terminal_close_confirm_title,
                            pendingCloseTab.number,
                        ),
                    )
                },
                text = {
                    Text(stringResource(R.string.workspace_terminal_close_confirm_message))
                },
                confirmButton = {
                    MochiTextButton(
                        onClick = {
                            root?.let { sessionManager.closeTab(it, pendingCloseTab.id) }
                            pendingCloseTabId = null
                        },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(stringResource(R.string.workspace_terminal_close))
                    }
                },
                dismissButton = {
                    MochiTextButton(onClick = { pendingCloseTabId = null }, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(R.string.common_cancel))
                    }
                },
            )
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun WorkspaceTerminalContent(
    root: String?,
    state: WorkspaceTerminalTabsState,
    contentPadding: PaddingValues,
    onCreateTab: () -> Unit,
    onChat: (Long) -> Unit,
    onSelectTab: (Long) -> Unit,
    onCloseTab: (Long) -> Unit,
) {
    val selectedIndex = state.tabs.indexOfFirst { it.id == state.selectedTabId }
        .takeIf { it >= 0 }
        ?: 0
    val selectedTab = state.tabs.getOrNull(selectedIndex)
    val nav = LocalNavController.current
    val context = LocalContext.current
    val viewClient = remember(selectedTab?.id, context) { WorkspaceTerminalViewClient(context) }

    KkSurface(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .consumeWindowInsets(contentPadding)
            // Resize to the final IME height at animation start so the toolbar moves immediately
            // and terminal rows stay stable instead of sending a SIGWINCH for every frame.
            .windowInsetsPadding(WindowInsets.imeAnimationTarget),
        color = Color.Black,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(MochiTheme.colorScheme.surface),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BackButton(onClick = {
                    viewClient.keyboard.dismiss()
                    nav.popBackStack()
                })
                Box(modifier = Modifier.weight(1f)) {
                    if (selectedTab != null) {
                        val tabTitles = state.tabs.map { tab ->
                            tab.title ?: stringResource(R.string.workspace_terminal_tab, tab.number)
                        }
                                                SecondaryScrollableTabRow(
                            selectedTabIndex = selectedIndex,
                            modifier = Modifier.fillMaxWidth(),
                            edgePadding = 0.dp,
                            minTabWidth = 160.dp,
                            containerColor = MochiTheme.colorScheme.surface,
                        ) {
                            state.tabs.forEach { tab ->
                                val tabDescription = stringResource(
                                    R.string.workspace_terminal_tab,
                                    tab.number,
                                )
                                val tabTitle = tab.title ?: tabDescription
                                val isSelected = selectedTab.id == tab.id
                                Tab(
                                    selected = isSelected,
                                    onClick = { onSelectTab(tab.id) },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .widthIn(min = 160.dp, max = 240.dp)
                                        .semantics {
                                            contentDescription = tabTitle
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = tabTitle,
                                            modifier = Modifier
                                                .weight(1f)
                                                .then(
                                                    if (isSelected) {
                                                        Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                                                    } else {
                                                        Modifier
                                                    },
                                                ),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = if (isSelected) {
                                                TextOverflow.Clip
                                            } else {
                                                TextOverflow.Ellipsis
                                            },
                                            style = MochiTheme.textStyles.body,
                                        )
                                        val closeDescription = stringResource(
                                            R.string.workspace_terminal_close_tab,
                                            tab.number,
                                        )
                                        MochiIconButton(
                                            onClick = { onCloseTab(tab.id) },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .semantics {
                                                    contentDescription = closeDescription
                                                },
                                            shapes = IconButtonDefaults.shapes(),
                                        ) {
                                            Icon(close, contentDescription = null)
                                        }
                                    }
                                }
                            }
                        }

                    }
                }
                if (selectedTab?.chat != null) {
                    val chat = stringResource(R.string.orca_page_chat_with, selectedTab.agent.orEmpty())
                    ui.feice.mochi.basic.MochiIconButton(
                        onClick = {
                            viewClient.keyboard.dismiss()
                            onChat(selectedTab.id)
                        }, size = 48.dp,
                        modifier = Modifier.semantics { contentDescription = chat },
                    ) { MochiLucideIcon("message-circle") }
                }
                val newTabDescription = stringResource(R.string.workspace_terminal_new_tab)
                MochiIconButton(
                    onClick = onCreateTab,
                    enabled = root != null && !state.isCreating,
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = newTabDescription },
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(add, contentDescription = null)
                }
            }
            if (selectedTab != null) {
                key(selectedTab.id) {
                    WorkspaceTerminalTabContent(
                        tab = selectedTab,
                        viewClient = viewClient,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = when {
                            root == null || state.isCreating || state.readiness == WorkspaceTerminalReadiness.Loading -> {
                                stringResource(R.string.workspace_terminal_loading)
                            }
                            state.readiness == WorkspaceTerminalReadiness.NotInstalled -> {
                                stringResource(R.string.workspace_terminal_not_installed)
                            }
                            state.readiness == WorkspaceTerminalReadiness.Failed -> stringResource(R.string.workspace_terminal_launch_failed)
                            else -> stringResource(R.string.workspace_terminal_no_tabs)
                        },
                        style = MochiTheme.textStyles.body,
                        color = MochiTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkspaceTerminalTabContent(
    tab: WorkspaceTerminalTab,
    viewClient: WorkspaceTerminalViewClient,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val terminalTextSizePx = with(LocalDensity.current) { 12.sp.roundToPx() }
    val terminalTypeface = remember(context) {
        ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
    }
    var controlDown by remember(tab.id) { mutableStateOf(false) }
    var altDown by remember(tab.id) { mutableStateOf(false) }
    viewClient.controlDown = controlDown
    viewClient.altDown = altDown

    DisposableEffect(tab.id, viewClient) {
        onDispose {
            viewClient.keyboard.dismiss()
            if (tab.client.terminalView === viewClient.terminalView) {
                tab.client.terminalView = null
            }
            viewClient.terminalView = null
        }
    }

    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    TerminalView(viewContext, null).apply {
                        isFocusable = true
                        isFocusableInTouchMode = true
                        setTextSize(terminalTextSizePx)
                        setTypeface(terminalTypeface)
                        setTerminalViewClient(viewClient)
                        attachSession(tab.session)
                        tab.client.terminalView = this
                        viewClient.terminalView = this
                        viewClient.focusAndShowKeyboard()
                    }
                },
                update = { terminalView ->
                    terminalView.isFocusable = true
                    terminalView.isFocusableInTouchMode = true
                    terminalView.setTextSize(terminalTextSizePx)
                    terminalView.setTypeface(terminalTypeface)
                    terminalView.setTerminalViewClient(viewClient)
                    tab.client.terminalView = terminalView
                    viewClient.terminalView = terminalView
                    terminalView.attachSession(tab.session)
                    terminalView.onScreenUpdated()
                },
            )
            if (tab.finished) {
                Text(
                    text = stringResource(R.string.workspace_terminal_exited),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(12.dp),
                    style = MochiTheme.textStyles.body,
                    color = MochiTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                )
            }
        }
        TerminalExtraKeysBar(
            controlDown = controlDown,
            altDown = altDown,
            onControlToggle = { controlDown = !controlDown },
            onAltToggle = { altDown = !altDown },
            onSendText = { tab.session.writeText(it) },
        )
    }
}

@Composable
private fun TerminalExtraKeysBar(
    controlDown: Boolean,
    altDown: Boolean,
    onControlToggle: () -> Unit,
    onAltToggle: () -> Unit,
    onSendText: (String) -> Unit,
) {
    val horizontalState = rememberScrollState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MochiTheme.colorScheme.surface)
            .mochiScrollFadeMask(horizontalState, vertical = false)
            .horizontalScroll(horizontalState, flingBehavior = MochiScrollDefaults.flingBehavior())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TerminalExtraKey("ESC") { onSendText("\u001B") }
        TerminalExtraKey("TAB") { onSendText("\t") }
        TerminalExtraKey("CTRL", selected = controlDown, onClick = onControlToggle)
        TerminalExtraKey("ALT", selected = altDown, onClick = onAltToggle)
        TerminalExtraKey("-") { onSendText("-") }
        TerminalExtraKey("/") { onSendText("/") }
        TerminalExtraKey("|") { onSendText("|") }
        TerminalExtraKey("←") { onSendText("\u001B[D") }
        TerminalExtraKey("↓") { onSendText("\u001B[B") }
        TerminalExtraKey("↑") { onSendText("\u001B[A") }
        TerminalExtraKey("→") { onSendText("\u001B[C") }
        TerminalExtraKey("HOME") { onSendText("\u001B[H") }
        TerminalExtraKey("END") { onSendText("\u001B[F") }
    }
}

@Composable
private fun TerminalExtraKey(
    label: String,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        modifier = Modifier
            .background(
                color = if (selected) {
                    MochiTheme.colorScheme.primary
                } else {
                    MochiTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                },
                shape = MochiRoundedRectangle(6.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        style = MochiTheme.textStyles.body,
        color = if (selected) {
            MochiTheme.colorScheme.onPrimary
        } else {
            MochiTheme.colorScheme.onSurface.copy(alpha = 0.9f)
        },
    )
}

private fun TerminalSession.writeText(text: String) {
    val bytes = text.toByteArray()
    write(bytes, 0, bytes.size)
}
