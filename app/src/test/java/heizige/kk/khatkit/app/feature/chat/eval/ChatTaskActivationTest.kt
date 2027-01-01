package heizige.kk.khatkit.app.feature.chat.eval

import android.app.Application
import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.ai.CodingActivation
import heizige.kk.khatkit.app.core.data.ai.transformers.InputMessageTransformer
import heizige.kk.khatkit.app.core.data.ai.transformers.TransformerContext
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ChatTaskActivationTest {
    @get:Rule val temp = TemporaryFolder()

    private fun tool(name: String, block: () -> Unit) = Tool(
        name, "fixture", parameters = { InputSchema.Obj(buildJsonObject {}, emptyList()) },
        execute = { block(); listOf(UIMessagePart.Text("done")) },
    )

    private fun call(index: Int, name: String) = UIMessage.assistant("").copy(
        parts = listOf(UIMessagePart.Tool("call-$index", name, "{}")),
    )

    @Test fun ordinaryChatWithBoundWorkspaceNeverStartsCoding() = runBlocking {
        for (count in listOf(0, 2)) {
            val events = mutableListOf<String>()
            val script = Replay("Kotlin 是什么？", "chat", 4, { false }) { index, _ ->
                if (index < count) call(index, "web_search") else UIMessage.assistant("answer")
            }
            val result = script.runIn(
                temp.newFolder(), "unused", codingTask = false,
                fixtureTools = listOf(tool("web_search") { events += "search" }, tool("workspace_read_file") {}),
                activateCoding = { error("unexpected coding task") },
            ) {}
            assertEquals("FINISHED", result)
            assertEquals(List(count) { "search" }, events)
        }
    }

    @Test fun firstProjectCallRebindsBeforeExecutionAndOnlyOnce() = runBlocking {
        val events = mutableListOf<String>()
        val script = Replay("阅读文件", "chat", 5, { false }) { index, _ ->
            when (index) {
                0 -> call(index, "web_search")
                1, 2 -> call(index, "workspace_read_file")
                else -> UIMessage.assistant("answer")
            }
        }
        val result = script.runIn(
            temp.newFolder(), "unused", codingTask = false, stream = true,
            fixtureTools = listOf(
                tool("web_search") { events += "search" },
                tool("workspace_read_file") { events += "unbound" },
            ),
            activateCoding = {
                events += "activate"
                CodingActivation(
                    listOf(tool("workspace_read_file") { events += "bound" }),
                    object : InputMessageTransformer {
                        override suspend fun transform(ctx: TransformerContext, messages: List<UIMessage>): List<UIMessage> {
                            events += "coding prompt"
                            return messages
                        }
                    },
                )
            },
        ) {}
        assertEquals("FINISHED", result)
        assertEquals(listOf("search", "activate", "bound", "coding prompt", "bound", "coding prompt"), events)
    }
}
