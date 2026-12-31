package heizige.kk.khatkit.search

import androidx.compose.material3.Text
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.search.SearchResult.SearchResultItem
import heizige.kk.khatkit.search.SearchRepository.Companion.httpClient
import heizige.kk.khatkit.search.SearchRepository.Companion.json
import heizige.kk.khatkit.search.SearchRepository.Companion.keyRoulette
import heizige.kk.khatkit.common.http.okhttp.toMediaType
import heizige.kk.khatkit.common.http.okhttp.Request
import heizige.kk.khatkit.common.http.okhttp.toRequestBody

object AnySearchRepository : SearchRepository<SearchOptions.AnySearchOptions> {
    override val name: String = "AnySearch"

    private const val BASE_URL = "https://api.anysearch.com/v1"
    private const val MAX_RESULTS = 10

    @Composable
    override fun Description() {
        val urlHandler = LocalUriHandler.current
        MochiButton(
            style = MochiButtonStyle.Text,
            onClick = {
                urlHandler.openUri("https://www.anysearch.com/console/api-keys")
            }
        ) {
            Text(stringResource(R.string.click_to_get_api_key))
        }
    }

    override fun parameters(options: SearchOptions.AnySearchOptions): InputSchema? =
        InputSchema.Obj(
            properties = buildJsonObject {
                put("query", buildJsonObject {
                    put("type", "string")
                    put("description", "Search query")
                })
            },
            required = listOf("query")
        )

    override fun scrapingParameters(options: SearchOptions.AnySearchOptions): InputSchema? =
        InputSchema.Obj(
            properties = buildJsonObject {
                put("url", buildJsonObject {
                    put("type", "string")
                    put("description", "url to scrape")
                })
            },
            required = listOf("url")
        )

    override suspend fun search(
        params: JsonObject,
        commonOptions: SearchCommonOptions,
        serviceOptions: SearchOptions.AnySearchOptions
    ): Result<SearchResult> = withContext(Dispatchers.IO) {
        runCatching {
            val query = params["query"]?.jsonPrimitive?.content ?: error("query is required")
            val bodyRaw = post(
                path = "search",
                body = buildJsonObject {
                    put("query", query)
                    put("max_results", commonOptions.resultSize.coerceIn(1, MAX_RESULTS))
                },
                options = serviceOptions,
            )

            SearchResult(
                items = json.decodeFromString<AnySearchResponse>(bodyRaw).data.results.map {
                    SearchResultItem(
                        title = it.title,
                        url = it.url,
                        text = it.snippet.ifBlank { it.content },
                        publishedDate = it.publishedAt.ifBlank { null },
                    )
                }
            )
        }
    }

    override suspend fun scrape(
        params: JsonObject,
        commonOptions: SearchCommonOptions,
        serviceOptions: SearchOptions.AnySearchOptions
    ): Result<ScrapedResult> = withContext(Dispatchers.IO) {
        runCatching {
            val url = params["url"]?.jsonPrimitive?.content ?: error("url is required")
            val bodyRaw = post(
                path = "extract",
                body = buildJsonObject { put("url", url) },
                options = serviceOptions,
            )

            val data = json.decodeFromString<AnySearchExtractResponse>(bodyRaw).data
            ScrapedResult(
                urls = listOf(
                    ScrapedResultUrl(
                        url = data.url.ifBlank { url },
                        content = data.content,
                        metadata = ScrapedResultMetadata(
                            title = data.title.ifBlank { null },
                        )
                    )
                )
            )
        }
    }

    private suspend fun post(
        path: String,
        body: JsonObject,
        options: SearchOptions.AnySearchOptions,
    ): String {
        val apiKey = keyRoulette.next(options.apiKey, options.id.toString())
        val request = Request.Builder()
            .url("$BASE_URL/$path")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .apply {
                // 没有 Key 时走匿名额度；带上空的 Authorization 会被当成无效 Key 拒绝
                if (apiKey.isNotBlank()) addHeader("Authorization", "Bearer $apiKey")
            }
            .build()

        return httpClient.newCall(request).await().use { response ->
            val bodyRaw = response.body.string()
            if (!response.isSuccessful) {
                val message = runCatching {
                    json.decodeFromString<AnySearchErrorResponse>(bodyRaw).message
                }.getOrNull() ?: bodyRaw
                error("AnySearch $path failed: #${response.code} $message")
            }
            bodyRaw
        }
    }

    @Serializable
    private data class AnySearchResponse(
        val data: AnySearchData,
    )

    @Serializable
    private data class AnySearchData(
        val results: List<AnySearchResultItem> = emptyList(),
    )

    @Serializable
    private data class AnySearchResultItem(
        val title: String = "",
        val url: String,
        val snippet: String = "",
        val content: String = "",
        @SerialName("published_at")
        val publishedAt: String = "",
    )

    @Serializable
    private data class AnySearchExtractResponse(
        val data: AnySearchExtractData,
    )

    @Serializable
    private data class AnySearchExtractData(
        val url: String = "",
        val title: String = "",
        val content: String = "",
    )

    @Serializable
    private data class AnySearchErrorResponse(
        val message: String,
    )
}
