package heizige.kk.khatkit.app.core.data.ai

import heizige.kk.khatkit.app.core.util.JsonInstant
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Preserve machine-readable facts when a JSON body's preview exceeds the context budget. */
internal fun boundedToolOutputJson(text: String, outputPath: String, totalChars: Int): String? {
    val original = runCatching { JsonInstant.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
    return buildJsonObject {
        val facts = setOf(
            "path", "sha256", "slice_sha256", "full_hash_unavailable", "change_id",
            "session_id", "state", "exitCode", "timedOut", "truncated", "log_path",
            "offset", "next_offset", "next_stdout_offset", "next_stderr_offset",
            "offset_unit", "file_size", "has_more", "instructions_complete",
        )
        original.filterKeys { it in facts }.forEach { (key, value) ->
            if (value is JsonPrimitive && value.toString().length <= 4096) put(key, value)
        }
        original["instruction_versions"]?.takeIf { it.toString().length <= 4096 }?.let {
            put("instruction_versions", it)
        }
        if (original.containsKey("error")) {
            put("error", original["error"].toString().take(1024))
        }
        put("output_truncated", true)
        put("full_output_path", outputPath)
        put("total_characters", totalChars)
        put("read_full_output_before_following_cursors", true)
        put("message", "Use read_tool_result with ref=full_output_path and offset=0, then next_offset. This preview omits body content.")
        put("preview", text.take(2048))
    }.toString()
}
