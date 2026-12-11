package heizige.kk.khatkit.app.feature.backup.tabs

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.R
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection

/**
 * 备份状态卡：S3Tab 与 WebDavTab 共用的同一份实现。
 */
@Composable
internal fun BackupStatusCard(
    title: String,
    lastBackupText: String,
    fileCount: Int?,
    loading: Boolean,
) {
    MochiListSection(header = title) {
        MochiListRow(title = lastBackupText)
        MochiListRow(
            title = stringResource(R.string.backup_page_files),
            value = fileCount?.toString(),
            loading = loading,
        )
    }
}
