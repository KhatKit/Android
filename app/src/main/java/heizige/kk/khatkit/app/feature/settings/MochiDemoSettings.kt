package heizige.kk.khatkit.app.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.BrowserExternalPolicy
import heizige.kk.khatkit.app.core.data.datastore.DisplaySetting
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.ui.theme.LocalKkThemeReveal
import heizige.kk.khatkit.app.core.ui.components.ui.LocalSettingFocusKey
import heizige.kk.khatkit.app.core.ui.components.ui.kkSettingFocusHighlight
import heizige.kk.khatkit.app.core.ui.components.ui.settingAnchor
import heizige.kk.khatkit.app.core.util.AppLanguage
import heizige.kk.khatkit.app.core.util.getActivity
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.effect.content.crossfadeOrChange
import ui.feice.mochi.haptic.MochiHapticBackend
import ui.feice.mochi.list.MochiListPickerRow
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSliderRow
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.MochiTopBarStyle
import ui.feice.mochi.utils.MochiHapticProfile
import kotlin.math.roundToInt

private typealias UpdateSettings = ((Settings) -> Settings) -> Unit

@Composable
private fun rowAnchor(anchor: String): Modifier {
    val focused = anchor == LocalSettingFocusKey.current
    val color by animateColorAsState(if (focused) MochiTheme.colorScheme.primary else Color.Transparent)
    return Modifier.kkSettingFocusHighlight(focused, color, MochiRoundedRectangle(MochiListDefaults.SectionCorner))
}

@Composable
private fun SettingToggle(
    title: String,
    checked: Boolean,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    onChange: (Boolean) -> Unit,
) {
    MochiListRow(
        title = title,
        subtitle = subtitle,
        modifier = modifier,
        onClick = { onChange(!checked) },
        trailing = { MochiSwitch(checked, onChange) },
    )
}

@Composable
internal fun MochiLanguageSettings() {
    val context = LocalContext.current
    val activity = context.getActivity()
    val labels = listOf(
        R.string.setting_mochi_language_system,
        R.string.setting_mochi_language_en,
        R.string.setting_mochi_language_zh,
        R.string.setting_mochi_language_zh_tw,
        R.string.setting_mochi_language_ja,
        R.string.setting_mochi_language_ko,
        R.string.setting_mochi_language_ru,
        R.string.setting_mochi_language_de,
        R.string.setting_mochi_language_ar,
        R.string.setting_mochi_language_th,
    ).map { stringResource(it) }.toImmutableList()
    MochiListSection(header = stringResource(R.string.setting_mochi_language)) {
        MochiListPickerRow(
            title = stringResource(R.string.setting_mochi_language_select),
            modifier = rowAnchor(settingAnchor(R.string.setting_mochi_language_select)),
            options = labels,
            selectedIndex = AppLanguage.tags.indexOf(AppLanguage.selectedTag(AppLanguage.current(context))),
            enabled = activity != null,
            onSelect = { index -> activity?.let { AppLanguage.select(it, AppLanguage.tags[index]) } },
        )
    }
}

@Composable
internal fun MochiOnboardingSettings(settings: Settings, update: UpdateSettings, onReopen: () -> Unit) {
    MochiListSection(header = stringResource(R.string.setting_mochi_onboarding)) {
        MochiListRow(
            title = stringResource(R.string.setting_mochi_onboarding_reopen),
            modifier = rowAnchor(settingAnchor(R.string.setting_mochi_onboarding_reopen)),
            chevron = true,
            onClick = onReopen,
        )
        SettingToggle(
            stringResource(R.string.setting_mochi_onboarding_replay),
            settings.displaySetting.mochiReplayOnboarding,
            modifier = rowAnchor(settingAnchor(R.string.setting_mochi_onboarding_replay)),
        ) { value ->
            update { it.copy(displaySetting = it.displaySetting.copy(mochiReplayOnboarding = value)) }
        }
    }
}

@Composable
internal fun MochiToolbarSettings(settings: Settings, update: UpdateSettings) {
    val display = settings.displaySetting
    val reveal = LocalKkThemeReveal.current
    fun change(transform: (DisplaySetting) -> DisplaySetting) {
        reveal.crossfadeOrChange { update { it.copy(displaySetting = transform(it.displaySetting)) } }
    }
    val options = listOf(
        MochiTopBarStyle.Frosted to stringResource(R.string.setting_mochi_edge_frosted),
        MochiTopBarStyle.GradientBlur to stringResource(R.string.setting_mochi_edge_gradient),
        MochiTopBarStyle.SolidFade to stringResource(R.string.setting_mochi_edge_solid),
        MochiTopBarStyle.TranslucentFade to stringResource(R.string.setting_mochi_edge_translucent),
    )
    MochiListSection(header = stringResource(R.string.setting_mochi_toolbar)) {
        SettingToggle(
            stringResource(R.string.setting_mochi_floating_controls), display.mochiFloatingControlsOnly,
            modifier = rowAnchor(settingAnchor(R.string.setting_mochi_floating_controls)),
        ) {
            change { d -> d.copy(mochiFloatingControlsOnly = it) }
        }
        MochiListPickerRow(
            title = stringResource(R.string.setting_mochi_topbar_style),
            modifier = rowAnchor(settingAnchor(R.string.setting_mochi_topbar_style)),
            options = options.map { it.second }.toImmutableList(),
            selectedIndex = options.indexOfFirst { it.first == display.mochiTopBarStyle },
            onSelect = { index -> change { it.copy(mochiTopBarStyle = options[index].first) } },
            enabled = display.mochiBlurEffects && !display.mochiFloatingControlsOnly,
        )
        SettingToggle(
            stringResource(R.string.setting_mochi_blur),
            display.mochiBlurEffects,
            stringResource(R.string.setting_mochi_blur_desc),
            modifier = rowAnchor(settingAnchor(R.string.setting_mochi_blur)),
        ) { change { d -> d.copy(mochiBlurEffects = it) } }
    }
}

@Composable
internal fun MochiFeedbackSettings(settings: Settings, update: UpdateSettings) {
    val d = settings.displaySetting
    fun change(transform: (DisplaySetting) -> DisplaySetting) {
        update { it.copy(displaySetting = transform(it.displaySetting)) }
    }
    val profiles = listOf(MochiHapticProfile.Off, MochiHapticProfile.IosLike, MochiHapticProfile.Rich)
    val profileLabels = listOf(
        stringResource(R.string.setting_mochi_haptic_off),
        stringResource(R.string.setting_mochi_haptic_standard),
        stringResource(R.string.setting_mochi_haptic_rich),
    ).toImmutableList()
    val backendLabels = listOf(
        stringResource(R.string.setting_mochi_backend_auto),
        stringResource(R.string.setting_mochi_backend_xiaomi),
        stringResource(R.string.setting_mochi_backend_richtap),
        stringResource(R.string.setting_mochi_backend_envelope),
        stringResource(R.string.setting_mochi_backend_composition),
        stringResource(R.string.setting_mochi_backend_system),
    ).toImmutableList()
    MochiListSection(header = stringResource(R.string.setting_mochi_haptics)) {
        MochiListPickerRow(
            title = stringResource(R.string.setting_mochi_haptic_profile),
            modifier = rowAnchor(settingAnchor(R.string.setting_mochi_haptic_profile)),
            options = profileLabels,
            selectedIndex = profiles.indexOf(d.mochiHapticProfile).coerceAtLeast(0),
            onSelect = { index -> change { it.copy(mochiHapticProfile = profiles[index]) } },
        )
        if (d.mochiHapticProfile != MochiHapticProfile.Off) {
            MochiListSliderRow(
                title = stringResource(R.string.setting_mochi_haptic_intensity),
                modifier = rowAnchor(settingAnchor(R.string.setting_mochi_haptic_intensity)),
                value = d.mochiHapticIntensity.coerceIn(0.2f, 1.5f),
                valueRange = 0.2f..1.5f,
                valueText = stringResource(R.string.setting_mochi_percent, (d.mochiHapticIntensity * 100).roundToInt()),
                detents = listOf(1f),
                onValueChange = { value -> change { it.copy(mochiHapticIntensity = value) } },
            )
            SettingToggle(
                stringResource(R.string.setting_mochi_haptic_tension),
                d.mochiHapticLiquidTension,
                stringResource(R.string.setting_mochi_haptic_tension_desc),
                modifier = rowAnchor(settingAnchor(R.string.setting_mochi_haptic_tension)),
            ) { value -> change { it.copy(mochiHapticLiquidTension = value) } }
            SettingToggle(
                stringResource(R.string.setting_mochi_haptic_texture), d.mochiHapticContinuousTexture,
                modifier = rowAnchor(settingAnchor(R.string.setting_mochi_haptic_texture)),
            ) { value ->
                change { it.copy(mochiHapticContinuousTexture = value) }
            }
            MochiListPickerRow(
                title = stringResource(R.string.setting_mochi_haptic_backend),
                modifier = rowAnchor(settingAnchor(R.string.setting_mochi_haptic_backend)),
                options = backendLabels,
                selectedIndex = MochiHapticBackend.entries.indexOf(d.mochiHapticBackend),
                onSelect = { index -> change { it.copy(mochiHapticBackend = MochiHapticBackend.entries[index]) } },
            )
        }
        SettingToggle(
            stringResource(R.string.setting_mochi_sound),
            d.mochiSoundEnabled,
            stringResource(R.string.setting_mochi_sound_desc),
            modifier = rowAnchor(settingAnchor(R.string.setting_mochi_sound)),
        ) { value -> change { it.copy(mochiSoundEnabled = value) } }
        if (d.mochiSoundEnabled) {
            MochiListSliderRow(
                title = stringResource(R.string.setting_mochi_sound_volume),
                modifier = rowAnchor(settingAnchor(R.string.setting_mochi_sound_volume)),
                value = d.mochiSoundVolume.coerceIn(0f, 1f),
                valueText = stringResource(R.string.setting_mochi_percent, (d.mochiSoundVolume * 100).roundToInt()),
                onValueChange = { value -> change { it.copy(mochiSoundVolume = value) } },
            )
        }
    }
}

@Composable
internal fun MochiBrowserSettings(settings: Settings, update: UpdateSettings) {
    val browser = settings.browserSetting
    val dismissOptions = listOf(
        stringResource(R.string.setting_mochi_browser_close_icon),
        stringResource(R.string.setting_mochi_browser_done),
    ).toImmutableList()
    val heightOptions = listOf(
        stringResource(R.string.setting_mochi_browser_full),
        stringResource(R.string.setting_mochi_browser_half),
    ).toImmutableList()
    val policies = listOf(
        stringResource(R.string.setting_mochi_browser_ask),
        stringResource(R.string.setting_mochi_browser_allow),
        stringResource(R.string.setting_mochi_browser_block),
    ).toImmutableList()
    MochiListSection(header = stringResource(R.string.setting_mochi_browser)) {
        SettingToggle(
            stringResource(R.string.setting_mochi_browser_enabled), browser.enabled,
            modifier = rowAnchor(settingAnchor(R.string.setting_mochi_browser_enabled)),
        ) { value ->
            update { it.copy(browserSetting = it.browserSetting.copy(enabled = value)) }
        }
        MochiListPickerRow(
            title = stringResource(R.string.setting_mochi_browser_close),
            modifier = rowAnchor(settingAnchor(R.string.setting_mochi_browser_close)),
            options = dismissOptions,
            selectedIndex = if (browser.dismissWithDone) 1 else 0,
            onSelect = { index -> update { it.copy(browserSetting = it.browserSetting.copy(dismissWithDone = index == 1)) } },
        )
        MochiListPickerRow(
            title = stringResource(R.string.setting_mochi_browser_height),
            modifier = rowAnchor(settingAnchor(R.string.setting_mochi_browser_height)),
            options = heightOptions,
            selectedIndex = if (browser.openHalfScreen) 1 else 0,
            onSelect = { index -> update { it.copy(browserSetting = it.browserSetting.copy(openHalfScreen = index == 1)) } },
        )
        MochiListPickerRow(
            title = stringResource(R.string.setting_mochi_browser_external),
            modifier = rowAnchor(settingAnchor(R.string.setting_mochi_browser_external)),
            options = policies,
            selectedIndex = BrowserExternalPolicy.entries.indexOf(browser.externalPolicy),
            onSelect = { index ->
                update { it.copy(browserSetting = it.browserSetting.copy(externalPolicy = BrowserExternalPolicy.entries[index])) }
            },
        )
        SettingToggle(
            stringResource(R.string.setting_mochi_browser_collapse), browser.collapseBarsOnScroll,
            modifier = rowAnchor(settingAnchor(R.string.setting_mochi_browser_collapse)),
        ) { value ->
            update { it.copy(browserSetting = it.browserSetting.copy(collapseBarsOnScroll = value)) }
        }
    }
}
