package heizige.kk.khatkit.app.core.data.terminal

import android.content.Context
import android.util.Log
import dalvik.system.DexClassLoader
import java.io.File

object TerminalPluginLoader {
    @Volatile private var loadedVersion: String? = null

    fun isLoadable(context: Context, record: TerminalPluginRecord?): Boolean {
        if (record == null) return false
        if (loadedVersion == record.version) return true
        return runCatching {
            val dex = File(TerminalPluginInstaller.versionDir(context, record.version), "classes.dex")
            require(dex.isFile)
            if (dex.canWrite()) dex.setReadOnly()
            // The host includes Termux JNI. The plugin copy prepends a second argv[0]
            // and would change the ABI of every workspace shell after opening this page.
            val loader = DexClassLoader(dex.absolutePath, context.codeCacheDir.absolutePath, null, context.classLoader)
            loader.loadClass(record.entryClass).getDeclaredConstructor().newInstance()
            loadedVersion = record.version
            true
        }.onFailure { Log.w("TerminalPluginLoader", "terminal plugin load failed", it) }.getOrDefault(false)
    }

    fun invalidate() {
        loadedVersion = null
    }
}
