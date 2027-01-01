package heizige.kk.khatkit.app.feature.chat

import android.app.Application
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import heizige.kk.khatkit.app.CliChatTarget
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.feature.chat.data.ChatTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.lightColorScheme
import kotlin.uuid.Uuid

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChatTabsMenuTest {
    @get:Rule val compose = createComposeRule()

    @Test
    @Config(qualifiers = "zh-w320dp-h640dp-xhdpi")
    fun blankChatUsesItsRoleAndStaysDistinctFromNewChat() {
        val role = Assistant(name = "Kitty")
        val chat = ChatTab("draft", assistantId = role.id.toString())
        val settings = Settings(assistantId = role.id, assistants = listOf(role))
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                WorkspaceDrawerList(
                    listState = rememberLazyListState(), vm = null, showUpdateCard = false, settings = settings,
                    currentTab = chat, projectTabs = mapOf(null to listOf(chat)), titles = emptyMap(),
                    projects = emptyList(), collapsed = emptyList(), runningConversationIds = emptySet(),
                    onSelectTab = {}, onCloseTab = {}, onExpand = { _, _ -> }, onChatOnly = {},
                    onNewProjectTab = {}, onOpenCardRuns = {}, onOpenHistory = {}, onOpenCli = {},
                    onManageWorkspaces = {}, onBackupReminder = {},
                )
            }
        }
        compose.onNodeWithText("新建聊天").assertHasClickAction().assertIsDisplayed()
        compose.onNodeWithText("Kitty").assertIsSelected().assertIsDisplayed()
        compose.onNodeWithText("聊天历史").assertHasClickAction().assertIsDisplayed()
        listOf("仅聊天", "新建聊天", "Kitty", "工作区", "创建工作区", "记录", "聊天历史", "任务").zipWithNext { a, b ->
            val first = compose.onNodeWithText(a).getUnclippedBoundsInRoot()
            val second = compose.onNodeWithText(b).getUnclippedBoundsInRoot()
            assertTrue("$a above $b", first.bottom <= second.top)
        }
    }

    @Test
    fun noProjectsAllowsChatAndKeepsWorkspaceCreationSeparate() {
        val app = RuntimeEnvironment.getApplication()
        var opened = 0
        var started = 0
        val chat = ChatTab("a", assistantId = "role", title = "Weekend plans")
        val selected = mutableListOf<ChatTab>()
        val closed = mutableListOf<ChatTab>()
        val settings = Settings()
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                LazyColumn {
                    drawerProjects(
                        projects = emptyList(), tabs = mapOf(null to listOf(chat)), current = chat,
                        titles = emptyMap(), collapsed = emptyList(), runningConversationIds = emptySet(),
                        onExpand = { _, _ -> }, onSelect = { selected += it }, onClose = { closed += it },
                        settings = settings, onChatOnly = { started++ },
                        onNew = { error("Unexpected project") }, onCli = { error("Unexpected CLI") },
                        onManage = { opened++ },
                    )
                }
            }
        }
        compose.onNodeWithText(app.getString(R.string.chat_drawer_chat_only)).assertExists()
        compose.onNodeWithText(app.getString(R.string.chat_role_panel_new_chat)).performClick()
        compose.onNodeWithText(chat.title).assertIsSelected().performClick()
        compose.onNodeWithText(chat.title).performTouchInput { longClick() }
        compose.onNodeWithText(app.getString(R.string.chat_drawer_close_tab_action)).performClick()
        compose.runOnIdle {
            assertEquals(1, started)
            assertEquals(0, opened)
            assertEquals(listOf(chat), selected)
            assertEquals(listOf(chat), closed)
        }
        compose.onNodeWithText(app.getString(R.string.workspace_page_create)).performClick()
        compose.runOnIdle { assertEquals(1, opened) }
    }

    @Test
    fun projectMenuTargetsItsOwnWorkspaceWithoutTogglingIt() {
        val app = RuntimeEnvironment.getApplication()
        val projects = listOf("One", "Two").map {
            WorkspaceEntity(id = it, name = it, root = "/$it", createdAt = 0L, updatedAt = 0L)
        }
        val collapsed = mutableStateListOf<String>()
        val created = mutableListOf<String>()
        var managed = 0
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                LazyColumn {
                    drawerProjects(
                        projects = projects,
                        tabs = mapOf(
                            "One" to listOf(ChatTab("a", title = "First")),
                            "Two" to listOf(ChatTab("b", CliChatTarget("Two", "codex"), title = "Second")),
                        ),
                        current = ChatTab("a"), titles = emptyMap(), collapsed = collapsed.toList(),
                        runningConversationIds = emptySet(),
                        onExpand = { id, expand -> if (expand) collapsed.remove(id) else collapsed.add(id) },
                        settings = Settings(), onChatOnly = {},
                        onSelect = {}, onClose = {}, onCli = {}, onNew = { created += it }, onManage = { managed++ },
                    )
                }
            }
        }
        compose.onNodeWithText("Two").performClick()
        compose.onNodeWithText("Second").assertDoesNotExist()
        compose.onNodeWithText("First").assertIsSelected()
        for (name in listOf("Two", "One", "One")) {
            compose.onNodeWithContentDescription(app.getString(R.string.chat_drawer_project_actions, name))
                .assertHasClickAction().performTouchInput { click() }
            compose.onNodeWithText(app.getString(R.string.chat_drawer_new_tab_action)).performClick()
        }
        compose.onNodeWithContentDescription(app.getString(R.string.chat_drawer_project_actions, "Two")).performClick()
        compose.onNodeWithText(app.getString(R.string.workspace_manage)).performClick()
        compose.waitForIdle()
        assertEquals(1, managed)
        assertEquals(listOf("Two"), collapsed.toList())
        assertEquals(listOf("Two", "One", "One"), created)
        compose.onNodeWithText("Two").performClick()
        compose.onNodeWithText("Second").assertExists()
    }

    @Test
    fun selectAndCloseAreIndependentForBothChatTypes() {
        val app = RuntimeEnvironment.getApplication()
        val conversation = Conversation.ofId(Uuid.random()).copy(title = "Notes")
        val chat = ChatTab(conversation.id.toString())
        val cli = ChatTab("b", CliChatTarget("work", "codex", "session"), "Project", title = "Fix sidebar")
        val project = WorkspaceEntity(id = "work", name = "Project", root = "/work", createdAt = 0L, updatedAt = 0L)
        val selected = mutableListOf<ChatTab>()
        val closed = mutableListOf<ChatTab>()
        val actions = mutableListOf<String>()
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                LazyColumn {
                    drawerProjects(
                        projects = listOf(project), tabs = mapOf(project.id to listOf(chat, cli)), current = chat,
                        titles = mapOf(chat.id to conversation.title), collapsed = emptyList(), runningConversationIds = emptySet(),
                        onExpand = { _, _ -> },
                        onSelect = { selected += it }, onClose = { closed += it },
                        settings = Settings(), onChatOnly = {},
                        onNew = {}, onCli = { actions += it }, onManage = {},
                    )
                }
            }
        }
        compose.onNodeWithText(conversation.title).assertIsSelected()
        for ((i, title) in listOf(cli.title, conversation.title).withIndex()) {
            compose.onNodeWithText(title).performClick()
            compose.waitForIdle()
            assertEquals(i + 1, selected.size)
            val close = compose.onNodeWithText(app.getString(R.string.chat_drawer_close_tab_action))
            close.assertDoesNotExist()
            compose.onNodeWithText(title).performTouchInput { longClick() }
            close.assertHasClickAction().performClick()
            compose.waitForIdle()
            assertEquals(i + 1, closed.size)
        }
        compose.onNodeWithContentDescription(app.getString(R.string.chat_drawer_project_actions, project.name)).performClick()
        compose.onNodeWithText(app.getString(R.string.agent_page_external_cli)).performClick()
        assertEquals(listOf(cli, chat), selected)
        assertEquals(listOf(cli, chat), closed)
        assertEquals(listOf(project.id), actions)
    }
}
