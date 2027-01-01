package heizige.kk.khatkit.app.feature.settings

import android.app.Application
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import heizige.kk.khatkit.app.PageBackInterceptor
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.ui.components.ui.LocalSettingFocusKey
import heizige.kk.khatkit.app.core.ui.components.ui.SettingFocusController
import heizige.kk.khatkit.app.core.ui.components.ui.settingAnchor
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.context.Navigator
import heizige.kk.khatkit.app.navigation.ScreenRoutes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.lightColorScheme

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "zh-w360dp-h760dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingSearchPageTest {
    @get:Rule val compose = createComposeRule()
    private val stack = mutableListOf<NavKey>()
    private lateinit var state: SettingSearchState

    @After fun clearFocus() = SettingFocusController.clear()

    @Test fun `enter and back keep one search field in place while only the content changes`() {
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                CompositionLocalProvider(LocalNavController provides Navigator(stack)) {
                    SettingsSearchScaffold(rememberLazyGridState()) {
                        BasicText("settings grid", Modifier.padding(it))
                    }
                }
            }
        }
        val field = compose.onNode(hasSetTextAction())
        val before = field.fetchSemanticsNode()
        val top = before.boundsInRoot.top
        field.performClick()
        compose.onNodeWithText("试试搜索").assertIsDisplayed()
        field.assertIsFocused().performTextInput("侧边栏")
        compose.onNodeWithText("侧边栏样式").assertIsDisplayed()
        assertEquals(before.id, field.fetchSemanticsNode().id)
        assertEquals(top, field.fetchSemanticsNode().boundsInRoot.top, 1f)
        compose.runOnIdle { assertTrue(PageBackInterceptor.intercept()) }
        compose.onNodeWithText("settings grid").assertIsDisplayed()
        field.assertIsNotFocused()
        assertEquals(before.id, field.fetchSemanticsNode().id)
    }

    @Test fun `target group is composed even when it starts below the viewport`() {
        compose.setContent {
            val list = rememberLazyListState()
            val target = R.string.setting_theme_sidebar_style
            CompositionLocalProvider(LocalSettingFocusKey provides settingAnchor(target)) {
                ScrollToSettingGroup(list, 2, target)
                LazyColumn(Modifier.height(100.dp), state = list) {
                    items(2) { Spacer(Modifier.height(200.dp)) }
                    item { BasicText("target") }
                }
            }
        }
        compose.onNodeWithText("target").assertIsDisplayed()
    }

    private fun showResults() {
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                CompositionLocalProvider(LocalNavController provides Navigator(stack)) {
                    state = rememberSettingSearchState()
                    SettingSearchResults(state)
                }
            }
        }
    }

    @Test fun `example refines to a result with the full path and opens the correct control`() {
        showResults()
        compose.onNodeWithText("顶栏样式").performClick()
        compose.onNodeWithText("界面与使用 → 界面 → 主题 → 材质").assertIsDisplayed()
        compose.onNodeWithText("顶栏样式").performClick()
        compose.runOnIdle {
            assertEquals(Screen.SettingThemeMaterials, stack.single())
            assertEquals(ScreenRoutes.routeOf(Screen.SettingThemeMaterials), SettingFocusController.request?.route)
            assertEquals(settingAnchor(R.string.setting_mochi_topbar_style), SettingFocusController.request?.anchor)
        }
    }

    @Test fun `no results can be refined with a mixed locale query`() {
        showResults()
        compose.runOnIdle { state.change("xyzxyz") }
        compose.onNodeWithText("没有找到与「xyzxyz」相关的设置").assertIsDisplayed()
        compose.runOnIdle { state.change("导航栏 ＳＩＤＥＢＡＲ") }
        compose.onNodeWithText("侧边栏样式").performClick()
        compose.runOnIdle {
            assertEquals(Screen.SettingThemeNavBar, stack.single())
            assertEquals(settingAnchor(R.string.setting_theme_sidebar_style), SettingFocusController.request?.anchor)
        }
    }
}
