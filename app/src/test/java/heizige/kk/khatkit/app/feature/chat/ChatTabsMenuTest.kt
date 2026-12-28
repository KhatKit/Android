package heizige.kk.khatkit.app.feature.chat

import android.app.Application
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import heizige.kk.khatkit.app.CliChatTarget
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.feature.chat.data.ChatTab
import org.junit.Assert.assertEquals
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
    fun selectAndCloseAreIndependentForBothChatTypes() {
        val app = RuntimeEnvironment.getApplication()
        val conversation = Conversation.ofId(Uuid.random()).copy(title = "Notes")
        val chat = ChatTab(conversation.id.toString())
        val cli = ChatTab("b", CliChatTarget("work", "codex", "session"), "Project")
        val settings = Settings()
        val selected = mutableListOf<ChatTab>()
        val closed = mutableListOf<ChatTab>()
        val actions = mutableListOf<String>()
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                ChatTabsMenu(
                    tabs = listOf(chat, cli), current = chat, conversations = listOf(conversation),
                    settings = settings, onSelect = { selected += it }, onClose = { closed += it },
                    onNew = { actions += "new" }, onCli = { actions += "cli" }, onBack = { actions += "back" },
                )
            }
        }
        val cliTitle = app.getString(R.string.orca_page_chat_shortcut, app.getString(R.string.orca_cli_codex), 2, "Project")
        compose.onNodeWithText(conversation.title).assertIsSelected()
        for ((i, title) in listOf(cliTitle, conversation.title).withIndex()) {
            compose.onNodeWithText(title).performClick()
            compose.waitForIdle()
            assertEquals(i + 1, selected.size)
            val close = compose.onNodeWithContentDescription(app.getString(R.string.chat_drawer_close_tab, title))
                .assertHasClickAction()
            if (i == 0) close.performTouchInput { click() } else close.performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            assertEquals(i + 1, closed.size)
        }
        compose.onNodeWithText(app.getString(R.string.chat_drawer_new_tab)).performClick()
        compose.onNodeWithText(app.getString(R.string.orca_page_external_cli)).performClick()
        compose.onNodeWithContentDescription(app.getString(R.string.back)).performClick()
        assertEquals(listOf(cli, chat), selected)
        assertEquals(listOf(cli, chat), closed)
        assertEquals(listOf("new", "cli", "back"), actions)
    }
}
