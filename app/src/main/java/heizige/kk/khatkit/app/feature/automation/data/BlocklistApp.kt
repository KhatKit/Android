package heizige.kk.khatkit.app.feature.automation.data

import android.content.Intent
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator

internal data class BlocklistApp(val packageName: String, val label: String)

internal suspend fun loadBlocklistApps(pm: PackageManager, blocked: Set<String>): List<BlocklistApp> =
    withContext(Dispatchers.IO) {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = runCatching { pm.queryIntentActivities(launcher, 0) }.getOrDefault(emptyList())
            .mapNotNull { it.activityInfo?.applicationInfo }
            .distinctBy { it.packageName }
            .map { info ->
                val label = runCatching { info.loadLabel(pm).toString() }.getOrNull()
                BlocklistApp(info.packageName, label?.takeIf { it.isNotBlank() } ?: info.packageName)
            }
        // Keep uninstall/reinstall protection removable even when the launcher entry is gone.
        val missing = blocked - apps.map { it.packageName }.toSet()
        (apps + missing.map { BlocklistApp(it, it) }).sortedWith(
            compareByDescending<BlocklistApp> { it.packageName in blocked }
                .thenBy(Collator.getInstance()) { it.label }
                .thenBy { it.packageName }
        )
    }
