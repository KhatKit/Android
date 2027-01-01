package heizige.kk.khatkit.app.core.ui.shell

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.core.data.datastore.ChatSidebarStyle
import heizige.kk.khatkit.app.core.data.datastore.MochiLayout
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.context.Navigator
import heizige.kk.khatkit.app.core.ui.icons.utility.add
import heizige.kk.khatkit.app.feature.chat.ChatPageLayout
import heizige.kk.khatkit.app.feature.chat.chatSidebarStyle
import heizige.kk.khatkit.app.feature.chat.rememberChatSidebarState
import heizige.kk.khatkit.app.feature.settings.SettingsGroupGrid
import heizige.kk.khatkit.app.feature.settings.SettingsSearchScaffold
import heizige.kk.khatkit.app.feature.translator.TranslationPanes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ui.feice.mochi.navigation.MochiSidebarLayout
import ui.feice.mochi.navigation.MochiSidebarStyle
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.darkColorScheme
import ui.feice.mochi.theme.lightColorScheme

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "zh-w1280dp-h800dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AdaptiveLayoutTest {
    @get:Rule val compose = createComposeRule()

    private fun bounds(tag: String) = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()

    @Test fun settingsMeasureBeforeClampingAndRespectPhoneOverride() {
        var width by mutableStateOf(839.dp)
        var layout by mutableStateOf(MochiLayout.AUTO)
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                CompositionLocalProvider(
                    LocalNavController provides remember { Navigator(mutableListOf()) },
                    LocalAppLayout provides layout,
                ) {
                    Box(Modifier.width(width)) {
                        val grid = rememberLazyGridState()
                        SettingsSearchScaffold(grid) { padding ->
                            SettingsGroupGrid(padding, grid) {
                                items(2) { Box(Modifier.fillMaxWidth().height(80.dp).testTag("group$it")) }
                            }
                        }
                    }
                }
            }
        }
        assertEquals(608.dp, bounds("group0").run { right - left })
        assertTrue(bounds("group1").top > bounds("group0").bottom)
        compose.runOnIdle { width = 840.dp }
        assertEquals(bounds("group0").top, bounds("group1").top)
        assertEquals(16.dp, bounds("group1").left - bounds("group0").right)
        compose.runOnIdle { layout = MochiLayout.PHONE }
        assertTrue(bounds("group1").top > bounds("group0").bottom)
    }

    @Test fun changingNavigationPlacementKeepsActivePageMountedAndClearsBottomInset() {
        var width by mutableStateOf(599.dp)
        var mounts = 0
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                Box(Modifier.width(width)) {
                    val pages = rememberMochiNavPagesState(2)
                    MochiPageScaffold(rail = {
                        MochiNavBottomBar(List(2) { index ->
                            MochiNavTab(add, "tab$index", pages.currentPage == index) { pages.select(index) }
                        })
                    }) { padding ->
                        MochiNavPages(pages) { index ->
                            LaunchedEffect(Unit) { mounts++ }
                            BasicText("page$index:${padding.calculateBottomPadding().value == 0f}",
                                Modifier.fillMaxSize().testTag("pane$index"))
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("page0:false").assertIsDisplayed()
        compose.runOnIdle { width = 600.dp }
        assertEquals(88.dp, bounds("pane0").left)
        compose.onNodeWithText("page0:true").assertIsDisplayed()
        compose.onNodeWithContentDescription("tab1").performClick()
        compose.onNodeWithText("page1:true").assertIsDisplayed()
        compose.runOnIdle { width = 390.dp }
        compose.onNodeWithText("page1:false").assertIsDisplayed()
        assertEquals(0.dp, bounds("pane1").left)
        assertEquals(2, mounts)
    }

    @Test fun chatDockUsesRemainingPaneAndDoesNotBecomeAnOpenDrawer() {
        var layout by mutableStateOf(MochiLayout.AUTO)
        var preference by mutableStateOf(ChatSidebarStyle.PUSH)
        var mounts = 0
        compose.setContent {
            MochiTheme(colors = darkColorScheme(), systemBarAppearance = false) {
                CompositionLocalProvider(LocalAppLayout provides layout) {
                    val style = chatSidebarStyle(preference)
                    val sidebar = rememberChatSidebarState(style == MochiSidebarStyle.Docked)
                    MochiSidebarLayout(sidebar, style = style, sidebar = { BasicText("directory") }) {
                        LaunchedEffect(Unit) { mounts++ }
                        ChatPageLayout(
                            settings = remember { Settings() },
                            scrollState = rememberLazyListState(),
                            topBar = {},
                            background = { Box(Modifier.fillMaxSize().testTag("canvas")) },
                            composer = {
                                var draft by remember { mutableStateOf("") }
                                BasicTextField(draft, { draft = it }, Modifier.fillMaxWidth().height(64.dp).testTag("composer"))
                            },
                        ) {
                            Box(Modifier.fillMaxSize().testTag("messages"))
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("directory").assertIsDisplayed()
        assertEquals(320.dp, bounds("canvas").left)
        assertEquals(640.dp, bounds("messages").run { right - left })
        assertEquals(480.dp, bounds("composer").left)
        assertEquals(bounds("composer").left, bounds("messages").left)
        compose.onNodeWithTag("composer").performTextInput("draft")
        compose.runOnIdle { layout = MochiLayout.PHONE }
        compose.onNodeWithText("directory").assertDoesNotExist()
        assertEquals(0.dp, bounds("canvas").left)
        assertEquals(320.dp, bounds("composer").left)
        compose.runOnIdle { layout = MochiLayout.AUTO }
        compose.onNodeWithText("directory").assertIsDisplayed()
        compose.runOnIdle { preference = ChatSidebarStyle.FLOATING }
        compose.onNodeWithText("directory").assertDoesNotExist()
        compose.onNodeWithText("draft").assertIsDisplayed()
        assertEquals(1, mounts)
    }

    @Test fun translationUsesPaneNotWindowWidth() {
        var width by mutableStateOf(900.dp)
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                Box(Modifier.width(width)) {
                    TranslationPanes(rememberLazyGridState(), PaddingValues.Zero, input = {
                        BasicText("source", Modifier.testTag("source"))
                    }) { BasicText("result", Modifier.testTag("result")) }
                }
            }
        }
        assertEquals(bounds("source").top, bounds("result").top)
        assertTrue(bounds("result").left > bounds("source").right)
        compose.runOnIdle { width = 812.dp }
        assertTrue(bounds("result").top > bounds("source").bottom)
    }
}
