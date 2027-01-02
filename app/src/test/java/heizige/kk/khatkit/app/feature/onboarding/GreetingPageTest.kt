package heizige.kk.khatkit.app.feature.onboarding

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import heizige.kk.khatkit.app.PageBackInterceptor
import heizige.kk.khatkit.uikit.mochi.LocalKkReduceMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.darkColorScheme
import ui.feice.mochi.theme.lightColorScheme

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "zh-w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GreetingPageTest {
    @get:Rule val compose = createComposeRule()

    private fun glyph() = compose.onNodeWithTag("welcomeGlyph").captureToImage().asAndroidBitmap()

    private fun Bitmap.assertColorAt(x: Float, y: Float, expected: Int) {
        val actual = getPixel((width * x).toInt(), (height * y).toInt())
        // Rasterization can round a color channel by one level.
        for (shift in 0..24 step 8) {
            val channel = (actual ushr shift) and 255
            val target = (expected ushr shift) and 255
            assertTrue("Pixel ($x, $y): expected $expected, got $actual", channel in target - 1..target + 1)
        }
    }

    @Test
    fun `glyph waits for splash then holds the complete primary colored mark without a plate`() {
        var exits = 0
        val ready = mutableStateOf(false)
        var primary = 0
        var background = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalKkReduceMotion provides false) {
                MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                    primary = MochiTheme.colorScheme.primary.toArgb()
                    background = MochiDefaults.groupedBackground().toArgb()
                    GreetingPage(
                        onFinish = { error("Unexpected finish") },
                        onExit = { exits++ },
                        splashFinished = ready.value,
                    )
                }
            }
        }
        compose.mainClock.advanceTimeBy(1800)
        val initial = glyph()
        initial.assertColorAt(0.23f, 0.5f, primary)
        initial.assertColorAt(0.64f, 0.78f, background)
        compose.runOnIdle { ready.value = true }
        compose.mainClock.advanceTimeBy(350)
        glyph().assertColorAt(0.64f, 0.60f, primary)
        compose.mainClock.advanceTimeBy(1000)
        val complete = glyph()
        complete.assertColorAt(0.64f, 0.60f, background)
        complete.assertColorAt(0.72f, 0.29f, primary)
        complete.assertColorAt(0.64f, 0.78f, primary)
        compose.mainClock.advanceTimeBy(3500)
        assertTrue(complete.sameAs(glyph()))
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
        glyph().assertColorAt(0.64f, 0.78f, darkColorScheme().primary.toArgb())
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
