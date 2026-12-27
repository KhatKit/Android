package heizige.kk.khatkit.app.feature.onboarding

import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.ModelType
import heizige.kk.khatkit.ai.provider.ProviderSetting
import heizige.kk.khatkit.app.core.data.datastore.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class GreetingTest {
    @Test
    fun `page control cannot skip consent`() {
        assertEquals(
            listOf(GreetingStep.Welcome, GreetingStep.Agreement),
            GreetingStep.entries.filter { it.canEnter(accepted = false) },
        )
        assertTrue(GreetingStep.entries.all { it.canEnter(accepted = true) })
    }

    @Test
    fun `discovery retains local ids and an existing default`() {
        val local = Model(modelId = "chat")
        val other = Model(modelId = "other")
        val source = ProviderSetting.OpenAI(models = listOf(local, other))
        val initial = Settings(providers = listOf(source), chatModelId = other.id)
        val updated = initial.withGreetingModels(source, listOf(Model("chat"), Model("new"), Model("new")))
        assertEquals(listOf("chat", "other", "new"), updated.providers.single().models.map { it.modelId })
        assertEquals(other.id, updated.chatModelId)
        assertEquals(local.id, updated.fastModelId)
    }

    @Test
    fun `non chat models are not selected as chat defaults`() {
        val source = ProviderSetting.OpenAI()
        val initial = Settings(providers = listOf(source))
        val updated = initial.withGreetingModels(source, listOf(Model("image", type = ModelType.IMAGE)))
        assertEquals(initial.chatModelId, updated.chatModelId)
        assertEquals(initial.fastModelId, updated.fastModelId)
    }

    @Test
    fun `stale discovery does not change an edited or disabled provider`() {
        val source = ProviderSetting.OpenAI()
        for (changed in listOf(source.copy(baseUrl = "https://example.org"), source.copy(enabled = false))) {
            val initial = Settings(providers = listOf(changed))
            assertSame(initial, initial.withGreetingModels(source, listOf(Model("old"))))
        }
    }
}
