package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.hub.CardCache
import heizige.kk.khatkit.hub.CardIndexEntry
import heizige.kk.khatkit.hub.HubClient
import heizige.kk.khatkit.hub.LoadedCard

/**
 * AI 与扩展管理共用的包入口。校验、下载和落盘继续由 CardCache/HubClient 负责；
 * 运行、审批、调度和目录通知属于调用方，不随包读写触发。
 */
internal class CardPackageRepository(
    private val cache: CardCache,
    private val hub: () -> HubClient,
) {
    fun installedCards(): List<LoadedCard> = cache.installedCards()

    fun installedVersions(): Map<String, String> = cache.installedVersions()

    suspend fun install(entry: CardIndexEntry, force: Boolean = false) {
        cache.ensure(entry, hub(), force)
    }

    suspend fun resolve(entry: CardIndexEntry): LoadedCard =
        cache.load(cache.ensure(entry, hub())).also { card ->
            require(card.manifest.version == entry.version) { "CARD_VERSION_CHANGED" }
            require(card.manifest.parameters == entry.parameters) { "CARD_SCHEMA_CHANGED" }
        }

    fun uninstall(name: String): Boolean = cache.uninstall(name)
}
