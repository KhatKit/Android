package heizige.kk.khatkit.app.core.data.datastore.migration

import androidx.datastore.preferences.core.mutablePreferencesOf
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.util.JsonInstant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AssistantExtensionsMigrationTest {
    private val old = """[{"name":"existing","mcpServers":[]}]"""

    @Test fun newAssistantsDoNotDiscoverCloudCards() {
        assertFalse(Assistant().enableCloudCardDiscovery)
        val roundTrip = JsonInstant.decodeFromString<Assistant>(JsonInstant.encodeToString(Assistant()))
        assertFalse(roundTrip.enableCloudCardDiscovery)
    }

    @Test fun oldInstallationKeepsItsCapabilityAndMigrationIsIdempotent() = runBlocking {
        val migration = PreferenceStoreV8Migration()
        val oldPrefs = mutablePreferencesOf(
            SettingsRepository.VERSION to 7,
            SettingsRepository.ASSISTANTS to old,
        )
        val result = migration.migrate(oldPrefs)
        val roles = JsonInstant.decodeFromString<List<Assistant>>(result[SettingsRepository.ASSISTANTS]!!)
        assertTrue(roles.single().enableCloudCardDiscovery)
        assertNull(roles.single().enabledCardNames)
        assertFalse(migration.shouldMigrate(result))
        assertEquals(migrateAssistantExtensions(old), migrateAssistantExtensions(migrateAssistantExtensions(old)))
    }

    @Test fun oldBackupKeepsCloudWhileExplicitDisabledAndCardSelectionStayDisabled() {
        val migrated = SettingsJsonMigrator.migrate("""{"assistants":$old}""")
        assertTrue(JsonInstant.decodeFromString<Settings>(migrated).assistants.single().enableCloudCardDiscovery)
        val explicit = """[{"enableCloudCardDiscovery":false,"enabledCardNames":[]}]"""
        val restored = JsonInstant.decodeFromString<Settings>(
            SettingsJsonMigrator.migrate("""{"assistants":$explicit}"""),
        ).assistants.single()
        assertFalse(restored.enableCloudCardDiscovery)
        assertEquals(emptySet<String>(), restored.enabledCardNames)
    }

    @Test fun preV4InstallDoesNotLoseLegacyStateWhenReserialized() = runBlocking {
        val result = PreferenceStoreV4Migration().migrate(mutablePreferencesOf(SettingsRepository.ASSISTANTS to old))
        val roles = JsonInstant.decodeFromString<List<Assistant>>(result[SettingsRepository.ASSISTANTS]!!)
        assertTrue(roles.single().enableCloudCardDiscovery)
    }
}
