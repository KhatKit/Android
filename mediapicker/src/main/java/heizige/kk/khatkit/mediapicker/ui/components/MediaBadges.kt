/*
 * 网格角标：图片格式（右上）与文件体积（左下）。
 * 对应 ImageToolbox `MediaExtensionHeader` / `MediaSizeFooter`（Apache-2.0, T8RIN）。
 */

package heizige.kk.khatkit.mediapicker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.mediapicker.domain.Media
import ui.feice.mochi.theme.MochiTheme

/** 图片遮罩上的前景色，不随页面底色反转。 */
internal val OnMediaOverlay = Color.White

@Composable
fun MediaExtensionHeader(
    modifier: Modifier = Modifier,
    media: Media,
) {
    MediaBadge(media.fileExtension.uppercase(), modifier)
}

@Composable
fun MediaSizeFooter(
    modifier: Modifier = Modifier,
    media: Media,
) {
    MediaBadge(media.humanFileSize, modifier)
}

@Composable
private fun MediaBadge(label: String, modifier: Modifier) {
    if (label.isBlank()) return
    Text(
        text = label,
        modifier = modifier
            .padding(8.dp)
            .background(MochiTheme.colorScheme.scrim.copy(alpha = 0.65f), MochiTheme.shapes.extraSmall)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        style = MochiTheme.textStyles.labelSmall,
        color = OnMediaOverlay,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
