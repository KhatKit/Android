package heizige.kk.khatkit.engine

import android.content.Context
import android.os.Build
import heizige.kk.khatkit.R
import heizige.kk.khatkit.hub.HubClient
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** First Lua use downloads the optional Hub extension. WASM / JS never enter this flow. */
class LuaRuntimeManager(
    context: Context,
    private val hubBaseUrl: () -> String,
    private val onStatus: (String) -> Unit = {},
) {
    private val context = context.applicationContext
    private val packages = LuaRuntimePackage(File(this.context.filesDir, "runtimes/lua"))

    fun status(): String = when {
        LuaRuntime.isAvailable -> "ready"
        !File(context.filesDir, "runtimes/lua/installed.json").isFile -> "not_installed"
        else -> "cached_unverified"
    }

    suspend fun ensure(): EngineResult.Err? = mutex.withLock {
        if (LuaRuntime.isAvailable) return null
        try {
            packages.cached(Build.SUPPORTED_ABIS.toList())?.let { library ->
                LuaRuntime.load(library.file, library.sha256)
                return null
            }
            val base = hubBaseUrl().trim().trimEnd('/')
            if (base.isEmpty()) return EngineResult.Err(
                "LUA_RUNTIME_REQUIRED", context.getString(R.string.khatkit_lua_runtime_required),
            )
            onStatus(context.getString(R.string.khatkit_lua_runtime_downloading))
            val hub = HubClient(base)
            try {
                val item = hub.fetchItems(kind = "dependency", query = LuaRuntime.MARKET_NAME, limit = 100)
                    .filter {
                        it.name == LuaRuntime.MARKET_NAME &&
                            (it.apiVersion == null || it.apiVersion == LuaRuntime.MARKET_API_VERSION)
                    }
                    .sortedByDescending { it.preferred }
                    .firstOrNull()
                    ?: return EngineResult.Err(
                        "LUA_RUNTIME_REQUIRED", context.getString(R.string.khatkit_lua_runtime_required),
                    )
                val archive = hub.downloadExtension(item, context.cacheDir)
                try {
                    val library = packages.install(archive, item.sha256, Build.SUPPORTED_ABIS.toList())
                    LuaRuntime.load(library.file, library.sha256)
                } finally {
                    archive.delete()
                }
            } finally {
                hub.close()
            }
            null
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            EngineResult.Err(
                "LUA_RUNTIME_UNAVAILABLE",
                context.getString(R.string.khatkit_lua_runtime_failed, error.message ?: error.javaClass.simpleName),
            )
        }
    }

    companion object {
        // Shared by all CardExecutors: concurrent Lua cards install/load once per process.
        private val mutex = Mutex()
    }
}
