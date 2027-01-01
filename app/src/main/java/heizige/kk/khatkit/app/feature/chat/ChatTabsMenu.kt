package heizige.kk.khatkit.app.feature.chat

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.feature.chat.data.ChatTab
import heizige.kk.khatkit.app.feature.orca.cliDisplayName
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.effect.content.MochiCounterText
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.navigation.MochiSidebarDefaults
import ui.feice.mochi.basic.Text
import ui.feice.mochi.theme.MochiTheme
import kotlin.uuid.Uuid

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
    onNew: (String) -> Unit,
    onCli: (String) -> Unit,
    onManage: () -> Unit,
) {
    item("projects-header") {
        Row(
            modifier = Modifier.padding(end = MochiSidebarDefaults.ItemInset + MochiSidebarDefaults.ItemPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.chat_drawer_projects).uppercase(),
                modifier = Modifier.weight(1f).padding(start = 24.dp),
                style = MochiTheme.textStyles.labelSmall.copy(letterSpacing = 0.5.sp),
                color = MochiTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
            ProjectButton(stringResource(R.string.workspace_manage), onManage)
        }
    }
    if (projects.isEmpty()) {
        item("projects-empty") {
            MochiDrawerItem(
                title = stringResource(R.string.workspace_page_create),
                leading = { MochiLucideIcon("folder-plus") },
                onClick = onManage,
            )
        }
    }
    projects.forEach { project ->
        val id = project.id
        val open = tabs[id].orEmpty()
        val expanded = id !in collapsed
        // 当前工作区下正在运行的会话数（有 Agent 在干活）
        val runningCount = open.count { tab ->
            runCatching { Uuid.parse(tab.id) }.getOrNull()?.let { it in runningConversationIds } == true
        }
        item("project-$id") {
            MochiDrawerItem(
                title = project.name,
                leading = { DisclosureArrow(expanded) },
                onClick = { onExpand(id, !expanded) },
                modifier = Modifier.semantics {
                    if (expanded) collapse { onExpand(id, false); true }
                    else expand { onExpand(id, true); true }
                },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // 活跃会话数（优先显示）：用 primary 色突出「有 Agent 在干活」
                        if (runningCount > 0) {
                            MochiCounterText(
                                value = runningCount.toLong(),
                                style = MochiTheme.textStyles.subhead,
                                color = MochiTheme.colorScheme.primary,
                            )
                        } else if (open.isNotEmpty()) {
                            // 无活跃时只展示总数（次要色）
                            MochiCounterText(
                                value = open.size.toLong(),
                                style = MochiTheme.textStyles.subhead,
                                color = MochiTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        ProjectButton(stringResource(R.string.chat_drawer_new_project_tab, project.name)) {
                            onNew(id)
                        }
                    }
                },
            )
        }
        itemsIndexed(open, key = { _, tab -> "tab-$id:${tab.cli?.agent}:${tab.id}" }) { index, tab ->
            ExpandAgentContent(expanded) {
                val agent = tab.cli?.let { cliDisplayName(it.agent) }
                val tabRunning = runCatching { Uuid.parse(tab.id) }.getOrNull()?.let { it in runningConversationIds } == true
                val title = (if (agent == null) titles[tab.id].orEmpty() else "").ifBlank { tab.title }.ifBlank {
                    if (agent == null) stringResource(R.string.chat_page_new_chat)
                    else stringResource(R.string.chat_drawer_tab_label, agent, index + 1)
                }
                MochiDrawerItem(
                    title = title,
                    selected = current.matches(tab),
                    modifier = Modifier.padding(start = 16.dp),
                    onClick = { onSelect(tab) },
                    leading = {
                        MochiLucideIcon(
                            if (agent == null) "message-circle" else "terminal",
                            size = 20.dp,
                            contentDescription = agent,
                            tint = if (tabRunning) MochiTheme.colorScheme.primary else MochiTheme.colorScheme.onSurfaceVariant,
                        )
                    },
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
        item("external-cli-$id") {
            ExpandAgentContent(expanded) {
                MochiDrawerItem(
                    title = stringResource(R.string.agent_page_external_cli),
                    modifier = Modifier.padding(start = 16.dp),
                    onClick = { onCli(id) },
                    leading = { MochiLucideIcon("terminal", size = 20.dp, tint = MochiTheme.colorScheme.onSurfaceVariant) },
                    trailing = { MochiLucideIcon("chevron-right") },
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
