package heizige.kk.khatkit.app.feature.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.feature.chat.data.ChatTab
import heizige.kk.khatkit.app.feature.chat.data.chatOnlyRole
import heizige.kk.khatkit.app.feature.orca.cliDisplayName
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiContextMenu
import ui.feice.mochi.basic.MochiDropdownDefaults
import ui.feice.mochi.basic.MochiIconDropdown
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.content.MochiCounterText
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.navigation.MochiSidebarDefaults
import ui.feice.mochi.navigation.MochiSidebarItem
import ui.feice.mochi.navigation.MochiSidebarSectionHeader
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.theme.MochiTheme
import kotlin.uuid.Uuid

@Composable
internal fun chatOnlyActionTitle(role: Assistant?): String = stringResource(
    if (role == null) R.string.chat_drawer_create_chat_role else R.string.chat_role_panel_new_chat
)

internal fun LazyListScope.drawerProjects(
    projects: List<WorkspaceEntity>,
    tabs: Map<String?, List<ChatTab>>,
    current: ChatTab,
    titles: Map<String, String>,
    collapsed: List<String>,
    /** 正在生成中的会话 ID 集（用于给工作区标记「有多少个 Agent 在干活」）。 */
    runningConversationIds: Set<Uuid>,
    onExpand: (String, Boolean) -> Unit,
    onSelect: (ChatTab) -> Unit,
    onClose: (ChatTab) -> Unit,
    settings: Settings,
    onChatOnly: () -> Unit,
    onNew: (String) -> Unit,
    onCli: (String) -> Unit,
    onManage: () -> Unit,
) {
    fun drawerTabs(open: List<ChatTab>, expanded: Boolean, nested: Boolean) {
        itemsIndexed(open, key = { _, tab -> "tab-${tab.cli?.workspaceId}:${tab.cli?.agent}:${tab.id}" }) { index, tab ->
            ExpandAgentContent(expanded) {
                val agent = tab.cli?.let { cliDisplayName(it.agent) }
                val tabRunning = Uuid.parseOrNull(tab.id) in runningConversationIds
                val title = (if (agent == null) titles[tab.id].orEmpty() else "").ifBlank { tab.title }.ifBlank {
                    if (agent != null) stringResource(R.string.chat_drawer_tab_label, agent, index + 1)
                    else settings.assistants.firstOrNull { it.id.toString() == tab.assistantId }
                        ?.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.chat_drawer_unnamed_conversation)
                }
                MochiContextMenu(
                    shape = MochiCapsule,
                    cornerRadius = MochiSidebarDefaults.ItemHeight / 2,
                    items = persistentListOf(MochiItem(stringResource(R.string.chat_drawer_close_tab_action))),
                    onItemClick = { onClose(tab) },
                ) {
                    MochiSidebarItem(
                        title = title,
                        selected = current.matches(tab),
                        onClick = { onSelect(tab) },
                        leading = {
                            // Reserve the disclosure arrow slot so child titles align with their workspace.
                            if (nested) Spacer(Modifier.width(20.dp))
                            else MochiLucideIcon("message-circle", size = 20.dp, tint = MochiTheme.colorScheme.onSurfaceVariant)
                        },
                        trailing = if (agent == null && !tabRunning) null else ({
                            MochiLucideIcon(
                                if (agent == null) "activity" else "terminal",
                                size = 18.dp,
                                contentDescription = agent,
                                tint = if (tabRunning) MochiTheme.colorScheme.primary else MochiTheme.colorScheme.onSurfaceVariant,
                            )
                        }),
                    )
                }
            }
        }
    }

    item("chat-only-header") {
        MochiSidebarSectionHeader(stringResource(R.string.chat_drawer_chat_only))
    }
    item("chat-only-new") {
        val accent = MochiTheme.colorScheme.primary
        val role = settings.chatOnlyRole()
        MochiSidebarItem(
            title = chatOnlyActionTitle(role),
            colors = MochiSidebarDefaults.colors(content = accent),
            leading = { MochiLucideIcon("square-pen", size = 20.dp, tint = accent) },
            trailing = if (role == null || role.id == settings.assistantId) null else ({
                MochiBlurText(
                    text = role.name.ifBlank { stringResource(R.string.assistant_page_default_assistant) },
                    style = MochiTheme.textStyles.subhead,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(max = 96.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }),
            onClick = onChatOnly,
        )
    }
    drawerTabs(tabs[null].orEmpty(), expanded = true, nested = false)
    item("projects-header") {
        MochiSidebarSectionHeader(stringResource(R.string.workspace_page_title))
    }
    if (projects.isEmpty()) {
        item("projects-empty") {
            MochiSidebarItem(
                title = stringResource(R.string.workspace_page_create),
                leading = { MochiLucideIcon("folder-plus", size = 20.dp, tint = MochiTheme.colorScheme.onSurfaceVariant) },
                onClick = onManage,
            )
        }
    }
    projects.forEach { project ->
        val id = project.id
        val open = tabs[id].orEmpty()
        val expanded = id !in collapsed
        // 当前工作区下正在运行的会话数（有 Agent 在干活）
        val runningCount = open.count { Uuid.parseOrNull(it.id) in runningConversationIds }
        item("project-$id") {
            MochiSidebarItem(
                title = project.name,
                leading = { DisclosureArrow(expanded) },
                onClick = { onExpand(id, !expanded) },
                modifier = Modifier.semantics {
                    if (expanded) collapse { onExpand(id, false); true }
                    else expand { onExpand(id, true); true }
                },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (open.isNotEmpty()) {
                            MochiCounterText(
                                value = (if (runningCount > 0) runningCount else open.size).toLong(),
                                style = MochiTheme.textStyles.subhead,
                                color = if (runningCount > 0) MochiTheme.colorScheme.primary else MochiTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        ProjectActions(project.name, onNew = { onNew(id) }, onCli = { onCli(id) }, onManage = onManage)
                    }
                },
            )
        }
        drawerTabs(open, expanded, nested = true)
    }
}

@Composable
private fun ProjectActions(name: String, onNew: () -> Unit, onCli: () -> Unit, onManage: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val label = stringResource(R.string.chat_drawer_project_actions, name)
    MochiIconDropdown(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = label },
        size = MochiSidebarDefaults.ItemHeight,
        colors = MochiDropdownDefaults.iconDropdownColors(buttonColor = Color.Transparent),
        items = persistentListOf(
            MochiItem(stringResource(R.string.chat_drawer_new_tab_action), onClick = onNew,
                icon = { MochiLucideIcon("square-pen", tint = it) }),
            MochiItem(stringResource(R.string.agent_page_external_cli), onClick = onCli,
                icon = { MochiLucideIcon("terminal", tint = it) }),
            MochiItem(stringResource(R.string.workspace_manage), divider = true, onClick = onManage,
                icon = { MochiLucideIcon("folder", tint = it) }),
        ),
        onItemClick = {},
    ) {
        MochiLucideIcon("ellipsis", size = 20.dp, tint = MochiTheme.colorScheme.onSurfaceVariant)
    }
}
