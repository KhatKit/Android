package heizige.kk.khatkit.app.core.data.ai

import heizige.kk.khatkit.app.core.util.JsonInstant
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Preserve refusal and verification facts even if the result body must be paged. */
internal fun boundedToolOutputJson(text: String, outputPath: String, totalChars: Int): String? {
    val original = runCatching { JsonInstant.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
    val receipt = buildJsonObject {
        for (key in listOf("ok", "success", "isError", "accepted", "launch_requested", "not_started", "code",
                "status", "snapshot", "source_sha256", "tests_passed")) {
            val value = original[key] as? JsonPrimitive ?: continue
            if (value.content.length <= 96) put(key, value)
        }
        original["error"]?.takeUnless { it is JsonNull }?.let { put("error", it.toString().take(1024)) }
        put("output_truncated", true)
        put("full_output_path", outputPath)
        put("total_characters", totalChars)
        put("read_full_output_before_following_cursors", true)
        put("message", "Use read_tool_result with ref=full_output_path and offset=0, then next_offset. This preview omits body content.")
    }
    val summary = buildJsonObject {
        receipt.forEach { (key, value) -> put(key, value) }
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
        put("preview", text.take(2048))
    }.toString()
    return if (summary.encodeToByteArray().size <= 256 * 1024) summary else receipt.toString()
}
