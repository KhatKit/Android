package heizige.kk.khatkit.app.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.db.entity.ManagedFileEntity
import heizige.kk.khatkit.app.core.util.fileSizeToString
import java.io.File
import java.text.DateFormat
import java.util.Date
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiBlurSheet
import ui.feice.mochi.basic.MochiBlurSheetState
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiFocusLens
import ui.feice.mochi.basic.MochiLightbox
import ui.feice.mochi.basic.MochiLightboxState
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.rememberMochiFocusLensState
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurRevealText
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.effect.glass.MochiBackdrop
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.LocalContentColor
import ui.feice.mochi.theme.MochiTheme

/**
 * Use the demo's actual lightbox engine. Source geometry, interrupted dismissals, double-tap zoom,
 * drag velocity and the blurred background all belong to Mochi.
 */
@Composable
internal fun StorageImageViewer(
    state: MochiLightboxState,
    images: List<ManagedFileEntity>,
    fileOnDisk: (ManagedFileEntity) -> File,
    backdrop: MochiBackdrop,
    saving: Boolean,
    onSave: (ManagedFileEntity) -> Unit,
    onBrowseAll: (ManagedFileEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    var retainedSource by remember { mutableStateOf<StorageImageSource?>(null) }
    val activeSource = state.activeKey as? StorageImageSource
    val sourceIsHidden = retainedSource?.let(state::isItemHidden) == true
    SideEffect {
        if (activeSource != null) retainedSource = activeSource
        else if (!sourceIsHidden) retainedSource = null
    }
    // Keep the closing frame's painter alive until Mochi has landed back at the source.
    val source = activeSource ?: retainedSource
    val file = remember(images, source?.fileId) {
        source?.let { active -> images.firstOrNull { it.id == active.fileId } }
    }
    val context = LocalContext.current
    val onDisk = remember(file, fileOnDisk) { file?.let(fileOnDisk) }
    // The host stays composed for dismissal; its high-resolution request exists only while needed.
    val painter =
        if (onDisk != null) {
            val request = remember(context, onDisk) {
                ImageRequest.Builder(context).data(onDisk).size(2048).build()
            }
            rememberAsyncImagePainter(request)
        } else null
    val imageState =
        painter?.state?.collectAsStateWithLifecycle()?.value ?: AsyncImagePainter.State.Empty
    val image = (imageState as? AsyncImagePainter.State.Success)?.result?.image
    val aspectRatio =
        if (image != null && image.width > 0 && image.height > 0) {
            image.width.toFloat() / image.height
        } else {
            4f / 3f
        }

    MochiLightbox(
        state = state,
        modifier = modifier,
        backdrop = backdrop,
        targetAspectRatio = aspectRatio,
        caption = {
            if (file != null && source != null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MochiBlurText(
                        file.displayName,
                        style = MochiTheme.textStyles.subhead,
                        color = LocalContentColor.current,
                        maxLines = 2,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MochiButton(
                            onClick = { onBrowseAll(file) },
                            style = MochiButtonStyle.Tonal,
                            enabled = !saving,
                        ) {
                            MochiIonicon("images-outline")
                            Text(stringResource(R.string.setting_files_page_browse_images))
                        }
                        MochiBarIconButton(
                            onClick = { onSave(file) },
                            enabled = !saving && imageState is AsyncImagePainter.State.Success,
                        ) {
                            MochiBlurCrossfade(saving) { inProgress ->
                                MochiIonicon(
                                    if (inProgress) "hourglass-outline" else "download-outline",
                                    contentDescription =
                                        stringResource(
                                            if (inProgress) R.string.image_preview_saving
                                            else R.string.image_preview_save
                                        ),
                                )
                            }
                        }
                    }
                }
            }
        },
    ) {
        if (onDisk != null && painter != null) {
            key(file?.id) { StorageImageContent(onDisk, painter, imageState, ContentScale.Crop) }
        }
    }
}

/**
 * Details are read-only; the lens never competes with the page's vertical scroll outside the image.
 */
@Composable
internal fun StorageFileDetails(
    file: ManagedFileEntity?,
    state: MochiBlurSheetState,
    fileOnDisk: (ManagedFileEntity) -> File,
    backdrop: MochiBackdrop,
    modifier: Modifier = Modifier,
) {
    MochiBlurSheet(
        state = state,
        modifier = modifier,
        backdrop = backdrop,
        header = { _, _ ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.setting_files_page_details),
                    style = MochiTheme.textStyles.navTitle,
                    modifier = Modifier.weight(1f),
                )
                MochiBarIconButton(onClick = state::hide) {
                    MochiIonicon(
                        "close",
                        contentDescription = stringResource(R.string.khatkit_close),
                    )
                }
            }
        },
    ) {
        if (file != null) {
            item("name") {
                MochiBlurRevealText(
                    text = file.displayName,
                    trigger = file.id,
                    style = MochiTheme.textStyles.titleMedium,
                    color = MochiTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                )
            }
            if (file.mimeType.startsWith("image/", ignoreCase = true)) {
                item("lens") {
                    key(file.id) {
                        val lens = rememberMochiFocusLensState()
                        val onDisk = fileOnDisk(file)
                        val context = LocalContext.current
                        val request =
                            remember(context, onDisk) {
                                ImageRequest.Builder(context).data(onDisk).size(1536).build()
                            }
                        val painter = rememberAsyncImagePainter(request)
                        val imageState by painter.state.collectAsStateWithLifecycle()
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            MochiFocusLens(
                                state = lens,
                                enabled =
                                    state.isVisible &&
                                        imageState is AsyncImagePainter.State.Success,
                                modifier = Modifier.fillMaxWidth().height(264.dp),
                            ) {
                                StorageImageContent(onDisk, painter, imageState, ContentScale.Fit)
                            }
                            Text(
                                stringResource(R.string.setting_files_page_lens_hint),
                                style = MochiTheme.textStyles.footnote,
                                color = MochiTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        LaunchedEffect(state.isVisible) { if (!state.isVisible) lens.dismiss() }
                    }
                }
            }
            item("metadata") {
                val locale = LocalConfiguration.current.locales[0]
                val dateFormat =
                    remember(locale) {
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
                    }
                MochiListSection {
                    MochiListRow(
                        title = stringResource(R.string.setting_files_page_used_space),
                        value = file.sizeBytes.coerceAtLeast(0).fileSizeToString(),
                    )
                    MochiListRow(
                        title = stringResource(R.string.setting_files_page_mime_type),
                        value = file.mimeType,
                    )
                    MochiListRow(
                        title = stringResource(R.string.setting_files_page_created_at),
                        value = dateFormat.format(Date(file.createdAt)),
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageImageContent(
    onDisk: File,
    painter: AsyncImagePainter,
    state: AsyncImagePainter.State,
    contentScale: ContentScale,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        StorageProgressivePhoto(
            onDisk = onDisk,
            painter = painter,
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentScale = contentScale,
            shape = MochiRoundedRectangle(0.dp),
        )
        MochiBlurVisibility(state is AsyncImagePainter.State.Error) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(16.dp),
            ) {
                Text(
                    stringResource(R.string.image_preview_load_failed),
                    style = MochiTheme.textStyles.body,
                    color = MochiTheme.colorScheme.onSurface,
                )
                MochiButton(onClick = painter::restart, style = MochiButtonStyle.Tonal) {
                    Text(stringResource(R.string.setting_about_retry_action))
                }
            }
        }
    }
}
