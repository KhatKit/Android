package heizige.kk.khatkit.app.core.ui.components.message

import android.app.Application
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.ai.ui.ServerToolStatus
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.context.LocalSettings
import heizige.kk.khatkit.app.core.ui.context.Navigator
import org.junit.Rule
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.lightColorScheme

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChatMessageThinkingBlockTest {
    @get:Rule val compose = createComposeRule()

    private fun text(id: Int, vararg args: Any) =
        compose.onNodeWithText(RuntimeEnvironment.getApplication().getString(id, *args))

    private fun more(count: Int) = text(R.string.chain_of_thought_show_more_steps, count)
    private fun row(name: String) = text(R.string.chat_message_tool_call_generic, name)

    private fun step(name: String, id: String = name, status: ServerToolStatus = ServerToolStatus.IN_PROGRESS) =
        ThinkingStep.ServerToolStep(UIMessagePart.ServerTool(id, name, status = status))

    private fun setCard(content: @Composable () -> Unit) {
        val navigator = Navigator(mutableListOf())
        val settings = Settings()
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                CompositionLocalProvider(
                    LocalAssistantCard provides true,
                    LocalNavController provides navigator,
                    LocalSettings provides settings,
                ) {
                    ChatMessageItemCard(container = Color.White, content = content)
                }
            }
        }
    }

    @Test
    fun `expanding and collapsing an item moves the next row progressively`() {
        val expanded = mutableStateOf(false)
        setCard {
            ChatMessageDisclosure("step", expanded.value, { expanded.value = it }) {
                Spacer(Modifier.height(100.dp))
            }
            Text("answer")
        }
        fun answerTop() = compose.onNodeWithText("answer").fetchSemanticsNode().boundsInRoot.top
        val start = answerTop()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("step").performClick()
        compose.mainClock.advanceTimeBy(96)
        val opening = answerTop()
        compose.mainClock.advanceTimeBy(800)
        val end = answerTop()
        assertTrue("opening: $start < $opening < $end", opening > start && opening < end)
        compose.onNodeWithText("step").performClick()
        compose.mainClock.advanceTimeBy(96)
        val closing = answerTop()
        assertTrue("closing: $start < $closing < $end", closing > start && closing < end)
        compose.mainClock.autoAdvance = true
        assertTrue(answerTop() == start)
    }

    @Test
    fun `dismissed local tool sheet stays closed when results arrive and history reopens`() {
        val tool = UIMessagePart.Tool("local", "local", "{}")
        val steps = mutableStateOf<List<ThinkingStep>>(listOf(ThinkingStep.ToolStep(tool)))
        setCard {
            ChatMessageThinkingBlock(steps.value) { step ->
                when (step) {
                    is ThinkingStep.ToolStep -> ChatMessageToolStep(step.tool, loading = !step.tool.isExecuted)
                    is ThinkingStep.ServerToolStep -> ChatMessageServerToolStep(step.tool)
                    else -> error("Unexpected step")
                }
            }
        }
        val close = RuntimeEnvironment.getApplication().getString(heizige.kk.khatkit.uikit.R.string.khatkit_close)
        fun closeSheet() = compose.onNodeWithContentDescription(close)
        closeSheet().assertDoesNotExist()
        row("local").performClick()
        closeSheet().performClick()
        closeSheet().assertDoesNotExist()
        compose.runOnIdle {
            steps.value = listOf(
                ThinkingStep.ToolStep(tool.copy(output = listOf(UIMessagePart.Text("{}")))),
                step("one"),
                step("two"),
            )
        }
        row("local").assertDoesNotExist()
        more(1).performClick()
        row("local").assertExists()
        closeSheet().assertDoesNotExist()
        row("local").performClick()
        closeSheet().assertExists()
        text(R.string.chat_message_tool_call_result).assertExists()
    }

    @Test
    fun `streaming tools finish and cross the expanded history boundary together`() {
        val steps = mutableStateOf(listOf(step("one"), step("two")))
        setCard {
            ChatMessageThinkingBlock(steps.value) {
                ChatMessageServerToolStep((it as ThinkingStep.ServerToolStep).tool)
            }
        }
        row("one").assertExists()
        compose.runOnIdle { steps.value += step("three") }
        row("one").assertDoesNotExist()
        more(1).performClick()
        row("one").assertExists()
        compose.runOnIdle {
            steps.value = listOf(
                step("one"), step("two", status = ServerToolStatus.COMPLETED),
                step("three", status = ServerToolStatus.FAILED), step("four"),
            )
        }
        row("two").assertExists()
        more(2).performClick()
        row("two").assertDoesNotExist()
        row("three").assertExists()
        more(2).performClick()
        row("two").assertExists()
        compose.runOnIdle { steps.value += listOf(step("five", "four"), step("six", ""), step("seven", "")) }
        row("four").assertExists()
        row("five").assertExists()
        row("seven").assertExists()
    }
}
