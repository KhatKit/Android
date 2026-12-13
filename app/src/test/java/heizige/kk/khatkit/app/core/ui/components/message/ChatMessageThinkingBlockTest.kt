package heizige.kk.khatkit.app.core.ui.components.message

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import heizige.kk.khatkit.ai.ui.ServerToolStatus
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ui.feice.mochi.list.MochiListCard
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
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                CompositionLocalProvider(LocalAssistantCard provides true) {
                    MochiListCard { content() }
                }
            }
        }
    }

    @Test
    fun `collapsed local tool stays collapsed when results arrive and history reopens`() {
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
        text(R.string.chat_message_tool_view_details).assertExists()
        row("local").performClick()
        text(R.string.chat_message_tool_view_details).assertDoesNotExist()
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
        text(R.string.chat_message_tool_view_details).assertDoesNotExist()
        row("local").performClick()
        text(R.string.chat_message_tool_view_details).assertExists()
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
