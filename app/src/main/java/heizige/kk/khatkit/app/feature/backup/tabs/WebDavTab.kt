package heizige.kk.khatkit.app.feature.backup.tabs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.WebDavConfig
import heizige.kk.khatkit.app.core.util.fileSizeToString
import heizige.kk.khatkit.app.core.util.toLocalDateTime
import heizige.kk.khatkit.app.feature.backup.BackupViewModel
import ui.feice.mochi.basic.MochiListTextFieldRow
import ui.feice.mochi.list.MochiListSection

@Composable
fun WebDavTab(vm: BackupViewModel, onShowRestartDialog: () -> Unit, tabs: @Composable () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val config = settings.webDavConfig
    val files by vm.webDavBackupItems.collectAsStateWithLifecycle()
    fun update(value: WebDavConfig) = vm.updateSettings(settings.copy(webDavConfig = value))
    RemoteBackupTab(
        title = stringResource(R.string.backup_page_webdav_backup),
        filesTitle = stringResource(R.string.backup_page_webdav_backup_files),
        lastBackupTime = settings.backupReminderConfig.lastBackupTime,
        files = files,
        fileName = { it.displayName },
        fileDescription = { "${it.lastModified.toLocalDateTime()}\n${it.size.fileSizeToString()}" },
        onTest = vm::testWebDav,
        onBackup = { vm.backup(); vm.loadBackupFileItems() },
        onLoadFiles = vm::loadBackupFileItems,
        onDelete = vm::deleteWebDavBackupFile,
        onRestore = vm::restore,
        onShowRestartDialog = onShowRestartDialog,
        tabs = tabs,
        configuration = {
            MochiListSection(header = stringResource(R.string.backup_page_webdav_backup)) {
                MochiListTextFieldRow(
                    value = config.url,
                    onValueChange = { update(config.copy(url = it.trim())) },
                    label = stringResource(R.string.backup_page_webdav_server_address),
                )
                MochiListTextFieldRow(
                    value = config.username,
                    onValueChange = { update(config.copy(username = it.trim())) },
                    label = stringResource(R.string.backup_page_username),
                )
                MochiListTextFieldRow(
                    value = config.password,
                    onValueChange = { update(config.copy(password = it)) },
                    label = stringResource(R.string.backup_page_password),
                    secure = true,
                )
                MochiListTextFieldRow(
                    value = config.path,
                    onValueChange = { update(config.copy(path = it.trim())) },
                    label = stringResource(R.string.backup_page_path),
                )
            }
        },
        backupItems = {
            BackupItemsSection(
                database = WebDavConfig.BackupItem.DATABASE in config.items,
                files = WebDavConfig.BackupItem.FILES in config.items,
                onDatabaseChange = {
                    val item = WebDavConfig.BackupItem.DATABASE
                    update(config.copy(items = if (it) config.items + item else config.items - item))
                },
                onFilesChange = {
                    val item = WebDavConfig.BackupItem.FILES
                    update(config.copy(items = if (it) config.items + item else config.items - item))
                },
            )
        },
    )
}
