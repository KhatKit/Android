package heizige.kk.khatkit.app.core.ui.components.ui

import heizige.kk.khatkit.uikit.mochi.MochiButton
import android.net.Uri
import android.Manifest
import android.content.pm.PackageManager
import heizige.kk.khatkit.uikit.mochi.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.common.android.appTempFolder
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.files.FilesManager
import heizige.kk.khatkit.app.core.data.model.Avatar
import heizige.kk.khatkit.app.core.ui.components.ai.useCropLauncher
import heizige.kk.khatkit.mediapicker.domain.AllowedMedia
import heizige.kk.khatkit.mediapicker.ui.KhatKitMediaPicker
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import java.io.File
import heizige.kk.khatkit.app.core.ui.icons.utility.editNote
import heizige.kk.khatkit.app.core.ui.icons.settings.palette
import heizige.kk.khatkit.app.core.util.computeAIIconByName
import heizige.kk.khatkit.uikit.mochi.KkActivityIndicator
import heizige.kk.khatkit.uikit.mochi.KkSkeleton
import ui.feice.mochi.basic.MochiAvatar
import ui.feice.mochi.basic.MochiAvatarButton
import ui.feice.mochi.basic.MochiAvatarDefaults
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiFramedAvatar
import ui.feice.mochi.theme.MochiTheme

@Composable
fun TextAvatar(
    text: String,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    color: Color = MochiTheme.colorScheme.secondaryContainer
) {
    BoxWithConstraints(
        modifier = modifier.then(Modifier.size(32.dp)),
        contentAlignment = Alignment.Center,
    ) {
        val diameter = minOf(maxWidth, maxHeight)
        MochiFramedAvatar(size = diameter) {
            MochiAvatar(
                initials = text.trim().take(1).uppercase().ifBlank { "?" },
                modifier = Modifier.fillMaxSize(),
                size = diameter - MochiAvatarDefaults.FrameInset * 2,
                background = SolidColor(color),
                contentColor = LocalContentColor.current,
            )
        }
        if (loading) {
            KkActivityIndicator(
                modifier = Modifier.align(Alignment.BottomEnd),
                size = 12.dp,
            )
        }
    }
}

@Composable
fun UIAvatar(
    name: String,
    value: Avatar,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    avatarShape: String = "Circle",
    defaultIconName: String? = null,
    avatarColor: String? = null,
    onUpdate: ((Avatar) -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val filesManager: FilesManager = rememberAppEntryPoint().filesManager()
    val context = LocalContext.current
    val cameraDeniedMsg = stringResource(R.string.avatar_camera_permission_denied)
    // 编辑头像的入口开关：内容与转场都在 AvatarEditSheet 里，这里只控制挂载。
    var showEditSheet by remember { mutableStateOf(false) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var imageRequestRevision by remember { mutableIntStateOf(0) }
    var preCropTempFile by remember { mutableStateOf<File?>(null) }
    // 拍照的落盘文件：TakePicture 需要一个可写的 FileProvider uri；
    // 拍完把文件移交给 preCropTempFile，裁切结束时由 useCropLauncher 的 onCleanup 删掉。
    var cameraOutputFile by remember { mutableStateOf<File?>(null) }
    var cameraOutputUri by remember { mutableStateOf<Uri?>(null) }

    fun saveAvatarImage(uri: Uri) {
        val localUris = filesManager.createChatFilesByContents(listOf(uri))
        localUris.firstOrNull()?.let { localUri ->
            onUpdate?.invoke(Avatar.Image(localUri.toString()))
        }
    }

    // 头像走自研媒体网格选择器（对齐 ImageToolbox），单选
    var showImagePicker by remember { mutableStateOf(false) }
    val launchImageCrop = useCropLauncher(
        onCroppedImageReady = { croppedUri ->
            saveAvatarImage(croppedUri)
        },
        onCleanup = {
            preCropTempFile?.delete()
            preCropTempFile = null
        },
        aspectRatio = 1f to 1f,
        freeStyleCropEnabled = false
    )
    val iconFilePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { selectedUri ->
        selectedUri ?: return@rememberLauncherForActivityResult
        val mime = context.contentResolver.getType(selectedUri).orEmpty()
        val isSvg = mime.equals("image/svg+xml", ignoreCase = true) ||
            selectedUri.toString().substringBefore('?').endsWith(".svg", ignoreCase = true)
        if (isSvg) {
            saveAvatarImage(selectedUri)
        } else {
            val tempFile = File(context.appTempFolder, "avatar_file_${System.currentTimeMillis()}.jpg")
            runCatching {
                context.contentResolver.openInputStream(selectedUri)?.use { input ->
                    tempFile.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Failed to open input stream for $selectedUri")
                preCropTempFile?.delete()
                preCropTempFile = tempFile
                launchImageCrop(tempFile.toUri())
            }.onFailure {
                tempFile.delete()
                launchImageCrop(selectedUri)
            }
        }
    }

    fun clearCameraTemp() {
        cameraOutputFile?.delete()
        cameraOutputFile = null
        cameraOutputUri = null
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { captureSuccessful ->
        val capturedUri = cameraOutputUri
        if (captureSuccessful && capturedUri != null) {
            // 与相册选图后的路径逐字一致：先裁切，onUpdate 只在裁切完成后触发。
            // 落盘文件移交给 preCropTempFile（它由 useCropLauncher 的 onCleanup 负责删）。
            preCropTempFile?.delete()
            preCropTempFile = cameraOutputFile
            cameraOutputFile = null
            cameraOutputUri = null
            launchImageCrop(capturedUri)
        } else {
            // 取消拍摄：把已建的空文件清掉，不留残渣
            clearCameraTemp()
        }
    }

    fun launchCameraCapture() {
        val tempFile = File(context.appTempFolder, "avatar_camera_${System.currentTimeMillis()}.jpg")
        // cache-path 已声明在 res/xml/file_paths.xml，FileProvider 可直接外发该文件
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
        }.getOrNull()
        if (uri == null) {
            tempFile.delete()
            return
        }
        cameraOutputFile = tempFile
        cameraOutputUri = uri
        cameraLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            Toast.show(cameraDeniedMsg, isError = true)
        }
    }

    fun takePhoto() {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchCameraCapture()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // 头像组件被移出组合时，别把拍摄落盘的临时图留在 cache 目录里
    DisposableEffect(Unit) {
        onDispose { cameraOutputFile?.delete() }
    }

    val editable = onUpdate != null
    val clickable = editable || onClick != null
    BoxWithConstraints(
        modifier = modifier.then(Modifier.size(if (clickable) 44.dp else 32.dp)),
        contentAlignment = Alignment.Center,
    ) {
        val diameter = minOf(maxWidth, maxHeight)
        RoleAvatar(
            name = name,
            value = value,
            modifier = Modifier.size(diameter),
            avatarShape = avatarShape,
            defaultIconName = defaultIconName,
            avatarColor = avatarColor,
            imageRequestRevision = imageRequestRevision,
            onClick = if (clickable) {
                {
                    onClick?.invoke()
                    if (editable) showEditSheet = true
                }
            } else null,
        )

        // Show edit icon when editable
        if (editable) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(14.dp)
                    .clip(MochiTheme.shapes.small)
                    .background(MochiTheme.colorScheme.tertiaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = editNote,
                    contentDescription = stringResource(R.string.editor_preview_edit),
                    modifier = Modifier
                        .size(10.dp)
                        .padding(1.dp),
                    tint = MochiTheme.colorScheme.onTertiaryContainer
                )
            }
        } else if (loading) {
            KkActivityIndicator(
                modifier = Modifier.align(Alignment.BottomEnd),
                size = 14.dp,
            )
        }
    }

    if (showEditSheet) {
        AvatarEditSheet(
            onDismissRequest = { showEditSheet = false },
            onAction = { action ->
                when (action) {
                    AvatarEditSheetAction.PickImage -> showImagePicker = true
                    AvatarEditSheetAction.TakePhoto -> takePhoto()
                    AvatarEditSheetAction.PickIconFile ->
                        iconFilePickerLauncher.launch(arrayOf("image/*", "image/svg+xml"))
                    AvatarEditSheetAction.PickEmoji -> showEmojiPicker = true
                    // 重置即清除：Avatar.Dummy 会把图片/emoji 一起清掉，回到默认头像
                    AvatarEditSheetAction.Reset -> onUpdate?.invoke(Avatar.Dummy)
                }
            },
            onSubmitUrl = { url ->
                // StateFlow may suppress an equal Avatar.Image value. A deliberate re-submit
                // still restarts its existing request without changing the persisted URL.
                if ((value as? Avatar.Image)?.url == url) imageRequestRevision++
                onUpdate?.invoke(Avatar.Image(url))
            },
        )
    }

        PrimaryBottomSheet(
            visible = showEmojiPicker,
            title = stringResource(id = R.string.avatar_pick_emoji),
            imageVector = palette,
            onDismiss = {
                showEmojiPicker = false
            },
            scrollable = false,
        ) { dismiss ->
            EmojiPicker(
                onEmojiSelected = { emoji ->
                    onUpdate?.invoke(Avatar.Emoji(content = emoji.emoji))
                    dismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
            )
        }


    KhatKitMediaPicker(
        visible = showImagePicker,
        allowedMedia = AllowedMedia.Photos(null),
        allowMultiple = false,
        onDismiss = { showImagePicker = false },
        onPicked = { uris ->
            showImagePicker = false
            uris.firstOrNull()?.let { selectedUri ->
                val tempFile = File(context.appTempFolder, "avatar_pick_${System.currentTimeMillis()}.jpg")
                runCatching {
                    context.contentResolver.openInputStream(selectedUri)?.use { input ->
                        tempFile.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("Failed to open input stream for $selectedUri")
                    preCropTempFile?.delete()
                    preCropTempFile = tempFile
                    launchImageCrop(tempFile.toUri())
                }.onFailure {
                    tempFile.delete()
                    launchImageCrop(selectedUri)
                }
            }
        },
    )
}

/** Shared renderer for live previews and avatars; editing belongs to [UIAvatar]. */
@Composable
fun RoleAvatar(
    name: String,
    value: Avatar,
    modifier: Modifier = Modifier,
    avatarShape: String = "Circle",
    defaultIconName: String? = null,
    avatarColor: String? = null,
    imageRequestRevision: Int = 0,
    onClick: (() -> Unit)? = null,
) {
    val shape = roleAvatarShape(avatarShape)
    val avatarLabel = name.ifBlank { stringResource(R.string.assistant_page_default_assistant) }
    val backgroundColor = remember(avatarLabel, avatarColor) { roleAvatarColor(avatarLabel, avatarColor) }
    val surface = MochiTheme.colorScheme.surface
    // Contrast is based on the user's color (including alpha), independently of theme mode.
    val foregroundColor = if (backgroundColor.compositeOver(surface).luminance() > 0.179f) {
        Color.Black
    } else {
        Color.White
    }
    BoxWithConstraints(
        modifier = modifier.then(Modifier.size(if (onClick != null) 44.dp else 32.dp)),
        contentAlignment = Alignment.Center,
    ) {
        val diameter = minOf(maxWidth, maxHeight)
        val imageSize = (diameter - MochiAvatarDefaults.FrameInset * 2).coerceAtLeast(1.dp)
        val avatarContent: @Composable BoxScope.() -> Unit = {
            RoleAvatarContent(
                name = avatarLabel,
                value = value,
                iconName = defaultIconName,
                size = imageSize,
                contentColor = foregroundColor,
                imageRequestRevision = imageRequestRevision,
            )
        }
        val semantics = Modifier.semantics { contentDescription = avatarLabel }
        if (onClick != null) {
            MochiAvatarButton(
                onClick = onClick,
                modifier = semantics,
                size = diameter,
                shape = shape,
                colors = MochiButtonDefaults.barColors().copy(
                    container = backgroundColor,
                    content = foregroundColor,
                ),
                content = avatarContent,
            )
        } else {
            MochiFramedAvatar(
                modifier = semantics,
                size = diameter,
                shape = shape,
                frameColor = backgroundColor,
                content = avatarContent,
            )
        }
    }
}

@Composable
private fun BoxScope.RoleAvatarContent(
    name: String,
    value: Avatar,
    iconName: String?,
    size: Dp,
    contentColor: Color,
    imageRequestRevision: Int,
) {
    when (value) {
        is Avatar.Image -> {
            val painter = rememberAsyncImagePainter(value.url)
            val imageState by painter.state.collectAsStateWithLifecycle()
            val imageLoading = imageState is AsyncImagePainter.State.Empty ||
                imageState is AsyncImagePainter.State.Loading
            val imageFailed = imageState is AsyncImagePainter.State.Error
            var handledRevision by remember(painter) { mutableIntStateOf(imageRequestRevision) }
            LaunchedEffect(painter, imageRequestRevision) {
                if (handledRevision != imageRequestRevision) {
                    handledRevision = imageRequestRevision
                    painter.restart()
                }
            }
            Box(Modifier.matchParentSize()) {
                KkSkeleton(loading = imageLoading, modifier = Modifier.matchParentSize()) {
                    Image(
                        painter = painter,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = if (imageFailed) 0f else 1f },
                        contentScale = ContentScale.Crop,
                    )
                }
                if (imageFailed) {
                    DefaultRoleAvatar(name, iconName, size, contentColor)
                }
            }
        }
        is Avatar.Emoji -> {
            Box(
                Modifier.matchParentSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = value.content,
                    style = MochiTheme.textStyles.body,
                    autoSize = TextAutoSize.StepBased(
                        minFontSize = 10.sp,
                        maxFontSize = (size.value * 0.7f).coerceAtLeast(10f).sp,
                    ),
                    lineHeight = 0.8.em,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(3.dp),
                )
            }
        }
        is Avatar.Dummy -> DefaultRoleAvatar(name, iconName, size, contentColor)
    }
}

@Composable
private fun BoxScope.DefaultRoleAvatar(
    name: String,
    iconName: String?,
    size: Dp,
    contentColor: Color,
) {
    val iconPath = remember(iconName) { iconName?.let(::computeAIIconByName) }
    if (iconPath != null) {
        Box(
            modifier = Modifier.matchParentSize(),
            contentAlignment = Alignment.Center,
        ) {
            val context = LocalContext.current
            val model = remember(iconPath, context) {
                coil3.request.ImageRequest.Builder(context)
                    .data("file:///android_asset/icons/$iconPath")
                    .build()
            }
            AsyncImage(
                model = model,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(size * 0.18f),
            )
        }
    } else {
        Text(
            text = name.trim().take(1).uppercase().ifBlank { "?" },
            style = MochiTheme.textStyles.body,
            fontSize = (size.value * 0.4f).sp,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PreviewUIAvatar() {
    var loading by remember { mutableStateOf(true) }
    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        UIAvatar(
            name = "John Doe",
            value = Avatar.Dummy,
            loading = false
        )

        UIAvatar(
            name = "John Doe",
            value = Avatar.Dummy,
            loading = loading,
        )

        MochiButton(
            onClick = {
                loading = !loading
            },
            shapes = ButtonDefaults.shapes(),
        ) {
            Text(stringResource(R.string.workspace_detail_loading))
        }
    }
}
