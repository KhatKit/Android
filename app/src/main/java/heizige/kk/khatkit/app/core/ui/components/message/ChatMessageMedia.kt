package heizige.kk.khatkit.app.core.ui.components.message

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.ui.ImagePreviewDialog
import heizige.kk.khatkit.app.core.ui.components.ui.LocalExportContext
import heizige.kk.khatkit.uikit.mochi.KkSkeletonBlock
import heizige.kk.khatkit.uikit.mochi.KkSurface
import heizige.kk.khatkit.uikit.mochi.Toast
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import java.io.File

private val EmptyBase64Image = Regex("^data:image/[^;]*;base64,\\s*$")

/** 固定相册几何，解码完成只换像素，不让消息与滚动位置跳动。 */
@Composable
internal fun ChatMessageMedia(
    parts: List<UIMessagePart>,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val exporting = LocalExportContext.current
    val images = remember(parts) {
        parts.filterIsInstance<UIMessagePart.Image>().map { it.url }.filterNot { it.isPendingImage() }
    }
    val previewIndices = remember(parts) {
        var imageIndex = 0
        parts.map { if (it is UIMessagePart.Image && !it.url.isPendingImage()) imageIndex++ else -1 }
    }
    var previewIndex by remember(parts) { mutableIntStateOf(-1) }
    val rows = remember(parts.size) {
        // 奇数张先放一张横幅，余下两两并排；三张图不会在最后剩一个空洞。
        val indices = parts.indices.toList()
        if (parts.size % 2 == 1) listOf(indices.take(1)) + indices.drop(1).chunked(2)
        else indices.chunked(2)
    }
    Column(
        modifier = modifier
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .clip(MochiRoundedRectangle(14.dp)),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                row.forEach tile@{ partIndex ->
                    val part = parts[partIndex]
                    val url = when (part) {
                        is UIMessagePart.Image -> part.url
                        is UIMessagePart.Video -> part.url
                        else -> return@tile
                    }
                    val video = part is UIMessagePart.Video
                    MediaTile(
                        url = url,
                        video = video,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(if (row.size == 1) 4f / 3f else 1f),
                        exporting = exporting,
                        onClick = {
                            if (video) {
                                openMessageAttachment(context, url, "video/*")
                            } else {
                                previewIndex = previewIndices[partIndex]
                            }
                        },
                    )
                }
            }
        }
    }
    if (previewIndex >= 0 && images.isNotEmpty()) {
        ImagePreviewDialog(images = images, initialPage = previewIndex) { previewIndex = -1 }
    }
}

@Composable
private fun MediaTile(
    url: String,
    video: Boolean,
    exporting: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val shape = MochiRoundedRectangle(2.dp)
    val pending = !video && url.isPendingImage()
    var loading by remember(url) { mutableStateOf(true) }
    var failed by remember(url) { mutableStateOf(false) }
    val request = remember(context, url, video, exporting) {
        ImageRequest.Builder(context)
            .data(url)
            .allowHardware(!exporting)
            .crossfade(false)
            .apply {
                if (video) {
                    // 不依赖文件扩展名：导入的视频常以无后缀的缓存文件保存。
                    decoderFactory { result, options, _ -> VideoFrameDecoder(result.source, options) }
                }
            }
            .build()
    }
    KkSurface(
        modifier = modifier,
        shape = shape,
        color = MochiDefaults.fill(),
        onClick = onClick.takeUnless { exporting || pending },
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (!pending) {
                AsyncImage(
                    model = request,
                    contentDescription = stringResource(if (video) R.string.video else R.string.editor_image),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    onSuccess = { loading = false; failed = false },
                    onError = { loading = false; failed = true },
                )
            }
            if (pending || loading) {
                KkSkeletonBlock(modifier = Modifier.fillMaxSize(), shape = shape)
            }
            if (video) {
                Box(
                    modifier = Modifier.size(48.dp).background(MochiTheme.colorScheme.surface.copy(alpha = 0.9f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    MochiIonicon("play", size = 24.dp, tint = MochiTheme.colorScheme.onSurface)
                }
            } else if (failed) {
                MochiIonicon(
                    "image-outline",
                    size = 32.dp,
                    tint = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun String.isPendingImage(): Boolean = isBlank() || matches(EmptyBase64Image)

@Composable
internal fun ChatMessageAttachment(title: String, icon: String, onClick: () -> Unit) {
    KkSurface(
        onClick = onClick,
        color = MochiDefaults.fill(),
        shape = MochiTheme.shapes.medium,
        modifier = Modifier.widthIn(max = 320.dp),
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 52.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MochiIonicon(icon, size = 24.dp, tint = MochiTheme.colorScheme.onSurfaceVariant)
            Text(
                text = title,
                style = MochiTheme.textStyles.subhead,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}

/** 本机文件通过 FileProvider 分享，远程与 content URI 保持原协议。 */
internal fun openMessageAttachment(context: Context, url: String, mime: String) {
    runCatching {
        val source = url.toUri()
        val uri = when (source.scheme) {
            null, "file" -> FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                File(requireNotNull(source.path)),
            )
            else -> source
        }
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, null))
    }.onFailure {
        Toast.show(context.getString(R.string.workspace_open_file_failed), isError = true)
    }
}
