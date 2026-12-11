package heizige.kk.khatkit.app.feature.tools.data

import android.content.Context

/** 只读取旧桌面快捷方式的 token，以校验迁移入口；保留原偏好数据。 */
internal object ToolShortcutTokenRepository {
    private const val PREFS_NAME = "tool_shortcuts"

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun matches(context: Context, name: String, token: String): Boolean =
        preferences(context).getString(name, null) == token
}
