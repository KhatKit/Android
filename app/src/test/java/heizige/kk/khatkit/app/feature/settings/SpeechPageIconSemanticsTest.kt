package heizige.kk.khatkit.app.feature.settings

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Keeps speech-setting icons aligned with the action/provider they represent. */
class SpeechPageIconSemanticsTest {
    @Test
    fun systemTtsUsesSpeechIconInsteadOfUnknownProviderInitials() {
        val tts = speechPageSource()
            .substringAfter("private fun TTSProviderItem(")
            .substringBefore("private fun ASRProviderItem(")

        assertTrue(tts.contains("provider is TTSProviderSetting.SystemTTS"))
        assertTrue(tts.contains("Icon(volumeUp, contentDescription = null)"))
        assertTrue(tts.contains("AutoAIIcon(name = name"))
    }

    @Test
    fun testPlaybackUsesPlayAndStopIcons() {
        val tts = speechPageSource()
            .substringAfter("private fun TTSProviderItem(")
            .substringBefore("private fun ASRProviderItem(")

        assertTrue(tts.contains("if (isSpeaking) stopCircle else playArrow"))
    }

    @Test
    fun tabsMoreAndSelectionKeepTheirDedicatedSemantics() {
        val source = speechPageSource()

        assertTrue(source.contains("icon = volumeUp,"))
        assertTrue(source.contains("icon = mic,"))
        assertTrue(source.contains("imageVector = moreVert,"))
        assertTrue(source.contains("checked = isSelected,"))
    }

    private fun speechPageSource(): String {
        var root = File("").absoluteFile
        while (!File(root, "settings.gradle.kts").isFile) {
            root = root.parentFile ?: error("Cannot locate repository root")
        }
        return File(
            root,
            "app/src/main/java/heizige/kk/khatkit/app/feature/settings/SettingSpeechPage.kt",
        ).readText()
    }
}
