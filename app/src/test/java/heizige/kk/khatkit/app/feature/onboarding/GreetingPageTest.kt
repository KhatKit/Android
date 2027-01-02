package heizige.kk.khatkit.app.feature.onboarding

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import heizige.kk.khatkit.app.PageBackInterceptor
import heizige.kk.khatkit.uikit.mochi.LocalKkReduceMotion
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
@Config(application = Application::class, sdk = [35], qualifiers = "zh-w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GreetingPageTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `animated welcome allows changing the artwork and closing without consent`() {
        var exits = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalKkReduceMotion provides false) {
                MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                    GreetingPage(onFinish = { error("Unexpected finish") }, onExit = { exits++ })
                }
            }
        }
        compose.mainClock.advanceTimeBy(1800)
        compose.onNodeWithContentDescription("切换 KhatKit 图标的玻璃效果").assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("欢迎使用", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("关闭引导").performClick()
        compose.runOnIdle { assertEquals(1, exits) }
    }

    @Test
    @Config(qualifiers = "+night")
    fun `reading does not give consent and back returns to welcome before exiting`() {
        var exits = 0
        compose.setContent {
            CompositionLocalProvider(LocalKkReduceMotion provides true) {
                MochiTheme(colors = darkColorScheme(), systemBarAppearance = false) {
                    GreetingPage(onFinish = { error("Unexpected finish") }, onExit = { exits++ })
                }
            }
        }
        compose.onNodeWithText("欢迎使用", substring = true).assertIsDisplayed()
        compose.onNodeWithText("继续").performClick()
        compose.onNodeWithText("阅读").performClick()
        compose.onNodeWithText("继续").performClick()
        compose.onNode(isToggleable()).assertIsOff()
        compose.onNodeWithText("我已完整阅读并同意上述全部条款").assertIsDisplayed().performClick()
        compose.onNode(isToggleable()).assertIsOn()
        compose.runOnIdle { PageBackInterceptor.intercept() }
        compose.onNodeWithText("欢迎使用", substring = true).assertIsDisplayed()
        assertEquals(0, exits)
        compose.runOnIdle { PageBackInterceptor.intercept() }
        assertEquals(1, exits)
    }
}
