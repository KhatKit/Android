package heizige.kk.khatkit.app.feature.chat

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.ai.core.ReasoningLevel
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
        compose.onNodeWithText("选择模型").assert(hasStateDescription("Alpha")).performClick()
        compose.onNodeWithText("Alpha").assertIsDisplayed()
        compose.onNodeWithText("Beta").performClick()
        compose.runOnIdle { assertEquals(other.id, agent.chatModelId); dark = true }
        compose.onNodeWithText("选择模型").assert(hasStateDescription("Beta"))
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

    @Test fun `reasoning slider previews steps and confirms only for capable agents`() {
        var capable by mutableStateOf(initial.copy(id = Uuid.random(), chatModelId = other.id))
        val settings = Settings(assistants = listOf(initial, capable))
        val updates = mutableListOf<Set<Uuid>>()
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                CompositionLocalProvider(LocalNavController provides Navigator(mutableListOf())) {
                    Box(Modifier.width(320.dp).height(550.dp), contentAlignment = androidx.compose.ui.Alignment.BottomStart) {
                        ComposerChipRow {
                            AgentOptionChips(listOf(initial, capable), settings, choices) { ids, change ->
                                updates += ids
                                capable = change(capable)
                            }
                        }
                    }
                }
            }
        }
        val chip = compose.onNodeWithText("思考程度")
        chip.assert(hasStateDescription("自动")).performClick()
        val slider = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        slider.assertIsDisplayed().performSemanticsAction(SemanticsActions.SetProgress) { it(2f) }
        slider.assert(hasStateDescription("低"))
        compose.onNodeWithText("低").assertIsDisplayed()
        // 高档的粒子效果会持续请求帧；在静止档位间验证两个方向的文字替换。
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        compose.onNodeWithText("自动").assertIsDisplayed()
        compose.onNodeWithText("低").assertDoesNotExist()
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(3f) }
        compose.onNodeWithText("自动").assertDoesNotExist()
        compose.onNodeWithText("中等").assertIsDisplayed()
        slider.assert(hasStateDescription("中等"))
        compose.runOnIdle { assertTrue(updates.isEmpty()) }
        compose.onNodeWithText("确认").performClick()
        compose.runOnIdle {
            assertEquals(listOf(setOf(capable.id)), updates)
            assertEquals(ReasoningLevel.MEDIUM, capable.reasoningLevel)
        }
        slider.assertDoesNotExist()
        chip.assert(hasStateDescription("中等"))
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

    @Test fun `search opens directly and empty chat shows a non interactive role name`() {
        var searching by mutableStateOf(false)
        var query by mutableStateOf("")
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                LaunchedEffect(searching) { if (searching) focus.requestFocus() }
                ChatTitleBar("", initial, null, "Model", null,
                    { searching = true }, ui.feice.mochi.navigation.rememberMochiSidebarState(),
                    false, searching, query, { query = it }, { searching = false }, focus)
            }
        }
        compose.onNodeWithContentDescription("消息").assertHasClickAction()
        compose.onNodeWithText("Agent").assertHasNoClickAction()
        compose.onNodeWithContentDescription("更多选项").assertDoesNotExist()
        compose.onNodeWithContentDescription("新聊天").assertDoesNotExist()
        compose.onNodeWithContentDescription("搜索消息").performTouchInput { click() }
        compose.onNode(hasSetTextAction()).performTextInput("test")
        compose.runOnIdle { assertEquals("test", query) }
        compose.onNodeWithContentDescription("取消搜索").performClick()
        compose.onNodeWithText("Agent").assertIsDisplayed()
    }

    @Test fun `only the conversation title opens rename and the composer still selects models`() {
        val models = List(25) { ChatChoice(Model(displayName = "Model $it"), "Local", ModelLocation.Local) }
        var picked: Uuid? = null
        var title by mutableStateOf("Chat")
        val expanded = mutableStateOf(false)
        compose.setContent {
            MochiTheme(colors = lightColorScheme(), systemBarAppearance = false) {
                CompositionLocalProvider(LocalNavController provides Navigator(mutableListOf())) {
                    Column(Modifier.width(320.dp).height(560.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        ChatTitleBar(title, initial, null, "Model 0", { title = it }, {},
                            ui.feice.mochi.navigation.rememberMochiSidebarState(), false, false, "", {}, {},
                            remember { androidx.compose.ui.focus.FocusRequester() })
                        ComposerChipRow {
                            ModelMenuChip(models, models.first().model.id, expanded) { picked = it }
                        }
                    }
                }
            }
        }
        val titleCenter = compose.onNodeWithText("Chat").fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput { click(titleCenter.copy(x = 80.dp.toPx())) }
        compose.onNodeWithText("编辑标题").assertDoesNotExist()
        compose.onNodeWithText("Model 0").assertHasNoClickAction().performTouchInput { click() }
        compose.onNodeWithText("编辑标题").assertDoesNotExist()
        compose.onNodeWithText("Chat").assertHasClickAction().performTouchInput { click() }
        compose.onNodeWithText("编辑标题").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertTextEquals("Chat").performTextReplacement("Draft")
        compose.onNodeWithText("取消").performClick()
        compose.onNodeWithText("Chat").performClick()
        compose.onNode(hasSetTextAction()).assertTextEquals("Chat").performTextReplacement("Updated")
        compose.onNodeWithText("保存").performClick()
        compose.onNodeWithText("Updated").assertIsDisplayed()
        compose.runOnIdle { assertFalse(expanded.value) }
        compose.onNodeWithText("选择模型").performClick()
        compose.onNodeWithText("Local（本地）").assertIsNotEnabled()
        compose.onNodeWithText("Model 24").assertDoesNotExist()
        // Mochi virtualizes its own menu rows; scroll via the same gesture as the user.
        val start = compose.onNodeWithText("Model 6").fetchSemanticsNode().boundsInRoot.center
        val end = compose.onNodeWithText("Model 1").fetchSemanticsNode().boundsInRoot.center
        val overlay = compose.onNode(isRoot() and !hasAnyDescendant(hasText("Updated")))
        repeat(5) {
            overlay.performTouchInput {
                swipe(start, end)
            }
        }
        compose.onNodeWithText("Model 24").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(models.last().model.id, picked)
            assertFalse(expanded.value)
        }
    }
}
