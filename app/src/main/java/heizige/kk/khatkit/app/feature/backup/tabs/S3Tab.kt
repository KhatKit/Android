package heizige.kk.khatkit.app.feature.backup.tabs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.sync.s3.S3Config
import heizige.kk.khatkit.app.core.util.fileSizeToString
import heizige.kk.khatkit.app.core.util.toLocalDateTime
import heizige.kk.khatkit.app.feature.backup.BackupViewModel
import ui.feice.mochi.basic.MochiListTextFieldRow
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection

@Composable
fun S3Tab(vm: BackupViewModel, onShowRestartDialog: () -> Unit, tabs: @Composable () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val config = settings.s3Config
    val files by vm.s3BackupItems.collectAsStateWithLifecycle()
    fun update(value: S3Config) = vm.updateSettings(settings.copy(s3Config = value))
    RemoteBackupTab(
        title = stringResource(R.string.backup_page_s3_backup),
        filesTitle = stringResource(R.string.backup_page_s3_backup_files),
        lastBackupTime = settings.backupReminderConfig.lastBackupTime,
        files = files,
        fileName = { it.displayName },
        fileDescription = { "${it.lastModified.toLocalDateTime()}\n${it.size.fileSizeToString()}" },
        onTest = vm::testS3,
        onBackup = { vm.backupToS3(); vm.loadS3BackupFileItems() },
        onLoadFiles = vm::loadS3BackupFileItems,
        onDelete = vm::deleteS3BackupFile,
        onRestore = vm::restoreFromS3,
        onShowRestartDialog = onShowRestartDialog,
        tabs = tabs,
        configuration = {
            MochiListSection(header = stringResource(R.string.backup_page_s3_backup)) {
                MochiListTextFieldRow(
                    value = config.endpoint,
                    onValueChange = { update(config.copy(endpoint = it.trim())) },
                    label = stringResource(R.string.backup_page_s3_endpoint),
                )
                MochiListTextFieldRow(
                    value = config.accessKeyId,
                    onValueChange = { update(config.copy(accessKeyId = it.trim())) },
                    label = stringResource(R.string.backup_page_s3_access_key_id),
                )
                MochiListTextFieldRow(
                    value = config.secretAccessKey,
                    onValueChange = { update(config.copy(secretAccessKey = it)) },
                    label = stringResource(R.string.backup_page_s3_secret_access_key),
                    secure = true,
                )
                MochiListTextFieldRow(
                    value = config.bucket,
                    onValueChange = { update(config.copy(bucket = it.trim())) },
                    label = stringResource(R.string.backup_page_s3_bucket),
                )
                MochiListTextFieldRow(
                    value = config.path,
                    onValueChange = { update(config.copy(path = it)) },
                    label = stringResource(R.string.backup_page_path),
                )
                MochiListRow(
                    title = stringResource(R.string.backup_page_s3_path_style),
                    subtitle = stringResource(R.string.backup_page_s3_path_style_desc),
                    trailing = {
                        MochiSwitch(config.pathStyle, { update(config.copy(pathStyle = it)) })
                    },
                )
                MochiListTextFieldRow(
                    value = config.region,
                    onValueChange = { update(config.copy(region = it.trim())) },
                    label = stringResource(R.string.backup_page_s3_region),
                )
            }
        },
        backupItems = {
            BackupItemsSection(
                database = S3Config.BackupItem.DATABASE in config.items,
                files = S3Config.BackupItem.FILES in config.items,
                onDatabaseChange = {
                    val item = S3Config.BackupItem.DATABASE
                    update(config.copy(items = if (it) config.items + item else config.items - item))
                },
                onFilesChange = {
                    val item = S3Config.BackupItem.FILES
                    update(config.copy(items = if (it) config.items + item else config.items - item))
                },
            )
        },
    )
}
