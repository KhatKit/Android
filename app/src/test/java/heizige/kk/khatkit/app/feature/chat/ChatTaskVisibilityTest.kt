package heizige.kk.khatkit.app.feature.chat

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.navigation3.runtime.NavKey
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.datastore.DisplaySetting
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.context.Navigator
import heizige.kk.khatkit.app.core.util.JsonInstant
import heizige.kk.khatkit.app.feature.chat.components.ui.AgentTaskPanel
import heizige.kk.khatkit.app.feature.chat.data.AgentCall
import heizige.kk.khatkit.app.feature.chat.data.AgentEvidence
import heizige.kk.khatkit.app.feature.chat.data.AgentTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChatTaskVisibilityTest {
    @get:Rule val compose = createComposeRule()

    @Test fun oldSettingsShowProgressAndOptOutPersists() {
        val old = JsonInstant.decodeFromString<DisplaySetting>("{}")
        assertTrue(old.showChatTaskProgress)
        val saved = JsonInstant.encodeToString(old.copy(showChatTaskProgress = false))
        assertFalse(JsonInstant.decodeFromString<DisplaySetting>(saved).showChatTaskProgress)
    }

    @Test fun closingProgressDoesNotStopOrResumeTheTask() {
        val task = AgentTask(branch = "a", goal = "test", project = "p", codingRun = null,
            plan = listOf("[x] read", "[ ] check"))
        val hidden = mutableStateOf(false)
        var controls = 0
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                if (!hidden.value) {
                    AgentTaskPanel(task, true, emptyList(), Modifier, onHide = { hidden.value = true }) { controls++ }
                }
            }
        }
        val label = RuntimeEnvironment.getApplication().getString(R.string.chat_task_hide)
        compose.onNodeWithContentDescription(label).performTouchInput { click() }
        compose.onNodeWithContentDescription(label).assertDoesNotExist()
        compose.runOnIdle {
            assertTrue(hidden.value)
            assertEquals(0, controls)
            hidden.value = false
        }
        compose.onNodeWithContentDescription(label).performClick()
        compose.onNodeWithContentDescription(label).assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, controls) }
    }

    @Test fun setupOpensOnlyThisAssistantsSettingsAndNeverResumesTheTask() {
        val task = AgentTask(branch = "a", goal = "test", project = "p", codingRun = null, state = "finished",
            calls = listOf(AgentCall("lookup", "tool_search", "{}", result = "ref",
                evidence = AgentEvidence("automatic", "tool", outcome = "returned_unverified", code = "FOLDER_REQUIRED"))))
        val stack = mutableListOf<NavKey>()
        val navigator = Navigator(stack)
        var controls = 0
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                CompositionLocalProvider(LocalNavController provides navigator) {
                    AgentTaskPanel(task, false, emptyList(), Modifier, assistantId = "owner", onHide = {}) { controls++ }
                }
            }
        }
        val app = RuntimeEnvironment.getApplication()
        compose.onNodeWithText(app.getString(R.string.agent_setup_title)).performClick()
        compose.runOnIdle { assertTrue(stack.isEmpty()) }
        compose.onNodeWithText(app.getString(R.string.agent_setup_manual)).performClick()
        compose.runOnIdle {
            assertEquals(listOf(Screen.AssistantInjections("owner")), stack)
            assertEquals(0, controls)
        }
    }
}
