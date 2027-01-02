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
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.ui.hooks.useEditState
import heizige.kk.khatkit.app.core.ui.shell.LocalKkBarBackdrop
import heizige.kk.khatkit.app.core.ui.theme.CustomColors
import heizige.kk.khatkit.app.feature.orca.cliDisplayName
import heizige.kk.khatkit.uikit.mochi.LocalMochiScrollEdgeProgress
import ui.feice.mochi.basic.*
import ui.feice.mochi.effect.glow.mochiPressIndication
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.navigation.MochiSidebarState
import ui.feice.mochi.navigation.MochiTitleBar

@Composable
internal fun ChatTitleBar(
    title: String, role: Assistant, cli: CliChatBackend?, modelName: String?,
    onRename: ((String) -> Unit)?, onSearch: () -> Unit,
    sidebar: MochiSidebarState, wide: Boolean, searching: Boolean, query: String,
    onQuery: (String) -> Unit, collapse: () -> Unit, focus: FocusRequester,
) {
    val name = cli?.let { cliDisplayName(it.agent) } ?: title.ifBlank {
        role.name.ifBlank { stringResource(R.string.assistant_page_default_assistant) }
    }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val terminal = cli?.takeIf { it.session != null }?.terminal
    val renameState = useEditState<String> { onRename?.invoke(it) }
    ChatTitleEditDialog(renameState)
    MochiTitleBar(
        title = if (searching) "" else name,
        subtitle = modelName?.takeUnless { searching || it.isBlank() },
        background = CustomColors.pageContainerColor,
        backdrop = LocalKkBarBackdrop.current,
        backgroundProgress = LocalMochiScrollEdgeProgress.current,
        titleModifier = if (searching || onRename == null) Modifier else Modifier.clickable(
            interactionSource = null, indication = mochiPressIndication(), role = Role.Button,
            onClickLabel = stringResource(R.string.chat_page_edit_title),
            onClick = { renameState.open(title) },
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
            if (terminal != null) {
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
