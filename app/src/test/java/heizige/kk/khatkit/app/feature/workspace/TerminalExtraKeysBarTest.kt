package heizige.kk.khatkit.app.feature.workspace

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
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
class TerminalExtraKeysBarTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun modifiersAndEscapeSequencesSurviveThemeSwitchAndHorizontalScroll() {
        val ctrl = mutableStateOf(false)
        val alt = mutableStateOf(false)
        val dark = mutableStateOf(false)
        val sent = mutableListOf<String>()
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                MochiTheme(colors = if (dark.value) darkColorScheme() else lightColorScheme(), systemBarAppearance = false) {
                    Box(Modifier.width(240.dp)) {
                        TerminalExtraKeysBar(
                            ctrl.value, alt.value,
                            onControlToggle = { ctrl.value = !ctrl.value },
                            onAltToggle = { alt.value = !alt.value },
                            onSendText = { sent.add(it) },
                        )
                    }
                }
            }
        }
        // Mochi exposes text separately. Measure the actionable button, not its glyph bounds.
        fun key(label: String) = compose.onNode(
            hasClickAction() and (hasText(label) or hasAnyDescendant(hasText(label))),
        ).performScrollTo()
            .assertHeightIsAtLeast(44.dp).assertWidthIsAtLeast(44.dp)
        key("Ctrl").assertIsNotSelected().performClick()
        compose.runOnIdle { dark.value = true }
        key("Ctrl").assertIsSelected()
        key("Alt").assertIsNotSelected().performClick()
        key("Alt").assertIsSelected()
        listOf("Esc", "Tab", "-", "/", "|", "←", "↓", "↑", "→", "Home", "End").forEach {
            key(it).performClick()
        }
        compose.runOnIdle {
            assertEquals(
                listOf("\u001B", "\t", "-", "/", "|", "\u001B[D", "\u001B[B", "\u001B[A", "\u001B[C", "\u001B[H", "\u001B[F"),
                sent,
            )
        }
    }
}
