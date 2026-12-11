package heizige.kk.khatkit.app.feature.backup.tabs

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import androidx.compose.ui.platform.LocalResources
import heizige.kk.khatkit.uikit.mochi.MochiTextButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import heizige.kk.khatkit.app.core.ui.components.ui.AppDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MultiChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import heizige.kk.khatkit.app.feature.backup.data.DeepSeekImportResult
import heizige.kk.khatkit.uikit.mochi.Toast
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.WebDavConfig
import heizige.kk.khatkit.app.core.ui.components.ui.CardGroup
import heizige.kk.khatkit.app.feature.backup.components.ui.StickyHeader
import heizige.kk.khatkit.app.feature.backup.BackupViewModel
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import heizige.kk.khatkit.app.core.ui.icons.files.description
import heizige.kk.khatkit.app.core.ui.icons.files.uploadFile
import heizige.kk.khatkit.uikit.mochi.KkSingleChoiceSegmentedRow
import heizige.kk.khatkit.uikit.mochi.KkMultiChoiceSegmentedRow
import heizige.kk.khatkit.uikit.mochi.SegmentedItem
import heizige.kk.khatkit.uikit.mochi.KkProgressIndicator
import heizige.kk.khatkit.uikit.mochi.KkProgressIndicatorType

@Composable
fun ImportExportTab(
    vm: BackupViewModel,
    onShowRestartDialog: () -> Unit
) {

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current

    val backupPageBackupSuccess = stringResource(R.string.backup_page_backup_success)
    val backupPageRestoreFailed = stringResource(R.string.backup_page_restore_failed)
    val backupPageRestoreSuccess = stringResource(R.string.backup_page_restore_success)
    val selectedBackupItems by vm.localBackupItems.collectAsStateWithLifecycle()
    var isExporting by remember { mutableStateOf(false) }
    var isRestoring by remember { mutableStateOf(false) }
    var showImportConfirmDialog by remember { mutableStateOf(false) }
    var deepSeekImportResult by remember { mutableStateOf<DeepSeekImportResult?>(null) }
    var showDeepSeekImportResult by remember { mutableStateOf(false) }

    // 导入类型：local 为本地备份，chatbox / deepseek / cherry 为其他应用导入
    var importType by remember { mutableStateOf("local") }

    // 创建文件保存的launcher
    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        uri?.let { targetUri ->
            scope.launch {
                isExporting = true
                runCatching {
                    // 导出文件
                    val exportFile = vm.exportToFile()

                    // 复制到用户选择的位置
                    context.contentResolver.openOutputStream(targetUri)?.use { outputStream ->
                        FileInputStream(exportFile).use { inputStream ->
                            inputStream.copyTo(outputStream)
                        }
                    }

                    // 清理临时文件
                    exportFile.delete()

                    Toast.show(
                        backupPageBackupSuccess,
                        isError = false
                    )
                }.onFailure { e ->
                    e.printStackTrace()
                    Toast.show(
                        String.format(backupPageRestoreFailed, e.message ?: ""),
                        isError = true
                    )
                }
                isExporting = false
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
                runCatching {
                    when (importType) {
                        "local" -> {
                            // 本地备份导入：处理zip文件
                            val tempFile =
                                File(context.cacheDir, "temp_restore_${System.currentTimeMillis()}.zip")

                            context.contentResolver.openInputStream(sourceUri)?.use { inputStream ->
                                FileOutputStream(tempFile).use { outputStream ->
                                    inputStream.copyTo(outputStream)
                                }
                            }

                            // 从临时文件恢复
                            vm.restoreFromLocalFile(tempFile)

                            // 清理临时文件
                            tempFile.delete()
                        }

                        "chatbox" -> {
                            // Chatbox Backup v2：处理 ZIP 文件
                            val tempFile =
                                File(context.cacheDir, "temp_chatbox_${System.currentTimeMillis()}.zip")

                            try {
                                context.contentResolver.openInputStream(sourceUri)?.use { inputStream ->
                                    FileOutputStream(tempFile).use { outputStream ->
                                        inputStream.copyTo(outputStream)
                                    }
                                }

                                vm.restoreFromChatBox(tempFile)
                            } finally {
                                tempFile.delete()
                            }
                        }

                        "deepseek" -> {
                            val tempFile = withContext(Dispatchers.IO) {
                                File.createTempFile("deepseek_import_", ".zip", context.cacheDir)
                            }
                            try {
                                withContext(Dispatchers.IO) {
                                    val input = context.contentResolver.openInputStream(sourceUri)
                                        ?: error(resources.getString(R.string.backup_page_import_deepseek_read_error))
                                    input.use { source ->
                                        tempFile.outputStream().use { source.copyTo(it) }
                                    }
                                }
                                deepSeekImportResult = vm.restoreFromDeepSeek(tempFile) { fileName ->
                                    resources.getString(R.string.backup_page_import_deepseek_missing_attachment, fileName)
                                }
                                showDeepSeekImportResult = true
                            } finally {
                                tempFile.delete()
                            }
                        }

                        "cherry" -> {
                            // Cherry Studio导入：处理zip文件
                            val tempFile =
                                File(context.cacheDir, "temp_cherry_${System.currentTimeMillis()}.zip")

                            context.contentResolver.openInputStream(sourceUri)?.use { inputStream ->
                                FileOutputStream(tempFile).use { outputStream ->
                                    inputStream.copyTo(outputStream)
                                }
                            }

                            // 从Cherry Studio备份恢复
                            vm.restoreFromCherryStudio(tempFile)

                            // 清理临时文件
                            tempFile.delete()
                        }
                    }

                    if (importType != "deepseek") {
                        Toast.show(backupPageRestoreSuccess, isError = false)
                        onShowRestartDialog()
                    }
                }.onFailure { e ->
                    e.printStackTrace()
                    Toast.show(
                        String.format(backupPageRestoreFailed, e.message ?: ""),
                        isError = true
                    )
                }
                isRestoring = false
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(16.dp),
        flingBehavior = MochiScrollDefaults.flingBehavior(),
    ) {
        stickyHeader {
            StickyHeader {
                Text(stringResource(R.string.backup_page_local_backup_export))
            }
        }

        item {
            CardGroup {
                item(
                    headlineContent = { Text(stringResource(R.string.backup_page_backup_items)) },
                    supportingContent = {
                        KkMultiChoiceSegmentedRow(
                            modifier = Modifier.fillMaxWidth(),
                            items = WebDavConfig.BackupItem.entries.map { item ->
                                SegmentedItem(
                                    label = when (item) {
                                        WebDavConfig.BackupItem.DATABASE -> stringResource(R.string.backup_page_chat_records)
                                        WebDavConfig.BackupItem.FILES -> stringResource(R.string.backup_page_files)
                                    },
                                    selected = item in selectedBackupItems,
                                    onClick = {
                                        val checked = item !in selectedBackupItems
                                        val newItems = if (checked) {
                                            selectedBackupItems + item
                                        } else {
                                            selectedBackupItems - item
                                        }
                                        vm.updateLocalBackupItems(newItems)
                                    },
                                )
                            },
                        )
                    },
                )
                item(
                    onClick = if (!isExporting) {
                        {
                            val timestamp = LocalDateTime.now()
                                .format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
                            createDocumentLauncher.launch("rikkahub_backup_$timestamp.zip")
                        }
                    } else null,
                    headlineContent = { Text(stringResource(R.string.backup_page_local_backup_export)) },
                    supportingContent = {
                        Text(
                            if (isExporting) {
                                stringResource(R.string.backup_page_exporting)
                            } else {
                                stringResource(R.string.backup_page_export_desc)
                            }
                        )
                    },
                    leadingContent = {
                        if (isExporting) {
                            KkProgressIndicator(
                        type = KkProgressIndicatorType.Circular,modifier = Modifier.size(24.dp))
                        } else {
                            Icon(description, null)
                        }
                    },
                )

                item(
                    onClick = if (!isRestoring) {
                        {
                            showImportConfirmDialog = true
                        }
                    } else null,
                    headlineContent = { Text(stringResource(R.string.backup_page_local_backup_import)) },
                    supportingContent = {
                        Text(
                            if (isRestoring) {
                                stringResource(R.string.backup_page_importing)
                            } else {
                                stringResource(R.string.backup_page_import_desc)
                            }
                        )
                    },
                    leadingContent = {
                        if (isRestoring) {
                            KkProgressIndicator(
                        type = KkProgressIndicatorType.Circular,modifier = Modifier.size(24.dp))
                        } else {
                            Icon(uploadFile, null)
                        }
                    },
                )
            }
        }

        stickyHeader {
            StickyHeader {
                Text(stringResource(R.string.backup_page_import_from_other_app))
            }
        }

        item {
            CardGroup {
                item(
                    onClick = if (!isRestoring) {
                        {
                            importType = "chatbox"
                            openDocumentLauncher.launch(arrayOf("application/zip"))
                        }
                    } else null,
                    headlineContent = { Text(stringResource(R.string.backup_page_import_from_chatbox)) },
                    supportingContent = { Text(stringResource(R.string.backup_page_import_chatbox_desc)) },
                    leadingContent = {
                        if (isRestoring && importType == "chatbox") {
                            KkProgressIndicator(
                        type = KkProgressIndicatorType.Circular,modifier = Modifier.size(24.dp))
                        } else {
                            Icon(uploadFile, null)
                        }
                    },
                )

                item(
                    onClick = if (!isRestoring) {
                        {
                            importType = "deepseek"
                            openDocumentLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed"))
                        }
                    } else null,
                    headlineContent = { Text(stringResource(R.string.backup_page_import_from_deepseek)) },
                    supportingContent = { Text(stringResource(R.string.backup_page_import_deepseek_desc)) },
                    leadingContent = {
                        if (isRestoring && importType == "deepseek") {
                            KkProgressIndicator(
                                type = KkProgressIndicatorType.Circular,
                                modifier = Modifier.size(24.dp),
                            )
                        } else {
                            Icon(uploadFile, null)
                        }
                    },
                )

                item(
                    onClick = if (!isRestoring) {
                        {
                            importType = "cherry"
                            openDocumentLauncher.launch(arrayOf("application/zip"))
                        }
                    } else null,
                    headlineContent = { Text(stringResource(R.string.backup_page_import_from_cherry_studio)) },
                    supportingContent = { Text(stringResource(R.string.backup_page_import_cherry_studio_desc)) },
                    leadingContent = {
                        if (isRestoring && importType == "cherry") {
                            KkProgressIndicator(
                        type = KkProgressIndicatorType.Circular,modifier = Modifier.size(24.dp))
                        } else {
                            Icon(uploadFile, null)
                        }
                    },
                )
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

    if (showImportConfirmDialog) {
        AppDialog(
            onDismissRequest = { showImportConfirmDialog = false },
            title = { Text(stringResource(R.string.backup_page_local_backup_import)) },
            text = { Text(stringResource(R.string.backup_page_import_overwrite_confirm)) },
            confirmButton = {
                MochiTextButton(
                    onClick = {
                        showImportConfirmDialog = false
                        importType = "local"
                        openDocumentLauncher.launch(arrayOf("application/zip"))
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.confirm))
                }
            },
            dismissButton = {
                MochiTextButton(onClick = { showImportConfirmDialog = false }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}
