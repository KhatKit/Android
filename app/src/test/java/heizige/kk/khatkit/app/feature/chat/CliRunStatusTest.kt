package heizige.kk.khatkit.app.feature.chat

import android.app.Application
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import heizige.kk.khatkit.app.R
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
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

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CliRunStatusTest {
    @get:Rule val compose = createComposeRule()

    private fun text(id: Int) = compose.onNodeWithText(RuntimeEnvironment.getApplication().getString(id))

    private val decisions = mutableListOf<Boolean>()
    private lateinit var back: OnBackPressedDispatcher

    private fun showApproval() {
        val request = buildJsonObject { put("description", "Read README.md") }
        compose.setContent {
            back = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                CliRunStatus("Codex", "read", request, decisions::add, onStop = null)
            }
        }
    }

    @Test
    fun `allow sends only one decision even when the dialog dismisses`() {
        showApproval()
        text(R.string.approval_allow_once).performClick()
        compose.runOnIdle { assertEquals(listOf(true), decisions) }
    }

    @Test
    fun `back keeps the request pending until explicitly denied`() {
        showApproval()
        compose.runOnIdle { back.onBackPressed() }
        text(R.string.approval_allow_once).assertDoesNotExist()
        assertEquals(emptyList<Boolean>(), decisions)
        text(R.string.workspace_detail_tool_approval).performClick()
        text(R.string.approval_deny).performClick()
        compose.runOnIdle { assertEquals(listOf(false), decisions) }
    }
}
