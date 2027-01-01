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
import heizige.kk.khatkit.app.core.data.datastore.MochiAppearance
import heizige.kk.khatkit.app.core.data.datastore.MochiOverrides
import heizige.kk.khatkit.app.core.ui.theme.activeLook
import heizige.kk.khatkit.app.core.ui.theme.editLook
import heizige.kk.khatkit.app.core.ui.theme.LocalKkThemeReveal
import heizige.kk.khatkit.app.core.ui.components.ui.LocalSettingFocusKey
import heizige.kk.khatkit.app.core.ui.components.ui.kkSettingFocusHighlight
import heizige.kk.khatkit.app.core.ui.components.ui.settingAnchor
import heizige.kk.khatkit.app.core.util.AppLanguage
import heizige.kk.khatkit.app.core.util.getActivity
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.effect.content.crossfadeOrChange
import ui.feice.mochi.list.MochiListPickerRow
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.MochiTopBarStyle
import ui.feice.mochi.utils.MochiHapticProfile

private typealias UpdateSettings = ((Settings) -> Settings) -> Unit

@Composable
internal fun rowAnchor(anchor: String): Modifier {
    val focused = anchor == LocalSettingFocusKey.current
    val color by animateColorAsState(if (focused) MochiTheme.colorScheme.primary else Color.Transparent)
    return Modifier.kkSettingFocusHighlight(focused, color, MochiRoundedRectangle(MochiListDefaults.SectionCorner))
}

@Composable
internal fun SettingToggle(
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
internal fun MochiMixSettings(settings: Settings, update: UpdateSettings) {
    val profile = settings.activeLook
    val reveal = LocalKkThemeReveal.current
    fun change(transform: MochiOverrides.() -> MochiOverrides) {
        reveal.crossfadeOrChange { update { it.editLook(change = transform) } }
    }
    MochiListSection(header = stringResource(R.string.setting_mochi_mix)) {
        val palettes = listOf(
            MochiAppearance.MOCHI to stringResource(R.string.setting_theme_seed),
            MochiAppearance.IOS to stringResource(R.string.setting_theme_ios),
            MochiAppearance.NOTHING to stringResource(R.string.setting_theme_nothing),
        )
        MochiListPickerRow(
            title = stringResource(R.string.setting_theme_colors),
            options = palettes.map { it.second }.toImmutableList(),
            selectedIndex = palettes.indexOfFirst { it.first == profile.palette },
            onSelect = { index -> change { copy(palette = palettes[index].first) } },
        )
        MochiListStylePicker(profile.separate) { value -> change { copy(separate = value) } }
        MochiListPickerRow(
            title = stringResource(R.string.setting_mochi_controls),
            modifier = rowAnchor(settingAnchor(R.string.setting_mochi_controls)),
            options = listOf(stringResource(R.string.setting_theme_mochi), stringResource(R.string.setting_mochi_material)).toImmutableList(),
            selectedIndex = if (profile.materialControls) 1 else 0,
            onSelect = { index -> change { copy(materialControls = index == 1) } },
        )
        SettingToggle(stringResource(R.string.setting_display_page_effects_title), profile.glass) { value ->
            change { copy(glass = value) }
        }
        TopBarPicker(settings, update)
        SettingToggle(stringResource(R.string.setting_preferences_font_serif_title), settings.displaySetting.mochiSerifTitles) { value ->
            reveal.crossfadeOrChange { update { it.copy(displaySetting = it.displaySetting.copy(mochiSerifTitles = value)) } }
        }
        if (profile.edits != MochiOverrides()) {
            MochiListRow(
                title = stringResource(R.string.setting_mochi_reset),
                onClick = { change { MochiOverrides() } },
            )
        }
    }
}

@Composable
internal fun MochiListStylePicker(separate: Boolean, onChange: (Boolean) -> Unit) {
    MochiListPickerRow(
        title = stringResource(R.string.setting_mochi_lists),
        modifier = rowAnchor(settingAnchor(R.string.setting_mochi_lists)),
        options = listOf(stringResource(R.string.setting_mochi_grouped), stringResource(R.string.setting_mochi_separate)).toImmutableList(),
        selectedIndex = if (separate) 1 else 0,
        onSelect = { onChange(it == 1) },
    )
}

@Composable
internal fun MochiToolbarSettings(settings: Settings, update: UpdateSettings) {
    val reveal = LocalKkThemeReveal.current
    MochiListSection(header = stringResource(R.string.setting_mochi_toolbar)) {
        TopBarPicker(settings, update)
        SettingToggle(
            stringResource(R.string.setting_mochi_blur),
            settings.activeLook.blur,
            stringResource(R.string.setting_mochi_blur_desc),
            modifier = rowAnchor(settingAnchor(R.string.setting_mochi_blur)),
        ) { value -> reveal.crossfadeOrChange { update { it.editLook { copy(blur = value) } } } }
    }
}

@Composable
private fun TopBarPicker(settings: Settings, update: UpdateSettings) {
    val profile = settings.activeLook
    val reveal = LocalKkThemeReveal.current
    val options = listOf(
        MochiTopBarStyle.Frosted to stringResource(R.string.setting_mochi_edge_frosted),
        MochiTopBarStyle.GradientBlur to stringResource(R.string.setting_mochi_edge_gradient),
        MochiTopBarStyle.SolidFade to stringResource(R.string.setting_mochi_edge_solid),
        MochiTopBarStyle.TranslucentFade to stringResource(R.string.setting_mochi_edge_translucent),
    )
    MochiListPickerRow(
        title = stringResource(R.string.setting_mochi_topbar_style),
        modifier = rowAnchor(settingAnchor(R.string.setting_mochi_topbar_style)),
        options = options.map { it.second }.toImmutableList(),
        selectedIndex = options.indexOfFirst { it.first == profile.topBar },
        onSelect = { index -> reveal.crossfadeOrChange { update { it.editLook { copy(topBar = options[index].first) } } } },
        enabled = profile.blur,
    )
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
    MochiListSection(header = stringResource(R.string.setting_mochi_haptics)) {
        MochiListPickerRow(
            title = stringResource(R.string.setting_mochi_haptic_profile),
            modifier = rowAnchor(settingAnchor(R.string.setting_mochi_haptic_profile)),
            options = profileLabels,
            selectedIndex = profiles.indexOf(d.mochiHapticProfile).coerceAtLeast(0),
            onSelect = { index -> change { it.copy(mochiHapticProfile = profiles[index]) } },
        )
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
