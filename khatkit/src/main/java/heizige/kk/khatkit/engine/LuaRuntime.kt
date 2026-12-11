package heizige.kk.khatkit.engine

import java.io.File
import java.security.MessageDigest

/** Process lifetime loader; never searches the APK for Lua. */
object LuaRuntime {
    const val API_VERSION = 1
    const val MARKET_NAME = "lua-runtime"
    const val MARKET_API_VERSION = "1.0.0"

    @Volatile
    var isAvailable: Boolean = false
        private set

    @Volatile
    private var loadedPath: String? = null

    /** Only call with an artifact installed in app-private storage and its verified digest. */
    @Synchronized
    internal fun load(library: File, expectedSha256: String) {
        if (isAvailable) return
        require(library.isFile && library.length() in 1..MAX_LIBRARY_BYTES) { "LUA_RUNTIME_FILE_INVALID" }
        require(sha256(library).equals(expectedSha256, ignoreCase = true)) { "LUA_RUNTIME_HASH_MISMATCH" }
        System.load(library.canonicalPath)
        check(LuaNative.nativeApiVersion() == API_VERSION) { "LUA_RUNTIME_API_MISMATCH" }
        loadedPath = library.canonicalPath
        isAvailable = true
    }

    internal fun isLoaded(library: File): Boolean = loadedPath == library.canonicalPath

    internal const val MAX_LIBRARY_BYTES = 8L * 1024 * 1024

    internal fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
