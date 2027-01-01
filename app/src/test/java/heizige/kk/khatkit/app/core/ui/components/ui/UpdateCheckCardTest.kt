package heizige.kk.khatkit.app.core.ui.components.ui

import android.app.Application
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.util.UiState
import heizige.kk.khatkit.app.core.util.UpdateCheckResponse
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.darkColorScheme
import ui.feice.mochi.theme.lightColorScheme

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UpdateCheckCardTest {
    @get:Rule val compose = createComposeRule()

    @Test fun failureUsesLocalCopyAndRetryDisablesUntilResult() {
        val app = RuntimeEnvironment.getApplication()
        val raw = "unresolved-host".repeat(100)
        val state = mutableStateOf<UiState<UpdateCheckResponse>>(UiState.Error(UnknownHostException(raw)))
        var retries = 0
        var details = 0
        compose.setContent {
            val colors = if (state.value is UiState.Error) darkColorScheme() else lightColorScheme()
            MochiTheme(colors = colors, systemBarAppearance = false) {
                UpdateCheckCard(
                    state = state.value,
                    modifier = Modifier.width(280.dp),
                    onCheck = { retries++; state.value = UiState.Loading },
                    onOpenDetail = { details++ },
                )
            }
        }
        compose.onNodeWithText(raw).assertDoesNotExist()
        compose.onNodeWithText(app.getString(R.string.update_check_offline)).assertExists()
        compose.onNodeWithText(app.getString(R.string.setting_about_retry_action)).performClick()
        compose.onNodeWithText(app.getString(R.string.setting_about_checking_updates)).assertHasNoClickAction()
        compose.onNodeWithText(app.getString(R.string.setting_about_retry_action)).assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, retries)
            state.value = UiState.Success(UpdateCheckResponse(hasUpdate = true, latestVersion = "2"))
        }
        compose.onNodeWithText(app.getString(R.string.setting_about_update_action)).performClick()
        compose.runOnIdle {
            assertEquals(1, details)
            assertEquals(1, retries)
        }
    }
}
