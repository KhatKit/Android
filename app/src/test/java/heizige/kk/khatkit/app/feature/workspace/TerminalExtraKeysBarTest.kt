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
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
@Config(application = Application::class, sdk = [35], qualifiers = "en-w390dp-h844dp-xhdpi")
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
        key("Esc").performClick()
        key("Tab").performClick()
        fun icon(label: String) = compose.onNodeWithContentDescription(label).performScrollTo()
        icon("Direction pad").performClick()
        listOf("Left", "Down", "Up", "Right", "Enter", "Backspace", "Clear screen").forEach {
            compose.onNodeWithContentDescription(it).performClick()
        }
        icon("Shortcuts").performClick()
        key("Alt").assertIsNotSelected().performClick()
        key("Alt").assertIsSelected()
        listOf("Home", "End", "PgUp", "PgDn", "⇧Tab").forEach { key(it).performClick() }
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("-"))
        listOf("-", "/", "|").forEach { key(it).performClick() }
        compose.runOnIdle {
            assertEquals(
                listOf("\u001B", "\t", "\u001B[D", "\u001B[B", "\u001B[A", "\u001B[C", "\r", "\u007f", "\u000c",
                    "\u001B[H", "\u001B[F", "\u001b[5~", "\u001b[6~", "\u001b[Z", "-", "/", "|"),
                sent,
            )
        }
    }

    @Test fun customKeysSendOnlyKeySequences() {
        assertEquals("\u001b[Z", shortcutSequence("Shift+Tab"))
        assertEquals("\u0003", shortcutSequence("Ctrl+C"))
        assertEquals("\u001bb", shortcutSequence("Alt+B"))
        assertEquals("\u001bOP", shortcutSequence("F1"))
        assertEquals("\u001b[24~", shortcutSequence("F12"))
        assertNull(shortcutSequence("F13"))
        assertNull(shortcutSequence("Ctrl+C\nexit"))
    }

    @Test fun codexShortcutsAndUserKeyWriteToCurrentSession() {
        val sent = mutableListOf<String>()
        compose.setContent {
            MochiTheme(colors = darkColorScheme(), systemBarAppearance = false) {
                TerminalExtraKeysBar(false, false, {}, {}, { sent.add(it) }, agent = "codex")
            }
        }
        compose.onNodeWithContentDescription("Shortcuts").performScrollTo().performClick()
        listOf("Stop", "Queue", "Edit", "Interrupt", "Clear screen", "Search history", "End input", "Suspend", "Delete word", "Add").forEach {
            compose.onNodeWithText(it).performScrollTo().performClick()
        }
        compose.onNode(hasSetTextAction()).performTextInput("Ctrl+A")
        compose.onNodeWithText("Add shortcut").performClick()
        compose.onNodeWithText("Ctrl+A").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(listOf("\u001b", "\t", "\u001b[1;2D", "\u0003", "\u000c", "\u0012", "\u0004", "\u001a", "\u0017", "\u0001"), sent)
        }
    }
}
