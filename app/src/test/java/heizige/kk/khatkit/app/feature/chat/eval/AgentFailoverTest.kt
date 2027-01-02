package heizige.kk.khatkit.app.feature.chat.eval

import android.app.Application
import androidx.room.Room
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.ModelAbility
import heizige.kk.khatkit.ai.provider.ProviderManager
import heizige.kk.khatkit.ai.provider.ProviderSetting
import heizige.kk.khatkit.ai.provider.TextGenerationResult
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.ai.GenerationLoop
import heizige.kk.khatkit.app.core.data.ai.GenerationStopReason
import heizige.kk.khatkit.app.core.data.ai.UsageRecorder
import heizige.kk.khatkit.app.core.data.ai.tools.agentTool
import heizige.kk.khatkit.app.core.data.ai.transformers.OutputMessageTransformer
import heizige.kk.khatkit.app.core.data.ai.transformers.TransformerContext
import heizige.kk.khatkit.app.core.data.datastore.NetworkSetting
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.db.AppDatabase
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.util.JsonInstant
import heizige.kk.khatkit.common.http.okhttp.OkHttpClient
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class AgentFailoverTest {
    @Test fun textOnlyFallbackNeverExecutesEvenIfItReturnsAToolCall() = failover(false)
    @Test fun toolCapableFallbackGetsToolsEvenWhenPrimaryWasTextOnly() = failover(true)

    private fun failover(supportsTools: Boolean) = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            fun model(id: String, tools: Boolean) = Model(modelId = id,
                abilities = if (tools) listOf(ModelAbility.TOOL) else emptyList())
            val primary = model("primary", !supportsTools)
            val fallback = model("fallback", supportsTools)
            val assistant = Assistant(streamOutput = false)
            val settings = Settings(
                providers = listOf(primary, fallback).map {
                    ProviderSetting.OpenAI(models = listOf(it), baseUrl = "https://${it.modelId}.invalid")
                },
                assistants = listOf(assistant), networkSetting = NetworkSetting(enableAutoRetry = true),
            )
            val requests = mutableListOf<Pair<String, Boolean>>()
            val replay = Replay("test", "offline", 1, { false }) { _, _ -> error("unexpected stream") }
            val provider = ScriptedProvider(replay) { _, params ->
                requests += params.model.modelId to params.tools.any { it.name == "device_info" }
                if (params.model.id == primary.id) error("503 offline fixture")
                val message = UIMessage.assistant("").copy(parts = listOf(UIMessagePart.Tool("call", "device_info", "{}")))
                TextGenerationResult("id", fallback.modelId, message)
            }
            val manager = ProviderManager(OkHttpClient(), context).apply { registerProvider("openai", provider) }
            val output = mutableListOf<String>()
            val transformer = object : OutputMessageTransformer {
                override suspend fun transform(ctx: TransformerContext, messages: List<UIMessage>) =
                    messages.also { output += "transform:${ctx.model.modelId}" }
                override suspend fun visualTransform(ctx: TransformerContext, messages: List<UIMessage>) =
                    messages.also { output += "visual:${ctx.model.modelId}" }
                override suspend fun onGenerationFinish(ctx: TransformerContext, messages: List<UIMessage>) =
                    messages.also { output += "finish:${ctx.model.modelId}" }
            }
            var started = 0
            var executed = 0
            val results = mutableListOf<UIMessagePart.Tool>()
            var stop: GenerationStopReason? = null
            val catalogues = mutableListOf<String>()
            fun toolsFor(candidate: Model) = if (ModelAbility.TOOL !in candidate.abilities) emptyList()
                else listOf(agentTool("device_info", "offline fixture") { executed++; JsonObject(emptyMap()) })
            GenerationLoop(context, manager, UsageRecorder(db.usageRecordDao()), JsonInstant).generateText(
                settings, primary, listOf(UIMessage.user("test")), assistant = assistant, maxSteps = 1,
                tools = toolsFor(primary),
                refreshDeviceTools = { candidate -> catalogues += candidate.modelId; toolsFor(candidate) },
                outputTransformers = listOf(transformer),
                onToolStarting = { started++; true }, onResultIndexed = { results += it }, onStopped = { stop = it },
            ).collect()
            assertEquals(listOf("primary" to !supportsTools, "fallback" to supportsTools), requests)
            assertEquals(if (supportsTools) listOf("fallback") else emptyList<String>(), catalogues)
            assertEquals(setOf("transform:fallback", "visual:fallback", "finish:fallback"), output.toSet())
            assertEquals(if (supportsTools) 1 else 0, started)
            assertEquals(started, executed)
            val result = results.single()
            if (!supportsTools) {
                val body = Json.parseToJsonElement((result.output.single() as UIMessagePart.Text).text).jsonObject
                assertEquals(JsonPrimitive("MODEL_TOOL_UNSUPPORTED"), body["code"])
                assertEquals(JsonPrimitive(true), body["not_started"])
                assertNull(result.startedAt)
                assertEquals(GenerationStopReason.REPAIR_PAUSED, stop)
            } else {
                assertNotNull(result.startedAt)
                assertEquals(GenerationStopReason.STEP_LIMIT, stop)
            }
        } finally {
            db.close()
        }
    }
}
