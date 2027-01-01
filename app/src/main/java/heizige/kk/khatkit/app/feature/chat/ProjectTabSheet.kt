package heizige.kk.khatkit.app.feature.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.datastore.findModelProviderName
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.ui.components.ai.AssistantChoiceRow
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.icons.chat.groups
import heizige.kk.khatkit.app.feature.chat.data.chatOnlyRole
import heizige.kk.khatkit.app.feature.orca.CliWorkspaceViewModel
import heizige.kk.khatkit.app.feature.orca.cliSectionsForWorkspace
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/** Workspace tabs require a bound role. Chat-only opens outside the workspace. */
@Composable
internal fun ProjectTabSheet(
    projectId: String?,
    settings: Settings,
    drawerVm: ChatDrawerViewModel,
    onChatOnly: () -> Unit,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onRole: (Assistant) -> Unit,
) {
    val projects by drawerVm.projects.collectAsStateWithLifecycle()
    val project = projects.find { it.id == projectId }
    val nav = LocalNavController.current
    PrimaryBottomSheet(
        visible = project != null,
        title = stringResource(R.string.chat_drawer_new_project_tab, project?.name.orEmpty()),
        imageVector = groups,
        scrollable = false,
        onDismiss = onDismiss,
    ) {
        if (project == null) return@PrimaryBottomSheet
        val vm: CliWorkspaceViewModel = hiltViewModel()
        val terminals by vm.terminals.allSessions.collectAsStateWithLifecycle()
        val cli = cliSectionsForWorkspace(
            spaces = listOf(project), space = project, tabs = terminals[project.root],
            vm = vm, onSelect = {}, dismissPicker = onOpen, newProjectTab = true,
        )
        val roles = settings.assistants.filter { it.workspaceId?.toString() == project.id }
        val header = stringResource(R.string.role_drawer_section_roles)
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(MochiDefaults.SectionSpacing),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        ) {
            if (roles.isEmpty()) {
                item("bind-role") {
                    val role = settings.chatOnlyRole()
                    MochiListSection(header = stringResource(R.string.chat_page_folder_default)) {
                        MochiListRow(
                            title = chatOnlyActionTitle(role),
                            subtitle = if (role == null) stringResource(R.string.chat_drawer_without_workspace)
                            else stringResource(
                                R.string.chat_drawer_chat_with_role,
                                role.name.ifBlank { stringResource(R.string.assistant_page_default_assistant) },
                            ),
                            leading = { MochiLucideIcon("square-pen", tint = MochiTheme.colorScheme.primary) },
                            onClick = onChatOnly,
                        )
                        MochiListRow(
                            title = stringResource(R.string.role_drawer_manage_roles),
                            subtitle = stringResource(R.string.chat_drawer_bind_role),
                            leading = { MochiLucideIcon("users") },
                            chevron = true,
                            onClick = {
                                onOpen()
                                nav.navigate(Screen.Assistant)
                            },
                        )
                    }
                }
            } else {
                mochiListSection(key = "project-roles", header = header) {
                    rows(roles, key = { it.id.toString() }) { role ->
                        AssistantChoiceRow(
                            assistant = role,
                            defaultAssistantName = stringResource(R.string.assistant_page_default_assistant),
                            selected = false,
                            providerName = settings.findModelProviderName(role.chatModelId ?: settings.chatModelId),
                            subtitle = stringResource(R.string.chat_drawer_main_chat),
                            onClick = {
                                onOpen()
                                onRole(role)
                            },
                        )
                    }
                }
            }
            cli()
        }
    }
}
