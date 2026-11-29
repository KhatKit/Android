package heizige.kk.khatkit.app.core.data.datastore.migration

import heizige.kk.khatkit.ai.provider.BalanceOption
import heizige.kk.khatkit.ai.provider.CustomHeader
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.ProviderSetting
import heizige.kk.khatkit.app.core.util.JsonInstant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class RetiredProvidersMigrationTest {
    private val siliconFlow = ProviderSetting.OpenAI(
        id = Uuid.parse("56a94d29-c88b-41c5-8e09-38a7612d6cf8"),
        name = "硅基流动",
        baseUrl = "https://api.siliconflow.cn/v1",
        builtIn = true,
    )
    private val sta1n = ProviderSetting.OpenAI(
        id = Uuid.parse("3de58b04-7ac6-4f25-8880-2e2638aeb1d6"),
        name = "STA1N API🍪",
        baseUrl = "https://sta1n.ai/v1",
        enabled = false,
        builtIn = true,
    )

    @Test
    fun `unused presets are removed after loading saved settings or a backup`() {
        val saved: List<ProviderSetting> = listOf(siliconFlow, sta1n)
        val restored = JsonInstant.decodeFromString<List<ProviderSetting>>(JsonInstant.encodeToString(saved))

        // builtIn is transient: migration must recognize persisted IDs without relying on it.
        assertTrue(restored.none { it.builtIn })
        assertTrue(migrateRetiredProviders(restored).isEmpty())
    }

    @Test
    fun `enabling or disabling an unused preset does not prevent removal`() {
        assertTrue(
            migrateRetiredProviders(listOf(siliconFlow.copy(enabled = false), sta1n.copy(enabled = true))).isEmpty(),
        )
    }

    @Test
    fun `configured entries preserve credentials models references and order as custom providers`() {
        val model = Model(modelId = "custom-model", displayName = "Custom model")
        val configured = siliconFlow.copy(apiKey = "test-key", models = listOf(model))
        val other = ProviderSetting.Google(name = "My Gemini")
        val configuredSta1n = sta1n.copy(apiKey = "other-test-key", enabled = true)

        val result = migrateRetiredProviders(listOf(configured, other, configuredSta1n))

        assertEquals(listOf(configured.id, other.id, configuredSta1n.id), result.map { it.id })
        val first = result.first() as ProviderSetting.OpenAI
        assertEquals("test-key", first.apiKey)
        assertEquals(listOf(model), first.models)
        assertEquals(configured.baseUrl, first.baseUrl)
        assertFalse(first.builtIn)
        assertSame(other, result[1])
        val last = result.last() as ProviderSetting.OpenAI
        assertEquals("other-test-key", last.apiKey)
        assertTrue(last.enabled)
        assertFalse(last.builtIn)
        assertEquals(result, migrateRetiredProviders(result))
    }

    @Test
    fun `each kind of customization is retained even without an api key`() {
        val customized = listOf(
            siliconFlow.copy(name = "Renamed provider"),
            siliconFlow.copy(baseUrl = "https://proxy.example/v1"),
            siliconFlow.copy(models = listOf(Model(modelId = "saved-model"))),
            siliconFlow.copy(customHeaders = listOf(CustomHeader("Authorization", "custom-token"))),
            siliconFlow.copy(balanceOption = BalanceOption(enabled = true)),
            siliconFlow.copy(chatCompletionsPath = "/custom/chat"),
            siliconFlow.copy(responsesPath = "/custom/responses"),
            siliconFlow.copy(useResponseApi = true),
            siliconFlow.copy(includeHistoryReasoning = false),
        )

        customized.forEach { original ->
            val migrated = migrateRetiredProviders(listOf(original)).single() as ProviderSetting.OpenAI
            assertEquals(original.copy(builtIn = false), migrated)
        }
    }

    @Test
    fun `manually added entries at the same endpoints are left unchanged`() {
        val manuallyAdded = listOf(
            siliconFlow.copy(id = Uuid.random(), builtIn = false),
            sta1n.copy(id = Uuid.random(), builtIn = false),
        )

        val result = migrateRetiredProviders(manuallyAdded)

        manuallyAdded.zip(result).forEach { (original, migrated) -> assertSame(original, migrated) }
    }

    @Test
    fun `a converted preset keeps its provider type and settings`() {
        val converted = ProviderSetting.Claude(
            id = sta1n.id,
            name = sta1n.name,
            baseUrl = "https://proxy.example/anthropic",
            apiKey = "test-key",
            builtIn = true,
        )

        val result = migrateRetiredProviders(listOf(converted)).single() as ProviderSetting.Claude

        // Compare persisted fields; UI description lambdas are deliberately cleared on retirement.
        assertEquals(
            JsonInstant.encodeToString<ProviderSetting>(converted),
            JsonInstant.encodeToString<ProviderSetting>(result),
        )
        assertFalse(result.builtIn)
    }
}
