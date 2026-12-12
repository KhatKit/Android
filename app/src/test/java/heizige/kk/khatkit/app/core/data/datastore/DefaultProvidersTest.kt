package heizige.kk.khatkit.app.core.data.datastore

import heizige.kk.khatkit.ai.provider.ProviderSetting
import heizige.kk.khatkit.ai.provider.ModelType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class DefaultProvidersTest {
    @Test
    fun `APIMart preset uses asynchronous media API for image and video models`() {
        val provider = DEFAULT_PROVIDERS.filterIsInstance<ProviderSetting.OpenAI>().single { it.name == "APIMart" }
        assertFalse(provider.enabled)
        assertTrue(provider.useApiMartMediaApi)
        assertTrue(provider.models.any { it.type == ModelType.VIDEO && it.modelId == "MiniMax-H3" })
        assertEquals(2, provider.models.count { it.type == ModelType.IMAGE })
    }

    @Test
    fun `retired presets are not included for new installations`() {
        val retiredIds = setOf(
            Uuid.parse("56a94d29-c88b-41c5-8e09-38a7612d6cf8"),
            Uuid.parse("3de58b04-7ac6-4f25-8880-2e2638aeb1d6"),
        )
        assertTrue(DEFAULT_PROVIDERS.none { it.id in retiredIds })
    }

    @Test
    fun `default providers should include vercel ai gateway with expected balance config`() {
        val vercelProviders = DEFAULT_PROVIDERS
            .filterIsInstance<ProviderSetting.OpenAI>()
            .filter { it.name == "Vercel AI Gateway" }

        assertEquals(1, vercelProviders.size)

        val provider = vercelProviders.single()
        assertEquals("https://ai-gateway.vercel.sh/v1", provider.baseUrl)
        assertFalse(provider.enabled)
        assertTrue(provider.builtIn)
        assertTrue(provider.balanceOption.enabled)
        assertEquals("/credits", provider.balanceOption.apiPath)
        assertEquals("balance", provider.balanceOption.resultPath)
    }
}
