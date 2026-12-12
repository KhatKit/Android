package heizige.kk.khatkit.app.feature.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.BitmapImage
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.allowHardware
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.db.entity.ManagedFileEntity
import heizige.kk.khatkit.app.core.util.fileSizeToString
import heizige.kk.khatkit.app.feature.settings.data.StorageFileType
import heizige.kk.khatkit.uikit.mochi.KkSkeletonBlock
import heizige.kk.khatkit.uikit.mochi.kkPressState
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import java.io.File
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiContextMenu
import ui.feice.mochi.basic.MochiDepthStack
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiLightboxState
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.mochiLightboxSource
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.effect.content.MochiProgressiveImage
import ui.feice.mochi.effect.content.mochiBlur
import ui.feice.mochi.effect.glass.mochiBackdropSource
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import ui.feice.mochi.effect.mask.MochiFadeEdges
import ui.feice.mochi.effect.mask.mochiFadeMask
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.ios.IosVibrancyLevel
import ui.feice.mochi.ios.IosVibrant
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListSectionHeader
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/** Different occurrences of the same file must never overwrite each other's source bounds. */
internal data class StorageImageSource(val fileId: Long, val location: String)

/** Bounded previews; the lightbox alone decodes the larger image. */
@Composable
internal fun StorageImageGallery(
    files: List<ManagedFileEntity>,
    fileOnDisk: (ManagedFileEntity) -> File,
    lightbox: MochiLightboxState,
    enabled: Boolean,
    onOpen: (ManagedFileEntity, StorageImageSource) -> Unit,
    onDetails: (ManagedFileEntity) -> Unit,
) {
    val state = rememberLazyListState()
    val stackFiles = remember(files) { files.toImmutableList() }
    val reduceMotion = rememberKkReduceMotion()
    var layout by rememberSaveable { mutableIntStateOf(0) }
    var activeIndex by rememberSaveable { mutableIntStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MochiListSectionHeader(stringResource(R.string.setting_files_page_recent_images))
        MochiSegmentedControl(
            selectedIndex = layout,
            onSelect = { layout = it },
            items =
                listOf(
                        stringResource(R.string.setting_files_page_gallery_strip),
                        stringResource(R.string.setting_files_page_gallery_stack),
                    )
                    .toImmutableList(),
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
        )
        if (layout == 1 && files.isNotEmpty()) {
            val active = files[activeIndex.coerceIn(files.indices)]
            MochiDepthStack(
                items = stackFiles,
                activeIndex = activeIndex.coerceIn(files.indices),
                onActiveIndexChange = { activeIndex = it },
                key = { it.id },
                enabled = enabled,
                cornerRadius = MochiListDefaults.SectionCorner,
            ) { file, isTop ->
                StoragePhoto(
                    file,
                    fileOnDisk(file),
                    Modifier.fillMaxWidth()
                        .then(
                            if (isTop)
                                Modifier.mochiLightboxSource(
                                    lightbox,
                                    StorageImageSource(file.id, "stack"),
                                    MochiListDefaults.SectionCorner,
                                )
                            else Modifier
                        ),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MochiButton(
                    onClick = { onOpen(active, StorageImageSource(active.id, "stack")) },
                    modifier = Modifier.weight(1f),
                    enabled = enabled,
                ) {
                    Text(stringResource(R.string.setting_files_page_open))
                }
                MochiButton(
                    onClick = { onDetails(active) },
                    style = MochiButtonStyle.Tonal,
                    enabled = enabled,
                ) {
                    Text(stringResource(R.string.setting_files_page_details))
                }
            }
        } else {
            LazyRow(
                state = state,
                modifier =
                    Modifier.fillMaxWidth()
                        .layout { measurable, constraints ->
                            val bleed = 16.dp.roundToPx()
                            val child =
                                measurable.measure(
                                    constraints.copy(
                                        minWidth = constraints.minWidth + bleed * 2,
                                        maxWidth = constraints.maxWidth + bleed * 2,
                                    )
                                )
                            layout(constraints.maxWidth, child.height) {
                                child.placeRelative(-bleed, 0)
                            }
                        }
                        .mochiScrollFadeMask(state, vertical = false),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                flingBehavior = MochiScrollDefaults.flingBehavior(),
            ) {
                items(files, key = { it.id }) { file ->
                    val onDisk = fileOnDisk(file)
                    val source = StorageImageSource(file.id, "gallery")
                    if (reduceMotion) {
                        // The current Mochi context engine always shrinks its anchor, even at zero
                        // animation scale.
                        // Keep long press useful without that decorative transform.
                        StoragePhoto(
                            file,
                            onDisk,
                            Modifier.width(248.dp)
                                .mochiLightboxSource(
                                    lightbox,
                                    source,
                                    MochiListDefaults.SectionCorner,
                                )
                                .combinedClickable(
                                    enabled = enabled,
                                    role = Role.Button,
                                    onClick = { onOpen(file, source) },
                                    onLongClick = { onDetails(file) },
                                ),
                        )
                    } else
                        MochiContextMenu(
                            items =
                                listOf(
                                    MochiItem(
                                        stringResource(R.string.setting_files_page_open),
                                        icon = { MochiIonicon("expand-outline", tint = it) },
                                    ),
                                    MochiItem(
                                        stringResource(R.string.setting_files_page_details),
                                        icon = {
                                            MochiIonicon("information-circle-outline", tint = it)
                                        },
                                    ),
                                ),
                            onItemClick = {
                                if (it == 0) onOpen(file, source) else onDetails(file)
                            },
                            modifier =
                                Modifier.width(248.dp)
                                    .mochiLightboxSource(
                                        lightbox,
                                        source,
                                        MochiListDefaults.SectionCorner,
                                    ),
                            enabled = enabled,
                            shape = MochiTheme.shapes.extraLarge,
                            blurBackdrop = true,
                            previewCornerRadius = MochiListDefaults.SectionCorner,
                            onPreviewClick = { onOpen(file, source) },
                            preview = { StoragePhoto(file, onDisk, Modifier.fillMaxWidth()) },
                        ) {
                            val interaction = remember { MutableInteractionSource() }
                            StoragePhoto(
                                file,
                                onDisk,
                                Modifier.fillMaxWidth()
                                    .kkPressState(interaction, enabled = enabled)
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = null,
                                        enabled = enabled,
                                        role = Role.Button,
                                        onClick = { onOpen(file, source) },
                                    ),
                            )
                        }
                }
            }
        }
    }
}

@Composable
private fun StoragePhoto(file: ManagedFileEntity, onDisk: File, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val request =
        remember(onDisk, context) { ImageRequest.Builder(context).data(onDisk).size(768).build() }
    val painter = rememberAsyncImagePainter(request, contentScale = ContentScale.Crop)
    val state by painter.state.collectAsStateWithLifecycle()
    val backdrop = rememberMochiBackdrop(MochiDefaults.groupedContainer())
    val loaded = state is AsyncImagePainter.State.Success
    val loading = state is AsyncImagePainter.State.Empty || state is AsyncImagePainter.State.Loading
    val reduceMotion = rememberKkReduceMotion()

    Box(modifier.heightIn(min = 224.dp).clip(MochiTheme.shapes.extraLarge)) {
        // Only the photograph and its material are recorded. Vibrant text is a later sibling.
        Box(
            Modifier.matchParentSize()
                .mochiBackdropSource(backdrop)
                .background(MochiDefaults.groupedContainer())
        ) {
            StorageProgressivePhoto(onDisk, painter, state, Modifier.fillMaxSize())
            if (loaded) {
                Box(Modifier.fillMaxSize().mochiFadeMask(MochiFadeEdges(top = 112.dp))) {
                    Image(
                        painter,
                        contentDescription = null,
                        modifier =
                            Modifier.fillMaxSize().mochiBlur { if (reduceMotion) 0.dp else 16.dp },
                        contentScale = ContentScale.Crop,
                    )
                    // A dark photographic material keeps labels readable for bright and transparent
                    // images.
                    Box(
                        Modifier.fillMaxSize().background(MochiDefaults.scrim().copy(alpha = 0.72f))
                    )
                }
            }
        }
        MochiBlurCrossfade(
            targetState = loaded,
            modifier =
                Modifier.fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .padding(MochiListDefaults.RowPadding),
            contentAlignment = Alignment.BottomStart,
        ) { photoLoaded ->
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (photoLoaded) {
                    IosVibrant(backdrop, IosVibrancyLevel.Primary, isDark = true) {
                        Text(
                            file.displayName,
                            style = MochiTheme.textStyles.navTitle,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IosVibrant(backdrop, IosVibrancyLevel.Secondary, isDark = true) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MochiIonicon("image-outline", size = 16.dp)
                            Text(
                                file.sizeBytes.coerceAtLeast(0L).fileSizeToString(),
                                style = MochiTheme.textStyles.footnote,
                            )
                        }
                    }
                } else {
                    Text(
                        file.displayName,
                        style = MochiTheme.textStyles.navTitle,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    MochiBlurVisibility(visible = !loading) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MochiIonicon(
                                "image-outline",
                                size = 16.dp,
                                tint = MochiTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                stringResource(R.string.image_preview_load_failed),
                                style = MochiTheme.textStyles.footnote,
                                color = MochiTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StorageFileThumbnail(
    file: ManagedFileEntity,
    onDisk: File,
    modifier: Modifier = Modifier,
) {
    val shape = MochiRoundedRectangle(MochiListDefaults.LeadingCorner)
    val type = StorageFileType.fromMimeType(file.mimeType)
    val context = LocalContext.current
    Box(
        modifier.size(MochiListDefaults.LeadingSize).clip(shape).background(MochiDefaults.fill()),
        contentAlignment = Alignment.Center,
    ) {
        if (type == StorageFileType.IMAGES) {
            val request =
                remember(onDisk, context) {
                    ImageRequest.Builder(context).data(onDisk).size(96).build()
                }
            val painter = rememberAsyncImagePainter(request, contentScale = ContentScale.Crop)
            val state by painter.state.collectAsStateWithLifecycle()
            // A 96px row image needs one decode, not a second progressive thumbnail request.
            Image(
                painter,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            MochiBlurVisibility(
                state is AsyncImagePainter.State.Empty || state is AsyncImagePainter.State.Loading
            ) {
                KkSkeletonBlock(Modifier.fillMaxSize(), shape = shape)
            }
            MochiBlurVisibility(state is AsyncImagePainter.State.Error) {
                MochiIonicon(
                    type.icon,
                    size = 20.dp,
                    tint = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            MochiIonicon(type.icon, size = 20.dp, tint = MochiTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Coil supplies real async thumbnail/full results, including a painter fallback for animated media.
 */
@Composable
internal fun StorageProgressivePhoto(
    onDisk: File,
    painter: AsyncImagePainter,
    state: AsyncImagePainter.State,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    shape: androidx.compose.ui.graphics.Shape = MochiTheme.shapes.extraLarge,
) {
    val image = (state as? AsyncImagePainter.State.Success)?.result?.image
    val thumbnail = rememberStorageBlurThumbnail(
        onDisk,
        loading = image == null && state !is AsyncImagePainter.State.Error,
    )
    val bitmap = remember(image) { (image as? BitmapImage)?.bitmap?.asImageBitmap() }
    if (image != null && bitmap == null) {
        Image(painter, contentDescription = null, modifier = modifier, contentScale = contentScale)
    } else {
        Box(modifier) {
            MochiProgressiveImage(
                image = bitmap,
                thumbnail = thumbnail,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
                shape = shape,
                placeholderColor = MochiDefaults.groupedContainer(),
            )
            // Reveal the real low-resolution result immediately, before the full decode finishes.
            MochiBlurVisibility(
                image == null && thumbnail == null && state !is AsyncImagePainter.State.Error
            ) {
                KkSkeletonBlock(Modifier.fillMaxSize(), shape = shape)
            }
        }
    }
}

@Composable
private fun rememberStorageBlurThumbnail(onDisk: File, loading: Boolean): ImageBitmap? {
    var retained by remember(onDisk) { mutableStateOf<ImageBitmap?>(null) }
    var loadThumbnail by remember(onDisk) { mutableStateOf(false) }
    LaunchedEffect(onDisk, loading) {
        if (loading) {
            // Let a full-size memory-cache hit arrive before starting a second request.
            withFrameNanos { }
            loadThumbnail = true
        } else loadThumbnail = false
    }
    if (loading && loadThumbnail && retained == null) {
        val thumbnail = storageBlurThumbnail(onDisk)
        SideEffect { if (thumbnail != null) retained = thumbnail }
        return thumbnail
    }
    // Keep the same owned input throughout Mochi's reveal, including its initial transparent frame.
    return retained
}

@Composable
private fun storageBlurThumbnail(onDisk: File): ImageBitmap? {
    val context = LocalContext.current
    val request = remember(onDisk, context) {
        ImageRequest.Builder(context).data(onDisk).size(36).allowHardware(false).build()
    }
    val painter = rememberAsyncImagePainter(request)
    val state by painter.state.collectAsStateWithLifecycle()
    val bitmap = ((state as? AsyncImagePainter.State.Success)?.result?.image as? BitmapImage)?.bitmap
    // Mochi's tiny blur may mutate/recycle its input. Never pass Coil's shared cached bitmap.
    return remember(bitmap) {
        bitmap?.copy(android.graphics.Bitmap.Config.ARGB_8888, true)?.asImageBitmap()
    }
}
