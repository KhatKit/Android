package heizige.kk.khatkit.app.feature.settings

import android.app.Application
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.SavedStateHandle
import androidx.navigation3.runtime.NavKey
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.ui.components.nav.BackButton
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchHost
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.context.Navigator
import heizige.kk.khatkit.app.feature.settings.data.DonationDataSource
import heizige.kk.khatkit.app.feature.settings.data.DonationRepository
import heizige.kk.khatkit.app.navigation.KkNavController
import heizige.kk.khatkit.app.navigation.ScreenRoutes
import heizige.kk.khatkit.uikit.mochi.KkNavBarStyle
import heizige.kk.khatkit.uikit.mochi.LocalKkNavBarStyle
import heizige.kk.khatkit.uikit.mochi.NavBarLabelStyle
import java.io.IOException
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ui.feice.mochi.effect.overscroll.ProvideMochiOverscroll
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.navigation.MochiNavHost
import ui.feice.mochi.navigation.MochiNavigator
import ui.feice.mochi.navigation.rememberMochiNavigator
import ui.feice.mochi.theme.MochiMaterials
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.darkColorScheme
import ui.feice.mochi.theme.lightColorScheme
import ui.feice.mochi.theme.mochiGlassMaterials

/** JVM rendering checks; hardware glass rendering and predictive gestures still need device verification. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "zh-w390dp-h844dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DonationPageRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `offline sponsor page opens from a settings row and remains interactive`() = openPage(offline = true)

    @Test
    fun `sponsor page opens with glass and selected tab labels`() = openPage(glass = true)

    @Test
    @Config(qualifiers = "zh-w320dp-h640dp-xhdpi", fontScale = 2f)
    fun `sponsor page works on a narrow screen with large text and dark colors`() = openPage(dark = true)

    private fun openPage(offline: Boolean = false, glass: Boolean = false, dark: Boolean = false) {
        val context = RuntimeEnvironment.getApplication()
        val repository = DonationRepository(
            configuredBaseUrl = { "https://hub.example" },
            source = DonationDataSource(
                readCache = { null },
                writeCache = { _, _ -> },
                fetch = { url ->
                    if (offline) throw IOException("offline")
                    if (url.contains("/acknowledgements?")) {
                        """{"items":[],"total":0,"offset":0,"limit":50}"""
                    } else {
                        """{"profile":{"name":"KhatKit","projectUrl":"https://github.com/KhatKit/Android","websiteUrl":"https://heizige.top"},"channels":[],"acknowledgements":[],"acknowledgementTotal":0}"""
                    }
                },
            ),
        )
        lateinit var navigator: MochiNavigator
        compose.setContent {
            MochiTheme(
                colors = if (dark) darkColorScheme() else lightColorScheme(),
                materials = if (glass) mochiGlassMaterials() else MochiMaterials(),
                systemBarAppearance = false,
            ) {
                ProvideMochiOverscroll {
                    navigator = rememberMochiNavigator("test-chat")
                    val kkNav = remember { KkNavController(navigator) }
                    val legacyNav = remember { Navigator(TestNavStack(kkNav)) }
                    CompositionLocalProvider(
                        LocalNavController provides legacyNav,
                        LocalKkNavBarStyle provides KkNavBarStyle(NavBarLabelStyle.SELECTED),
                    ) {
                        SharedTransitionLayout {
                        MochiNavHost(navigator) { route ->
                            if (route == "test-chat") {
                                MochiLazyCompactTitleScaffold(title = "会话") {}
                            } else if (ScreenRoutes.screenOf(route) == Screen.Setting) {
                                // Include the settings row's pointer handler, search backdrop and navigation adapter.
                                KkSearchHost("", {}, placeholder = "搜索", searchResults = {}) { _, _ ->
                                    MochiLazyCompactTitleScaffold(title = "设置", navigationIcon = { BackButton() }) {
                                        item("donate-entry") {
                                            MochiListSection {
                                                MochiListRow(
                                                    title = "赞助入口",
                                                    chevron = true,
                                                    onClick = { legacyNav.navigate(Screen.SettingDonate) },
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                SettingDonatePage(remember { DonationViewModel(context, SavedStateHandle(), repository) })
                            }
                        }
                        }
                    }
                }
            }
        }
        compose.runOnIdle { navigator.push(ScreenRoutes.routeOf(Screen.Setting)) }
        compose.waitForIdle()
        compose.onNodeWithText("赞助入口").performTouchInput { click() }
        compose.waitForIdle()
        compose.runOnIdle { assertFalse(navigator.isTransitioning) }
        // No scroll, tab change or second tap may be needed to place the first page.
        compose.onNodeWithContentDescription("赞助").assertIsDisplayed()
        if (!dark) compose.onNodeWithContentDescription("微信支付赞助二维码").assertIsDisplayed()
        compose.onNodeWithContentDescription("微信支付赞助二维码").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("鸣谢榜").performClick()
        if (!offline) compose.onNodeWithText("暂无公开的赞助记录").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("赞助").performClick()
        compose.onNodeWithContentDescription("微信支付赞助二维码").performScrollTo().performClick()
        compose.onNodeWithContentDescription("关闭二维码").assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("微信支付赞助二维码").assertIsDisplayed()
        compose.runOnIdle {
            assertFalse(navigator.isTransitioning)
            navigator.pop()
        }
        compose.onNodeWithText("赞助入口").assertIsDisplayed()
    }

    private class TestNavStack(private val controller: KkNavController) : AbstractMutableList<NavKey>() {
        override val size get() = controller.backStack.size
        override fun get(index: Int): NavKey = controller.backStack[index]
        override fun add(index: Int, element: NavKey) = controller.navigate(element as Screen)
        override fun removeAt(index: Int): NavKey = get(index).also { controller.popBackStack() }
        override fun set(index: Int, element: NavKey): NavKey = error("Not used")
    }
}
