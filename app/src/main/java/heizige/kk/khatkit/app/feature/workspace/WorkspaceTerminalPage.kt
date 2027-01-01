package heizige.kk.khatkit.app.feature.workspace

import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.basic.MochiBarGroup
import ui.feice.mochi.basic.MochiBarGroupItem
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.Text as ButtonText
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.effect.glow.mochiPressIndication
import ui.feice.mochi.theme.MochiDefaults
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import heizige.kk.khatkit.uikit.mochi.MochiTextButton
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import heizige.kk.khatkit.uikit.mochi.KkSurface
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.LocalKkNavController
import heizige.kk.khatkit.app.feature.chat.cliChatRoute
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.termux.terminal.TerminalSession
import com.termux.view.TerminalView
import kotlinx.coroutines.flow.flowOf
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.nav.BackButton
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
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
    val nav = LocalNavController.current
    val controller = LocalKkNavController.current
    Scaffold(containerColor = MochiDefaults.groupedBackground()) { innerPadding ->
        WorkspaceTerminalContent(
            root = root,
            state = terminalState,
            contentPadding = innerPadding,
            onCreateTab = { root?.let { sessionManager.createTab(it, shellCompatibilityMode) } },
            onChat = { tabId ->
                keyboard?.hide()
                val tab = terminalState.tabs.find { it.id == tabId }
                tab?.cliChatRoute(id)?.let { route ->
                    val previous = controller?.backStack?.dropLast(1)?.lastOrNull() as? Screen.Chat
                    if (previous?.cli?.workspaceId == id && previous.cli.agent == route.cli?.agent &&
                        (previous.id == route.id || previous.cli.sessionId != null && previous.cli.sessionId == route.cli?.sessionId)
                    ) nav.popBackStack() else nav.navigate(route)
                }
            },
            onSelectTab = { tabId ->
                root?.let { sessionManager.selectTab(it, tabId) }
            },
            onCloseTab = { tabId ->
                pendingCloseTabId = tabId
            },
        )
        val pendingCloseTab = terminalState.tabs.firstOrNull { it.id == pendingCloseTabId }
        if (pendingCloseTab != null) {
            AppDialog(
                onDismissRequest = { pendingCloseTabId = null },
                destructive = true,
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
        color = MochiDefaults.groupedBackground(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BackButton(onClick = {
                    viewClient.keyboard.dismiss()
                    nav.popBackStack()
                })
                TerminalTabs(state.tabs, selectedIndex, onSelectTab, onCloseTab, Modifier.weight(1f))
                val createLabel = stringResource(R.string.workspace_terminal_new_tab)
                val canCreate = root != null && !state.isCreating
                if (selectedTab?.chat != null) {
                    val chat = stringResource(R.string.agent_page_chat_with, selectedTab.agent.orEmpty())
                    MochiBarGroup(navId = "actions") {
                        MochiBarGroupItem(
                            onClick = {
                                viewClient.keyboard.dismiss()
                                onChat(selectedTab.id)
                            },
                            modifier = Modifier.semantics { contentDescription = chat },
                            navId = "chat", contentKey = "message-circle",
                        ) { MochiLucideIcon("message-circle") }
                        MochiBarGroupItem(
                            onClick = onCreateTab, enabled = canCreate,
                            modifier = Modifier.semantics { contentDescription = createLabel },
                            navId = "add", contentKey = "plus",
                        ) { MochiLucideIcon("plus") }
                    }
                } else {
                    MochiBarIconButton(
                        onClick = onCreateTab, enabled = canCreate,
                        modifier = Modifier.semantics { contentDescription = createLabel },
                        navId = "add", contentKey = "plus",
                    ) { MochiLucideIcon("plus") }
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
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun TerminalTabs(
    tabs: List<WorkspaceTerminalTab>,
    selectedIndex: Int,
    onSelect: (Long) -> Unit,
    onClose: (Long) -> Unit,
    modifier: Modifier,
) {
    // MochiTabRow 只接受文字；终端需要独立关闭任意会话，关闭键不能触发选中。
    val scroll = rememberLazyListState()
    val reduceMotion = rememberKkReduceMotion()
    LaunchedEffect(tabs.getOrNull(selectedIndex)?.id, selectedIndex) {
        if (selectedIndex in tabs.indices) scroll.scrollToItem(selectedIndex)
    }
    LazyRow(
        modifier = modifier.selectableGroup().mochiScrollFadeMask(scroll, vertical = false),
        state = scroll,
        flingBehavior = MochiScrollDefaults.flingBehavior(),
        contentPadding = PaddingValues(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(tabs, key = { it.id }) { tab ->
            val active = tabs.getOrNull(selectedIndex)?.id == tab.id
            val marquee = active && !reduceMotion
            val closeLabel = stringResource(R.string.workspace_terminal_close_tab, tab.number)
            Row(
                modifier = Modifier
                    .widthIn(min = 144.dp, max = 220.dp)
                    .background(if (active) MochiDefaults.selectedIndicator() else Color.Transparent, MochiCapsule),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                        .selectable(
                            selected = active,
                            interactionSource = null,
                            indication = mochiPressIndication(MochiCapsule),
                            role = Role.Tab,
                            onClick = { onSelect(tab.id) },
                        )
                        .padding(start = 16.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = tab.title ?: stringResource(R.string.workspace_terminal_tab, tab.number),
                        modifier = if (marquee) Modifier.basicMarquee() else Modifier,
                        maxLines = 1,
                        overflow = if (marquee) TextOverflow.Clip else TextOverflow.Ellipsis,
                        style = MochiTheme.textStyles.subhead,
                        color = if (active) MochiDefaults.selectedContent(false) else MochiTheme.colorScheme.onSurfaceVariant,
                    )
                }
                MochiIconButton(
                    onClick = { onClose(tab.id) },
                    modifier = Modifier.size(44.dp).semantics { contentDescription = closeLabel },
                    shapes = IconButtonDefaults.shapes(),
                ) { Icon(close, contentDescription = null) }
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
    val terminalFontSize = MochiTheme.textStyles.bodySmall.fontSize
    val terminalTextSizePx = with(LocalDensity.current) { terminalFontSize.roundToPx() }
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
                .fillMaxWidth()
                .background(Color.Black),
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
                        .padding(12.dp)
                        .background(MochiDefaults.groupedContainer(), MochiCapsule)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MochiTheme.textStyles.body,
                    color = MochiTheme.colorScheme.onSurface,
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
internal fun TerminalExtraKeysBar(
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
        TerminalExtraKey(stringResource(R.string.terminal_key_esc)) { onSendText("\u001B") }
        TerminalExtraKey(stringResource(R.string.terminal_key_tab)) { onSendText("\t") }
        TerminalExtraKey(stringResource(R.string.terminal_key_ctrl), controlDown, onControlToggle)
        TerminalExtraKey(stringResource(R.string.terminal_key_alt), altDown, onAltToggle)
        TerminalExtraKey(stringResource(R.string.terminal_key_dash)) { onSendText("-") }
        TerminalExtraKey(stringResource(R.string.terminal_key_slash)) { onSendText("/") }
        TerminalExtraKey(stringResource(R.string.terminal_key_pipe)) { onSendText("|") }
        TerminalExtraKey(stringResource(R.string.terminal_key_left)) { onSendText("\u001B[D") }
        TerminalExtraKey(stringResource(R.string.terminal_key_down)) { onSendText("\u001B[B") }
        TerminalExtraKey(stringResource(R.string.terminal_key_up)) { onSendText("\u001B[A") }
        TerminalExtraKey(stringResource(R.string.terminal_key_right)) { onSendText("\u001B[C") }
        TerminalExtraKey(stringResource(R.string.terminal_key_home)) { onSendText("\u001B[H") }
        TerminalExtraKey(stringResource(R.string.terminal_key_end)) { onSendText("\u001B[F") }
    }
}

@Composable
private fun TerminalExtraKey(
    label: String,
    active: Boolean? = null,
    onClick: () -> Unit,
) {
    MochiButton(
        onClick = onClick,
        modifier = Modifier.widthIn(min = 44.dp).semantics { if (active != null) selected = active },
        minHeight = 44.dp,
        style = if (active == true) MochiButtonStyle.Filled else MochiButtonStyle.Tonal,
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) { ButtonText(label) }
}

private fun TerminalSession.writeText(text: String) {
    val bytes = text.toByteArray()
    write(bytes, 0, bytes.size)
}
