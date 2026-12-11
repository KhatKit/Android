package heizige.kk.khatkit.card

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** 解析 card.json。 */
object CardParser {
    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = false
        encodeDefaults = true
    }

    fun parse(text: String): Result<CardManifest> = runCatching {
        val element = json.parseToJsonElement(text)
        val manifest = element as? JsonObject
        val entry = manifest?.get("entry") as? JsonObject
        fun JsonObject?.text(key: String) = (this?.get(key) as? JsonPrimitive)?.contentOrNull
        // Old packages could omit engine while declaring Lua / JS entries. Keep their
        // original auto selection; a WASM declaration always takes precedence.
        val legacyScript = manifest != null && "engine" !in manifest &&
            manifest.text("runtime") != "wasm" && entry.text("wasm").isNullOrBlank() &&
            (!entry.text("lua").isNullOrBlank() || !entry.text("js").isNullOrBlank())
        val normalized = if (legacyScript) {
            JsonObject(manifest + ("engine" to JsonPrimitive("auto")))
        } else {
            element
        }
        json.decodeFromJsonElement(CardManifest.serializer(), normalized)
    }

    fun serialize(manifest: CardManifest): String =
        json.encodeToString(manifest)
}
