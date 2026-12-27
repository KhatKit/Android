package heizige.kk.khatkit.app.core.data.datastore

import heizige.kk.khatkit.app.core.ui.theme.resolvedMochiGlassStyle
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ui.feice.mochi.theme.MochiGlassStyle
import ui.feice.mochi.utils.MochiHapticProfile

class MochiSettingsCompatibilityTest {
    @Test
    fun `legacy backend names still load after Mochi removed hardware selection`() {
        val legacy = listOf("Auto", "XiaomiCrisp", "RichTap", "Android16Envelope", "AndroidComposition", "SystemView")
        legacy.forEach { backend ->
            val restored = Json.decodeFromString<DisplaySetting>(
                """{"mochiHapticBackend":"$backend","mochiHapticProfile":"Off","mochiSoundEnabled":false}""",
            )
            assertEquals(backend, restored.mochiHapticBackend.name)
            assertEquals(MochiHapticProfile.Off, restored.mochiHapticProfile)
            assertFalse(restored.mochiSoundEnabled)
        }
    }

    @Test
    fun `legacy display JSON preserves choices and supplies new demo defaults`() {
        val restored = Json.decodeFromString<DisplaySetting>(
            """{"glassBlurOnly":true,"glassTint":0.2,"mochiHdrHighlights":true,"effectsEnabled":false}""",
        )

        assertEquals(MochiGlassStyle.Frosted, restored.resolvedMochiGlassStyle)
        assertFalse(restored.effectsEnabled)
        assertTrue(restored.mochiBlurEffects)
        assertFalse(restored.mochiFloatingControlsOnly)
        assertEquals(MochiHapticProfile.IosLike, restored.mochiHapticProfile)
        assertEquals(MochiHapticBackend.Auto, restored.mochiHapticBackend)
        assertEquals(1f, restored.mochiHapticIntensity)
        assertTrue(restored.mochiSoundEnabled)
        assertFalse(restored.mochiReplayOnboarding)
    }

    @Test
    fun `haptic enum choices and sound controls survive persistence`() {
        MochiHapticBackend.entries.forEach { backend ->
            val saved = DisplaySetting(
                mochiHapticBackend = backend,
                mochiHapticProfile = MochiHapticProfile.Off,
                mochiHapticIntensity = 0.7f,
                mochiHapticContinuousTexture = true,
                mochiHapticLiquidTension = false,
                mochiSoundEnabled = false,
                mochiSoundVolume = 0.3f,
                mochiFloatingControlsOnly = true,
                mochiBlurEffects = false,
                mochiReplayOnboarding = true,
            )
            assertEquals(saved, Json.decodeFromString<DisplaySetting>(Json.encodeToString(saved)))
        }
    }

    @Test
    fun `absent browser preferences use full screen and ask before opening apps`() {
        val restored = Json.decodeFromString<BrowserSetting>("{}")

        assertTrue(restored.enabled)
        assertFalse(restored.openHalfScreen)
        assertFalse(restored.dismissWithDone)
        assertTrue(restored.collapseBarsOnScroll)
        assertEquals(BrowserExternalPolicy.ASK, restored.externalPolicy)
    }

    @Test
    fun `every browser policy survives persistence with custom presentation`() {
        BrowserExternalPolicy.entries.forEach { policy ->
            val saved = BrowserSetting(
                enabled = false,
                dismissWithDone = true,
                openHalfScreen = true,
                externalPolicy = policy,
                collapseBarsOnScroll = false,
            )
            assertEquals(saved, Json.decodeFromString<BrowserSetting>(Json.encodeToString(saved)))
        }
    }
}
