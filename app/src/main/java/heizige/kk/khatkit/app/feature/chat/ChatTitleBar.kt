package heizige.kk.khatkit.app.feature.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.feature.orca.cliDisplayName
import heizige.kk.khatkit.uikit.mochi.LocalMochiScrollEdgeProgress
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.*
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.glow.mochiPressIndication
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.navigation.MochiSidebarState
import ui.feice.mochi.navigation.MochiTitleBar
import ui.feice.mochi.theme.MochiTheme

internal val ChatBarHeight = 64.dp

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
    val cs = MochiTheme.colorScheme
    val progress = LocalMochiScrollEdgeProgress.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val terminal = cli?.takeIf { it.session != null }?.terminal
    var more by remember { mutableStateOf(false) }
    val colors = MochiButtonDefaults.colors(MochiButtonStyle.Text)
    // Edge progress drives Mochi's own background layer over the base surface.
    // Use the bridged palette for tonal elevation, not a floating control's shadow.
    val raised = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp)
    Box(Modifier.fillMaxWidth().background(cs.surface)) {
        MochiTitleBar(
            title = "", barHeight = ChatBarHeight, background = raised, backgroundProgress = progress,
            navigationIcon = {
                if (!wide || searching) {
                    MochiIconButton(onClick = { if (searching) collapse() else sidebar.open() },
                        style = MochiButtonStyle.Text, size = 40.dp) {
                        MochiLucideIcon(if (searching) "arrow-left" else "menu", size = 24.dp,
                            contentDescription = stringResource(if (searching) R.string.common_cancel else R.string.chat_page_messages_menu))
                    }
                }
            },
            actions = {
                if (searching) {
                    MochiIconButton(onClick = collapse, style = MochiButtonStyle.Text, size = 40.dp) {
                        MochiLucideIcon("x", contentDescription = stringResource(R.string.chat_page_cancel_search))
                    }
                } else if (cli != null) {
                    if (terminal != null) MochiIconButton(onClick = {
                        focusManager.clearFocus(force = true); keyboard?.hide(); terminal()
                    }, style = MochiButtonStyle.Text, size = 40.dp) {
                        MochiLucideIcon("terminal", contentDescription = stringResource(R.string.workspace_terminal_title))
                    }
                    MochiIconButton(onClick = onSearch, style = MochiButtonStyle.Text, size = 40.dp) {
                        MochiLucideIcon("search", contentDescription = stringResource(R.string.chat_page_search_messages))
                    }
                } else {
                    MochiIconButton(onClick = onNew, style = MochiButtonStyle.Text, size = 40.dp) {
                        MochiLucideIcon("square-pen", size = 24.dp, contentDescription = stringResource(R.string.chat_page_new_chat))
                    }
                    val menu = persistentListOf(
                        MochiItem(stringResource(R.string.chat_page_search_messages)),
                        MochiItem(stringResource(R.string.chat_topbar_role_chip, name)),
                    )
                    MochiBarIconDropdown(
                        expanded = more, onExpandedChange = { more = it }, colors = colors,
                        navId = "more", contentKey = "ellipsis",
                        items = menu,
                        onItemClick = { index ->
                            more = false
                            when (index) {
                                0 -> onSearch()
                                1 -> onRole()
                            }
                        },
                    ) { MochiLucideIcon("ellipsis", size = 24.dp, contentDescription = stringResource(R.string.more_options)) }
                }
            },
        )
        // Keep the title hit area entirely between the two action slots, also at 320dp.
        val slot = Modifier.statusBarsPadding().height(ChatBarHeight).fillMaxWidth()
            .padding(start = 60.dp, end = if (searching) 60.dp else 108.dp)
        if (searching) {
            Box(slot, contentAlignment = Alignment.CenterStart) {
                if (query.isBlank()) Text(stringResource(R.string.history_page_search), color = cs.onSurfaceVariant)
                BasicTextField(query, onQuery, modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    singleLine = true, textStyle = MochiTheme.textStyles.navTitle.copy(color = cs.onSurface),
                    cursorBrush = SolidColor(cs.primary))
            }
        } else {
            Column(slot.clickable(interactionSource = null, indication = mochiPressIndication(),
                enabled = !settings.init, role = Role.Button,
                onClickLabel = if (onModel != null) stringResource(R.string.select_model) else null,
                onClick = onModel ?: onRole), verticalArrangement = Arrangement.Center) {
                MochiBlurText(name, style = MochiTheme.textStyles.navTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!modelName.isNullOrBlank()) MochiBlurText(modelName, style = MochiTheme.textStyles.labelMedium,
                    color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
