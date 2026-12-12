package heizige.kk.khatkit.ai.provider.providers.apimart

import heizige.kk.khatkit.ai.provider.CustomBody
import heizige.kk.khatkit.ai.provider.CustomHeader
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.ModelType
import heizige.kk.khatkit.ai.provider.ProviderSetting
import heizige.kk.khatkit.ai.ui.ImageGenerationItem
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.ai.util.KeyRoulette
import heizige.kk.khatkit.ai.util.encodeBase64
import heizige.kk.khatkit.ai.util.json
import heizige.kk.khatkit.ai.util.mergeCustomHeaders
import heizige.kk.khatkit.common.http.okhttp.OkHttpClient
import heizige.kk.khatkit.common.http.okhttp.Request
import heizige.kk.khatkit.common.http.okhttp.toMediaType
import heizige.kk.khatkit.common.http.okhttp.toRequestBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.net.URLEncoder
import kotlin.io.encoding.Base64

/** APIMart submits asynchronous media tasks and exposes their results through /tasks/{id}. */
internal class ApiMartMediaGenerationHelper(
    private val client: OkHttpClient,
    private val keyRoulette: KeyRoulette,
    private val pollingIntervalMillis: Long = 5_000,
    private val timeoutMillis: Long = 15 * 60_000,
) {
    fun generate(
        setting: ProviderSetting.OpenAI,
        model: Model,
        prompt: String,
        count: Int,
        size: String,
        images: List<String> = emptyList(),
        customHeaders: List<CustomHeader> = emptyList(),
        customBody: List<CustomBody> = emptyList(),
    ): Flow<ImageGenerationItem> = flow {
        withTimeout(timeoutMillis) {
            val key = keyRoulette.next(setting.apiKey, setting.id.toString())
            fun request(path: String) = Request.Builder()
                .url("${setting.baseUrl.trimEnd('/')}$path")
                .headers(setting.mergeCustomHeaders(customHeaders))
                .header("Authorization", "Bearer $key")

            val video = model.type == ModelType.VIDEO
            val body = if (video) buildVideoBody(model.modelId, prompt, count, size, images, customBody)
            else buildBody(model.modelId, prompt, count, size, images, customBody)
            val submission = executeJson(
                request(if (video) "/videos/generations" else "/images/generations")
                    .post(body.toString().toRequestBody("application/json".toMediaType()))
                    .build()
            )
            val taskId = parseSubmission(submission)
            val pathId = URLEncoder.encode(taskId, "UTF-8").replace("+", "%20")
            while (true) {
                delay(pollingIntervalMillis)
                val task = executeJson(request("/tasks/$pathId").get().build())
                val urls = completedImageUrls(task, if (video) "videos" else "images") ?: continue
                for (url in urls) {
                    if (video) {
                        emit(ImageGenerationItem(data = "", mimeType = "video/mp4", downloadUrl = url))
                        continue
                    }
                    // Download URLs are often signed CDN URLs. Provider credentials stay on the API.
                    client.newCall(Request.Builder().url(url).get().build()).await().use { response ->
                        check(response.isSuccessful) { "APIMart image download failed: HTTP ${response.code}" }
                        emit(
                            ImageGenerationItem(
                                data = Base64.encode(response.body.bytes()),
                                mimeType = response.body.contentType()?.toString()
                                    ?.takeIf { it.startsWith("image/") } ?: imageMimeType(url),
                            )
                        )
                    }
                }
                break
            }
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun executeJson(request: Request): JsonObject =
        client.newCall(request).await().use { response ->
            check(response.isSuccessful) { "APIMart request failed: HTTP ${response.code}: ${response.body.string()}" }
            json.parseToJsonElement(response.body.string()).jsonObject
        }

    internal companion object {
        fun buildVideoBody(
            modelId: String,
            prompt: String,
            count: Int,
            size: String,
            images: List<String>,
            customBody: List<CustomBody>,
        ): JsonObject = buildJsonObject {
            require(count == 1) { "APIMart generates one video per task" }
            require(prompt.isNotBlank()) { "APIMart video generation requires a prompt" }
            customBody.forEach { put(it.key, it.value) }
            put("model", modelId)
            put("prompt", prompt)
            if (images.isNotEmpty()) {
                put("image_with_roles", JsonArray(images.map {
                    buildJsonObject {
                        put("url", UIMessagePart.Image(it).encodeBase64().getOrThrow().base64)
                        put("role", "reference_image")
                    }
                }))
            }
            if (size.isNotBlank() && !size.equals("auto", ignoreCase = true)) {
                if (':' in size) put("aspect_ratio", size)
                else put("resolution", size)
            }
        }

        fun buildBody(
            modelId: String,
            prompt: String,
            count: Int,
            size: String,
            images: List<String>,
            customBody: List<CustomBody>,
        ): JsonObject = buildJsonObject {
            require(prompt.isNotBlank()) { "APIMart image generation requires a prompt" }
            require(count > 0) { "Image count must be positive" }
            customBody.forEach { put(it.key, it.value) }
            put("model", modelId)
            put("prompt", prompt)
            put("n", count)
            if (images.isNotEmpty()) {
                put("image_urls", JsonArray(images.map {
                    JsonPrimitive(UIMessagePart.Image(it).encodeBase64().getOrThrow().base64)
                }))
            }
            if (size.isNotBlank() && !size.equals("auto", ignoreCase = true)) {
                when {
                    Regex("""\d+[xX]\d+""").matches(size) || ':' in size -> put("size", size.lowercase())
                    else -> put("resolution", size.lowercase())
                }
            }
        }

        fun parseSubmission(root: JsonObject): String {
            val item = when (val data = root["data"]) {
                is JsonArray -> data.firstOrNull() as? JsonObject
                is JsonObject -> data
                else -> null
            } ?: error("APIMart response does not contain task data")
            return item.string("task_id")?.takeIf(String::isNotBlank)
                ?: error("APIMart response does not contain task_id")
        }

        /** null means still running; terminal errors must never be mistaken for an empty success. */
        fun completedImageUrls(root: JsonObject, kind: String = "images"): List<String>? {
            val data = root["data"] as? JsonObject ?: error("APIMart response does not contain task data")
            when (val status = data.string("status")?.lowercase()) {
                "submitted", "pending", "processing" -> return null
                "failed", "cancelled", "canceled" -> {
                    val reason = (data["error"] as? JsonObject)?.string("message")
                    error(reason ?: "APIMart task $status")
                }
                "completed" -> Unit
                else -> error("Unknown APIMart task status: $status")
            }
            val result = data["result"] as? JsonObject
            val urls = (result?.get(kind) as? JsonArray).orEmpty()
                .filterIsInstance<JsonObject>().flatMap { image ->
                    when (val url = image["url"]) {
                        is JsonArray -> url.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                        is JsonPrimitive -> listOfNotNull(url.contentOrNull)
                        else -> emptyList()
                    }
                }.filter(String::isNotBlank)
            check(urls.isNotEmpty()) { "APIMart completed task has no $kind" }
            return urls
        }

        private fun JsonObject.string(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull

        private fun imageMimeType(url: String): String = when (
            url.substringBefore('?').substringAfterLast('.').lowercase()
        ) {
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            else -> "image/png"
        }
    }
}
