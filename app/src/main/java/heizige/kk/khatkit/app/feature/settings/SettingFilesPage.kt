package heizige.kk.khatkit.app.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.db.entity.ManagedFileEntity
import heizige.kk.khatkit.app.core.data.files.FileFolders
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiSettingsPageScaffold
import heizige.kk.khatkit.app.core.util.fileSizeToString
import heizige.kk.khatkit.app.core.util.plus
import heizige.kk.khatkit.uikit.mochi.Toast
import heizige.kk.khatkit.uikit.mochi.kkBarButtonColors
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiConfirmationDialogBox
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.mochiSheetBackdrop
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.effect.content.MochiCounterText
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.LocalMochiListItemSpacing
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListLeadingStyle
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import java.io.File
import java.util.concurrent.TimeUnit
import heizige.kk.khatkit.uikit.mochi.KkSheetHeader
import heizige.kk.khatkit.uikit.mochi.KkSheetScaffold

@Composable
fun SettingFilesPage() {
    val filesManager = rememberAppEntryPoint().filesManager()
    val filesFlow = remember(filesManager) { filesManager.observe(FileFolders.UPLOAD) }
    val observedFiles: List<ManagedFileEntity>? by filesFlow.collectAsStateWithLifecycle(initialValue = null)
    val files = observedFiles.orEmpty()
    val totalBytes = remember(files) { files.sumOf { it.sizeBytes.coerceAtLeast(0L) } }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val cleanSheet = rememberMochiSheetState()
    var selectedCleanRange by rememberSaveable { mutableStateOf(CleanRange.DAYS_7) }
    var busy by remember { mutableStateOf(false) }

    val deletedToast = stringResource(R.string.setting_files_page_deleted_toast)
    val deleteFailedToast = stringResource(R.string.setting_files_page_delete_failed_toast)
    val cleanedToast = stringResource(R.string.setting_files_page_cleaned_toast)
    val cleanFailedToast = stringResource(R.string.setting_files_page_clean_failed_toast)
    val uploadTitle = folderDisplayName(FileFolders.UPLOAD)

    MochiSheet(state = cleanSheet, onDismiss = { cleanSheet.hide() }) {
        KkSheetScaffold(
            header = {
                KkSheetHeader(
                    title = stringResource(R.string.setting_files_page_clean_title),
                    navigationIcon = {
                        MochiBarButton(
                            text = stringResource(R.string.setting_files_page_cancel_action),
                            onClick = { cleanSheet.hide() },
                            navId = "sheet.leading",
                        )
                    },
                    actions = {
                        MochiBarButton(
                            text = stringResource(R.string.setting_files_page_clean_action),
                            enabled = !busy && files.isNotEmpty(),
                            navId = "sheet.trailing",
                            onClick = {
                                if (busy || files.isEmpty()) return@MochiBarButton
                                val range = selectedCleanRange
                                busy = true
                                cleanSheet.hide()
                                scope.launch {
                                    try {
                                        val ok =
                                            range.days?.let { days ->
                                                filesManager.deleteOlderThan(
                                                    folder = FileFolders.UPLOAD,
                                                    cutoffMillis = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days.toLong()),
                                                )
                                            } ?: filesManager.deleteAll(FileFolders.UPLOAD)
                                        Toast.show(if (ok) cleanedToast else cleanFailedToast, isError = !ok)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Exception) {
                                        Toast.show(cleanFailedToast, isError = true)
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                        )
                    },
                )
            },
            onDismiss = { cleanSheet.hide() },
            modifier = Modifier.weight(1f, fill = false),
        ) {
            CleanFilesSheet(selectedRange = selectedCleanRange, enabled = !busy, onRangeSelected = { selectedCleanRange = it })
        }
    }

    MochiSettingsPageScaffold(
        modifier = Modifier.mochiSheetBackdrop(cleanSheet),
        title = stringResource(R.string.setting_page_chat_storage),
        largeTitle = false,
        scrollEdgeProgress = MochiScrollEdgeDefaults.progress(listState),
        actions = {
            MochiBarIconButton(
                onClick = { cleanSheet.show() },
                enabled = !busy && files.isNotEmpty(),
                colors = kkBarButtonColors(),
                navId = "storage.clean",
                contentKey = "trash-outline",
            ) {
                MochiIonicon("trash-outline", contentDescription = stringResource(R.string.setting_files_page_clean_content_description))
            }
        },
    ) { innerPadding ->
        CompositionLocalProvider(LocalMochiListItemSpacing provides MochiListDefaults.SectionSpacing) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = innerPadding + PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SectionSpacing),
                flingBehavior = MochiScrollDefaults.flingBehavior(),
            ) {
                if (observedFiles == null) {
                    item("loading") {
                        MochiListSection { MochiListRow(title = stringResource(R.string.setting_files_page_reading), loading = true) }
                    }
                } else {
                    item("usage") { StorageUsage(fileCount = files.size, totalBytes = totalBytes) }
                    mochiListSection(key = "uploads", header = uploadTitle) {
                        if (files.isEmpty()) {
                            row("empty") {
                                MochiEmptyState(
                                    title = stringResource(R.string.setting_files_page_no_files),
                                    icon = { MochiIonicon("folder-open-outline", size = 40.dp) },
                                )
                            }
                        }
                        rows(files, key = { it.id }) { file ->
                            FileItem(
                                file = file,
                                fileOnDisk = filesManager.getFile(file),
                                enabled = !busy,
                                onDelete = {
                                    if (!busy) {
                                        busy = true
                                        scope.launch {
                                            try {
                                                val ok = filesManager.delete(file.id, deleteFromDisk = true)
                                                Toast.show(if (ok) deletedToast else deleteFailedToast, isError = !ok)
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (_: Exception) {
                                                Toast.show(deleteFailedToast, isError = true)
                                            } finally {
                                                busy = false
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StorageUsage(fileCount: Int, totalBytes: Long) {
    MochiListSection(header = stringResource(R.string.setting_files_page_summary_title)) {
        MochiListRow(
            title = stringResource(R.string.setting_files_page_used_space),
            leadingStyle = MochiListLeadingStyle.Symbol,
            leading = { MochiIonicon("server-outline", tint = MochiTheme.colorScheme.onSurfaceVariant) },
            trailing = {
                MochiCounterText(
                    value = totalBytes,
                    format = { it.fileSizeToString() },
                    style = MochiTheme.textStyles.body,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            },
        )
        MochiListRow(
            title = stringResource(R.string.setting_files_page_file_count),
            leadingStyle = MochiListLeadingStyle.Symbol,
            leading = { MochiIonicon("documents-outline", tint = MochiTheme.colorScheme.onSurfaceVariant) },
            trailing = {
                MochiCounterText(
                    value = fileCount.toLong(),
                    style = MochiTheme.textStyles.body,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            },
        )
    }
}

internal enum class CleanRange(val days: Int?) {
    DAYS_7(7),
    DAYS_14(14),
    DAYS_30(30),
    ALL(null),
}

@Composable
internal fun CleanFilesSheet(
    selectedRange: CleanRange,
    onRangeSelected: (CleanRange) -> Unit,
    enabled: Boolean = true,
) {
    MochiListSection(
        header = stringResource(R.string.setting_files_page_clean_range),
        footer = stringResource(R.string.setting_files_page_clean_range_description),
    ) {
        CleanRange.entries.forEach { range ->
            MochiListRow(
                title = range.days?.let {
                    pluralStringResource(R.plurals.setting_files_page_clean_older_than_days, it, it)
                } ?: stringResource(R.string.setting_files_page_clean_all),
                checked = selectedRange == range,
                enabled = enabled,
                onClick = { onRangeSelected(range) },
            )
        }
    }
}

@Composable
internal fun folderDisplayName(folder: String): String = when (folder) {
    FileFolders.UPLOAD -> stringResource(R.string.setting_files_page_folder_upload)
    else -> folder
}

@Composable
internal fun FileItem(
    file: ManagedFileEntity,
    fileOnDisk: File,
    onDelete: () -> Unit,
    enabled: Boolean = true,
) {
    var confirmDelete by remember(file.id) { mutableStateOf(false) }
    MochiListRow(
        title = file.displayName,
        subtitle = stringResource(
            R.string.setting_files_page_file_details,
            file.sizeBytes.fileSizeToString(),
            file.mimeType,
        ),
        leading = { FileThumbnail(file, fileOnDisk) },
        trailing = {
            MochiConfirmationDialogBox(
                expanded = confirmDelete,
                onExpandedChange = { confirmDelete = it },
                title = stringResource(R.string.setting_files_page_delete_file_title),
                message = stringResource(R.string.setting_files_page_delete_confirmation, file.displayName),
                enabled = enabled,
                actions = persistentListOf(
                    MochiDialogAction(
                        label = stringResource(R.string.setting_files_page_delete_action),
                        role = MochiDialogActionRole.Destructive,
                        enabled = enabled,
                        onClick = onDelete,
                    ),
                ),
                buttonMinHeight = 44.dp,
                buttonPadding = PaddingValues(10.dp),
            ) {
                MochiIonicon(
                    "trash-outline",
                    size = 24.dp,
                    tint = MochiTheme.colorScheme.error,
                    contentDescription = stringResource(R.string.setting_files_page_delete_content_description),
                )
            }
        },
    )
}

@Composable
private fun FileThumbnail(file: ManagedFileEntity, fileOnDisk: File) {
    val icon = when {
        file.mimeType.startsWith("image/") -> "image-outline"
        file.mimeType.startsWith("video/") -> "videocam-outline"
        file.mimeType.startsWith("audio/") -> "musical-notes-outline"
        else -> "document-text-outline"
    }
    Box(
        modifier = Modifier
            .size(MochiListDefaults.LeadingSize)
            .clip(MochiRoundedRectangle(MochiListDefaults.LeadingCorner))
            .background(MochiDefaults.fill()),
        contentAlignment = Alignment.Center,
    ) {
        MochiIonicon(icon, size = 20.dp, tint = MochiTheme.colorScheme.onSurfaceVariant)
        if (file.mimeType.startsWith("image/")) {
            AsyncImage(
                model = fileOnDisk,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}
