package heizige.kk.khatkit.app.feature.imggen

import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import heizige.kk.khatkit.uikit.mochi.KkSkeletonBlock
import androidx.compose.ui.platform.LocalResources
import heizige.kk.khatkit.app.core.ui.components.ui.kkScrollEdgeFade
import heizige.kk.khatkit.app.LocalPageRoute
import ui.feice.mochi.basic.MochiChipGroup
import heizige.kk.khatkit.uikit.mochi.Md3OutlinedTextFieldWithSlots
import heizige.kk.khatkit.uikit.mochi.Md3Checkbox
import heizige.kk.khatkit.uikit.mochi.MochiTextButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import heizige.kk.khatkit.uikit.mochi.KkCard
import heizige.kk.khatkit.uikit.mochi.KkSurface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import ui.feice.mochi.effect.glow.mochiPressIndication
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import heizige.kk.khatkit.app.core.ui.shell.CenteredContent
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import heizige.kk.khatkit.app.core.ui.shell.MochiNavPages
import heizige.kk.khatkit.app.core.ui.shell.MochiNavPagesState
import heizige.kk.khatkit.app.core.ui.shell.MochiNavPageReselectHandler
import heizige.kk.khatkit.app.core.ui.shell.rememberMochiNavPagesState
import heizige.kk.khatkit.app.core.ui.shell.LocalKkPageContentPadding
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import heizige.kk.khatkit.app.core.ui.components.ui.AppDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import heizige.kk.khatkit.app.core.ui.components.ui.KkFilterChip
import ui.feice.mochi.navigation.MochiTitleBar
import ui.feice.mochi.basic.MochiBarIconButton
import heizige.kk.khatkit.app.core.ui.shell.LocalKkBarBackdrop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import androidx.core.content.FileProvider
import heizige.kk.khatkit.app.core.data.datastore.findModelById
import ui.feice.mochi.icons.MochiLucideIcon
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import coil3.compose.AsyncImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet // 项目内转发，按风格分流：Miuix 走 MochiPrimaryBottomSheet
import heizige.kk.khatkit.uikit.mochi.Toast
import heizige.kk.khatkit.ai.provider.ModelType
import heizige.kk.khatkit.ai.ui.ImageGenSize
import heizige.kk.khatkit.common.android.appTempFolder
import heizige.kk.khatkit.mediapicker.domain.AllowedMedia
import heizige.kk.khatkit.mediapicker.ui.KhatKitMediaPicker
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.files.FileHelper
import heizige.kk.khatkit.app.core.data.files.FilesManager
import heizige.kk.khatkit.app.core.ui.components.ai.ModelSelector
import heizige.kk.khatkit.app.core.ui.components.nav.BackButton
import heizige.kk.khatkit.app.core.ui.components.ui.ImagePreviewDialog
import heizige.kk.khatkit.app.core.ui.components.ui.OutlinedNumberInput
import heizige.kk.khatkit.app.core.util.ImageHelper
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import java.io.File
import kotlin.uuid.Uuid
import heizige.kk.khatkit.app.core.ui.icons.utility.add
import heizige.kk.khatkit.app.core.ui.icons.navigation.arrowUpward
import heizige.kk.khatkit.app.core.ui.icons.utility.build
import heizige.kk.khatkit.app.core.ui.icons.navigation.close
import heizige.kk.khatkit.app.core.ui.icons.utility.contentCopy
import heizige.kk.khatkit.app.core.ui.icons.utility.delete
import heizige.kk.khatkit.app.core.ui.icons.settings.palette
import heizige.kk.khatkit.app.core.ui.icons.media.photo
import heizige.kk.khatkit.app.core.ui.icons.files.save
import heizige.kk.khatkit.app.core.ui.icons.settings.tune
import heizige.kk.khatkit.app.core.ui.shell.MochiPageScaffold
import ui.feice.mochi.theme.MochiTheme
import heizige.kk.khatkit.app.core.ui.shell.MochiNavBottomBar
import heizige.kk.khatkit.app.core.ui.shell.MochiNavTab
import heizige.kk.khatkit.uikit.mochi.MochiPullToRefreshBox
import androidx.compose.runtime.DisposableEffect
import heizige.kk.khatkit.app.PageBackInterceptor
import heizige.kk.khatkit.app.feature.imggen.data.GeneratedImage
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection

@Composable
fun ImageGenPage(
    modifier: Modifier = Modifier,
    vm: ImgGenViewModel = hiltViewModel()
) {
    val navPages = rememberMochiNavPagesState(2)

    val isGenerating by vm.isGenerating.collectAsStateWithLifecycle()
    var showCancelDialog by remember { mutableStateOf(false) }
    // U7a-6：生成中返回 = 弹取消确认，登记到 PageBackInterceptor（不再页面级 BackHandler）。
    // 登记时带上所在页：只拦本页的返回，压在下面的页里还开着的浮层不会吞掉栈顶页的返回
    val genBackTokenRoute = LocalPageRoute.current
    val genBackToken = remember { Any() }
    DisposableEffect(isGenerating) {
        if (isGenerating) {
            PageBackInterceptor.push(genBackToken, genBackTokenRoute) {
                showCancelDialog = true
                true
            }
        } else {
            PageBackInterceptor.pop(genBackToken)
        }
        onDispose { PageBackInterceptor.pop(genBackToken) }
    }
    if (showCancelDialog) {
        CancelDialog(
            onDismiss = { showCancelDialog = false },
            onConfirm = {
                showCancelDialog = false
                vm.cancelGeneration()
            }
        )
    }

    MochiPageScaffold(
        scrollUnderTopBar = true,
        scrollEdgeProgress = navPages::scrollEdgeProgress,
        // 底部输入栏保持清晰，顶部的渐进模糊由骨架单独处理。
        edgeFade = false,
        topBar = {
            MochiTitleBar(
                title = stringResource(R.string.imggen_page_media_title),
                backgroundProgress = navPages::scrollEdgeProgress,
                backdrop = LocalKkBarBackdrop.current,
                navigationIcon = {
                    BackButton()
                },
                actions = {
                    MochiBarIconButton(
                        onClick = vm::startNewSession,
                        navId = "session.new",
                        contentKey = "plus",
                    ) {
                        Icon(
                            imageVector = add,
                            contentDescription = stringResource(R.string.imggen_page_new_session)
                        )
                    }

                }
            )
        },
        rail = {
            BottomBar(navPages)
        },

    ) { innerPadding ->
        MochiNavPages(
            state = navPages,
            modifier = modifier
                .padding(bottom = innerPadding.calculateBottomPadding())
                .consumeWindowInsets(innerPadding)
        ) { page ->
            when (page) {
                0 -> CenteredContent { ImageGenScreen(vm = vm) }
                1 -> ImageGalleryScreen(vm = vm, isActive = navPages.currentPage == 1)
            }
        }
    }
}

@Composable
private fun CancelDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AppDialog(
        onDismissRequest = onDismiss,
        destructive = true,
        title = { Text(stringResource(R.string.imggen_page_cancel_generation_title)) },
        text = { Text(stringResource(R.string.imggen_page_cancel_generation_message)) },
        confirmButton = {
            MochiTextButton(onClick = onConfirm, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.imggen_page_confirm))
            }
        },
        dismissButton = {
            MochiTextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.imggen_page_cancel))
            }
        }
    )
}

@Composable
private fun BottomBar(
    navPages: MochiNavPagesState
) {
    MochiNavBottomBar(
        items = listOf(
            MochiNavTab(
                selected = 0 == navPages.currentPage,
                icon = palette,
                label = stringResource(R.string.imggen_page_media_title),
                onClick = { navPages.select(0) },
            ),
            MochiNavTab(
                selected = 1 == navPages.currentPage,
                icon = photo,
                label = stringResource(R.string.imggen_page_gallery),
                onClick = { navPages.select(1) },
            ),
        ),
    )
}

@Composable
private fun ImageGenScreen(
    vm: ImgGenViewModel,
) {
    val scrollState = rememberScrollState()
    MochiNavPageReselectHandler(MochiScrollEdgeDefaults.progress(scrollState)) {
        scrollState.animateScrollTo(0)
    }
    val prompt by vm.prompt.collectAsStateWithLifecycle()
    val numberOfImages by vm.numberOfImages.collectAsStateWithLifecycle()
    val size by vm.size.collectAsStateWithLifecycle()
    val isGenerating by vm.isGenerating.collectAsStateWithLifecycle()
    val currentGeneratedImages by vm.currentGeneratedImages.collectAsStateWithLifecycle()
    val referenceImages by vm.referenceImages.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val settings by vm.settingsStore.settingsFlow.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var showSettingsSheet by remember { mutableStateOf(false) }

    LaunchedEffect(error) {
        error?.let { errorMessage ->
            Toast.show(message = errorMessage, isError = true)
            vm.clearError()
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp)
            .imePadding()
    ) {
        Box(
            // 输入栏钉在底部：上接顶栏、下接输入栏两处交界都只渐隐这块滚动区
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .kkScrollEdgeFade(top = 0.dp)
                .verticalScroll(scrollState, flingBehavior = MochiScrollDefaults.flingBehavior())
                .padding(top = LocalKkPageContentPadding.current.calculateTopPadding() + 16.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                (0 until minOf(2, currentGeneratedImages.size)).forEach { index ->
                    val image = currentGeneratedImages[index]
                    var showPreview by remember { mutableStateOf(false) }
                    GeneratedMediaThumbnail(
                        image = image,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(MochiTheme.shapes.small)
                            .clickable(interactionSource = null, indication = mochiPressIndication()) {
                                if (image.isVideo) openGeneratedVideo(context, image) else showPreview = true
                            },
                    )

                    if (showPreview) {
                        ImagePreviewDialog(
                            images = listOf(image.filePath),
                            onDismissRequest = { showPreview = false },
                        )
                    }
                }
            }
            if (isGenerating) {
                KkSkeletonBlock(
                    Modifier.fillMaxWidth().padding(vertical = 16.dp).aspectRatio(1f),
                    shape = MochiTheme.shapes.extraLarge,
                )
            }
        }
        InputBar(
            prompt = prompt,
            vm = vm,
            isGenerating = isGenerating,
            referenceImages = referenceImages,
            settings = settings,
            onShowSettings = { showSettingsSheet = true },
            modifier = Modifier
        )
    }

    if (showSettingsSheet) {
        SettingsBottomSheet(
            vm = vm,
            numberOfImages = numberOfImages,
            size = size,
            scope = scope,
            onDismiss = { showSettingsSheet = false }
        )
    }
}

@Composable
private fun InputBar(
    prompt: String,
    vm: ImgGenViewModel,
    isGenerating: Boolean,
    referenceImages: List<String>,
    settings: Settings,
    onShowSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resources = LocalResources.current

    val scope = rememberCoroutineScope()
    // 参考图走自研媒体网格选择器（对齐 ImageToolbox）
    var showImagePicker by remember { mutableStateOf(false) }

    KhatKitMediaPicker(
        visible = showImagePicker,
        allowedMedia = AllowedMedia.Photos(null),
        allowMultiple = true,
        onDismiss = { showImagePicker = false },
        onPicked = { selectedUris ->
            showImagePicker = false
            if (selectedUris.isEmpty()) return@KhatKitMediaPicker
            scope.launch {
                val paths = selectedUris.mapNotNull { uri ->
                    withContext(Dispatchers.IO) {
                        runCatching {
                            val bitmap = ImageHelper.loadOptimizedBitmap(context, uri, maxSize = 2048)
                                ?: error("Failed to decode image")
                            val pngBytes = FileHelper.compressBitmapToPng(bitmap)
                            bitmap.recycle()
                            val file = File(context.appTempFolder, "imggen_ref_${Uuid.random()}.png")
                            file.writeBytes(pngBytes)
                            file.absolutePath
                        }.getOrNull()
                    }
                }
                vm.addReferenceImages(paths)
            }
        },
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (referenceImages.isNotEmpty()) {
            ReferenceImagesRow(
                images = referenceImages,
                onRemove = vm::removeReferenceImage
            )
        }

        Md3OutlinedTextFieldWithSlots(
            value = prompt,
            onValueChange = vm::updatePrompt,
            placeholder = { Text(stringResource(R.string.imggen_page_media_prompt)) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 140.dp),
            minLines = 1,
            maxLines = 5,
            shape = MochiTheme.shapes.large,
            textStyle = MochiTheme.textStyles.body,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ModelSelector(
                modelId = settings.imageGenerationModelId,
                providers = settings.providers,
                type = ModelType.IMAGE,
                additionalTypes = setOf(ModelType.VIDEO),
                onlyIcon = true,
                onSelect = { model ->
                    scope.launch {
                        vm.settingsStore.update { oldSettings ->
                            oldSettings.copy(imageGenerationModelId = model.id)
                        }
                    }
                }
            )

            MochiIconButton(
                onClick = onShowSettings,
                shapes = IconButtonDefaults.shapes(),
            ) {
                Icon(build, null)
            }

            MochiIconButton(
                onClick = { showImagePicker = true },
                shapes = IconButtonDefaults.shapes(),
            ) {
                Icon(
                    imageVector = add,
                    contentDescription = stringResource(R.string.imggen_page_add_reference_image)
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            val canSend = prompt.isNotBlank()
            KkSurface(
                onClick = {
                    if (!isGenerating) {
                        if (referenceImages.isEmpty()) {
                            vm.generateImage()
                        } else {
                            vm.editImage()
                        }
                    } else {
                        vm.cancelGeneration()
                    }
                },
                enabled = isGenerating || canSend,
                modifier = Modifier.size(40.dp),
                shape = CircleShape,
                color = when {
                    isGenerating -> MochiTheme.colorScheme.errorContainer
                    !canSend -> MochiTheme.colorScheme.surfaceContainerHigh
                    else -> MochiTheme.colorScheme.primary
                },
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isGenerating) close else arrowUpward,
                        contentDescription = stringResource(R.string.imggen_page_generate_image),
                        tint = when {
                            isGenerating -> MochiTheme.colorScheme.onErrorContainer
                            !canSend -> MochiTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            else -> MochiTheme.colorScheme.onPrimary
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ReferenceImagesRow(
    images: List<String>,
    onRemove: (String) -> Unit,
) {
    val horizontalState = rememberScrollState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .mochiScrollFadeMask(horizontalState, vertical = false)
            .horizontalScroll(horizontalState, flingBehavior = MochiScrollDefaults.flingBehavior()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        images.forEach { image ->
            KkSurface(
                modifier = Modifier.size(56.dp),
                shape = MochiTheme.shapes.medium,
                border = BorderStroke(1.dp, MochiTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                color = MochiTheme.colorScheme.surfaceContainerHigh,
            ) {
                Box {
                    AsyncImage(
                        model = File(image),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )

                    KkSurface(
                        onClick = { onRemove(image) },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(3.dp)
                            .size(20.dp),
                        shape = CircleShape,
                        color = MochiTheme.colorScheme.scrim.copy(alpha = 0.55f),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = delete,
                                contentDescription = null,
                                tint = MochiTheme.colorScheme.inverseOnSurface,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageGalleryScreen(
    vm: ImgGenViewModel,
    isActive: Boolean,
) {
    val gridState = rememberLazyGridState()
    val generatedImages = vm.generatedImages.collectAsLazyPagingItems()
    val context = LocalContext.current
    val resources = LocalResources.current

    val imggenPageDeleteImagesSuccess = stringResource(R.string.imggen_page_delete_images_success)
    val imggenPageDeleteImagesFailed = stringResource(R.string.imggen_page_delete_images_failed)
    val imggenPageImageSavedSuccess = stringResource(R.string.imggen_page_image_saved_success)
    val imggenPageSaveFailed = stringResource(R.string.imggen_page_save_failed)
    val filesManager: FilesManager = rememberAppEntryPoint().filesManager()
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var pendingVideoExport by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val exportVideo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { uri ->
        val path = pendingVideoExport
        pendingVideoExport = null
        if (uri != null && path != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        File(path).inputStream().use { it.copyTo(output) }
                    } ?: error(resources.getString(R.string.imggen_page_download_failed))
                }
                Toast.show(resources.getString(R.string.imggen_page_video_saved), false)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Toast.show(String.format(imggenPageSaveFailed, error.message), true)
            }
        }
    }

    var selectionMode by remember { mutableStateOf(false) }
    val topInset = LocalKkPageContentPadding.current.calculateTopPadding()
    val gridProgress = MochiScrollEdgeDefaults.progress(gridState)
    MochiNavPageReselectHandler({ if (selectionMode) 0f else gridProgress() }) {
        gridState.animateScrollToItem(0)
    }
    var selectedImages by remember { mutableStateOf<Map<Int, GeneratedImage>>(emptyMap()) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }

    fun clearSelection() {
        selectionMode = false
        selectedImages = emptyMap()
        showDeleteDialog = false
    }

    fun toggleSelection(image: GeneratedImage) {
        if (!isDeleting) {
            selectedImages = if (image.id in selectedImages) {
                selectedImages - image.id
            } else {
                selectedImages + (image.id to image)
            }
        }
    }

    // 登记时带上所在页：只拦本页的返回，压在下面的页里还开着的浮层不会吞掉栈顶页的返回

    val selectBackTokenRoute = LocalPageRoute.current

    val selectBackToken = remember { Any() }
    val selectBackEnabled = isActive && selectionMode
    DisposableEffect(selectBackEnabled) {
        if (selectBackEnabled) {
            PageBackInterceptor.push(selectBackToken, selectBackTokenRoute) {
                if (!isDeleting) clearSelection()
                true
            }
        } else {
            PageBackInterceptor.pop(selectBackToken)
        }
        onDispose { PageBackInterceptor.pop(selectBackToken) }
    }
    LaunchedEffect(isActive) {
        if (!isActive && !isDeleting) clearSelection()
    }

    if (showDeleteDialog) {
        AppDialog(
            onDismissRequest = { showDeleteDialog = false },
            destructive = true,
            title = { Text(stringResource(R.string.imggen_page_delete_images_title)) },
            text = { Text(stringResource(R.string.imggen_page_delete_images_message, selectedImages.size)) },
            confirmButton = {
                MochiTextButton(onClick = {
                    showDeleteDialog = false
                    isDeleting = true
                    val images = selectedImages.values.toList()
                    scope.launch {
                        try {
                            val failed = vm.deleteImages(images)
                            selectedImages = failed.associateBy { it.id }
                            selectionMode = failed.isNotEmpty()
                            Toast.show(
                                message = if (failed.isEmpty()) String.format(imggenPageDeleteImagesSuccess, images.size)
                                else String.format(imggenPageDeleteImagesFailed, images.size - failed.size, failed.size),
                                isError = failed.isNotEmpty(),
                            )
                        } finally {
                            isDeleting = false
                        }
                    }
                },
                     shapes = ButtonDefaults.shapes(),) { Text(stringResource(R.string.imggen_page_delete)) }
            },
            dismissButton = {
                MochiTextButton(onClick = { showDeleteDialog = false }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.imggen_page_cancel)) }
            }
        )
    }

    // 多选工具条固定在顶栏下，普通浏览时图片网格滚进顶栏背后。
    Column(modifier = Modifier.fillMaxSize().padding(top = if (selectionMode) topInset else 0.dp)) {
        if (selectionMode) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MochiTextButton(onClick = { clearSelection() }, enabled = !isDeleting, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.imggen_page_cancel))
                }
                Text(
                    if (isDeleting) stringResource(R.string.imggen_page_deleting)
                    else stringResource(R.string.imggen_page_selected_count, selectedImages.size)
                )
                MochiTextButton(
                    onClick = { showDeleteDialog = true },
                    colors = MochiButtonDefaults.destructiveColors(MochiButtonStyle.Text),
                    enabled = selectedImages.isNotEmpty() && !isDeleting,
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.imggen_page_delete)) }
            }
        }

        MochiPullToRefreshBox(
            onRefresh = {
                generatedImages.refresh()
                // Paging 的刷新请求异步开始；还在 Loading 就等它结束再释放刷新占位。
                // 不先等 Loading 出现：本地 Room 刷新可能在一帧内完成，等 Loading 会挂住指示器。
                snapshotFlow { generatedImages.loadState.refresh }
                    .first { it !is androidx.paging.LoadState.Loading }
                if (gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0) {
                    gridState.requestScrollToItem(0)
                }
            },
            indicatorPadding = PaddingValues(top = if (selectionMode) 0.dp else topInset),
        ) { overscroll, hold ->
            if (generatedImages.itemCount == 0) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = photo,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MochiTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.imggen_page_no_generated_images),
                            style = MochiTheme.textStyles.body,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    state = gridState,
                    // Leave room for three touch targets plus the card's horizontal padding.
                    columns = GridCells.Adaptive(152.dp),
                    contentPadding = PaddingValues(
                        start = 16.dp, end = 16.dp, bottom = 16.dp,
                        top = if (selectionMode) 16.dp else topInset + 16.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize().then(hold).kkScrollEdgeFade(top = 0.dp),
                    overscrollEffect = overscroll,
                    flingBehavior = MochiScrollDefaults.flingBehavior(),
                ) {
                    items(
                        count = generatedImages.itemCount,
                        key = generatedImages.itemKey { it.id },
                        contentType = generatedImages.itemContentType { "GeneratedImage" }
                    ) { index ->
                        val image = generatedImages[index]
                        image?.let {
                            var showPreview by remember { mutableStateOf(false) }

                            KkCard(
                                modifier = Modifier.fillMaxWidth().combinedClickable(
                                    onClick = {
                                        if (selectionMode) toggleSelection(it)
                                        else if (it.isVideo) openGeneratedVideo(context, it)
                                        else showPreview = true
                                    },
                                    onLongClick = {
                                        if (!isDeleting) {
                                            selectionMode = true
                                            selectedImages = selectedImages + (it.id to it)
                                        }
                                    },
                                    onLongClickLabel = stringResource(R.string.imggen_page_select_image)
                                ),
                                border = if (it.id in selectedImages) {
                                    BorderStroke(2.dp, MochiTheme.colorScheme.primary)
                                } else null
                            ) {
                                Column {
                                    Box {
                                        GeneratedMediaThumbnail(
                                            image = it,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f),
                                        )
                                        if (selectionMode) {
                                            Md3Checkbox(
                                                checked = it.id in selectedImages,
                                                onCheckedChange = { _ -> toggleSelection(it) },
                                                enabled = !isDeleting,
                                                modifier = Modifier.align(Alignment.TopEnd)
                                            )
                                        }
                                    }

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Column {
                                            Text(
                                                text = it.model,
                                                style = MochiTheme.textStyles.labelSmall,
                                                color = MochiTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = it.prompt.take(20) + if (it.prompt.length > 20) "..." else "",
                                                style = MochiTheme.textStyles.body,
                                                color = MochiTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2
                                            )
                                        }

                                        if (!selectionMode) Row {
                                            MochiIconButton(
                                                onClick = {
                                                    clipboardManager.setText(AnnotatedString(it.prompt))
                                                    Toast.show(
                                                        message = resources.getString(R.string.imggen_page_prompt_copied),
                                                        isError = false
                                                    )
                                                },
                                                modifier = Modifier.size(44.dp),
                                                shapes = IconButtonDefaults.shapes(),
                                            ) {
                                                Icon(
                                                    imageVector = contentCopy,
                                                    contentDescription = stringResource(R.string.imggen_page_copy_prompt),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }

                                            MochiIconButton(
                                                onClick = {
                                                    if (it.isVideo) {
                                                        pendingVideoExport = it.filePath
                                                        exportVideo.launch(File(it.filePath).name)
                                                        return@MochiIconButton
                                                    }
                                                    scope.launch {
                                                        try {
                                                            filesManager.saveMessageImage(context, "file://${it.filePath}")
                                                            Toast.show(
                                                                message = imggenPageImageSavedSuccess,
                                                                isError = false
                                                            )
                                                        } catch (e: Exception) {
                                                            Toast.show(
                                                                message = String.format(imggenPageSaveFailed, e.message),
                                                                isError = true
                                                            )
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.size(44.dp),
                                                shapes = IconButtonDefaults.shapes(),
                                            ) {
                                                Icon(
                                                    imageVector = save,
                                                    contentDescription = stringResource(R.string.imggen_page_save),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }

                                            MochiIconButton(
                                                onClick = { vm.deleteImage(it) },
                                                colors = MochiButtonDefaults.destructiveColors(MochiButtonStyle.Text),
                                                modifier = Modifier.size(44.dp),
                                                shapes = IconButtonDefaults.shapes(),
                                            ) {
                                                Icon(
                                                    imageVector = delete,
                                                    contentDescription = stringResource(R.string.imggen_page_delete),
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (showPreview) {
                                ImagePreviewDialog(
                                    images = listOf(it.filePath),
                                    onDismissRequest = { showPreview = false }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GeneratedMediaThumbnail(image: GeneratedImage, modifier: Modifier = Modifier) {
    if (image.isVideo) {
        KkSurface(modifier = modifier, shape = MochiTheme.shapes.small) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                MochiLucideIcon("play", contentDescription = stringResource(R.string.imggen_page_open_video), size = 44.dp)
            }
        }
    } else {
        AsyncImage(
            model = File(image.filePath),
            contentDescription = null,
            modifier = modifier,
            contentScale = ContentScale.Crop,
        )
    }
}

private fun openGeneratedVideo(context: android.content.Context, image: GeneratedImage) {
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(image.filePath))
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }.onFailure {
        Toast.show(context.getString(R.string.imggen_page_video_player_unavailable), true)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsBottomSheet(vm: ImgGenViewModel, numberOfImages: Int, size: String, scope: CoroutineScope, onDismiss: () -> Unit) {
    val settings by vm.settingsStore.settingsFlow.collectAsStateWithLifecycle()
    val video = settings.findModelById(settings.imageGenerationModelId)?.type == ModelType.VIDEO
    PrimaryBottomSheet(
        visible = true,
        title = stringResource(R.string.imggen_page_settings_title),
        imageVector = tune,
        onDismiss = onDismiss,
    ) { _ ->
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (video) {
                ui.feice.mochi.list.MochiListSectionFooter(stringResource(R.string.imggen_page_video_settings))
                return@Column
            }
            MochiListSection(footer = stringResource(R.string.imggen_page_generation_count_desc)) {
                MochiListRow(
                    title = stringResource(R.string.imggen_page_generation_count),
                    trailing = {
                        OutlinedNumberInput(
                            value = numberOfImages,
                            onValueChange = vm::updateNumberOfImages,
                            modifier = Modifier.width(120.dp),
                        )
                    },
                )
            }

            MochiListSection(header = stringResource(R.string.imggen_page_image_size)) {
                Column(Modifier.padding(MochiListDefaults.RowPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // CH1：单选 chip 组统一用 MochiChipGroup（wrap = true 自动换行）。
                    MochiChipGroup(wrap = true, contentPadding = PaddingValues(0.dp)) {
                        ImageGenSize.entries.forEach { sizeOption ->
                            KkFilterChip(
                                selected = size == sizeOption.value,
                                onClick = { vm.updateSize(sizeOption.value) },
                                label = sizeOption.value,
                            )
                        }
                    }

                    Md3OutlinedTextFieldWithSlots(
                        value = size,
                        onValueChange = vm::updateSize,
                        label = { Text(stringResource(R.string.imggen_page_custom_size)) },
                        placeholder = { Text(stringResource(R.string.imggen_page_custom_size_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MochiTheme.textStyles.body,
                        shape = MochiTheme.shapes.large,
                    )
                }
            }
        }
    }
}
