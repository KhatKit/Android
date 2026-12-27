package heizige.kk.khatkit.app.feature.chat

import android.app.Application
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.core.data.datastore.DisplaySetting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.darkColorScheme

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "zh-w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChatWelcomeLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `empty chat defaults to centered greeting with actions above the input`() {
        assertFalse(DisplaySetting().showChatWidgetBoard)
        var connections = 0
        compose.setContent {
            MochiTheme(colors = darkColorScheme(), systemBarAppearance = false) {
                ChatWelcomeHost(
                    visible = true,
                    model = null,
                    greetingName = "Kitty",
                    inputBarHeight = 58.dp,
                    topInset = 56.dp,
                    listState = rememberLazyListState(),
                    onConnectModel = { connections++ },
                    onDraft = {},
                    onPickDocument = {},
                    onPickImage = {},
                )
            }
        }
        val greeting = compose.onNodeWithText("Hi，Kitty").assertIsDisplayed()
        compose.onNodeWithText("聊问题、读文件，也帮你整理文字。").assertIsDisplayed()
        val action = compose.onNodeWithText("连接模型").assertIsDisplayed()
        val height = compose.density.run { 800.dp.toPx() }
        val center = greeting.fetchSemanticsNode().boundsInRoot.center.y
        val bottom = action.fetchSemanticsNode().boundsInRoot.bottom
        assertEquals(height * 0.45f, center, height * 0.1f)
        assertEquals(height * 0.9f, bottom, height * 0.05f)
        action.performClick()
        assertEquals(1, connections)
    }
}
