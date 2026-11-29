package heizige.kk.khatkit.app.core.data.datastore.migration

import heizige.kk.khatkit.ai.provider.ProviderSetting
import kotlin.uuid.Uuid

/** Historical identities only: these entries are never added to the provider list. */
private val retiredProviders = listOf(
    ProviderSetting.OpenAI(
        id = Uuid.parse("56a94d29-c88b-41c5-8e09-38a7612d6cf8"),
        name = "硅基流动",
        baseUrl = "https://api.siliconflow.cn/v1",
    ),
    ProviderSetting.OpenAI(
        id = Uuid.parse("3de58b04-7ac6-4f25-8880-2e2638aeb1d6"),
        name = "STA1N API🍪",
        baseUrl = "https://sta1n.ai/v1",
        enabled = false,
    ),
).associateBy { it.id }

/**
 * Remove unused presets on upgrade or backup restore. Customized entries retain their IDs and
 * settings as regular providers, so model selections and saved credentials remain usable.
 */
internal fun migrateRetiredProviders(providers: List<ProviderSetting>): List<ProviderSetting> =
    providers.mapNotNull { provider ->
        val retired = retiredProviders[provider.id] ?: return@mapNotNull provider
        val custom = provider.copyProvider(
            builtIn = false,
            description = retired.description,
            shortDescription = retired.shortDescription,
        )
        // Enabling/disabling an otherwise untouched preset does not configure it.
        custom.takeUnless { it.copyProvider(enabled = retired.enabled) == retired }
    }
