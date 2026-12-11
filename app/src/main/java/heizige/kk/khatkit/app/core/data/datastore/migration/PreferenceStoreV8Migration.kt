package heizige.kk.khatkit.app.core.data.datastore.migration

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.util.JsonInstant
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Preserve the previous implicit cloud capability for existing assistants only. */
internal fun migrateAssistantExtensions(raw: String): String {
    val assistants = JsonInstant.parseToJsonElement(raw) as JsonArray
    return JsonArray(assistants.map { item ->
        val assistant = item as JsonObject
        if ("enableCloudCardDiscovery" in assistant) assistant
        else JsonObject(assistant + ("enableCloudCardDiscovery" to JsonPrimitive(true)))
    }).toString()
}

class PreferenceStoreV8Migration : DataMigration<Preferences> {
    override suspend fun shouldMigrate(currentData: Preferences) =
        (currentData[SettingsRepository.VERSION] ?: 0) < 8

    override suspend fun migrate(currentData: Preferences): Preferences {
        val prefs = currentData.toMutablePreferences()
        prefs[SettingsRepository.ASSISTANTS]?.let { raw ->
            // Invalid data stays recoverable; do not replace it with an empty list.
            runCatching { migrateAssistantExtensions(raw) }.getOrNull()?.let {
                prefs[SettingsRepository.ASSISTANTS] = it
            }
        }
        prefs[SettingsRepository.VERSION] = 8
        return prefs.toPreferences()
    }

    override suspend fun cleanUp() = Unit
}
