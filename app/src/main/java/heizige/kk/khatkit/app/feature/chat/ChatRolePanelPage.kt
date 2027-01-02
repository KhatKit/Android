package heizige.kk.khatkit.app.feature.chat

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.datastore.findModelById
import heizige.kk.khatkit.app.core.data.datastore.findModelProviderName
import heizige.kk.khatkit.app.core.data.datastore.getAssistantById
import heizige.kk.khatkit.app.core.data.datastore.team
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.hooks.EditState
import heizige.kk.khatkit.app.core.ui.hooks.EditStateContent
import heizige.kk.khatkit.app.core.ui.hooks.useEditState
import heizige.kk.khatkit.app.core.util.navigateToChatPage
import heizige.kk.khatkit.app.feature.assistant.detail.AssistantProfileCard
import heizige.kk.khatkit.app.feature.chat.data.RolePanelRenameTarget
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.uuid.Uuid

/** 角色面板。权限与重命名作用于传入的会话。 */
@Composable
fun ChatRolePanelPage(roleId: String, conversationId: String? = null) {
    // 同 ChatPage：key 要带 roleId，否则不同角色的面板复用同一个 ViewModel。
    val vm: ChatRolePanelViewModel = hiltViewModel<ChatRolePanelViewModel, ChatRolePanelViewModel.Factory>(
        key = "role-panel-$roleId",
        creationCallback = { it.create(roleId) }
    )
    val appSettings by vm.settings.collectAsStateWithLifecycle()
    val roleChats by vm.roleChats.collectAsStateWithLifecycle()
    val navController = LocalNavController.current

    val roleUuid = remember(roleId) { runCatching { Uuid.parse(roleId) }.getOrNull() }
    val currentConversationUuid = remember(conversationId) {
        conversationId?.let { runCatching { Uuid.parse(it) }.getOrNull() }
    }
    val role = roleUuid?.let { appSettings.getAssistantById(it) }

    // 角色不存在时给**可见提示**，不静默回退到「当前角色」（那样面板显示的角色和顶栏不一致）。
    if (role == null) {
        MochiLazyCompactTitleScaffold(
            title = stringResource(R.string.chat_role_panel_title),
            navigationIcon = { MochiBackButton(onClick = { navController.popBackStack() }) },
        ) {
            item {
                MochiEmptyState(
                    title = stringResource(R.string.chat_role_panel_role_missing),
                    message = stringResource(R.string.chat_role_panel_role_missing_desc),
                )
            }
        }
        return
    }

    val model = appSettings.findModelById(role.chatModelId ?: appSettings.chatModelId)
    val roleName = role.name.ifBlank { stringResource(R.string.assistant_page_default_assistant) }
    val modelName = model?.displayName ?: stringResource(R.string.chat_role_panel_no_model)

    // 「重命名当前聊天」的可用性/初始标题：取 DB 全量会话（带 messageNodes），
    // 历史列表那些行没有节点，判断不了「有没有消息」。
    var renameTarget by remember(currentConversationUuid) {
        mutableStateOf<RolePanelRenameTarget?>(null)
    }
    LaunchedEffect(currentConversationUuid) {
        renameTarget = currentConversationUuid?.let { vm.loadRenameTarget(it) }
    }
    val renameState = useEditState<String> { title ->
        currentConversationUuid?.let { id ->
            vm.renameConversation(id, title)
            renameTarget = renameTarget?.copy(title = title.trim())
        }
    }
    ChatTitleEditDialog(renameState)

    // 「新建聊天」时角色已被删除（设置里没了）：不静默失败，落一条可见提示。
    var roleGoneHint by remember { mutableStateOf(false) }
    val historyTitle = stringResource(R.string.chat_role_panel_section_history)
    MochiLazyCompactTitleScaffold(
        title = stringResource(R.string.chat_role_panel_title),
        navigationIcon = { MochiBackButton(onClick = { navController.popBackStack() }) },
    ) {
        item(key = "profile") {
            AssistantProfileCard(
                assistant = role,
                title = roleName,
                providerName = appSettings.findModelProviderName(role.chatModelId ?: appSettings.chatModelId),
                modelName = modelName,
                description = role.systemPrompt.take(120),
            )
        }
        item(key = "role") {
            MochiListSection(header = stringResource(R.string.chat_role_panel_section_role)) {
                MochiListRow(
                    title = stringResource(R.string.chat_role_panel_role_settings),
                    subtitle = stringResource(R.string.chat_role_panel_role_settings_desc),
                    leading = { MochiLucideIcon("settings") },
                    chevron = true,
                    onClick = { navController.navigate(Screen.AssistantDetail(roleId)) },
                )
                MochiListRow(
                    title = stringResource(R.string.chat_role_panel_prompt),
                    subtitle = stringResource(R.string.chat_role_panel_prompt_desc),
                    leading = { MochiLucideIcon("message-square") },
                    chevron = true,
                    onClick = { navController.navigate(Screen.AssistantPrompt(roleId)) },
                )
                MochiListRow(
                    title = stringResource(R.string.chat_role_panel_memory),
                    subtitle = stringResource(R.string.chat_role_panel_memory_desc),
                    leading = { MochiLucideIcon("brain") },
                    chevron = true,
                    onClick = { navController.navigate(Screen.AssistantMemory(roleId)) },
                )
            }
        }
        if (currentConversationUuid != null) {
            item(key = "team-$currentConversationUuid") {
                ConversationTeamPanel(
                    actor = role.id,
                    team = appSettings.team(currentConversationUuid),
                    update = { vm.updateTeam(currentConversationUuid, it) },
                    save = { id, name, duties, promote -> vm.saveRole(currentConversationUuid, id, name, duties, promote) },
                )
            }
        }
        if (roleChats.isEmpty()) {
            item(key = "empty-history") {
                MochiListSection(header = historyTitle, animateHeight = false) {
                    MochiEmptyState(
                        title = stringResource(R.string.chat_role_panel_history_empty),
                        message = stringResource(R.string.chat_role_panel_history_empty_desc),
                    )
                }
            }
        } else {
            mochiListSection(key = "history", header = historyTitle) {
                rows(roleChats, key = { it.id.toString() }) { conversation ->
                    MochiListRow(
                        title = conversation.title.ifBlank { stringResource(R.string.chat_page_new_chat) },
                        subtitle = rolePanelTimeLabel(conversation.updateAt),
                        leading = { MochiLucideIcon("message-circle") },
                        chevron = true,
                        onClick = { navigateToChatPage(navController, conversation.id) },
                    )
                }
            }
        }
        item(key = "actions") {
            val canRename = renameTarget?.canRename == true
            MochiListSection(
                header = stringResource(R.string.chat_role_panel_section_actions),
                footer = if (roleGoneHint) stringResource(R.string.chat_role_panel_role_missing) else null,
            ) {
                MochiListRow(
                    title = stringResource(R.string.chat_role_panel_new_chat),
                    subtitle = stringResource(R.string.chat_role_panel_new_chat_desc),
                    leading = { MochiLucideIcon("plus") },
                    onClick = {
                        vm.startNewChat { started ->
                            if (started) navigateToChatPage(navController) else roleGoneHint = true
                        }
                    },
                )
                MochiListRow(
                    title = stringResource(R.string.chat_role_panel_rename_chat),
                    subtitle = stringResource(
                        if (canRename) R.string.chat_role_panel_rename_chat_desc
                        else R.string.chat_role_panel_rename_chat_unavailable
                    ),
                    leading = { MochiLucideIcon("pencil") },
                    enabled = canRename,
                    onClick = { renameState.open(renameTarget?.title.orEmpty()) },
                )
            }
        }
    }
}

@Composable
internal fun ChatTitleEditDialog(renameState: EditState<String>) {
    MochiDialog(
        visible = renameState.isEditing,
        onDismissRequest = renameState::dismiss,
        title = stringResource(R.string.chat_page_edit_title),
        actions = persistentListOf(
            MochiDialogAction(
                label = stringResource(R.string.chat_page_cancel),
                role = MochiDialogActionRole.Cancel,
            ),
            MochiDialogAction(
                label = stringResource(R.string.chat_page_save),
                role = MochiDialogActionRole.Primary,
                onClick = renameState::confirm,
            ),
        ),
        dismissOnOutsideTap = true,
    ) {
        renameState.EditStateContent { value, onUpdate ->
            MochiTextField(
                value = value,
                onValueChange = onUpdate,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
        }
    }
}

private fun rolePanelTimeLabel(instant: Instant): String {
    val local = instant.atZone(ZoneId.systemDefault())
    val today = LocalDate.now()
    return when (local.toLocalDate()) {
        today -> local.format(DateTimeFormatter.ofPattern("HH:mm"))
        else -> local.format(DateTimeFormatter.ofPattern("M/d"))
    }
}
