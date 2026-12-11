package heizige.kk.khatkit.app.feature.backup.tabs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.util.UiState
import heizige.kk.khatkit.app.core.util.toLocalDateTime
import heizige.kk.khatkit.app.feature.backup.components.BackupTabScaffold
import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton
import heizige.kk.khatkit.uikit.mochi.KkSheetHeader
import heizige.kk.khatkit.uikit.mochi.KkSheetScaffold
import heizige.kk.khatkit.uikit.mochi.Toast
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import java.time.Instant

/** Both remote providers share operation state, confirmations and file-list feedback. */
@Composable
internal fun <T> RemoteBackupTab(
    title: String,
    filesTitle: String,
    lastBackupTime: Long,
    files: UiState<List<T>>,
    fileName: (T) -> String,
    fileDescription: (T) -> String,
    onTest: suspend () -> Unit,
    onBackup: suspend () -> Unit,
    onLoadFiles: () -> Unit,
    onDelete: suspend (T) -> Unit,
    onRestore: suspend (T) -> Unit,
    onShowRestartDialog: () -> Unit,
    tabs: @Composable () -> Unit,
    configuration: @Composable () -> Unit,
    backupItems: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheet = rememberMochiSheetState()
    var operation by remember { mutableStateOf<String?>(null) }
    var target by remember { mutableStateOf<T?>(null) }
    var deleteTarget by remember { mutableStateOf(false) }

    fun perform(kind: String, success: Int, failure: Int, action: suspend () -> Unit) {
        if (operation != null) return
        operation = kind
        scope.launch {
            try {
                action()
                Toast.show(context.getString(success), isError = false)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Toast.show(
                    context.getString(failure, error.message ?: context.getString(R.string.backup_page_unknown_error)),
                    isError = true,
                )
            } finally {
                operation = null
            }
        }
    }
    val lastBackup = if (lastBackupTime == 0L) {
        stringResource(R.string.backup_page_reminder_no_record)
    } else {
        stringResource(R.string.backup_page_reminder_last_time, Instant.ofEpochMilli(lastBackupTime).toLocalDateTime())
    }
    BackupTabScaffold(tabs) {
        item {
            BackupStatusCard(title, lastBackup, (files as? UiState.Success)?.data?.size, files is UiState.Loading)
        }
        item { configuration() }
        item { backupItems() }
        item {
            MochiListSection {
                MochiListRow(
                    title = stringResource(R.string.backup_page_test_connection),
                    enabled = operation == null,
                    loading = operation == "test",
                    onClick = {
                        perform("test", R.string.backup_page_connection_success, R.string.backup_page_connection_failed, onTest)
                    },
                )
                MochiListRow(
                    title = stringResource(R.string.backup_page_restore),
                    enabled = operation == null,
                    onClick = { onLoadFiles(); sheet.show() },
                )
                MochiListRow(
                    title = stringResource(if (operation == "backup") R.string.backup_page_backing_up else R.string.backup_page_backup_now),
                    enabled = operation == null,
                    loading = operation == "backup",
                    onClick = {
                        perform("backup", R.string.backup_page_backup_success, R.string.backup_page_operation_failed, onBackup)
                    },
                )
            }
        }
    }
    MochiSheet(state = sheet) {
        KkSheetScaffold(
            header = { KkSheetHeader(title = filesTitle) },
            modifier = Modifier.fillMaxSize(),
            scrollable = false,
            onDismiss = { sheet.hide() },
        ) {
            when (files) {
                UiState.Idle, UiState.Loading -> KkLoadingSkeleton(Modifier.fillMaxWidth(), rows = 4)
                is UiState.Error -> MochiEmptyState(
                    title = filesTitle,
                    message = stringResource(R.string.backup_page_loading_failed, files.error.message.orEmpty()),
                    action = {
                        MochiButton(onClick = onLoadFiles) {
                            ui.feice.mochi.basic.Text(stringResource(R.string.setting_about_retry_action))
                        }
                    },
                )
                is UiState.Success -> if (files.data.isEmpty()) {
                    MochiEmptyState(title = stringResource(R.string.setting_files_page_no_files))
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SectionSpacing),
                        flingBehavior = MochiScrollDefaults.flingBehavior(),
                    ) {
                        items(files.data, key = fileName) { file ->
                            val name = fileName(file)
                            MochiListSection {
                                MochiListRow(title = name, subtitle = fileDescription(file))
                                MochiListRow(
                                    title = stringResource(if (operation == "restore:$name") R.string.backup_page_restoring else R.string.backup_page_restore_now),
                                    enabled = operation == null,
                                    loading = operation == "restore:$name",
                                    onClick = { deleteTarget = false; target = file },
                                )
                                MochiListRow(
                                    title = stringResource(R.string.backup_page_delete),
                                    enabled = operation == null,
                                    loading = operation == "delete:$name",
                                    destructive = true,
                                    onClick = { deleteTarget = true; target = file },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    MochiDialog(
        visible = target != null,
        onDismissRequest = { target = null },
        title = stringResource(if (deleteTarget) R.string.backup_page_delete else R.string.backup_page_restore),
        message = if (deleteTarget) {
            stringResource(R.string.common_delete_confirm_message, target?.let(fileName).orEmpty())
        } else {
            stringResource(R.string.backup_page_import_overwrite_confirm)
        },
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.cancel), MochiDialogActionRole.Cancel),
            MochiDialogAction(
                stringResource(if (deleteTarget) R.string.backup_page_delete else R.string.backup_page_restore_now),
                MochiDialogActionRole.Destructive,
            ) {
                target?.let { file ->
                    if (deleteTarget) {
                        perform("delete:${fileName(file)}", R.string.backup_page_delete_success, R.string.backup_page_delete_failed) {
                            onDelete(file)
                            onLoadFiles()
                        }
                    } else {
                        perform("restore:${fileName(file)}", R.string.backup_page_restore_success, R.string.backup_page_restore_failed) {
                            onRestore(file)
                            sheet.hide()
                            onShowRestartDialog()
                        }
                    }
                }
            },
        ),
    )
}
