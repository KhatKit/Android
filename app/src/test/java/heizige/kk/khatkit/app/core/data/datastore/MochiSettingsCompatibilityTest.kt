package heizige.kk.khatkit.app.core.data.datastore

import heizige.kk.khatkit.app.core.ui.theme.resolvedMochiGlassStyle
import heizige.kk.khatkit.app.core.ui.theme.activeLook
import heizige.kk.khatkit.app.core.ui.theme.editLook
import heizige.kk.khatkit.app.core.ui.theme.resolveListStyle
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ui.feice.mochi.theme.MochiGlassStyle
import ui.feice.mochi.utils.MochiHapticProfile

class MochiSettingsCompatibilityTest {
    @Test
    fun `material starts with separate rows and edits survive switching and serialization`() {
        val material = Settings().editLook(select = MochiPreset.MATERIAL)
        assertTrue(material.activeLook.materialControls)
        assertTrue(material.activeLook.tonal)
        assertTrue(material.activeLook.separate)
        assertFalse(material.activeLook.glass)
        assertTrue(material.resolveListStyle(true).gap.value > 0f)

        val edited = material.editLook { copy(separate = false, palette = MochiAppearance.IOS, pureBlack = false) }
        val ios = edited.editLook(select = MochiPreset.IOS)
        assertTrue(ios.activeLook.glass)
        assertTrue(ios.activeLook.pureBlack)
        assertFalse(ios.activeLook.materialControls)
        val saved = Json.encodeToString(ios.displaySetting)
        val restored = ios.copy(displaySetting = Json.decodeFromString<DisplaySetting>(saved))
            .editLook(select = MochiPreset.MATERIAL)
        assertEquals(edited.activeLook, restored.activeLook)
        assertFalse(restored.activeLook.separate)
        assertFalse(restored.activeLook.pureBlack)
        assertEquals(material.activeLook, restored.editLook { MochiOverrides() }.activeLook)
    }

    @Test
    fun `legacy nothing and glass settings stay with their original preset`() {
        val legacy = Settings(
            displaySetting = Json.decodeFromString<DisplaySetting>(
                """{"mochiNothingPalette":true,"glassBlurOnly":true}""",
            ).copy(legacyAmoled = true),
            listCardGap = 6f,
        )
        val reset = legacy.editLook(select = MochiPreset.MATERIAL).editLook { MochiOverrides() }
        val original = reset.editLook(select = MochiPreset.NOTHING)
        assertEquals(legacy.activeLook, original.activeLook)
        assertTrue(original.activeLook.separate)
        assertTrue(original.activeLook.pureBlack)
        assertEquals(MochiGlassStyle.Frosted, original.activeLook.glassStyle)
        assertEquals(0f, original.resolveListStyle(false).gap.value)
        assertEquals(6f, original.resolveListStyle(true).gap.value)
    }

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
