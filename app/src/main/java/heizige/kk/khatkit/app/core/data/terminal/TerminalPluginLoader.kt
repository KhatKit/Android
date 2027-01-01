package heizige.kk.khatkit.app.core.data.terminal

import android.content.Context
import android.util.Log
import dalvik.system.DexClassLoader
import java.io.File
import heizige.kk.khatkit.terminal.api.TerminalRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object TerminalPluginLoader {
    private var loaded: Pair<String, TerminalRuntime>? = null

    suspend fun runtime(context: Context): TerminalRuntime? = withContext(Dispatchers.IO) {
        TerminalPluginRepository(context).read()?.let { load(context, it) }
    }

    fun isLoadable(context: Context, record: TerminalPluginRecord?): Boolean {
        return record != null && load(context, record) != null
    }

    @Synchronized
    private fun load(context: Context, record: TerminalPluginRecord): TerminalRuntime? {
        return runCatching {
            require(record.entryClass == TerminalPluginInfo.ENTRY && record.pluginId == TerminalPluginInfo.ID)
            val root = TerminalPluginInstaller.versionDir(context, record)
            val libs = requireNotNull(TerminalPluginInstaller.nativeLibDir(context, record))
            val dex = File(root, "classes.dex")
            val so = File(libs, "libtermux.so")
            require(dex.isFile && so.isFile)
            loaded?.takeIf { it.first == record.directory }?.let { return it.second }
            for (file in listOf(dex, so)) {
                require(!file.canWrite() && TerminalPluginInstaller.sha256(file) == record.hashes[file.relativeTo(root).path])
            }
            val loader = DexClassLoader(dex.absolutePath, context.codeCacheDir.absolutePath, libs.absolutePath, context.classLoader)
            val runtime = loader.loadClass(record.entryClass).asSubclass(TerminalRuntime::class.java)
                .getDeclaredConstructor().newInstance()
            Class.forName("com.termux.terminal.JNI", true, loader)
            loaded = record.directory to runtime
            runtime
        }.onFailure { Log.w("TerminalPluginLoader", "terminal plugin load failed", it) }.getOrNull()
    }

    @Synchronized
    fun invalidate() { loaded = null }
}
