package heizige.kk.khatkit.app.core.data.plugin

import android.content.Context
import heizige.kk.khatkit.app.BuildConfig
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.ocr.OcrPluginInstaller
import heizige.kk.khatkit.app.core.data.ocr.OcrPluginLoader
import heizige.kk.khatkit.app.core.data.ssh.SshPluginInstaller
import heizige.kk.khatkit.app.core.data.ssh.SshPluginLoader
import heizige.kk.khatkit.app.core.data.terminal.TerminalPluginInfo
import heizige.kk.khatkit.app.core.data.terminal.TerminalPluginInstaller
import heizige.kk.khatkit.hub.HubClient
import heizige.kk.khatkit.hub.HubItemSummary
import heizige.kk.khatkit.ssh.api.SshPluginInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class NativePlugin(val marketName: String) {
    Terminal(TerminalPluginInfo.MARKET_NAME),
    Ssh(SshPluginInfo.MARKET_NAME),
    Ocr("ocr-mlkit");

    companion object {
        fun named(name: String) = entries.firstOrNull { it.marketName == name }
    }
}

// 这两个已发布的包沿用旧宿主 2.5.5 的下限，KhatKit 重新从 1.x 编号。
// 仅补回已核对的原包，不把整个客户端伪报为旧版本，也不放开后续版本的限制。
private val legacyHashes = mapOf(
    NativePlugin.Ssh.marketName to "156ad1027e4ecdac5468bc25fb0646366e2df4d4a0dcda713a902488a183a9c5",
    NativePlugin.Ocr.marketName to "3e729a6cf1ba8925515c0a2a1bb1f6676da25d0800d4c1410a36e96a5e208321",
)

internal fun nativePluginCatalog(current: List<HubItemSummary>, legacy: List<HubItemSummary>): List<HubItemSummary> {
    val compatible = legacy.filter {
        it.minAppVersion == "2.5.5" && legacyHashes[it.name] == it.sha256 && it.status == "approved"
    }
    return (current + compatible.filterNot { old -> current.any { it.name == old.name } })
        .filter { it.kind == "dependency" && it.id.isNotBlank() && NativePlugin.named(it.name) != null }
        .filter { it.status.isBlank() || it.status == "approved" }
        .filter { it.name != TerminalPluginInfo.MARKET_NAME || it.apiVersion == TerminalPluginInfo.API }
        .groupBy { it.name }.values.map { releases -> releases.firstOrNull { it.preferred } ?: releases.first() }
}

internal class NativePluginRepository(private val context: Context, baseUrl: String) {
    private val base = baseUrl.trim().trimEnd('/')

    private suspend fun catalog(hub: HubClient): List<HubItemSummary> {
        val current = hub.extensionItems(appVersion = BuildConfig.VERSION_NAME)
        val legacy = if (legacyHashes.keys.any { name -> current.none { it.name == name } }) {
            hub.extensionItems(appVersion = "2.5.5")
        } else emptyList()
        return nativePluginCatalog(current, legacy)
    }

    suspend fun list(): List<HubItemSummary> {
        if (base.isEmpty()) return emptyList()
        val hub = HubClient(base)
        return try { catalog(hub) } finally { hub.close() }
    }

    suspend fun install(plugin: NativePlugin, id: String? = null): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(base.isNotEmpty()) { context.getString(R.string.plugin_hub_url_missing) }
            val hub = HubClient(base)
            try {
                val item = catalog(hub).firstOrNull { it.name == plugin.marketName && (id == null || id == it.id) }
                    ?: error(context.getString(R.string.plugin_entry_missing, plugin.marketName))
                val file = hub.downloadExtension(item, context.cacheDir)
                try {
                    when (plugin) {
                        NativePlugin.Terminal -> TerminalPluginInstaller.install(context, file, item.sha256, item.id, item.version)
                            .getOrThrow().version
                        NativePlugin.Ssh -> SshPluginInstaller.install(context, file, item.sha256, item.id)
                            .getOrThrow().also { SshPluginLoader.updateRecord(it) }.version
                        NativePlugin.Ocr -> OcrPluginInstaller.install(context, file, item.sha256, item.id)
                            .getOrThrow().also { OcrPluginLoader.updateRecord(it) }.version
                    }
                } finally { file.delete() }
            } finally { hub.close() }
        }.onFailure { if (it is CancellationException) throw it }
    }
}
