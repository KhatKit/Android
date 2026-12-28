package heizige.kk.khatkit.app.core.ui.components.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import heizige.kk.khatkit.uikit.mochi.KkBarIconScope
import heizige.kk.khatkit.uikit.mochi.MochiButton
import heizige.kk.khatkit.uikit.mochi.MochiButtonVariant
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import heizige.kk.khatkit.uikit.mochi.MochiTextButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.darkColorScheme
import ui.feice.mochi.theme.lightColorScheme

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MochiButtonContentTest {
    @get:Rule val compose = createComposeRule()

    @Composable
    private fun CheckContent() {
        assertNotEquals(Color.Magenta, LocalContentColor.current)
        assertEquals(ui.feice.mochi.theme.LocalContentColor.current, LocalContentColor.current)
        assertEquals(ui.feice.mochi.theme.LocalTextStyle.current, LocalTextStyle.current)
    }

    @Test
    fun `material slots inherit mochi controls across theme and enabled changes`() {
        val dark = mutableStateOf(false)
        val enabled = mutableStateOf(true)
        compose.setContent {
            MochiTheme(colors = if (dark.value) darkColorScheme() else lightColorScheme(), systemBarAppearance = false) {
                CompositionLocalProvider(LocalContentColor provides Color.Magenta) {
                    Column {
                        MochiButton({}, enabled = enabled.value) { CheckContent() }
                        MochiButton({}, enabled = enabled.value, variant = MochiButtonVariant.Secondary) { CheckContent() }
                        MochiTextButton({}, enabled = enabled.value) { CheckContent() }
                        MochiIconButton({}, enabled = enabled.value) { CheckContent() }
                        KkBarIconScope { MochiIconButton({}, enabled = enabled.value) { CheckContent() } }
                    }
                }
            }
        }
        compose.runOnIdle { enabled.value = false }
        compose.runOnIdle { dark.value = true }
        compose.runOnIdle { enabled.value = true }
        compose.waitForIdle()
    }
}
