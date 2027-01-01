package heizige.kk.khatkit.app.feature.settings

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.DisplaySetting
import heizige.kk.khatkit.app.core.data.datastore.MochiLayout
import heizige.kk.khatkit.app.core.data.datastore.MochiNavigation
import heizige.kk.khatkit.app.core.data.datastore.MochiWidthRange
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.ui.components.ui.settingAnchor
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiDialogTextField
import ui.feice.mochi.list.MochiListPickerRow
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection

@Composable
internal fun MochiDisplaySettings(settings: Settings, update: ((Settings) -> Settings) -> Unit) {
    val display = settings.displaySetting
    fun change(transform: DisplaySetting.() -> DisplaySetting) {
        update { it.copy(displaySetting = it.displaySetting.transform()) }
    }
    val auto = stringResource(R.string.setting_mochi_backend_auto)
    val follow = stringResource(R.string.setting_mochi_language_system)
    val title = stringResource(R.string.setting_mochi_width)
    val width = display.mochiWidthDp?.takeIf { it in MochiWidthRange }
    val config = LocalConfiguration.current
    var editing by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf("") }
    MochiListSection(header = stringResource(R.string.setting_mochi_display)) {
        SettingToggle(stringResource(R.string.setting_preferences_predictive_back_title), display.mochiPredictiveBack) { value ->
            change { copy(mochiPredictiveBack = value) }
        }
        MochiListPickerRow(
            title = stringResource(R.string.setting_mochi_layout),
            modifier = rowAnchor(settingAnchor(R.string.setting_mochi_layout)),
            options = persistentListOf(auto, stringResource(R.string.setting_mochi_phone), stringResource(R.string.setting_mochi_tablet)),
            selectedIndex = display.mochiLayout.ordinal,
            onSelect = { change { copy(mochiLayout = MochiLayout.entries[it]) } },
        )
        if (display.mochiLayout != MochiLayout.PHONE) {
            MochiListPickerRow(
                title = stringResource(R.string.setting_mochi_nav),
                options = persistentListOf(auto, stringResource(R.string.setting_mochi_rail), stringResource(R.string.setting_mochi_sidebar)),
                selectedIndex = display.mochiNavigation.ordinal,
                onSelect = { change { copy(mochiNavigation = MochiNavigation.entries[it]) } },
            )
        }
        MochiListRow(
            title = title,
            modifier = rowAnchor(settingAnchor(R.string.setting_mochi_width)),
            value = if (width == null) follow else stringResource(R.string.setting_mochi_width_value, width),
            onClick = {
                draft = (width ?: config.smallestScreenWidthDp).toString()
                editing = true
            },
        )
    }
    val parsed = draft.toIntOrNull()?.takeIf { it in MochiWidthRange }
    MochiDialog(
        visible = editing,
        onDismissRequest = { editing = false },
        title = title,
        message = stringResource(R.string.setting_mochi_width_hint, MochiWidthRange.first, MochiWidthRange.last),
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.cancel), MochiDialogActionRole.Cancel),
            MochiDialogAction(follow) { change { copy(mochiWidthDp = null) } },
            MochiDialogAction(stringResource(R.string.setting_mochi_apply), MochiDialogActionRole.Primary, enabled = parsed != null) {
                if (parsed != null) change { copy(mochiWidthDp = parsed) }
            },
        ),
    ) {
        MochiDialogTextField(
            draft,
            { value -> if (value.length <= 4 && value.all { it in '0'..'9' }) draft = value },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
    }
}
