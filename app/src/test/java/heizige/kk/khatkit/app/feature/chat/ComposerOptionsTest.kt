package heizige.kk.khatkit.app.feature.chat

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.ai.provider.*
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.context.Navigator
import heizige.kk.khatkit.app.feature.agents.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ui.feice.mochi.theme.*
import kotlin.uuid.Uuid

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "zh-w320dp-h720dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerOptionsTest {
    @get:Rule val compose = createComposeRule()
    private val first = Model(displayName = "Alpha")
    private val other = Model(displayName = "Beta", abilities = listOf(ModelAbility.REASONING))
    private val choices = chatChoices(listOf(ProviderSetting.OpenAI(models = listOf(first, other))))
    private val initial = Assistant(name = "Agent", chatModelId = first.id, localTools = emptyList())

    @Test fun `groups only enabled chat models by source`() {
        val local = ProviderSetting.OpenAI(baseUrl = "http://127.0.0.1:8080", models = listOf(other))
        val saved = Model()
        val cloud = ProviderSetting.OpenAI(models = listOf(first, saved, Model(type = ModelType.IMAGE)))
        val hidden = ProviderSetting.OpenAI(enabled = false, models = listOf(Model()))
        val models = chatChoices(listOf(local, hidden, cloud), setOf(saved.id))
        assertEquals(listOf(first, other, saved), models.map { it.model })
        assertEquals(ModelLocation.entries, models.map { it.location })
    }

    @Test fun `one model chip switches reasoning and protects write access`() {
        var agent by mutableStateOf(initial)
        var dark by mutableStateOf(false)
        val settings = Settings(assistants = listOf(initial))
        compose.setContent {
            MochiTheme(colors = if (dark) darkColorScheme() else lightColorScheme(), systemBarAppearance = false) {
                CompositionLocalProvider(LocalNavController provides Navigator(mutableListOf())) {
                    Box(Modifier.width(320.dp).height(550.dp), contentAlignment = androidx.compose.ui.Alignment.BottomStart) {
                        ComposerChipRow {
                            ModelMenuChip(choices, agent.chatModelId) { agent = agent.copy(chatModelId = it) }
                            AgentOptionChips(listOf(agent), settings, choices) { _, edit -> agent = edit(agent) }
                        }
                    }
                }
            }
        }
        compose.onAllNodesWithText("选择模型").assertCountEquals(1)
        compose.onNodeWithText("思考程度").assertIsNotEnabled()
        compose.onNodeWithText("选择模型").performClick()
        compose.onNodeWithText("Alpha").assertIsSelected()
        compose.onNodeWithText("Beta").performClick()
        compose.runOnIdle { assertEquals(other.id, agent.chatModelId); dark = true }
        compose.onNodeWithText("思考程度").assertIsEnabled()
        compose.onNodeWithText("权限").performScrollTo().performClick()
        compose.onNodeWithText("全部内置工具（可写入）").performClick()
        compose.runOnIdle { assertTrue(agent.localTools.isEmpty()) }
        compose.onNodeWithText("取消").performClick()
        compose.runOnIdle { assertTrue(agent.localTools.isEmpty()) }
        compose.onNodeWithText("权限").performClick()
        compose.onNodeWithText("全部内置工具（可写入）").performClick()
        compose.onNodeWithText("确认").performClick()
        compose.runOnIdle { assertEquals(LocalAccess.All.tools, agent.localTools) }
    }

    @Test fun `narrow agent card expands completed result and adopts it once`() {
        val adopted = mutableListOf<String>()
        val reply = Answer(Phase.Done, Uuid.random(), "Summary\nFull text")
        compose.setContent {
            MochiTheme(colors = darkColorScheme(), systemBarAppearance = false) {
                CompositionLocalProvider(LocalNavController provides Navigator(mutableListOf())) {
                    Box(Modifier.width(288.dp)) {
                        AgentCard(initial, first.id, choices, true, reply, false, {}, {}, {}, {}, {}, { adopted.add(it) })
                    }
                }
            }
        }
        compose.onNodeWithText("采纳此结果").assertDoesNotExist()
        compose.onNodeWithText("Summary").performClick()
        compose.onNodeWithText("采纳此结果").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf(reply.text), adopted) }
        compose.onNodeWithText("Summary").performClick()
        compose.onNodeWithText("采纳此结果").assertDoesNotExist()
    }

    @Test fun `title opens the same bounded menu and last model can be reached`() {
        val models = List(25) { ChatChoice(Model(displayName = "Model $it"), "Local", ModelLocation.Local) }
        var picked: Uuid? = null
        val expanded = mutableStateOf(false)
        val settings = Settings(assistants = listOf(initial))
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                CompositionLocalProvider(LocalNavController provides Navigator(mutableListOf())) {
                    Column(Modifier.width(320.dp).height(560.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        ChatTitleBar(settings, initial, null, "Model 0", { expanded.value = true }, {}, {}, {},
                            ui.feice.mochi.navigation.rememberMochiSidebarState(), false, false, "", {}, {},
                            remember { androidx.compose.ui.focus.FocusRequester() })
                        ComposerChipRow {
                            ModelMenuChip(models, models.first().model.id, expanded) { picked = it }
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("Agent").performClick()
        compose.onNodeWithText("Model 24").assertDoesNotExist()
        val list = compose.onNode(hasScrollToIndexAction())
        val bounds = list.getUnclippedBoundsInRoot()
        assertTrue(bounds.bottom - bounds.top <= 286.dp)
        list.performScrollToIndex(25)
        compose.onNodeWithText("Model 24").performClick()
        compose.runOnIdle {
            assertEquals(models.last().model.id, picked)
            assertFalse(expanded.value)
        }
    }
}
