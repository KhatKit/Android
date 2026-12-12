package heizige.kk.khatkit.app.feature.settings

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.db.entity.ManagedFileEntity
import heizige.kk.khatkit.app.core.data.files.FileFolders
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import heizige.kk.khatkit.app.core.ui.components.ui.ImagePreviewDialog
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiSettingsPageScaffold
import heizige.kk.khatkit.app.core.ui.hooks.SearchBackInterceptor
import heizige.kk.khatkit.app.core.util.fileSizeToString
import heizige.kk.khatkit.app.core.util.plus
import heizige.kk.khatkit.app.feature.settings.data.CleanRange
import heizige.kk.khatkit.app.feature.settings.data.StorageFileType
import heizige.kk.khatkit.app.feature.settings.data.StorageFileOverview
import heizige.kk.khatkit.app.feature.settings.data.searchStorageFiles
import heizige.kk.khatkit.app.feature.settings.data.storageCleanup
import heizige.kk.khatkit.app.feature.settings.data.storageFileOverview
import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton
import heizige.kk.khatkit.uikit.mochi.KkSheetHeader
import heizige.kk.khatkit.uikit.mochi.KkSheetScaffold
import heizige.kk.khatkit.uikit.mochi.LocalKkEffectsEnabled
import heizige.kk.khatkit.uikit.mochi.Toast
import heizige.kk.khatkit.uikit.mochi.kkBarButtonColors
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import java.io.File
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiCapsuleHudHost
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiConfirmationDialogBox
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiIconDropdown
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiLightboxState
import ui.feice.mochi.basic.MochiSearchOverlay
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSpotlightItem
import ui.feice.mochi.basic.MochiSpotlightStage
import ui.feice.mochi.basic.MochiSpotlightState
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.mochiLightboxSource
import ui.feice.mochi.basic.mochiSheetBackdrop
import ui.feice.mochi.basic.rememberMochiBlurSheetState
import ui.feice.mochi.basic.rememberMochiCapsuleHudState
import ui.feice.mochi.basic.rememberMochiLightboxState
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.basic.rememberMochiSpotlightState
import ui.feice.mochi.effect.content.MochiBlurPortal
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.content.MochiMotionTicker
import ui.feice.mochi.effect.glass.mochiBackdropSource
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.effect.scroll.mochiVelocityBlur
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.LocalMochiListItemSpacing
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListLeadingStyle
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionHeader
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

@Composable
fun SettingFilesPage() {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val filesManager = rememberAppEntryPoint().filesManager()
    val overviewFlow = remember(filesManager) {
        filesManager
            .observe(FileFolders.UPLOAD)
            .mapLatest { storageFileOverview(it) }
            .flowOn(Dispatchers.Default)
    }
    val overview: StorageFileOverview? by overviewFlow.collectAsStateWithLifecycle(initialValue = null)
    val files = overview?.files.orEmpty()
    val totalBytes = overview?.totalBytes ?: 0L
    val images = overview?.images.orEmpty()
    val recentImages = overview?.recentImages.orEmpty()
    var selectedType by rememberSaveable { mutableStateOf(StorageFileType.ALL) }
    val filteredFiles = remember(files, selectedType) {
        if (selectedType == StorageFileType.ALL) files else files.filter(selectedType::matches)
    }
    val lightbox = rememberMochiLightboxState()
    var previewImages by remember { mutableStateOf(emptyList<ManagedFileEntity>()) }
    var fullPreviewId by remember { mutableStateOf<Long?>(null) }
    val backdrop = rememberMochiBackdrop(MochiDefaults.groupedBackground())
    val contentBackdrop = rememberMochiBackdrop(MochiDefaults.groupedBackground())
    val searchCapture = remember { StorageBackdropCapture() }
    val overlayCapture = remember { StorageBackdropCapture() }
    val spotlight = rememberMochiSpotlightState()
    val detailsSheet = rememberMochiBlurSheetState()
    var detailsFile by remember { mutableStateOf<ManagedFileEntity?>(null) }
    val hud = rememberMochiCapsuleHudState()
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchResults by remember { mutableStateOf(emptyList<ManagedFileEntity>()) }
    // Cancel stale work immediately, scan off the UI thread, and do nothing while search is closed.
    LaunchedEffect(files) {
        snapshotFlow { StorageSearchInput(files, selectedType, query, searching) }
            .collectLatest { input ->
                if (input.expanded) {
                    if (input.query.isNotBlank()) delay(120)
                    searchResults = withContext(Dispatchers.Default) {
                        searchStorageFiles(input.files, input.type, input.query)
                    }
                } else searchResults = emptyList()
            }
    }
    val capturePage = searching || searchCapture.required
    val captureContent =
        lightbox.activeKey != null || detailsSheet.isVisible ||
            hud.current != null || overlayCapture.required
    val searchListState = rememberLazyListState()
    val motionEnabled = LocalKkEffectsEnabled.current && !rememberKkReduceMotion()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val cleanSheet = rememberMochiSheetState()
    var selectedCleanRange by rememberSaveable { mutableStateOf(CleanRange.DAYS_7) }
    var cleanReferenceMillis by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    var busy by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    val deletedToast = stringResource(R.string.setting_files_page_deleted_toast)
    val deleteFailedToast = stringResource(R.string.setting_files_page_delete_failed_toast)
    val cleanedToast = stringResource(R.string.setting_files_page_cleaned_toast)
    val cleanFailedToast = stringResource(R.string.setting_files_page_clean_failed_toast)
    val openFailedToast = stringResource(R.string.setting_files_page_open_failed)
    val deletingText = stringResource(R.string.setting_files_page_deleting)
    val cleaningText = stringResource(R.string.setting_files_page_cleaning)
    val savingText = stringResource(R.string.image_preview_saving)
    val savedText = stringResource(R.string.image_preview_saved)
    val saveFailedText = stringResource(R.string.setting_files_page_save_failed)
    val uploadTitle = folderDisplayName(FileFolders.UPLOAD)
    val searchResultsTitle = stringResource(R.string.setting_files_page_search_results)
    val openFile: (ManagedFileEntity, StorageImageSource) -> Unit = { file, source ->
        focusManager.clearFocus()
        spotlight.dismiss()
        if (StorageFileType.IMAGES.matches(file)) {
            previewImages = images
            lightbox.open(source)
        } else {
            runCatching {
                    val onDisk = filesManager.getFile(file)
                    check(onDisk.isFile)
                    val uri =
                        FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            onDisk,
                        )
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, file.mimeType)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                    )
                }
                .onFailure { Toast.show(openFailedToast, isError = true) }
        }
    }
    val showDetails: (ManagedFileEntity) -> Unit = { file ->
        focusManager.clearFocus()
        spotlight.dismiss()
        detailsFile = file
        detailsSheet.showHalf()
    }
    val showResult: (String, Int, Long, Boolean) -> Unit = { title, count, bytes, success ->
        hud.show(
            title = title,
            subtitle = bytes.fileSizeToString(),
            trailingText = count.toString(),
            leading = {
                MochiIonicon(
                    if (success) "checkmark-circle-outline" else "alert-circle-outline",
                    tint =
                        if (success) MochiTheme.colorScheme.primary
                        else MochiTheme.colorScheme.error,
                )
            },
            expandedContent = {
                MochiListSection {
                    MochiListRow(
                        title = stringResource(R.string.setting_files_page_file_count),
                        trailing = { StorageCounter(count.toLong()) },
                    )
                    MochiListRow(
                        title = stringResource(R.string.setting_files_page_used_space),
                        trailing = { StorageCounter(bytes, bytes = true) },
                    )
                }
            },
        )
    }
    val deleteFile: (ManagedFileEntity) -> Unit = { file ->
        if (!busy) {
            busy = true
            hud.show(
                title = deletingText,
                subtitle = file.displayName,
                durationMillis = Long.MAX_VALUE,
            )
            scope.launch {
                try {
                    val ok = filesManager.delete(file.id, deleteFromDisk = true)
                    showResult(
                        if (ok) deletedToast else deleteFailedToast,
                        if (ok) 1 else 0,
                        if (ok) file.sizeBytes.coerceAtLeast(0) else 0,
                        ok,
                    )
                } catch (e: CancellationException) {
                    hud.dismiss()
                    throw e
                } catch (_: Exception) {
                    hud.dismiss()
                    Toast.show(deleteFailedToast, isError = true)
                } finally {
                    busy = false
                }
            }
        }
    }
    // One registration pauses the page's predictive pop; the uppermost storage overlay closes
    // first.
    SearchBackInterceptor(
        enabled =
            searching ||
                lightbox.activeKey != null ||
                detailsSheet.isVisible ||
                spotlight.activeKey != null,
        onDismiss = {
            when {
                lightbox.activeKey != null -> lightbox.dismiss()
                detailsSheet.isVisible -> detailsSheet.hide()
                searching -> {
                    searching = false
                    query = ""
                }
                else -> spotlight.dismiss()
            }
        },
    )

    MochiSheet(state = cleanSheet, onDismiss = { cleanSheet.hide() }) {
        val cleanup = remember(files, selectedCleanRange, cleanReferenceMillis) {
            storageCleanup(files, selectedCleanRange, cleanReferenceMillis)
        }
        var confirmClean by remember { mutableStateOf(false) }
        KkSheetScaffold(
            header = {
                KkSheetHeader(
                    title = stringResource(R.string.setting_files_page_clean_range),
                    navigationIcon = {
                        MochiBarButton(
                            text = stringResource(R.string.setting_files_page_cancel_action),
                            onClick = { cleanSheet.hide() },
                            navId = "sheet.leading",
                        )
                    },
                    actions = {
                        MochiConfirmationDialogBox(
                            expanded = confirmClean,
                            onExpandedChange = { confirmClean = it },
                            title = stringResource(R.string.setting_files_page_clean_title),
                            message =
                                pluralStringResource(
                                    R.plurals.setting_files_page_clean_preview,
                                    cleanup.fileCount,
                                    cleanup.fileCount,
                                    cleanup.totalBytes.fileSizeToString(),
                                ),
                            enabled = !busy && cleanup.fileCount > 0,
                            actions =
                                persistentListOf(
                                    MochiDialogAction(
                                        label =
                                            stringResource(
                                                R.string.setting_files_page_clean_action
                                            ),
                                        role = MochiDialogActionRole.Destructive,
                                        enabled = !busy && cleanup.fileCount > 0,
                                        onClick = {
                                            if (!busy && cleanup.fileCount > 0) {
                                                val targetIds = cleanup.fileIds.toSet()
                                                val targets = files.filter { it.id in targetIds }
                                                busy = true
                                                cleanSheet.hide()
                                                hud.show(
                                                    title = cleaningText,
                                                    trailingText = targets.size.toString(),
                                                    durationMillis = Long.MAX_VALUE,
                                                )
                                                scope.launch {
                                                    try {
                                                        var ok = true
                                                        var deletedCount = 0
                                                        var deletedBytes = 0L
                                                        targets.forEach { target ->
                                                            if (
                                                                filesManager.delete(
                                                                    target.id,
                                                                    deleteFromDisk = true,
                                                                )
                                                            ) {
                                                                deletedCount++
                                                                deletedBytes +=
                                                                    target.sizeBytes.coerceAtLeast(
                                                                        0
                                                                    )
                                                            } else ok = false
                                                        }
                                                        showResult(
                                                            if (ok) cleanedToast
                                                            else cleanFailedToast,
                                                            deletedCount,
                                                            deletedBytes,
                                                            ok,
                                                        )
                                                    } catch (e: CancellationException) {
                                                        hud.dismiss()
                                                        throw e
                                                    } catch (_: Exception) {
                                                        hud.dismiss()
                                                        Toast.show(cleanFailedToast, isError = true)
                                                    } finally {
                                                        busy = false
                                                    }
                                                }
                                            }
                                        },
                                    )
                                ),
                            buttonMinHeight = 44.dp,
                            buttonPadding = PaddingValues(horizontal = 16.dp),
                        ) {
                            Text(stringResource(R.string.setting_files_page_clean_action))
                        }
                    },
                )
            },
            onDismiss = { cleanSheet.hide() },
            modifier = Modifier.weight(1f, fill = false),
        ) {
            CleanFilesSheet(
                selectedRange = selectedCleanRange,
                enabled = !busy,
                onRangeSelected = { selectedCleanRange = it },
            )
            MochiBlurPortal(targetState = selectedCleanRange, modifier = Modifier.fillMaxWidth()) {
                range ->
                val preview =
                    remember(files, range, cleanReferenceMillis) {
                        storageCleanup(files, range, cleanReferenceMillis)
                    }
                Column(
                    verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SectionSpacing)
                ) {
                    MochiListSection {
                        MochiListRow(
                            title = stringResource(R.string.setting_files_page_file_count),
                            leadingStyle = MochiListLeadingStyle.Symbol,
                            leading = { MochiIonicon("documents-outline") },
                            trailing = { StorageCounter(preview.fileCount.toLong()) },
                        )
                        MochiListRow(
                            title = stringResource(R.string.setting_files_page_used_space),
                            leadingStyle = MochiListLeadingStyle.Symbol,
                            leading = { MochiIonicon("server-outline") },
                            trailing = { StorageCounter(preview.totalBytes, bytes = true) },
                        )
                    }
                    MochiBlurText(
                        text =
                            if (preview.fileCount == 0)
                                stringResource(R.string.setting_files_page_clean_no_matches)
                            else
                                pluralStringResource(
                                    R.plurals.setting_files_page_clean_preview,
                                    preview.fileCount,
                                    preview.fileCount,
                                    preview.totalBytes.fileSizeToString(),
                                ),
                        style = MochiTheme.textStyles.footnote,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        // Search samples the page; media/details sample the page together with search results.
        Box(Modifier.fillMaxSize().mochiBackdropSource(contentBackdrop.takeIf { captureContent })) {
            Box(Modifier.fillMaxSize().mochiBackdropSource(backdrop.takeIf { capturePage })) {
                MochiSpotlightStage(
                    state = spotlight,
                    modifier = Modifier.fillMaxSize(),
                    backgroundColor = MochiDefaults.groupedBackground(),
                    detail = {
                        MochiListSection(
                            footer = stringResource(R.string.setting_files_page_summary_note)
                        ) {
                            MochiListRow(
                                title = stringResource(R.string.setting_files_page_clean_range),
                                chevron = true,
                                onClick = {
                                    spotlight.dismiss()
                                    cleanReferenceMillis = System.currentTimeMillis()
                                    cleanSheet.show()
                                },
                                enabled = !busy && files.isNotEmpty(),
                            )
                        }
                    },
                ) {
                    MochiSettingsPageScaffold(
                        modifier = Modifier.mochiSheetBackdrop(cleanSheet),
                        title = stringResource(R.string.setting_page_chat_storage),
                        largeTitle = false,
                        scrollEdgeProgress = MochiScrollEdgeDefaults.progress(listState),
                        actions = {
                            MochiBarIconButton(
                                onClick = {
                                    spotlight.dismiss()
                                    searching = true
                                },
                                navId = "storage.search",
                                contentKey = "search-outline",
                                colors = kkBarButtonColors(),
                            ) {
                                MochiIonicon(
                                    "search-outline",
                                    contentDescription =
                                        stringResource(R.string.setting_files_page_search),
                                )
                            }
                            MochiBarIconButton(
                                onClick = {
                                    spotlight.dismiss()
                                    cleanReferenceMillis = System.currentTimeMillis()
                                    cleanSheet.show()
                                },
                                enabled = !busy && files.isNotEmpty(),
                                colors = kkBarButtonColors(),
                                navId = "storage.clean",
                                contentKey = "trash-outline",
                            ) {
                                MochiIonicon(
                                    "trash-outline",
                                    contentDescription =
                                        stringResource(
                                            R.string.setting_files_page_clean_content_description
                                        ),
                                )
                            }
                        },
                    ) { innerPadding ->
                        CompositionLocalProvider(
                            LocalMochiListItemSpacing provides MochiListDefaults.SectionSpacing
                        ) {
                            LazyColumn(
                                state = listState,
                                modifier =
                                    Modifier.fillMaxSize()
                                        .mochiVelocityBlur(listState, enabled = motionEnabled),
                                contentPadding = innerPadding + PaddingValues(16.dp),
                                verticalArrangement =
                                    Arrangement.spacedBy(MochiListDefaults.SectionSpacing),
                                flingBehavior = MochiScrollDefaults.flingBehavior(),
                            ) {
                                if (overview == null) {
                                    item("loading") { KkLoadingSkeleton(rows = 4) }
                                } else {
                                    item("usage") {
                                        StorageUsage(
                                            fileCount = files.size,
                                            totalBytes = totalBytes,
                                            spotlight = spotlight,
                                        )
                                    }
                                    if (images.isNotEmpty()) {
                                        item("recent-images") {
                                            StorageImageGallery(
                                                recentImages,
                                                filesManager::getFile,
                                                lightbox = lightbox,
                                                enabled = !busy,
                                                onOpen = openFile,
                                                onDetails = showDetails,
                                            )
                                        }
                                    }
                                    if (files.isNotEmpty()) {
                                        item("file-types") {
                                            MochiChipGroup(
                                                contentPadding = PaddingValues(0.dp),
                                                bleed = 16.dp,
                                            ) {
                                                StorageFileType.entries.forEach { type ->
                                                    MochiChip(
                                                        label = storageFileTypeLabel(type),
                                                        selected = type == selectedType,
                                                        onClick = {
                                                            if (type != selectedType)
                                                                selectedType = type
                                                        },
                                                        modifier = Modifier.heightIn(min = 44.dp),
                                                        leadingIcon = {
                                                            MochiIonicon(type.icon, size = 18.dp)
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    mochiListSection(key = "uploads", header = uploadTitle) {
                                        if (filteredFiles.isEmpty()) {
                                            row("empty") {
                                                MochiEmptyState(
                                                    title =
                                                        stringResource(
                                                            if (files.isEmpty())
                                                                R.string.setting_files_page_no_files
                                                            else
                                                                R.string
                                                                    .setting_files_page_no_matching_files
                                                        ),
                                                    icon = {
                                                        MochiIonicon(selectedType.icon, size = 40.dp)
                                                    },
                                                )
                                            }
                                        }
                                        rows(filteredFiles, key = { it.id }) { file ->
                                            FileItem(
                                                file = file,
                                                fileOnDisk = filesManager.getFile(file),
                                                enabled = !busy,
                                                lightbox = lightbox,
                                                onOpen = {
                                                    openFile(file, StorageImageSource(file.id, "list"))
                                                },
                                                onDetails = { showDetails(file) },
                                                onDelete = { deleteFile(file) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            MochiSearchOverlay(
                modifier = Modifier.storageBackdropConsumer(searchCapture),
                expanded = searching,
                enabled = searching,
                onExpandedChange = {
                    if (!it) {
                        searching = false
                        query = ""
                    }
                },
                query = query,
                onQueryChange = { query = it },
                placeholder = stringResource(R.string.setting_files_page_search),
                backdrop = backdrop,
            ) {
                LazyColumn(
                    state = searchListState,
                    modifier =
                        Modifier.fillMaxSize()
                            .navigationBarsPadding()
                            .imePadding()
                            .mochiVelocityBlur(searchListState, enabled = motionEnabled),
                    contentPadding = PaddingValues(vertical = 16.dp),
                    flingBehavior = MochiScrollDefaults.flingBehavior(),
                ) {
                    mochiListSection(key = "search-results", header = searchResultsTitle) {
                        if (searchResults.isEmpty()) {
                            row("empty") {
                                MochiEmptyState(
                                    title = stringResource(R.string.setting_files_page_search_empty),
                                    icon = { MochiIonicon("search-outline") },
                                )
                            }
                        }
                        rows(searchResults, key = { it.id }) { file ->
                            FileItem(
                                file = file,
                                fileOnDisk = filesManager.getFile(file),
                                enabled = !busy,
                                lightbox = lightbox,
                                sourceLocation = "search",
                                onOpen = { openFile(file, StorageImageSource(file.id, "search")) },
                                onDetails = { showDetails(file) },
                                onDelete = { deleteFile(file) },
                            )
                        }
                    }
                }
            }
        }
        StorageFileDetails(
            detailsFile,
            detailsSheet,
            filesManager::getFile,
            contentBackdrop,
            modifier = Modifier.storageBackdropConsumer(overlayCapture),
        )
        StorageImageViewer(
            state = lightbox,
            modifier = Modifier.storageBackdropConsumer(overlayCapture),
            images = previewImages,
            fileOnDisk = filesManager::getFile,
            backdrop = contentBackdrop,
            saving = saving,
            onBrowseAll = { fullPreviewId = it.id },
            onSave = { file ->
                if (!saving) {
                    saving = true
                    hud.show(
                        title = savingText,
                        subtitle = file.displayName,
                        durationMillis = Long.MAX_VALUE,
                    )
                    scope.launch {
                        try {
                            filesManager.saveMessageImage(
                                context,
                                filesManager.getFile(file).toURI().toString(),
                            )
                            hud.show(
                                title = savedText,
                                subtitle = file.displayName,
                                leading = { MochiIonicon("checkmark-circle-outline") },
                            )
                        } catch (e: CancellationException) {
                            hud.dismiss()
                            throw e
                        } catch (_: Exception) {
                            hud.dismiss()
                            Toast.show(saveFailedText, isError = true)
                        } finally {
                            saving = false
                        }
                    }
                }
            },
        )
        MochiCapsuleHudHost(
            state = hud,
            backdrop = contentBackdrop,
            modifier = Modifier.storageBackdropConsumer(overlayCapture),
        )
        // Preserve the existing pinch-zoom and swipe pager without competing with Lightbox
        // gestures.
        fullPreviewId?.let { fileId ->
            val imageUris =
                remember(previewImages, filesManager) {
                    previewImages.map { filesManager.getFile(it).toURI().toString() }
                }
            ImagePreviewDialog(
                images = imageUris,
                initialPage = previewImages.indexOfFirst { it.id == fileId }.coerceAtLeast(0),
                onDismissRequest = { fullPreviewId = null },
            )
        }
    }
}

private data class StorageSearchInput(
    val files: List<ManagedFileEntity>,
    val type: StorageFileType,
    val query: String,
    val expanded: Boolean,
)

@Composable
private fun StorageUsage(fileCount: Int, totalBytes: Long, spotlight: MochiSpotlightState) {
    Column {
        MochiListSectionHeader(stringResource(R.string.setting_files_page_summary_title))
        MochiSpotlightItem(
            state = spotlight,
            key = "storage-usage",
            cornerRadius = MochiListDefaults.SectionCorner,
        ) {
            MochiListSection {
                MochiListRow(
                    title = stringResource(R.string.setting_files_page_used_space),
                    leadingStyle = MochiListLeadingStyle.Symbol,
                    leading = {
                        MochiIonicon(
                            "server-outline",
                            tint = MochiTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailing = { StorageCounter(totalBytes, bytes = true) },
                )
                MochiListRow(
                    title = stringResource(R.string.setting_files_page_file_count),
                    leadingStyle = MochiListLeadingStyle.Symbol,
                    leading = {
                        MochiIonicon(
                            "documents-outline",
                            tint = MochiTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailing = { StorageCounter(fileCount.toLong()) },
                )
            }
        }
    }
}

@Composable
private fun StorageCounter(value: Long, bytes: Boolean = false) {
    MochiMotionTicker(
        value = value,
        format = { if (bytes) it.fileSizeToString() else it.toString() },
        style = MochiTheme.textStyles.body,
        color = MochiTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun CleanFilesSheet(
    selectedRange: CleanRange,
    onRangeSelected: (CleanRange) -> Unit,
    enabled: Boolean = true,
) {
    MochiListSection(footer = stringResource(R.string.setting_files_page_clean_range_description)) {
        CleanRange.entries.forEach { range ->
            MochiListRow(
                title =
                    range.days?.let {
                        pluralStringResource(
                            R.plurals.setting_files_page_clean_older_than_days,
                            it,
                            it,
                        )
                    } ?: stringResource(R.string.setting_files_page_clean_all),
                checked = selectedRange == range,
                enabled = enabled,
                onClick = { if (range != selectedRange) onRangeSelected(range) },
            )
        }
    }
}

@Composable
internal fun folderDisplayName(folder: String): String =
    when (folder) {
        FileFolders.UPLOAD -> stringResource(R.string.setting_files_page_folder_upload)
        else -> folder
    }

@Composable
private fun storageFileTypeLabel(type: StorageFileType): String =
    stringResource(
        when (type) {
            StorageFileType.ALL -> R.string.setting_files_page_filter_all
            StorageFileType.IMAGES -> R.string.setting_files_page_filter_images
            StorageFileType.VIDEOS -> R.string.setting_files_page_filter_videos
            StorageFileType.AUDIO -> R.string.setting_files_page_filter_audio
            StorageFileType.DOCUMENTS -> R.string.setting_files_page_filter_documents
        }
    )

@Composable
internal fun FileItem(
    file: ManagedFileEntity,
    fileOnDisk: File,
    onDelete: () -> Unit,
    lightbox: MochiLightboxState,
    onDetails: () -> Unit,
    enabled: Boolean = true,
    onOpen: () -> Unit = {},
    sourceLocation: String = "list",
) {
    var menuOpen by remember(file.id) { mutableStateOf(false) }
    var confirmDelete by remember(file.id) { mutableStateOf(false) }
    MochiDialog(
        visible = confirmDelete,
        onDismissRequest = { confirmDelete = false },
        title = stringResource(R.string.setting_files_page_delete_file_title),
        message = stringResource(R.string.setting_files_page_delete_confirmation, file.displayName),
        icon = { MochiIonicon("trash-outline") },
        actions =
            persistentListOf(
                MochiDialogAction(
                    stringResource(R.string.setting_files_page_delete_action),
                    role = MochiDialogActionRole.Destructive,
                    enabled = enabled,
                    onClick = onDelete,
                ),
                MochiDialogAction(
                    stringResource(R.string.setting_files_page_cancel_action),
                    role = MochiDialogActionRole.Cancel,
                ),
            ),
    )
    MochiListRow(
        title = file.displayName,
        subtitle =
            stringResource(
                R.string.setting_files_page_file_details,
                file.sizeBytes.coerceAtLeast(0L).fileSizeToString(),
                file.mimeType,
            ),
        onClick = onOpen,
        enabled = enabled,
        leading = {
            StorageFileThumbnail(
                file,
                fileOnDisk,
                modifier =
                    if (StorageFileType.IMAGES.matches(file)) {
                        Modifier.mochiLightboxSource(
                            lightbox,
                            StorageImageSource(file.id, sourceLocation),
                            MochiListDefaults.LeadingCorner,
                        )
                    } else Modifier,
            )
        },
        trailing = {
            MochiIconDropdown(
                expanded = menuOpen,
                onExpandedChange = { menuOpen = it },
                enabled = enabled,
                items =
                    persistentListOf(
                        MochiItem(
                            stringResource(R.string.setting_files_page_open),
                            icon = { MochiIonicon("open-outline", tint = it) },
                        ),
                        MochiItem(
                            stringResource(R.string.setting_files_page_details),
                            icon = { MochiIonicon("information-circle-outline", tint = it) },
                        ),
                        MochiItem(
                            stringResource(R.string.setting_files_page_delete_action),
                            destructive = true,
                            icon = { MochiIonicon("trash-outline", tint = it) },
                        ),
                    ),
                onItemClick = {
                    when (it) {
                        0 -> onOpen()
                        1 -> onDetails()
                        else -> confirmDelete = true
                    }
                },
                icon = {
                    MochiIonicon(
                        "ellipsis-horizontal",
                        contentDescription = stringResource(R.string.setting_files_page_actions),
                    )
                },
            )
        },
    )
}
