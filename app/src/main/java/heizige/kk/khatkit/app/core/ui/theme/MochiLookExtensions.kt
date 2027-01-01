package heizige.kk.khatkit.app.core.ui.theme

import heizige.kk.khatkit.app.core.data.datastore.MochiAppearance
import heizige.kk.khatkit.app.core.data.datastore.MochiOverrides
import heizige.kk.khatkit.app.core.data.datastore.MochiPreset
import heizige.kk.khatkit.app.core.data.datastore.Settings
import ui.feice.mochi.ios.Ios
import ui.feice.mochi.m3.Material
import ui.feice.mochi.nothing.Nothing
import ui.feice.mochi.theme.MochiGlassStyle
import ui.feice.mochi.theme.MochiListStyle
import ui.feice.mochi.theme.MochiLooks
import ui.feice.mochi.theme.MochiTopBarStyle

internal val MochiPreset.baseLook
    get() = when (this) {
        MochiPreset.MOCHI -> MochiLooks.Mochi
        MochiPreset.MATERIAL -> MochiLooks.Material
        MochiPreset.IOS -> MochiLooks.Ios
        MochiPreset.NOTHING -> MochiLooks.Nothing
    }

internal data class ActiveLook(val preset: MochiPreset, val edits: MochiOverrides) {
    private val base = preset.baseLook
    val palette = edits.palette ?: preset.palette
    val separate = edits.separate ?: (base.lists == MochiListStyle.Separate)
    val materialControls = edits.materialControls ?: (base.controls != null)
    val tonal = edits.tonal ?: base.colors.tonalSurfaces
    val pureBlack = edits.pureBlack ?: (palette == MochiAppearance.IOS)
    val glass = edits.glass ?: (base.glass != null)
    val glassStyle = edits.glassStyle ?: MochiGlassStyle.Regular
    val glassButtons = edits.glassButtons ?: true
    val blur = edits.blur ?: true
    // 与示例一致，只有 iOS 默认开启顶栏毛玻璃。
    val topBar = edits.topBar ?: if (preset == MochiPreset.IOS) MochiTopBarStyle.Frosted else MochiTopBarStyle.SolidFade

    fun normalized(): MochiOverrides {
        val defaults = ActiveLook(preset, MochiOverrides())
        return MochiOverrides(
            palette = palette.takeUnless { it == defaults.palette },
            separate = separate.takeUnless { it == defaults.separate },
            materialControls = materialControls.takeUnless { it == defaults.materialControls },
            tonal = tonal.takeUnless { it == defaults.tonal },
            pureBlack = edits.pureBlack?.takeUnless { it == (palette == MochiAppearance.IOS) },
            glass = glass.takeUnless { it == defaults.glass },
            glassStyle = glassStyle.takeUnless { it == defaults.glassStyle },
            glassButtons = glassButtons.takeUnless { it == defaults.glassButtons },
            blur = blur.takeUnless { it == defaults.blur },
            topBar = topBar.takeUnless { it == defaults.topBar },
        )
    }
}

internal val Settings.activeLook: ActiveLook
    get() {
        val d = displaySetting
        d.mochiPreset?.let { return ActiveLook(it, d.mochiOverrides[it] ?: MochiOverrides()) }
        // 旧版只有一份全局材质。首次切换时仅归到原外观，避免污染其余预设。
        val preset = MochiPreset.entries.first { it.palette == d.resolvedMochiAppearance }
        val legacy = MochiOverrides(
            pureBlack = true.takeIf { d.legacyAmoled },
            separate = listCardGap > 0f, glass = d.effectsEnabled, glassStyle = d.resolvedMochiGlassStyle,
            glassButtons = d.glassButtons, topBar = d.mochiTopBarStyle, blur = d.mochiBlurEffects,
        )
        return ActiveLook(preset, ActiveLook(preset, legacy).normalized())
    }

internal fun Settings.editLook(
    select: MochiPreset = activeLook.preset,
    change: MochiOverrides.() -> MochiOverrides = { this },
): Settings {
    val current = activeLook
    val edits = current.copy(edits = current.edits.change()).normalized()
    val saved = if (edits == MochiOverrides()) displaySetting.mochiOverrides - current.preset
        else displaySetting.mochiOverrides + (current.preset to edits)
    return copy(displaySetting = displaySetting.copy(mochiPreset = select, mochiOverrides = saved))
}
