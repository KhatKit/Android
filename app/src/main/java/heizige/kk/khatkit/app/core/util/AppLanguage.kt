package heizige.kk.khatkit.app.core.util

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import heizige.kk.khatkit.app.core.ui.hooks.readStringPreference
import heizige.kk.khatkit.app.core.ui.hooks.writeStringPreference
import java.util.Locale

/** Matches the translations shipped by the app and its generated locale config. */
internal object AppLanguage {
    val tags = listOf("", "en", "zh", "zh-TW", "ja", "ko", "ru", "de", "ar", "th")
    private const val PreferenceKey = "app_language"

    fun current(context: Context): String = if (Build.VERSION.SDK_INT >= 33) {
        context.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags().substringBefore(',')
    } else {
        context.readStringPreference(PreferenceKey).orEmpty()
    }

    /** ComponentActivity needs an explicit resource context on Android 12 and earlier. */
    fun wrap(context: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return context
        val tag = current(context)
        if (tag.isEmpty()) return context
        val config = Configuration(context.resources.configuration)
        config.setLocales(LocaleList.forLanguageTags(tag))
        return context.createConfigurationContext(config)
    }

    fun select(activity: Activity, tag: String) {
        require(tag in tags)
        if (Build.VERSION.SDK_INT >= 33) {
            activity.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
        } else {
            activity.writeStringPreference(PreferenceKey, tag)
            activity.recreate()
        }
    }

    fun selectedTag(tag: String): String {
        if (tag.isBlank()) return ""
        val locale = Locale.forLanguageTag(tag)
        return when {
            locale.language == "zh" && (locale.script == "Hant" || locale.country in listOf("TW", "HK", "MO")) -> "zh-TW"
            locale.language in tags -> locale.language
            else -> ""
        }
    }
}
