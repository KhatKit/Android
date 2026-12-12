/*
 * 顶部相册行 + 刷新指示（对应 ImageToolbox `MediaPickerHavePermissions` 里的
 * topBar 部分，Apache-2.0, T8RIN）。
 *
 * 行为：
 *  - 横向滚动的相册 chip，第一个是「全部」
 *  - 网格滚离顶部时收起相册行，回到顶部再展开
 *  - 重查数据时（已有内容但仍在加载）出现 Mochi 加载指示
 */

package heizige.kk.khatkit.mediapicker.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.mediapicker.R
import heizige.kk.khatkit.mediapicker.domain.ALL_ALBUM_ID
import heizige.kk.khatkit.mediapicker.domain.Album
import heizige.kk.khatkit.mediapicker.domain.AlbumState
import heizige.kk.khatkit.mediapicker.domain.MediaState
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.effect.content.MochiBlurVisibility

@Composable
internal fun MediaAlbumRow(
    albumsState: AlbumState,
    mediaState: MediaState,
    selectedAlbumId: Long,
    onAlbumSelected: (Long) -> Unit,
    modifier: Modifier = Modifier,
    /** 网格往下滚时收起芯片行（工具台同款），回到顶部再展开。 */
    collapsed: Boolean = false,
) {
    val hasAlbums = albumsState.albums.size > 1
    val isRefreshing = mediaState.isLoading && mediaState.media.isNotEmpty()

    Column(modifier = modifier) {
        // 显隐组件独占高度动画，避免外层高度弹簧追赶芯片行的中间尺寸。
        MochiBlurVisibility(
            visible = hasAlbums && !collapsed,
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopStart,
        ) {
            MediaAlbumChips(
                albums = albumsState.albums,
                selectedAlbumId = selectedAlbumId,
                onAlbumSelected = onAlbumSelected,
                enabled = !collapsed,
            )
        }
        MochiBlurVisibility(visible = isRefreshing, modifier = Modifier.fillMaxWidth()) {
            WavyPickerProgress(modifier = Modifier.padding(12.dp))
        }
    }
}

@Composable
private fun MediaAlbumChips(
    albums: List<Album>,
    selectedAlbumId: Long,
    onAlbumSelected: (Long) -> Unit,
    enabled: Boolean,
) {
    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    val cutout = WindowInsets.displayCutout.asPaddingValues()
    // Mochi 的芯片组：单行横向滚动、芯片按下有 Mochi 的形变，手指按在芯片上拖动时
    // 拖动交给滚动容器（不会误触选中）；左右留白跟挖孔屏对齐。
    MochiChipGroup(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentPadding = PaddingValues(
            start = cutout.calculateStartPadding(layoutDirection) + 8.dp,
            end = cutout.calculateEndPadding(layoutDirection) + 8.dp,
        ),
    ) {
        albums.forEach { album ->
            val title = if (album.id == ALL_ALBUM_ID) {
                stringResource(R.string.media_picker_all)
            } else {
                album.label
            }
            MochiChip(
                label = title,
                selected = selectedAlbumId == album.id,
                onClick = { onAlbumSelected(album.id) },
                enabled = enabled,
            )
        }
    }
}
