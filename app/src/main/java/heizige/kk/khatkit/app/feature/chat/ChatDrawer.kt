package heizige.kk.khatkit.app.feature.chat

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.effect.scroll.mochiVelocityBlur
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.navigation.MochiSidebarHeader
import ui.feice.mochi.navigation.MochiSidebarHeaderButton
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import heizige.kk.khatkit.app.LocalKkNavController
import ui.feice.mochi.navigation.mochiNavSource
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.shape.MochiCapsule
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import heizige.kk.khatkit.app.core.ui.components.ui.kkScrollEdgeFade
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.core.data.db.fts.MessageSearchResult
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.feature.chat.components.ui.BackupReminderCard
import heizige.kk.khatkit.app.feature.chat.components.ui.UpdateCard
import heizige.kk.khatkit.uikit.mochi.KkSurface
import ui.feice.mochi.navigation.MochiSidebarItem
import ui.feice.mochi.navigation.MochiSidebarProfileRow
import ui.feice.mochi.navigation.MochiSidebarState
import ui.feice.mochi.theme.MochiTheme
import heizige.kk.khatkit.app.core.ui.context.Navigator
import heizige.kk.khatkit.app.feature.chat.hooks.rememberIsPlayStoreVersion
import heizige.kk.khatkit.app.core.util.navigateToChatPage
import heizige.kk.khatkit.app.feature.chat.data.ChatTab
import heizige.kk.khatkit.app.feature.chat.data.DrawerMessageSearchState
import heizige.kk.khatkit.app.feature.chat.data.neighbourOf
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.uuid.Uuid
import heizige.kk.khatkit.app.core.ui.icons.chat.chat
import heizige.kk.khatkit.app.core.ui.icons.utility.edit
import heizige.kk.khatkit.app.core.ui.icons.utility.extension
import heizige.kk.khatkit.app.core.ui.icons.settings.settings as settingsIcon

/**
 * 侧边栏（工作区视图）。
 *
 * 角色不再在侧栏列出：切换角色走聊天页顶栏的角色 chip（AssistantPickerSheet），
 * 管理角色走侧栏头部的编辑圆钮。侧栏主体只显示工作区分组 —— 可折叠，
 * 组头带「活跃会话数」（正在生成的 Agent 数）徽标。
 */
@Composable
internal fun ChatDrawerContent(
    navController: Navigator,
    vm: ChatViewModel?,
    settings: Settings,
    current: Conversation?,
    drawerVm: ChatDrawerViewModel,
    currentTab: ChatTab,
    onNewProjectTab: (String) -> Unit,
    sidebarState: MochiSidebarState? = null,
) {
    val scope = rememberCoroutineScope()
    val isPlayStore = rememberIsPlayStoreVersion()
    val tabs by drawerVm.tabs.collectAsStateWithLifecycle()
    val roleChats by drawerVm.roleChats.collectAsStateWithLifecycle()
    val projects by drawerVm.projects.collectAsStateWithLifecycle()
    val collapsed by drawerVm.collapsedProjects.collectAsStateWithLifecycle()
    val drawerListState = rememberLazyListState()

    // 角色工作区绑定：普通聊天 tab 的工作区跟随角色当前的 workspaceId（含打开后的变更）。
    val roleProjects = remember(settings.assistants) {
        settings.assistants.associate { it.id.toString() to it.workspaceId?.toString() }
    }
    val projectTabs = remember(tabs, roleProjects) { tabs.groupBy { it.projectId(roleProjects) } }
    val titles = remember(roleChats) { roleChats.associate { it.id.toString() to it.title } }

    // 正在生成的会话 ID 集：工作区组头用它显示「N 个 Agent 在干活」，行图标用它染色。
    val conversationJobs by drawerVm.jobs.collectAsStateWithLifecycle()
    val runningConversationIds =
        remember(conversationJobs) { conversationJobs.filterValues { it?.isActive == true }.keys }

    fun openTab(target: ChatTab, closing: ChatTab? = null) {
        scope.launch {
            val switch = !currentTab.matches(target)
            if (switch) drawerVm.prepareTab(target)
            if (closing != null) drawerVm.closeTab(closing)
            sidebarState?.close()
            if (switch) navController.clearAndNavigate(target.route)
        }
    }

    // 侧栏搜索（MochiSidebarHeader 的搜索框）：关键字非空 = 搜索态，
    // 检索当前角色下所有会话的消息正文（FTS 命中），点命中行跳进会话并定位 nodeId；
    // 关键字为空回到工作区列表。角色入口不在侧栏，结果不再显示角色名分节。
    val searchKeyword by drawerVm.searchKeyword.collectAsStateWithLifecycle()
    val messageSearch by drawerVm.messageSearch.collectAsStateWithLifecycle()

    val openMessageHit: (MessageSearchResult) -> Unit = { hit ->
        val conversationId = runCatching { Uuid.parse(hit.conversationId) }.getOrNull()
        if (conversationId != null) {
            sidebarState?.close()
            navigateToChatPage(navController, conversationId, nodeId = runCatching { Uuid.parse(hit.nodeId) }.getOrNull())
        }
    }

    // 更新卡片可见性计时
    val updateCheckDisabledUntil = settings.displaySetting.updateCheckDisabledUntilEpochMillis
    var updateChecksEnabled by remember(updateCheckDisabledUntil) { mutableStateOf(updateCheckDisabledUntil <= System.currentTimeMillis()) }
    LaunchedEffect(updateCheckDisabledUntil) {
        while (true) {
            val remaining = updateCheckDisabledUntil - System.currentTimeMillis()
            if (remaining <= 0) {
                updateChecksEnabled = true
                break
            }
            updateChecksEnabled = false
            delay(minOf(remaining, 60 * 60 * 1_000L))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 顶部：搜索框 + 角色管理圆钮（侧栏不再列角色，圆钮进管理页）
        MochiSidebarHeader(
            query = searchKeyword,
            onQueryChange = drawerVm::updateSearchKeyword,
            placeholder = stringResource(R.string.chat_page_search_chats),
        ) {
            MochiSidebarHeaderButton(onClick = { navController.navigate(Screen.Assistant) }) {
                Icon(
                    imageVector = edit,
                    contentDescription = null,
                    tint = MochiTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        // 中间主体：搜索态或工作区列表
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            if (searchKeyword.isNotBlank()) {
                // 搜索态：命中当前角色会话的消息正文，点命中行跳进会话并定位 nodeId。
                // 角色不在侧栏列出，结果不显示角色名分节（roleName = null）。
                DrawerMessageSearchList(
                    keyword = searchKeyword,
                    state = messageSearch,
                    roleName = null,
                    groupByConversation = false,
                    contentPadding = DrawerListPadding,
                    listTag = "drawer_role_search_list",
                    onOpenHit = openMessageHit,
                    onOpenConversation = { conversation ->
                        sidebarState?.close()
                        navigateToChatPage(navController, conversation.id)
                    },
                )
            } else {
                WorkspaceDrawerList(
                    listState = drawerListState,
                    vm = vm,
                    showUpdateCard = vm != null && updateChecksEnabled && !isPlayStore,
                    settings = settings,
                    currentTab = currentTab,
                    projectTabs = projectTabs,
                    tabs = tabs,
                    titles = titles,
                    projects = projects,
                    collapsed = collapsed,
                    runningConversationIds = runningConversationIds,
                    roleProjects = roleProjects,
                    onSelectTab = ::openTab,
                    onCloseTab = { tab ->
                        // 关闭当前标签页：先找邻居再关闭，让用户不会停留在已关闭的 tab
                        if (currentTab.matches(tab)) {
                            val next = projectTabs[tab.projectId(roleProjects)].orEmpty().neighbourOf(tab)
                                ?: tabs.neighbourOf(tab)
                            openTab(next ?: ChatTab(Uuid.random().toString()), closing = tab)
                        } else {
                            drawerVm.closeTab(tab)
                        }
                    },
                    onExpand = drawerVm::setProjectExpanded,
                    onNewProjectTab = onNewProjectTab,
                    onOpenCardRuns = {
                        sidebarState?.close()
                        navController.navigate(Screen.CardRuns)
                    },
                    onOpenHistory = {
                        sidebarState?.close()
                        navController.navigate(Screen.History)
                    },
                    onOpenCli = { id ->
                        sidebarState?.close()
                        navController.navigate(Screen.OrcaCli(id))
                    },
                    onManageWorkspaces = {
                        sidebarState?.close()
                        navController.navigate(Screen.Workspaces)
                    },
                    onBackupReminder = { navController.navigate(Screen.Backup) },
                )
            }
        }
        // 底部：设置 + Orca 入口
        MochiSidebarProfileRow(
            name = stringResource(R.string.app_name),
            subtitle = stringResource(R.string.settings),
            onClick = { navController.navigate(Screen.Setting) },
            avatar = {
                Box(
                    modifier = Modifier.size(32.dp).background(MochiTheme.colorScheme.primaryContainer, MochiCapsule),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = settingsIcon,
                        contentDescription = null,
                        tint = MochiTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                }
            },
            trailing = {
                val title = stringResource(R.string.orca_page_title)
                val nav = LocalKkNavController.current
                MochiIconButton(
                    modifier = Modifier.testTag("drawer_orca")
                        .semantics { contentDescription = title }
                        .mochiNavSource("drawer-orca", 22.dp, MochiTheme.colorScheme.primaryContainer),
                    size = 44.dp,
                    onClick = {
                        sidebarState?.close()
                        nav?.navigate(Screen.Orca, source = "drawer-orca") ?: navController.navigate(Screen.Orca)
                    },
                ) { MochiLucideIcon("panels-top-left") }
            },
            modifier = Modifier.testTag("drawer_profile_row"),
        )
    }
}

/**
 * 工作区列表（侧栏主体）：功能入口行 + 按工作区分组的会话 tab，
 * 组头显示活跃会话数（正在生成的 Agent 数），行图标对运行中的会话染色。
 */
@Composable
private fun WorkspaceDrawerList(
    listState: androidx.compose.foundation.lazy.LazyListState,
    vm: ChatViewModel?,
    showUpdateCard: Boolean,
    settings: Settings,
    currentTab: ChatTab,
    projectTabs: Map<String?, List<ChatTab>>,
    tabs: List<ChatTab>,
    titles: Map<String, String>,
    projects: List<WorkspaceEntity>,
    collapsed: List<String>,
    runningConversationIds: Set<Uuid>,
    roleProjects: Map<String, String?>,
    onSelectTab: (ChatTab) -> Unit,
    onCloseTab: (ChatTab) -> Unit,
    onExpand: (String, Boolean) -> Unit,
    onNewProjectTab: (String) -> Unit,
    onOpenCardRuns: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenCli: (String) -> Unit,
    onManageWorkspaces: () -> Unit,
    onBackupReminder: () -> Unit,
) {
    val reduceMotion = rememberKkReduceMotion()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("drawer_workspace_list")
            .kkScrollEdgeFade(listState)
            .mochiVelocityBlur(listState, enabled = !reduceMotion),
        state = listState,
        contentPadding = DrawerListPadding,
        flingBehavior = MochiScrollDefaults.flingBehavior(),
    ) {
        item("header") {
            Column {
                if (showUpdateCard && vm != null) UpdateCard(vm)
                BackupReminderCard(settings = settings, onClick = onBackupReminder)
                MochiSidebarItem(
                    title = stringResource(R.string.card_runs_title),
                    onClick = onOpenCardRuns,
                    leading = { DrawerRowIcon(extension) },
                    modifier = Modifier.testTag("drawer_card_runs"),
                )
                MochiSidebarItem(
                    title = stringResource(R.string.history_page_title),
                    onClick = onOpenHistory,
                    leading = { DrawerRowIcon(chat) },
                    modifier = Modifier.testTag("drawer_history"),
                )
            }
        }
        drawerProjects(
            projects = projects,
            tabs = projectTabs,
            current = currentTab,
            titles = titles,
            collapsed = collapsed,
            runningConversationIds = runningConversationIds,
            onExpand = onExpand,
            onSelect = onSelectTab,
            onClose = onCloseTab,
            onNew = onNewProjectTab,
            onCli = onOpenCli,
            onManage = onManageWorkspaces,
        )
    }
}

/** 侧栏功能行的前导图标：与 Mochi 示例同一尺寸（20dp），次要文字色 */
@Composable
private fun DrawerRowIcon(icon: ImageVector) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MochiTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
    )
}

// 侧栏列表的留白：上下缘有渐隐遮罩，底部照 Mochi 示例留 12dp
private val DrawerListPadding = PaddingValues(bottom = 12.dp)

// ---------------------------------------------------------------------------
// 抽屉搜索态：消息正文检索结果（FTS 命中）
// ---------------------------------------------------------------------------

private fun highlightedSnippet(snippet: String, highlight: Color): AnnotatedString =
    buildAnnotatedString {
        var index = 0
        while (index < snippet.length) {
            val start = snippet.indexOf('[', index)
            if (start < 0) { append(snippet.substring(index)); return@buildAnnotatedString }
            if (start > index) append(snippet.substring(index, start))
            val end = snippet.indexOf(']', start + 1)
            if (end < 0) { append(snippet.substring(start)); return@buildAnnotatedString }
            withStyle(SpanStyle(background = highlight)) { append(snippet.substring(start + 1, end)) }
            index = end + 1
        }
    }

@Composable
private fun drawerSearchTimeLabel(instant: Instant): String {
    val local = instant.atZone(ZoneId.systemDefault())
    val today = LocalDate.now()
    return when (local.toLocalDate()) {
        today -> local.format(DateTimeFormatter.ofPattern("HH:mm"))
        today.minusDays(1) -> stringResource(R.string.common_yesterday)
        else -> local.format(DateTimeFormatter.ofPattern("M/d"))
    }
}

@Composable
private fun DrawerMessageSearchList(
    keyword: String,
    state: DrawerMessageSearchState,
    roleName: String?,
    groupByConversation: Boolean,
    contentPadding: PaddingValues,
    listTag: String,
    onOpenHit: (MessageSearchResult) -> Unit,
    onOpenConversation: (Conversation) -> Unit,
) {
    val highlight = MochiTheme.colorScheme.tertiaryContainer
    val muted = MochiTheme.colorScheme.onSurfaceVariant
    val bodyStyle = MochiTheme.textStyles.body
    val footnote = MochiTheme.textStyles.labelSmall
    val grouped = remember(state.hits) { state.hits.groupBy { it.conversationId } }
    val pending = state.searching || state.keyword != keyword
    val hasAny = grouped.isNotEmpty() || state.titleFallback.isNotEmpty()
    val listState = rememberLazyListState()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag(listTag)
            .kkScrollEdgeFade(listState)
            .mochiVelocityBlur(listState, enabled = !rememberKkReduceMotion()),
        state = listState,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        flingBehavior = MochiScrollDefaults.flingBehavior(),
    ) {
        roleName?.let { name ->
            item("search-role") {
                Text(
                    text = name,
                    style = footnote,
                    color = muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                )
            }
        }
        when {
            pending -> item("search-pending") {
                Text(
                    text = stringResource(R.string.chat_drawer_search_searching),
                    style = bodyStyle,
                    color = muted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                )
            }
            !hasAny -> item("search-empty") {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp)) {
                    Text(stringResource(R.string.chat_drawer_search_empty), style = bodyStyle, color = muted)
                    Text(
                        text = stringResource(R.string.chat_drawer_search_empty_hint),
                        style = footnote, color = muted,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
            else -> {
                if (grouped.isNotEmpty()) {
                    item("search-heading") {
                        Text(
                            text = stringResource(
                                R.string.chat_drawer_search_hits_heading,
                                state.hits.size, grouped.size, DRAWER_SEARCH_HIT_LIMIT,
                            ),
                            style = footnote, color = muted,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                        )
                    }
                    if (groupByConversation) {
                        grouped.entries.forEach { (conversationId, hits) ->
                            val head = hits.first()
                            item("conv-$conversationId") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = head.title.ifBlank { stringResource(R.string.chat_drawer_unnamed_conversation) },
                                        style = MochiTheme.textStyles.titleMedium,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(drawerSearchTimeLabel(head.updateAt), style = footnote, color = muted, maxLines = 1)
                                }
                            }
                            items(hits, key = { "hit-${it.conversationId}-${it.nodeId}-${it.messageId}" }, contentType = { "message-hit" }) { hit ->
                                DrawerSearchHitRow(hit, showTitle = false, highlight, onClick = { onOpenHit(hit) })
                            }
                        }
                    } else {
                        items(state.hits, key = { "hit-${it.conversationId}-${it.nodeId}-${it.messageId}" }, contentType = { "message-hit" }) { hit ->
                            DrawerSearchHitRow(hit, showTitle = true, highlight, onClick = { onOpenHit(hit) })
                        }
                    }
                }
                if (state.titleFallback.isNotEmpty()) {
                    item("fallback-heading") {
                        Text(
                            text = stringResource(R.string.chat_drawer_search_title_fallback),
                            style = footnote, color = muted,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
                        )
                    }
                    items(state.titleFallback, key = { "title-${it.id}" }, contentType = { "title-fallback" }) { conversation ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MochiRoundedRectangle(10.dp))
                                .combinedClickable(onClick = { onOpenConversation(conversation) })
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = conversation.title.ifBlank { stringResource(R.string.chat_drawer_unnamed_conversation) },
                                style = bodyStyle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(drawerSearchTimeLabel(conversation.updateAt), style = footnote, color = muted, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerSearchHitRow(
    hit: MessageSearchResult,
    showTitle: Boolean,
    highlight: Color,
    onClick: () -> Unit,
) {
    val muted = MochiTheme.colorScheme.onSurfaceVariant
    val snippet = remember(hit.snippet, highlight) { highlightedSnippet(hit.snippet, highlight) }
    val time = drawerSearchTimeLabel(hit.updateAt)
    KkSurface(
        onClick = onClick,
        shape = MochiRoundedRectangle(10.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (showTitle) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = hit.title.ifBlank { stringResource(R.string.chat_drawer_unnamed_conversation) },
                        style = MochiTheme.textStyles.titleMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(time, style = MochiTheme.textStyles.labelSmall, color = muted, maxLines = 1)
                }
                Text(text = snippet, style = MochiTheme.textStyles.body, maxLines = 2, overflow = TextOverflow.Ellipsis)
            } else {
                Row(verticalAlignment = Alignment.Top) {
                    Text(text = snippet, style = MochiTheme.textStyles.body, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(time, style = MochiTheme.textStyles.labelSmall, color = muted, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}
