package heizige.kk.khatkit.app.feature.backup.tabs

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.R
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection

@Composable
internal fun BackupItemsSection(
    database: Boolean,
    files: Boolean,
    onDatabaseChange: (Boolean) -> Unit,
    onFilesChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    MochiListSection(header = stringResource(R.string.backup_page_backup_items)) {
        MochiListRow(
            title = stringResource(R.string.backup_page_chat_records),
            enabled = enabled,
            trailing = { MochiSwitch(database, onDatabaseChange, enabled = enabled) },
        )
        MochiListRow(
            title = stringResource(R.string.backup_page_files),
            enabled = enabled,
            trailing = { MochiSwitch(files, onFilesChange, enabled = enabled) },
        )
    }
}
