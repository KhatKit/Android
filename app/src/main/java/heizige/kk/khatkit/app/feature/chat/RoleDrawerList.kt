package heizige.kk.khatkit.app.feature.chat

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.effect.scroll.mochiVelocityBlur
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.ui.kkScrollEdgeFade
import ui.feice.mochi.navigation.MochiSidebarItem
import ui.feice.mochi.navigation.MochiSidebarProfileRow
import ui.feice.mochi.navigation.MochiSidebarSectionHeader
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.model.GroupChat
import heizige.kk.khatkit.app.core.ui.components.ui.RoleAvatar
import heizige.kk.khatkit.app.core.ui.components.ui.ItemContextPreview
import ui.feice.mochi.basic.MochiContextMenu
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.theme.MochiTheme
import heizige.kk.khatkit.app.core.ui.icons.navigation.arrowForward
import heizige.kk.khatkit.app.core.ui.icons.utility.check
import heizige.kk.khatkit.app.core.ui.icons.chat.groups
import kotlin.uuid.Uuid
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val RoleTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val RoleDateFormatter = DateTimeFormatter.ofPattern("M/d")

/** 功能、角色与项目共用一个滚动容器，角色资料与主聊天分别可点。 */
@Composable
internal fun RoleDrawerList(
    roles: List<Assistant>,
    selected: Uuid?,
    chats: List<Conversation>,
    running: Set<Uuid>,
    keyword: String,
    contentPadding: PaddingValues,
    onRole: (Assistant) -> Unit,
    onPanel: (Assistant) -> Unit,
    onEditRole: (Assistant) -> Unit,
    providerName: (Assistant) -> String?,
    onManage: () -> Unit,
    header: @Composable () -> Unit,
    projects: LazyListScope.() -> Unit,
    listState: LazyListState = rememberLazyListState(),
) {
    val reduceMotion = rememberKkReduceMotion()
    val visibleRoles = remember(roles, keyword) {
        roles.filter {
            keyword.isBlank() || it.name.contains(keyword, true) || it.description.contains(keyword, true)
        }
    }
    // Index the light conversation summaries once. The old per-row firstOrNull/any scans
    // multiplied work by roles * chats during every drawer recomposition.
    val chatsByRole = remember(chats) {
        buildMap<Uuid, Conversation> {
            chats.forEach { chat ->
                val roleIds = if (chat.groupConfig != null) {
                    chat.groupConfig.roles.mapNotNull { role ->
                        runCatching { Uuid.parse(role.assistantId) }.getOrNull()
                    }
                } else if (chat.type == GroupChat.TYPE_DIRECT) {
                    listOf(chat.assistantId)
                } else {
                    emptyList()
                }
                roleIds.forEach { roleId -> putIfAbsent(roleId, chat) }
            }
        }
    }
    val activeRoles = remember(chats, running) {
        buildSet<Uuid> {
            chats.filter { it.id in running }.forEach { chat ->
                val roleIds = if (chat.groupConfig != null) {
                    chat.groupConfig.roles.mapNotNull { role ->
                        runCatching { Uuid.parse(role.assistantId) }.getOrNull()
                    }
                } else if (chat.type == GroupChat.TYPE_DIRECT) {
                    listOf(chat.assistantId)
                } else {
                    emptyList()
                }
                addAll(roleIds)
            }
        }
    }
    // 渐隐/渐进模糊跟着滚动位置走（滚到顶时顶边是实的），否则首行 —— 列表头里的
    // 「探索市场 / 下载中心」—— 会一直被顶边的固定渐隐 + 模糊糊住。
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("drawer_role_list")
            .kkScrollEdgeFade(listState)
            .mochiVelocityBlur(listState, enabled = !reduceMotion),
        state = listState,
        contentPadding = contentPadding,
        flingBehavior = MochiScrollDefaults.flingBehavior(),
    ) {
        item("header") { header() }

        // SIDE1：行列改用 Mochi 的侧栏组件（MochiSidebarSectionHeader / MochiSidebarItem）。
        // 胶囊高亮、按下反馈、选中底色淡入淡出、单行省略都由 Mochi 负责，这里只给数据与回调。
        item("section-roles") { MochiSidebarSectionHeader(stringResource(R.string.role_drawer_section_roles)) }

        if (visibleRoles.isEmpty()) {
            item("roles-empty") {
                MochiSidebarItem(
                    title = if (keyword.isNotBlank()) stringResource(R.string.role_drawer_empty_search) else stringResource(R.string.role_drawer_empty),
                    onClick = {},
                    leading = { Icon(groups, null) },
                    modifier = Modifier.testTag("drawer_roles_empty"),
                )
            }
        }
        visibleRoles.forEach { role ->
            val recent = chatsByRole[role.id]
            val active = role.id in activeRoles
            item("role-${role.id}") {
                val displayName = role.name.ifBlank { stringResource(R.string.assistant_page_default_assistant) }
                MochiContextMenu(
                    enabled = !reduceMotion,
                    shape = MochiCapsule,
                    cornerRadius = 28.dp,
                    items = listOf(
                        MochiItem(stringResource(R.string.assistant_page_set_current), icon = { MochiLucideIcon("user-check", tint = it) }),
                        MochiItem(stringResource(R.string.assistant_page_edit_role), icon = { MochiLucideIcon("pencil", tint = it) }),
                    ),
                    onItemClick = { if (it == 0) onRole(role) else onEditRole(role) },
                    onPreviewClick = { onRole(role) },
                    preview = {
                        ItemContextPreview(
                            title = displayName,
                            subtitle = role.description,
                            details = listOfNotNull(
                                recent?.title?.takeIf { it.isNotBlank() },
                                recent?.updateAt?.atZone(ZoneId.systemDefault())?.format(RoleDateFormatter),
                            ),
                        )
                    },
                ) {
                    MochiSidebarProfileRow(
                        name = displayName,
                        subtitle = recent?.title?.takeIf(String::isNotBlank)
                            ?: role.description.takeIf(String::isNotBlank),
                        onClick = { onPanel(role) },
                        avatar = {
                            RoleAvatar(
                                name = displayName,
                                value = role.avatar,
                                avatarShape = role.avatarShape,
                                defaultIconName = providerName(role),
                                avatarColor = role.avatarColor,
                                modifier = Modifier.size(40.dp),
                            )
                        },
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val recentTime = recent?.let {
                                    val local = it.updateAt.atZone(ZoneId.systemDefault())
                                    val today = LocalDate.now()
                                    when (local.toLocalDate()) {
                                        today -> local.format(RoleTimeFormatter)
                                        today.minusDays(1) -> stringResource(R.string.common_yesterday)
                                        else -> local.format(RoleDateFormatter)
                                    }
                                }.orEmpty()
                                // One content transition owns both status replacement and its changing width.
                                MochiBlurText(
                                    text = if (active) stringResource(R.string.role_drawer_replying) else recentTime,
                                    style = MochiTheme.textStyles.footnote,
                                    color = if (active) MochiTheme.colorScheme.primary else MochiTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        },
                        modifier = Modifier.testTag("role_panel_${role.id}"),
                    )
                }
                MochiSidebarItem(
                    title = stringResource(R.string.chat_drawer_main_chat),
                    leading = { MochiLucideIcon("house", size = 16.dp) },
                    selected = selected == role.id,
                    onClick = { onRole(role) },
                    trailing = {
                        if (selected == role.id) {
                            Icon(check, stringResource(R.string.role_drawer_current_role),
                                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }
                    },
                    modifier = Modifier.padding(start = 16.dp).testTag("role_${role.id}"),
                )
            }
        }
        item("manage-role") {
            MochiSidebarItem(
                title = stringResource(R.string.role_drawer_manage_roles),
                onClick = onManage,
                leading = { Icon(groups, null) },
                trailing = { Icon(arrowForward, null) },
                modifier = Modifier.testTag("drawer_manage_role"),
            )
        }
        projects()
    }
}
