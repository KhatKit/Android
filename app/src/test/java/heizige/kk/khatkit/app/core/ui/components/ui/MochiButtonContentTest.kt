package heizige.kk.khatkit.app.core.ui.components.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsEnabled
import heizige.kk.khatkit.app.core.ui.theme.ProvideMaterial3Theme
import heizige.kk.khatkit.ui.UiSheetNavItem
import heizige.kk.khatkit.ui.UiSheetOptions
import heizige.kk.khatkit.uikit.KhatKitPageActions
import heizige.kk.khatkit.uikit.mochi.KkCard
import heizige.kk.khatkit.uikit.mochi.KkSurface
import heizige.kk.khatkit.uikit.mochi.KkBarIconScope
import heizige.kk.khatkit.uikit.mochi.KkExtendedFloatingActionButton
import heizige.kk.khatkit.uikit.mochi.KkFloatingActionButton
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
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiDialogDefaults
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
    fun `card actions keep labels and route one event after regrouping`() {
        val first = UiSheetNavItem("find", "Search", "search")
        val options = mutableStateOf(UiSheetOptions(topActions = listOf(first)))
        val enabled = mutableStateOf(false)
        val events = mutableListOf<String>()
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                Row {
                    KhatKitPageActions(options.value, { events.add(it) }, enabled.value)
                }
            }
        }
        compose.onNodeWithContentDescription("Search").assertIsNotEnabled()
        compose.runOnIdle { enabled.value = true }
        compose.onNodeWithContentDescription("Search").assertIsEnabled().performClick()
        compose.runOnIdle {
            options.value = UiSheetOptions.from(
                mapOf(
                    "top_actions" to listOf(
                        mapOf("id" to "find", "label" to "Search", "enabled" to false),
                        mapOf("id" to "create", "label" to "New"),
                    ),
                ),
            )
        }
        compose.onNodeWithContentDescription("Search").assertIsNotEnabled()
        compose.onNodeWithContentDescription("New").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf("find", "create"), events) }
    }

    @Test
    fun `nested surfaces bridge foreground colors and respect disabled actions`() {
        var taps = 0
        val enabled = mutableStateOf(false)
        val scheme = lightColorScheme()
        compose.setContent {
            MochiTheme(colors = scheme, systemBarAppearance = false) {
                KkCard(contentColor = scheme.primary) {
                    assertEquals(scheme.primary, LocalContentColor.current)
                    assertEquals(scheme.primary, ui.feice.mochi.theme.LocalContentColor.current)
                    KkSurface(
                        modifier = androidx.compose.ui.Modifier.testTag("action"),
                        enabled = enabled.value,
                        onClick = { taps++ },
                        contentColor = scheme.onErrorContainer,
                        color = scheme.errorContainer,
                    ) {
                        assertEquals(scheme.onErrorContainer, LocalContentColor.current)
                        assertEquals(scheme.onErrorContainer, ui.feice.mochi.theme.LocalContentColor.current)
                        androidx.compose.material3.Text("Action")
                    }
                    assertEquals(scheme.primary, LocalContentColor.current)
                }
            }
        }
        compose.onNodeWithTag("action").assertIsNotEnabled()
        compose.runOnIdle { enabled.value = true }
        compose.onNodeWithTag("action").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(1, taps) }
    }

    @Test
    fun `extended button updates both slots when server starts and disables while busy`() {
        val running = mutableStateOf(false)
        val busy = mutableStateOf(false)
        val scheme = darkColorScheme()
        var iconColor = Color.Unspecified
        var textColor = Color.Unspecified
        compose.setContent {
            MochiTheme(colors = scheme, systemBarAppearance = false) {
                CompositionLocalProvider(LocalContentColor provides Color.Magenta) {
                    KkExtendedFloatingActionButton(
                        modifier = androidx.compose.ui.Modifier.testTag("server"),
                        onClick = {},
                        enabled = !busy.value,
                        containerColor = if (running.value) scheme.errorContainer else scheme.primaryContainer,
                        contentColor = if (running.value) scheme.onErrorContainer else scheme.onPrimaryContainer,
                        icon = { CheckContent(); iconColor = LocalContentColor.current },
                        text = { CheckContent(); textColor = LocalContentColor.current },
                    )
                }
            }
        }
        compose.runOnIdle {
            assertEquals(scheme.onPrimaryContainer, iconColor)
            assertEquals(iconColor, textColor)
            busy.value = true
        }
        compose.onNodeWithTag("server").assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(iconColor, textColor)
            running.value = true
            busy.value = false
        }
        compose.runOnIdle {
            assertEquals(scheme.onErrorContainer, iconColor)
            assertEquals(iconColor, textColor)
        }
    }

    @Test
    fun `explicit mochi palettes reach legacy slots and preserve disabled foreground`() {
        val enabled = mutableStateOf(true)
        compose.setContent {
            MochiTheme(colors = darkColorScheme(), systemBarAppearance = false) {
                val palette = MochiButtonDefaults.destructiveColors(MochiButtonStyle.Text)
                val expected = if (enabled.value) palette.content else palette.disabledContent
                Column {
                    MochiButton({}, enabled = enabled.value, colors = palette) {
                        assertEquals(expected, LocalContentColor.current)
                    }
                    MochiTextButton({}, enabled = enabled.value, colors = palette) {
                        assertEquals(expected, LocalContentColor.current)
                    }
                    MochiIconButton({}, enabled = enabled.value, colors = palette) {
                        assertEquals(expected, LocalContentColor.current)
                    }
                    KkFloatingActionButton({}, containerColor = palette.container, contentColor = palette.content) {
                        assertEquals(palette.content, LocalContentColor.current)
                    }
                }
            }
        }
        compose.runOnIdle { enabled.value = false }
        compose.waitForIdle()
    }

    @Test
    fun `native buttons override page and card foreground even when disabled`() {
        val enabled = mutableStateOf(true)
        val dark = mutableStateOf(false)
        compose.setContent {
            val scheme = if (dark.value) darkColorScheme() else lightColorScheme()
            MochiTheme(colors = scheme, systemBarAppearance = false) {
                ProvideMaterial3Theme(amoled = dark.value) {
                    val palette = MochiButtonDefaults.colors()
                    val expected = if (enabled.value) palette.content else palette.disabledContent
                    Column {
                        ui.feice.mochi.basic.MochiButton({}, enabled = enabled.value) {
                            assertEquals(expected, LocalContentColor.current)
                        }
                        KkCard(contentColor = Color.Magenta) {
                            ui.feice.mochi.basic.MochiIconButton(
                                {}, enabled = enabled.value, style = MochiButtonStyle.Filled,
                            ) {
                                assertEquals(expected, LocalContentColor.current)
                            }
                            assertEquals(Color.Magenta, LocalContentColor.current)
                        }
                    }
                }
            }
        }
        compose.runOnIdle { enabled.value = false }
        compose.runOnIdle { dark.value = true }
        compose.runOnIdle { enabled.value = true }
        compose.waitForIdle()
    }

    @Test
    fun `dialog actions distinguish cancel confirm and destructive without recoloring body buttons`() {
        val danger = mutableStateOf(false)
        val enabled = mutableStateOf(true)
        var confirm = Color.Unspecified
        var cancel = Color.Unspecified
        var body = Color.Unspecified
        val scheme = lightColorScheme()
        var disabled = Color.Unspecified
        compose.setContent {
            MochiTheme(colors = scheme, systemBarAppearance = false) {
                ProvideMaterial3Theme(amoled = false) {
                    disabled = MochiButtonDefaults.colors().disabledContent
                    AppDialog(
                        onDismissRequest = {},
                        destructive = danger.value,
                        text = { MochiTextButton({}) { body = LocalContentColor.current } },
                        dismissButton = {
                            MochiTextButton({}) {
                                cancel = LocalContentColor.current
                                assertEquals(MochiDialogDefaults.colors().buttonContent, cancel)
                            }
                        },
                        confirmButton = {
                            MochiTextButton({}, enabled = enabled.value) { confirm = LocalContentColor.current }
                        },
                    )
                }
            }
        }
        compose.runOnIdle {
            assertEquals(scheme.primary, body)
            assertEquals(scheme.onSurface, cancel)
            assertEquals(scheme.onPrimary, confirm)
            danger.value = true
        }
        compose.runOnIdle {
            assertEquals(scheme.error, confirm)
            enabled.value = false
        }
        compose.runOnIdle {
            assertEquals(disabled, confirm)
            assertEquals(scheme.onSurface, cancel)
        }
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
