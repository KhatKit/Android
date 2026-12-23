package heizige.kk.khatkit.workspace

import android.content.Context
import android.net.ConnectivityManager

/** Both background commands and interactive shells need the current network, not the install-time one. */
fun Context.activeDnsServers(): List<String> {
    val manager = getSystemService(ConnectivityManager::class.java) ?: return emptyList()
    return try {
        val network = manager.activeNetwork ?: return emptyList()
        manager.getLinkProperties(network)?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()
    } catch (_: SecurityException) {
        emptyList()
    }
}
