package heizige.kk.khatkit.app.feature.backup.tabs

import androidx.compose.ui.platform.LocalResources
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import ui.feice.mochi.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import heizige.kk.khatkit.app.feature.backup.data.DeepSeekImportResult
import heizige.kk.khatkit.uikit.mochi.Toast
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.WebDavConfig
import heizige.kk.khatkit.app.feature.backup.components.BackupTabScaffold
import heizige.kk.khatkit.app.feature.backup.BackupViewModel
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection

@Composable
fun ImportExportTab(
    vm: BackupViewModel,
    onShowRestartDialog: () -> Unit,
    tabs: @Composable () -> Unit,
) {

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current

    val backupPageBackupSuccess = stringResource(R.string.backup_page_backup_success)
    val backupPageRestoreSuccess = stringResource(R.string.backup_page_restore_success)
    val selectedBackupItems by vm.localBackupItems.collectAsStateWithLifecycle()
    var isExporting by remember { mutableStateOf(false) }
    var isRestoring by remember { mutableStateOf(false) }
    var showImportConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var deepSeekImportResult by remember { mutableStateOf<DeepSeekImportResult?>(null) }
    var showDeepSeekImportResult by remember { mutableStateOf(false) }

    // 导入类型：local 为本地备份，chatbox / deepseek / cherry 为其他应用导入
    var importType by rememberSaveable { mutableStateOf("local") }

    // 创建文件保存的launcher
    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        uri?.let { targetUri ->
            scope.launch {
                isExporting = true
                try {
                    val exportFile = vm.exportToFile()
                    try {
                        withContext(Dispatchers.IO) {
                            val output = context.contentResolver.openOutputStream(targetUri)
                                ?: error(context.getString(R.string.backup_page_unknown_error))
                            output.use { outputStream ->
                                exportFile.inputStream().use { it.copyTo(outputStream) }
                            }
                        }
                    } finally {
                        withContext(NonCancellable + Dispatchers.IO) { exportFile.delete() }
                    }
                    Toast.show(backupPageBackupSuccess, isError = false)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    e.printStackTrace()
                    Toast.show(
                        context.getString(
                            R.string.backup_page_operation_failed,
                            e.message ?: context.getString(R.string.backup_page_unknown_error),
                        ),
                        isError = true
                    )
                } finally {
                    isExporting = false
                }
            }
        }
    }

    // 创建文件选择的launcher
    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { sourceUri ->
            scope.launch {
                isRestoring = true
                try {
                    val tempFile = withContext(Dispatchers.IO) {
                        File.createTempFile("backup_import_", ".zip", context.cacheDir)
                    }
                    try {
                        withContext(Dispatchers.IO) {
                            val input = context.contentResolver.openInputStream(sourceUri)
                                ?: error(resources.getString(R.string.backup_page_unknown_error))
                            input.use { source ->
                                tempFile.outputStream().use { source.copyTo(it) }
                            }
                        }
                        when (importType) {
                            "local" -> vm.restoreFromLocalFile(tempFile)
                            "chatbox" -> vm.restoreFromChatBox(tempFile)
                            "deepseek" -> {
                                deepSeekImportResult = vm.restoreFromDeepSeek(tempFile) { fileName ->
                                    resources.getString(R.string.backup_page_import_deepseek_missing_attachment, fileName)
                                }
                                showDeepSeekImportResult = true
                            }
                            "cherry" -> withContext(Dispatchers.IO) { vm.restoreFromCherryStudio(tempFile) }
                        }
                    } finally {
                        withContext(NonCancellable + Dispatchers.IO) { tempFile.delete() }
                    }
                    if (importType != "deepseek") {
                        Toast.show(backupPageRestoreSuccess, isError = false)
                        onShowRestartDialog()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    e.printStackTrace()
                    Toast.show(
                        context.getString(
                            R.string.backup_page_restore_failed,
                            e.message ?: context.getString(R.string.backup_page_unknown_error),
                        ),
                        isError = true
                    )
                } finally {
                    isRestoring = false
                }
            }
        }
    }

    BackupTabScaffold(tabs) {
        item {
            BackupItemsSection(
                database = WebDavConfig.BackupItem.DATABASE in selectedBackupItems,
                files = WebDavConfig.BackupItem.FILES in selectedBackupItems,
                enabled = !isExporting && !isRestoring,
                onDatabaseChange = {
                    val item = WebDavConfig.BackupItem.DATABASE
                    vm.updateLocalBackupItems(if (it) selectedBackupItems + item else selectedBackupItems - item)
                },
                onFilesChange = {
                    val item = WebDavConfig.BackupItem.FILES
                    vm.updateLocalBackupItems(if (it) selectedBackupItems + item else selectedBackupItems - item)
                },
            )
        }
        item {
            MochiListSection(header = stringResource(R.string.backup_page_import_export)) {
                MochiListRow(
                    title = stringResource(R.string.backup_page_local_backup_export),
                    subtitle = stringResource(if (isExporting) R.string.backup_page_exporting else R.string.backup_page_export_desc),
                    loading = isExporting,
                    enabled = !isExporting && !isRestoring,
                    onClick = {
                        val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
                        createDocumentLauncher.launch("rikkahub_backup_$timestamp.zip")
                    },
                )
                MochiListRow(
                    title = stringResource(R.string.backup_page_local_backup_import),
                    subtitle = stringResource(if (isRestoring && importType == "local") R.string.backup_page_importing else R.string.backup_page_import_desc),
                    loading = isRestoring && importType == "local",
                    enabled = !isExporting && !isRestoring,
                    onClick = { showImportConfirmDialog = true },
                )
            }
        }
        item {
            MochiListSection(header = stringResource(R.string.backup_page_import_from_other_app)) {
                listOf(
                    Triple("chatbox", R.string.backup_page_import_from_chatbox, R.string.backup_page_import_chatbox_desc),
                    Triple("deepseek", R.string.backup_page_import_from_deepseek, R.string.backup_page_import_deepseek_desc),
                    Triple("cherry", R.string.backup_page_import_from_cherry_studio, R.string.backup_page_import_cherry_studio_desc),
                ).forEach { (type, title, description) ->
                    MochiListRow(
                        title = stringResource(title),
                        subtitle = stringResource(if (isRestoring && importType == type) R.string.backup_page_importing else description),
                        loading = isRestoring && importType == type,
                        enabled = !isExporting && !isRestoring,
                        onClick = {
                            importType = type
                            openDocumentLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed"))
                        },
                    )
                }
            }
        }
    }

    MochiDialog(
        visible = showDeepSeekImportResult,
        onDismissRequest = { showDeepSeekImportResult = false },
        title = stringResource(R.string.backup_page_import_deepseek_complete),
        actions = persistentListOf(
            MochiDialogAction(
                label = stringResource(R.string.confirm),
                role = MochiDialogActionRole.Primary,
            ),
        ),
    ) {
        deepSeekImportResult?.let { result ->
            Text(stringResource(
                R.string.backup_page_import_deepseek_summary,
                result.importedConversations,
                result.skippedExistingConversations,
                result.skippedEmptyConversations,
                result.missingAttachments,
            ))
        }
    }

    MochiDialog(
        visible = showImportConfirmDialog,
        onDismissRequest = { showImportConfirmDialog = false },
        title = stringResource(R.string.backup_page_local_backup_import),
        message = stringResource(R.string.backup_page_import_overwrite_confirm),
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.cancel), MochiDialogActionRole.Cancel),
            MochiDialogAction(stringResource(R.string.backup_page_local_backup_import), MochiDialogActionRole.Destructive) {
                importType = "local"
                openDocumentLauncher.launch(arrayOf("application/zip"))
            },
        ),
    )
}
