package heizige.kk.khatkit.app.feature.backup.tabs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.feature.backup.BackupViewModel
import heizige.kk.khatkit.app.feature.backup.components.BackupTabScaffold
import heizige.kk.khatkit.app.core.util.toLocalDateTime
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.list.MochiListPickerRow
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import java.time.Instant

@Composable
fun ReminderTab(vm: BackupViewModel, tabs: @Composable () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val config = settings.backupReminderConfig
    BackupTabScaffold(tabs) {
        item {
            MochiListSection(header = stringResource(R.string.backup_page_reminder)) {
                MochiListRow(
                    title = stringResource(R.string.backup_page_reminder_enable),
                    trailing = {
                        MochiSwitch(
                            checked = config.enabled,
                            onCheckedChange = { vm.updateSettings(settings.copy(backupReminderConfig = config.copy(enabled = it))) },
                        )
                    },
                )
                if (config.enabled) {
                    val intervals = listOf(1, 3, 7, 14, 30)
                    MochiListPickerRow(
                        title = stringResource(R.string.backup_page_reminder_interval),
                        options = intervals.map { stringResource(R.string.backup_page_reminder_interval_days, it) }.toImmutableList(),
                        selectedIndex = intervals.indexOf(config.intervalDays),
                        onSelect = { vm.updateSettings(settings.copy(backupReminderConfig = config.copy(intervalDays = intervals[it]))) },
                    )
                }
            }
        }
        item {
            MochiListSection {
                MochiListRow(
                    title = if (config.lastBackupTime == 0L) {
                        stringResource(R.string.backup_page_reminder_no_record)
                    } else {
                        stringResource(
                            R.string.backup_page_reminder_last_time,
                            Instant.ofEpochMilli(config.lastBackupTime).toLocalDateTime(),
                        )
                    },
                )
            }
        }
    }
}
