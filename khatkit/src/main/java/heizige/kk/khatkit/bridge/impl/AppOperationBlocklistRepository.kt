package heizige.kk.khatkit.bridge.impl

import android.content.Context

/** Shared by the host and card bridges. Read the latest set even during a running task. */
class AppOperationBlocklistRepository(context: Context) {
    private val preferences = context.getSharedPreferences("app_operation_blocklist", Context.MODE_PRIVATE)

    val packages: Set<String>
        get() = preferences.getStringSet("packages", emptySet()).orEmpty().toSet()

    fun isBlocked(packageName: String?): Boolean =
        packageName != null && preferences.getStringSet("packages", emptySet()).orEmpty().contains(packageName)

    fun setBlocked(packageName: String, blocked: Boolean) {
        require(packageName.isNotBlank())
        synchronized(preferences) {
            val updated = if (blocked) packages + packageName else packages - packageName
            preferences.edit().putStringSet("packages", updated).apply()
        }
    }
}
