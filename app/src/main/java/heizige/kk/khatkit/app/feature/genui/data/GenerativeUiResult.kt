package heizige.kk.khatkit.app.feature.genui.data

import heizige.kk.khatkit.ai.ui.UIMessagePart
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

sealed interface GenerativeUiResult {
    data object Pending : GenerativeUiResult
    data class Ready(val spec: GenerativeUiSpec) : GenerativeUiResult
    data class Failed(val code: String, val diagnostic: String) : GenerativeUiResult
}

/** Execution failures must never be mistaken for an empty or successful UI. */
fun UIMessagePart.Tool.generativeUiResult(): GenerativeUiResult {
    if (!isExecuted) return GenerativeUiResult.Pending
    val outputText = output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
    return try {
        val raw = Json.parseToJsonElement(outputText)
        val obj = raw as? JsonObject
        fun text(key: String) = (obj?.get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
        if ((obj?.get("success") as? JsonPrimitive)?.booleanOrNull == false || text("error").isNotBlank()) {
            GenerativeUiResult.Failed(
                code = text("error").ifBlank { "INVALID_GENERATIVE_UI" },
                diagnostic = text("diagnostic").ifBlank { text("message") }.take(500),
            )
        } else {
            GenerativeUiResult.Ready(parseGenerativeUiSpec(raw))
        }
    } catch (e: Exception) {
        GenerativeUiResult.Failed("INVALID_GENERATIVE_UI", e.message.orEmpty().take(500))
    }
}

/** Retry is tied to a failed call in the current branch; it cannot execute the unvalidated input. */
fun UIMessagePart.Tool.generativeUiRetryMessage(): String {
    require(toolName == GENERATIVE_UI_TOOL_NAME)
    val failure = generativeUiResult() as? GenerativeUiResult.Failed ?: error("UI has not failed")
    return buildJsonObject {
        put("type", "generative_ui_retry")
        put("tool_call_id", toolCallId)
        put("message", "Correct the failed render_generative_ui arguments using its diagnostic and call the tool again. Use only documented nodes, properties and icon names. Do not replace the interface with HTML or claim it works before success=true.")
        put("error", failure.code)
        put("diagnostic", failure.diagnostic)
        if (input.toByteArray().size <= GENERATIVE_UI_MAX_BYTES) {
            runCatching { Json.parseToJsonElement(input) }.getOrNull()?.let { put("arguments", it) }
        }
    }.toString()
}
