package heizige.kk.khatkit.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguageTest {
    @Test
    fun `regional system locales select the shipped translation`() {
        val aliases = mapOf(
            "en-US" to "en",
            "zh-CN" to "zh",
            "zh-Hans-SG" to "zh",
            "zh-Hant-HK" to "zh-TW",
            "zh-TW" to "zh-TW",
            "ko-KR" to "ko",
            "de-DE" to "de",
            "ar-EG" to "ar",
            "th-TH" to "th",
        )
        aliases.forEach { (locale, expected) ->
            assertEquals(locale, expected, AppLanguage.selectedTag(locale))
        }
    }

    @Test
    fun `system default and unsupported locale stay on the system option`() {
        assertEquals("", AppLanguage.selectedTag(""))
        assertEquals("", AppLanguage.selectedTag("fr-FR"))
    }
}
