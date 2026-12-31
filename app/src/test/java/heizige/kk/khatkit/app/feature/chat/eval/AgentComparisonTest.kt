package heizige.kk.khatkit.app.feature.chat.eval

import android.app.Application
import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.ai.core.TokenUsage
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.provider.*
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.common.http.okhttp.OkHttpClient
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.net.URI
import java.util.UUID
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class AgentComparisonTest {
    @get:Rule val temp = TemporaryFolder()

    private suspend fun trial(
        dynamic: Boolean, target: Int, model: String,
        complete: suspend (List<UIMessage>, TextGenerationParams) -> TextGenerationResult,
    ): JsonObject {
        val code = UUID.randomUUID().toString().take(8)
        val wanted = "khatkit__station_$target"
        var attempts = 0
        var correct = 0
        var calls = 0
        var interventions = 0
        var requests = 0
        var tokens: Long? = 0
        var solved = false
        val cards = (1..40).map { n ->
            Tool("khatkit__station_$n", "查询第 $n 号站回执码 / station_$n receipt",
                parameters = { InputSchema.Obj(buildJsonObject {
                    putJsonObject("ticket") { put("type", "string") }
                }, listOf("ticket")) },
                execute = { args ->
                    val outcome = when {
                        n != target -> "WRONG_STATION"
                        args.jsonObject["ticket"] != JsonPrimitive("A12") -> "INVALID_TICKET"
                        ++attempts == 1 -> "TEMPORARY_ERROR: retry once"
                        else -> code
                    }
                    listOf(UIMessagePart.Text(outcome))
                })
        }
        val ask = Tool("ask_user", "请求用户协助", parameters = { InputSchema.Obj(buildJsonObject {}, emptyList()) },
            execute = { interventions++; listOf(UIMessagePart.Text("User unavailable")) })
        val search = Tool("khatkit__search_cloud_cards",
            "用 query 搜索本地卡片，未列出的卡片可用 run 传完整名称（如 station_1），args 传 JSON 字符串。",
            parameters = { InputSchema.Obj(buildJsonObject {
                for (name in listOf("query", "run", "args")) putJsonObject(name) { put("type", "string") }
            }, emptyList()) },
            execute = { input ->
                val args = input.jsonObject
                val run = args["run"]?.jsonPrimitive?.content.orEmpty()
                if (run.isNotBlank()) {
                    val card = cards.singleOrNull { it.name == "khatkit__$run" }
                    card?.execute(Json.parseToJsonElement(args.getValue("args").jsonPrimitive.content))
                        ?: listOf(UIMessagePart.Text("NOT_FOUND"))
                } else {
                    val query = args["query"]?.jsonPrimitive?.content.orEmpty()
                    listOf(UIMessagePart.Text(cards.filter { it.description.contains(query, true) }
                        .take(10).joinToString { "${it.name.removePrefix("khatkit__")}(ticket: string)" }))
                }
            })
        val available = (if (dynamic) cards else cards.take(20)) + search + ask
        val replay = Replay("请用工具查询第 $target 号站 (station_$target) 票号 A12 的回执码。可自行重试，只回答回执码。",
            model, 5, { interventions++; false }) { _, _ -> error("Non-streaming only") }
        val stop = replay.runIn(temp.newFolder(), UUID.randomUUID().toString(), codingTask = false,
            fixtureTools = available,
            onAnswer = { solved = attempts >= 2 && it.trim() == code },
            completion = { messages, params ->
                check(++requests <= replay.budget)
                val exposed = if (dynamic) params.tools.filter { it.name != "read_tool_result" } else available
                val response = complete(messages, params.copy(tools = exposed, maxTokens = 256))
                val total = response.usage?.totalTokens?.takeIf { it > 0 }
                tokens = if (total == null) null else tokens?.plus(total)
                for (tool in response.message.getTools()) {
                    calls++
                    val run = runCatching { Json.parseToJsonElement(tool.input).jsonObject["run"]?.jsonPrimitive?.content }.getOrNull()
                    if (tool.toolName == wanted && exposed.any { it.name == wanted } ||
                        dynamic && tool.toolName == "tool_search" && exposed.none { it.name == wanted } ||
                        tool.toolName == search.name && (run.isNullOrBlank() || "khatkit__$run" == wanted)) correct++
                }
                response
            }, event = {})
        return buildJsonObject {
            put("arm", if (dynamic) "registry" else "static20")
            put("station", target)
            put("stop", stop)
            put("requests", requests)
            put("autonomous", solved && interventions == 0 && stop == "FINISHED")
            put("interventions", interventions)
            put("calls", calls)
            put("correct", correct)
            put("tokens", tokens?.let(::JsonPrimitive) ?: JsonNull)
            put("recovered", if (attempts == 0) JsonNull else JsonPrimitive(attempts >= 2))
        }
    }

    @Test fun staticArmCanReachLateCardUsingRun() = runBlocking {
        var step = 0
        val row = trial(false, 40, "offline") { history, params ->
            check(params.tools.none { it.name == "tool_search" || it.name == "khatkit__station_40" })
            val message = if (++step < 3) UIMessage.assistant("").copy(parts = listOf(
                UIMessagePart.Tool("read$step", "khatkit__search_cloud_cards",
                    """{"run":"station_40","args":"{\"ticket\":\"A12\"}"}""")
            )) else UIMessage.assistant((history.last().getTools().last().output.single() as UIMessagePart.Text).text)
            TextGenerationResult("b$step", "offline", message)
        }
        assertEquals(JsonPrimitive(true), row["autonomous"])
        assertEquals(JsonNull, row["tokens"])
    }

    @Test fun offlineRecoveryAndUsage() = runBlocking {
        var step = 0
        val row = trial(true, 40, "offline") { history, params ->
            val name = "khatkit__station_40"
            check((step != 0) == params.tools.any { it.name == name })
            val call = when (step++) {
                0 -> UIMessagePart.Tool("search", "tool_search", """{"query":"station_40"}""")
                1, 2 -> UIMessagePart.Tool("read$step", name, """{"ticket":"A12"}""")
                else -> null
            }
            val message = if (call != null) UIMessage.assistant("").copy(parts = listOf(call)) else {
                val result = history.last().getTools().last().output.single() as UIMessagePart.Text
                UIMessage.assistant(result.text)
            }
            TextGenerationResult("s$step", "offline", message, usage = TokenUsage(totalTokens = 12))
        }
        assertEquals(JsonPrimitive(true), row["autonomous"])
        assertEquals(JsonPrimitive(true), row["recovered"])
        assertEquals(JsonPrimitive(3), row["correct"])
        assertEquals(JsonPrimitive(48L), row["tokens"])
    }

    @Test fun compareLiveModel() = runBlocking {
        assumeTrue(System.getenv("KHATKIT_EVAL_OPT_IN") == "20x256")
        fun required(key: String) = requireNotNull(System.getenv("KHATKIT_EVAL_$key")?.takeIf { it.isNotBlank() })
        val model = required("MODEL")
        val base = required("BASE_URL").trimEnd('/')
        val uri = URI(base)
        require(uri.scheme == "https" && uri.host != null && uri.userInfo == null && uri.query == null && uri.fragment == null)
        val config = ProviderSetting.OpenAI(baseUrl = base, apiKey = required("API_KEY"))
        val client = OkHttpClient.Builder().callTimeout(45, TimeUnit.SECONDS)
            .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build()
        try {
            val provider = ProviderManager(client, RuntimeEnvironment.getApplication()).getProviderByType(config)
            val rows = mutableListOf<JsonObject>()
            for ((dynamic, station) in listOf(false to 3, true to 3, true to 40, false to 40)) {
                rows += trial(dynamic, station, model) { messages, params ->
                    provider.generateText(config, messages, params)
                }
            }
            val output = File("build/reports/vibe/live").apply { mkdirs() }
            output.resolve("${UUID.randomUUID()}.json").writeText(buildJsonObject {
                put("model", model)
                put("rows", JsonArray(rows))
                for ((arm, group) in rows.groupBy { it.getValue("arm").jsonPrimitive.content }) {
                    fun sum(key: String) = group.sumOf { it.getValue(key).jsonPrimitive.long }
                    fun rate(a: Long, b: Long) = if (b == 0L) JsonNull else JsonPrimitive(a.toDouble() / b)
                    val recovery = group.mapNotNull { it["recovered"]?.jsonPrimitive?.booleanOrNull }
                    putJsonObject(arm) {
                        put("completion", rate(group.count { it["autonomous"] == JsonPrimitive(true) }.toLong(), group.size.toLong()))
                        put("interventions", sum("interventions"))
                        put("selection", rate(sum("correct"), sum("calls")))
                        put("tokens", if (group.any { it["tokens"] == JsonNull }) JsonNull else JsonPrimitive(sum("tokens")))
                        put("recovery", rate(recovery.count { it }.toLong(), recovery.size.toLong()))
                    }
                }
            }.toString())
        } finally {
            client.connectionPool.evictAll()
        }
    }
}
