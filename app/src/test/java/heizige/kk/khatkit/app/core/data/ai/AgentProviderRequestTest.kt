package heizige.kk.khatkit.app.core.data.ai

import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.ModelAbility
import heizige.kk.khatkit.ai.provider.ProviderSetting
import heizige.kk.khatkit.ai.provider.TextGenerationParams
import heizige.kk.khatkit.ai.provider.providers.openai.ChatCompletionsAPI
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.util.KeyRoulette
import heizige.kk.khatkit.app.core.data.ai.tools.*
import heizige.kk.khatkit.common.http.okhttp.OkHttpClient
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

/** Use the SDK's request serializer with no credentials, socket or model response. */
class AgentProviderRequestTest {
    private val api = ChatCompletionsAPI(OkHttpClient(), KeyRoulette.default())
    private val serialize = ChatCompletionsAPI::class.java.getDeclaredMethod(
        "buildChatCompletionRequest", List::class.java, TextGenerationParams::class.java,
        ProviderSetting.OpenAI::class.java, Boolean::class.javaPrimitiveType,
    ).apply { isAccessible = true }
    private val supported = Model(modelId = "fixture", abilities = listOf(ModelAbility.TOOL))

    private fun request(registry: AgentToolRegistry, model: Model): JsonObject {
        val params = TextGenerationParams(model = model, tools = registry.visibleFor(model))
        val message = environmentPrompt(buildJsonObject {}, ModelAbility.TOOL in model.abilities, false)
        return serialize.invoke(api, listOf(UIMessage.system(message), UIMessage.user("计算")),
            params, ProviderSetting.OpenAI(baseUrl = "https://fixture.invalid"), true) as JsonObject
    }

    @Test fun nextWireRequestHasOnlyEnabledLanguagesAndFailoverDropsFunctions() = runBlocking {
        val info = agentTool("device_info", "battery") { JsonNull }
        val script = agentTool("run_script", "script", scriptProperties(listOf("javascript"), false)) { JsonNull }
        val registry = AgentToolRegistry(listOf(info, script), personal = true)
        assertFalse("run_script" in request(registry, supported).toString())
        registry.visible().single { it.name == "tool_search" }.execute(buildJsonObject { put("query", "运行代码") })
        val body = request(registry, supported)
        val functions = body.getValue("tools").jsonArray.map { it.jsonObject.getValue("function").jsonObject }
        val schema = functions.single { it.string("name") == "run_script" }.getValue("parameters").jsonObject
        val properties = schema.getValue("properties").jsonObject
        assertEquals("""["javascript"]""", properties.getValue("language").jsonObject["enum"].toString())
        assertFalse("capabilities" in properties)
        assertEquals(1, Regex("<khatkit_environment>").findAll(body.toString()).count())
        val textOnly = supported.copy(abilities = emptyList())
        assertTrue(registry.visibleFor(textOnly).isEmpty())
        val fallback = request(registry, textOnly)
        assertFalse("tools" in fallback)
        assertFalse("tool_search" in fallback.toString())
        assertFalse("run_script" in request(registry.rebind(listOf(info)), supported).toString())
    }
}
