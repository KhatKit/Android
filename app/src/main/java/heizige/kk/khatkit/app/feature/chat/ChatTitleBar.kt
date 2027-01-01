package heizige.kk.khatkit.app.feature.chat

import androidx.compose.foundation.clickable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.ui.shell.LocalKkBarBackdrop
import heizige.kk.khatkit.app.core.ui.theme.CustomColors
import heizige.kk.khatkit.app.feature.orca.cliDisplayName
import heizige.kk.khatkit.uikit.mochi.LocalMochiScrollEdgeProgress
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.*
import ui.feice.mochi.effect.glow.mochiPressIndication
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.navigation.MochiSidebarState
import ui.feice.mochi.navigation.MochiTitleBar

@Composable
internal fun ChatTitleBar(
    settings: Settings, role: Assistant, cli: CliChatBackend?, modelName: String?,
    onModel: (() -> Unit)?, onNew: () -> Unit, onRole: () -> Unit, onSearch: () -> Unit,
    sidebar: MochiSidebarState, wide: Boolean, searching: Boolean, query: String,
    onQuery: (String) -> Unit, collapse: () -> Unit, focus: FocusRequester,
) {
    val name = cli?.let { cliDisplayName(it.agent) } ?: role.name.ifBlank {
        stringResource(R.string.assistant_page_default_assistant)
    }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val terminal = cli?.takeIf { it.session != null }?.terminal
    var more by remember(cli, searching) { mutableStateOf(false) }
    MochiTitleBar(
        title = if (searching) "" else name,
        subtitle = modelName?.takeUnless { searching || it.isBlank() },
        background = CustomColors.pageContainerColor,
        backdrop = LocalKkBarBackdrop.current,
        backgroundProgress = LocalMochiScrollEdgeProgress.current,
        modifier = if (searching || settings.init) Modifier else Modifier.clickable(
            interactionSource = null, indication = mochiPressIndication(), role = Role.Button,
            onClickLabel = if (onModel != null) stringResource(R.string.select_model) else null,
            onClick = onModel ?: onRole,
        ),
        navigationIcon = {
            if (searching) {
                MochiSearchBar(
                    query = query, onQueryChange = onQuery, focusRequester = focus,
                    placeholder = stringResource(R.string.history_page_search),
                    cancelText = stringResource(R.string.chat_page_cancel_search), onCancel = collapse,
                )
            } else if (!wide) {
                MochiBarIconButton(
                    onClick = { sidebar.open() }, navId = "sidebar-menu", contentKey = "menu",
                    modifier = Modifier.semantics(mergeDescendants = true) {},
                ) {
                    MochiLucideIcon("menu", contentDescription = stringResource(R.string.chat_page_messages_menu))
                }
            }
        },
        actions = {
            if (searching) return@MochiTitleBar
            if (cli == null) {
                MochiBarGroup(navId = "chat-actions") {
                    MochiBarGroupItem(onClick = onNew, navId = "new-chat", contentKey = "square-pen") {
                        MochiLucideIcon("square-pen", contentDescription = stringResource(R.string.chat_page_new_chat))
                    }
                    MochiBarGroupDropdownItem(
                        expanded = more, onExpandedChange = { more = it },
                        modifier = Modifier.semantics(mergeDescendants = true) {},
                        navId = "more", contentKey = "ellipsis",
                        items = persistentListOf(
                            MochiItem(stringResource(R.string.chat_page_search_messages), onClick = onSearch),
                            MochiItem(stringResource(R.string.chat_topbar_role_chip, name), onClick = onRole),
                        ),
                        onItemClick = {},
                    ) {
                        MochiLucideIcon("ellipsis", contentDescription = stringResource(R.string.more_options))
                    }
                }
            } else if (terminal != null) {
                MochiBarGroup(navId = "cli-actions") {
                    MochiBarGroupItem(
                        onClick = {
                            focusManager.clearFocus(force = true)
                            keyboard?.hide()
                            terminal()
                        },
                        navId = "terminal", contentKey = "terminal",
                    ) {
                        MochiLucideIcon("terminal", contentDescription = stringResource(R.string.workspace_terminal_title))
                    }
                    MochiBarGroupItem(onClick = onSearch, navId = "search", contentKey = "search") {
                        MochiLucideIcon("search", contentDescription = stringResource(R.string.chat_page_search_messages))
                    }
                }
            } else {
                MochiBarIconButton(
                    onClick = onSearch, navId = "search", contentKey = "search",
                    modifier = Modifier.semantics(mergeDescendants = true) {},
                ) {
                    MochiLucideIcon("search", contentDescription = stringResource(R.string.chat_page_search_messages))
                }
            }
        },
    )
}
