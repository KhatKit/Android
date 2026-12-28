package heizige.kk.khatkit.app.feature.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.ui.components.ui.kkScrollEdgeFade
import heizige.kk.khatkit.app.feature.chat.data.ChatTab
import heizige.kk.khatkit.app.feature.orca.cliDisplayName
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiCounterText
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.navigation.MochiSidebarDefaults
import ui.feice.mochi.navigation.MochiSidebarHeaderButton
import ui.feice.mochi.navigation.MochiSidebarItem
import ui.feice.mochi.navigation.MochiSidebarSectionHeader
import ui.feice.mochi.theme.MochiTheme

internal fun LazyListScope.drawerProjects(
    projects: List<WorkspaceEntity>,
    tabs: Map<String?, List<ChatTab>>,
    currentId: String?,
    onProject: (String) -> Unit,
    onNew: (String) -> Unit,
    onManage: () -> Unit,
) {
    item("projects-header") {
        Row(
            modifier = Modifier.padding(end = MochiSidebarDefaults.ItemInset + MochiSidebarDefaults.ItemPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MochiSidebarSectionHeader(stringResource(R.string.chat_drawer_projects), Modifier.weight(1f))
            ProjectButton(stringResource(R.string.workspace_manage), onManage)
        }
    }
    if (projects.isEmpty()) {
        item("projects-empty") {
            MochiSidebarItem(
                title = stringResource(R.string.workspace_page_create),
                leading = { MochiLucideIcon("folder-plus") },
                onClick = onManage,
            )
        }
    }
    items(projects, key = { "project-${it.id}" }) { project ->
        val open = tabs[project.id].orEmpty()
        Column {
            MochiSidebarItem(
                title = project.name,
                leading = { MochiLucideIcon("folder", size = 20.dp) },
                onClick = { onProject(project.id) },
                trailing = {
                    ProjectButton(stringResource(R.string.chat_drawer_new_project_tab, project.name)) {
                        onNew(project.id)
                    }
                },
            )
            if (open.isNotEmpty()) {
                MochiSidebarItem(
                    title = stringResource(R.string.chat_drawer_tabs),
                    selected = project.id == currentId,
                    modifier = Modifier.padding(start = 16.dp),
                    onClick = { onProject(project.id) },
                    leading = {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            open.take(3).forEach {
                                MochiLucideIcon(if (it.cli == null) "message-circle" else "terminal", size = 16.dp)
                            }
                        }
                    },
                    trailing = {
                        MochiCounterText(
                            value = open.size.toLong(),
                            style = MochiTheme.textStyles.subhead,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun ProjectButton(label: String, onClick: () -> Unit) {
    MochiIconButton(
        onClick = onClick, size = 44.dp, style = MochiButtonStyle.Text,
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        MochiLucideIcon("plus", contentDescription = label)
    }
}

@Composable
internal fun ChatTabsMenu(
    tabs: List<ChatTab>,
    current: ChatTab,
    conversations: List<Conversation>,
    settings: Settings,
    onBack: () -> Unit,
    onSelect: (ChatTab) -> Unit,
    onClose: (ChatTab) -> Unit,
    onNew: () -> Unit,
    onCli: () -> Unit,
    projectName: String? = null,
) {
    val titles = remember(conversations) { conversations.associate { it.id.toString() to it.title } }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = tabs.indexOfFirst(current::matches).coerceAtLeast(0))
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.padding(horizontal = MochiSidebarDefaults.ItemInset, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MochiSidebarHeaderButton(onClick = onBack, modifier = Modifier.semantics(mergeDescendants = true) {}) {
                MochiLucideIcon("chevron-left", contentDescription = stringResource(R.string.back))
            }
            Text(
                projectName ?: stringResource(R.string.chat_drawer_tabs),
                modifier = Modifier.padding(start = 12.dp),
                style = MochiTheme.textStyles.navTitle,
                color = MochiTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        LazyColumn(
            modifier = Modifier.weight(1f).kkScrollEdgeFade(state),
            state = state,
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        ) {
            if (tabs.isEmpty() && projectName != null) {
                item { MochiSidebarSectionHeader(stringResource(R.string.chat_drawer_project_empty)) }
            }
            itemsIndexed(tabs, key = { _, tab -> "${tab.cli?.workspaceId}:${tab.cli?.agent}:${tab.id}" }) { index, tab ->
                val cli = tab.cli
                val title = if (cli != null && projectName != null) {
                    stringResource(R.string.chat_drawer_tab_label, cliDisplayName(cli.agent), index + 1)
                } else if (cli != null) {
                    stringResource(R.string.orca_page_chat_shortcut, cliDisplayName(cli.agent), index + 1, tab.workspace)
                } else {
                    titles[tab.id].orEmpty().ifBlank {
                        val role = settings.assistants.find { it.id.toString() == tab.assistantId }
                        val name = role?.name.orEmpty().ifBlank { stringResource(R.string.chat_page_new_chat) }
                        stringResource(R.string.chat_drawer_tab_label, name, index + 1)
                    }
                }
                MochiSidebarItem(
                    title = title,
                    selected = current.matches(tab),
                    onClick = { onSelect(tab) },
                    leading = { MochiLucideIcon(if (cli == null) "message-circle" else "terminal") },
                    trailing = {
                        MochiIconButton(
                            onClick = { onClose(tab) },
                            modifier = Modifier.semantics(mergeDescendants = true) {},
                            style = MochiButtonStyle.Text,
                            size = 44.dp,
                        ) {
                            MochiLucideIcon("x", contentDescription = stringResource(R.string.chat_drawer_close_tab, title))
                        }
                    },
                )
            }
        }
        MochiSidebarItem(
            title = stringResource(R.string.orca_page_external_cli),
            onClick = onCli,
            leading = { MochiLucideIcon("terminal") },
            trailing = { MochiLucideIcon("chevron-right") },
        )
        MochiButton(onClick = onNew, modifier = Modifier.align(Alignment.End).padding(16.dp)) {
            MochiLucideIcon("plus")
            Text(
                stringResource(R.string.chat_drawer_new_tab),
                modifier = Modifier.padding(start = 8.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
