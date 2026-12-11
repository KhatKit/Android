package heizige.kk.khatkit.app.feature.tools.helper

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutManager
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.feature.tools.data.ToolShortcutTokenRepository

internal object ToolShortcutHelper {
    const val ACTION = "heizige.kk.khatkit.app.action.OPEN_PINNED_TOOL"
    private const val EXTRA_NAME = "tool_name"
    private const val EXTRA_TOKEN = "tool_token"
    private val cardName = Regex("[a-z][a-z0-9_-]{0,63}")

    fun resolve(context: Context, intent: Intent): Screen.ToolMigration? {
        val name = intent.getStringExtra(EXTRA_NAME)?.takeIf(cardName::matches) ?: return null
        val token = intent.getStringExtra(EXTRA_TOKEN) ?: return null
        if (!ToolShortcutTokenRepository.matches(context, name, token)) return null
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return null
        val shortcut = runCatching { manager.pinnedShortcuts.firstOrNull { it.id == id(name) && it.isEnabled } }
            .getOrNull() ?: return null
        return Screen.ToolMigration(name)
    }

    private fun id(name: String) = "tool-card:$name"
}
