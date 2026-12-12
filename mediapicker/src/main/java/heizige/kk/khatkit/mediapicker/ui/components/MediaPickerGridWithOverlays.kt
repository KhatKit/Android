/*
 * 网格之上的浮层：选择确认条、加载态、空态、搜索/筛选入口
 * （对应 ImageToolbox `MediaPickerGridWithOverlays`，Apache-2.0, T8RIN）。
 */

package heizige.kk.khatkit.mediapicker.ui.components

import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.icons.rememberMochiLucideIcon
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.mediapicker.R
import heizige.kk.khatkit.mediapicker.domain.ALL_ALBUM_ID
import heizige.kk.khatkit.mediapicker.domain.AlbumState
import heizige.kk.khatkit.mediapicker.domain.Media
import heizige.kk.khatkit.mediapicker.domain.MediaState
import kotlin.coroutines.cancellation.CancellationException
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarGroup
import ui.feice.mochi.basic.MochiBarGroupItem
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiBottomToolbar
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiSearchBar
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurTransitions
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.mochiBackdropSource
import ui.feice.mochi.effect.glass.mochiGlassOverflow
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.LocalContentColor

@Composable
internal fun MediaPickerGridWithOverlays(
    mediaState: MediaState,
    filteredMediaState: MediaState,
    albumsState: AlbumState,
    selectedMedia: SnapshotStateList<Media>,
    selectedAlbumId: Long,
    isSearching: Boolean,
    allowMultiple: Boolean,
    isManagePermissionAllowed: Boolean,
    onSearchingChange: (Boolean) -> Unit,
    onKeywordChange: (String) -> Unit,
    onPicked: () -> Unit,
    onRetry: () -> Unit,
    onRequestManagePermission: () -> Unit,
    onRequestFilter: () -> Unit,
    onPreview: (String?) -> Unit,
    modifier: Modifier = Modifier,
    /** 第一格「拍照」；null 时不出这一格。 */
    onTakePicture: (() -> Unit)? = null,
    /** 网格滚离顶部时回调 true（收起相册芯片行用）。 */
    onScrolled: (Boolean) -> Unit = {},
    /** 栏底渐显进度 0..1。 */
    /** Mochi 下拉刷新：重新扫一遍 MediaStore。 */
    onRefresh: (suspend () -> Unit)? = null,
    /** 玻璃取样源：只录网格本身，录完给栏 / 按钮取样。 */
    backdrop: ui.feice.mochi.effect.glass.MochiBackdrop? = null,
    /** 网格顶部的留白（= 栏高 + 状态栏），让内容能从栏底下面滚过去。 */
    topContentPadding: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp.Unspecified,
    gridState: LazyGridState = rememberLazyGridState(),
) {
    var searchKeyword by rememberSaveable(isSearching) { mutableStateOf("") }

    LaunchedEffect(isSearching) {
        if (!isSearching) {
            searchKeyword = ""
            onKeywordChange("")
        }
    }

    val isButtonVisible = (!allowMultiple || selectedMedia.isNotEmpty()) && !isSearching
    val canPick = selectedMedia.isNotEmpty()
    val clearSelectionLabel = stringResource(R.string.media_picker_clear_selection)
    val pickLabel = stringResource(R.string.media_picker_pick)
    val glassOverflow = mochiGlassOverflow()
    val controlsAppear = MochiBlurTransitions.Appear.copy(overflow = glassOverflow)
    val controlsReplace = MochiBlurTransitions.Replace.copy(overflow = glassOverflow)

    // 底部浮着的按钮（搜索 / 筛选 / 取消选择 / 选取）在网格录制层外面，
    // 这里把网格那份背景来源下发给它们，玻璃样式才有东西可取样。
    CompositionLocalProvider(LocalMochiBackdrop provides backdrop) {
        Box(modifier = modifier.fillMaxSize()) {
            // 只录图片内容；栏、搜索框与加载浮层均在来源之外并在它之后绘制。
            Box(Modifier.fillMaxSize().mochiBackdropSource(backdrop)) {
                MediaPickerGrid(
                    state = filteredMediaState,
                    isSelectionOfAll = selectedAlbumId == ALL_ALBUM_ID,
                    selectedMedia = selectedMedia,
                    allowMultiple = allowMultiple,
                    isGalleryMode = false,
                    isButtonVisible = isButtonVisible,
                    isManagePermissionAllowed = isManagePermissionAllowed,
                    onRequestManagePermission = onRequestManagePermission,
                    onPreview = onPreview,
                    onTakePicture = onTakePicture,
                    onScrolled = onScrolled,
                    onRefresh = onRefresh,
                    topContentPadding = topContentPadding,
                    gridState = gridState,
                )
            }

            // ── 首次加载 / 搜索重算时的遮罩
            val isHaveNoData = mediaState.media.isEmpty() && !mediaState.isLoading
            val showToolbar = !mediaState.isLoading && !isHaveNoData
            val showLoading = (mediaState.isLoading && mediaState.media.isEmpty() || filteredMediaState.isLoading) &&
                !isHaveNoData
            val scrimColor by animateColorAsState(
                targetValue = MaterialTheme.colorScheme.scrim.copy(
                    if (showLoading && filteredMediaState.media.isNotEmpty()) 0.5f else 0f,
                ),
                label = "pickerScrim",
            )
            MochiBlurVisibility(
                visible = showLoading,
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .background(scrimColor),
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    MochiActivityIndicator()
                }
            }

            // ── 搜索无结果
            MochiBlurVisibility(
                visible = filteredMediaState.media.isEmpty() &&
                    !filteredMediaState.isLoading && isSearching,
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding(),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = stringResource(R.string.media_picker_nothing_found_by_search),
                        fontSize = MochiTheme.textStyles.body.fontSize,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    )
                    Icon(
                        imageVector = checkNotNull(rememberMochiLucideIcon("search-x")),
                        contentDescription = null,
                        modifier = Modifier
                            .weight(2f)
                            .sizeIn(maxHeight = 140.dp, maxWidth = 140.dp)
                            .fillMaxSize(),
                    )
                    Spacer(Modifier.weight(1f))
                }
            }

            // ── 没有任何媒体（空相册 / 查询失败）
            MochiBlurVisibility(
                visible = isHaveNoData,
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding(),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Spacer(Modifier.weight(1f))
                    MochiEmptyState(
                        title = (albumsState.error + "\n" + mediaState.error).trim()
                            .ifEmpty { stringResource(R.string.media_picker_no_data) },
                        icon = { MochiIonicon("images", size = 36.dp) },
                        action = {
                            MochiButton(
                                onClick = onRetry,
                                enabled = isHaveNoData,
                            ) { Text(stringResource(R.string.media_picker_try_again)) }
                        },
                    )
                    Spacer(Modifier.weight(1f))
                }
            }

            // 和 Mochi demo 的选择工具栏一致，显隐与搜索切换都交给内容过渡；
            // 玻璃外阴影也录进过渡图层，淡出时不会被裁成矩形。
            MochiBlurVisibility(
                visible = showToolbar,
                modifier = Modifier.align(Alignment.BottomCenter),
                transition = controlsAppear,
                contentAlignment = Alignment.BottomCenter,
            ) {
                MochiBottomToolbar(
                    modifier = Modifier.imePadding(),
                    // 按钮本身负责玻璃/纯色回退，别再用工具栏的近不透明底色遮住图片。
                    edgeColor = Color.Transparent,
                ) {
                    MochiBlurCrossfade(
                        targetState = isSearching,
                        modifier = Modifier.fillMaxWidth(),
                        transition = controlsReplace,
                        contentAlignment = Alignment.CenterStart,
                    ) { searchMode ->
                        if (searchMode) {
                            MochiSearchBar(
                                query = searchKeyword,
                                onQueryChange = {
                                    searchKeyword = it
                                    onKeywordChange(it)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = stringResource(R.string.media_picker_search_here),
                                cancelText = stringResource(R.string.media_picker_exit),
                                height = MochiButtonDefaults.BarItemSize,
                                enabled = showToolbar && isSearching,
                                onCancel = {
                                    searchKeyword = ""
                                    onKeywordChange("")
                                    onSearchingChange(false)
                                },
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MediaSearchAndFilterButtons(
                                    onSearch = { onSearchingChange(true) },
                                    onFilter = onRequestFilter,
                                    enabled = showToolbar && !isSearching,
                                )
                                Spacer(Modifier.weight(1f))
                                // 保留栏按钮的高度，只让横向占位变化；右侧按钮从原位显隐。
                                // 清空按钮单独过渡，最后一项取消后仍能完整播放退场。
                                MochiBlurVisibility(
                                    visible = canPick,
                                    modifier = Modifier.height(MochiButtonDefaults.BarItemSize),
                                    transition = controlsAppear,
                                    contentAlignment = Alignment.CenterEnd,
                                ) {
                                    MochiBarIconButton(
                                        onClick = { selectedMedia.clear() },
                                        enabled = showToolbar && !isSearching && canPick,
                                    ) {
                                        Icon(
                                            imageVector = checkNotNull(rememberMochiLucideIcon("square-dashed")),
                                            contentDescription = clearSelectionLabel,
                                            tint = LocalContentColor.current,
                                        )
                                    }
                                }
                                MochiBlurVisibility(
                                    visible = !allowMultiple || canPick,
                                    modifier = Modifier.height(MochiButtonDefaults.BarItemSize),
                                    transition = controlsAppear,
                                    contentAlignment = Alignment.CenterEnd,
                                ) {
                                    MochiBarButton(
                                        text = if (allowMultiple && canPick) androidx.compose.ui.res.pluralStringResource(R.plurals.media_picker_selected_count, selectedMedia.size, pickLabel, selectedMedia.size) else pickLabel,
                                        onClick = { if (canPick) onPicked() },
                                        enabled = showToolbar && !isSearching && canPick,
                                        modifier = Modifier.semantics { contentDescription = pickLabel },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            // 清空选择只在返回手势提交时执行，取消手势保留选择。
            // 返回优先级（外层 KhatKitMediaPicker）：搜索 → 相册「全部」→ 清空选择 → 关闭选择器；
            // 所以相册筛选态下这条选择处理器必须让位，否则会先清空选择、违背优先级。
            PredictiveBackHandler(
                selectedMedia.isNotEmpty() && !isSearching && selectedAlbumId == ALL_ALBUM_ID,
            ) { events ->
                try {
                    events.collect { }
                    selectedMedia.clear()
                } catch (_: CancellationException) {
                }
            }
        }
    }
}

/** 底部左下角的「搜索 / 筛选」双按钮，两颗贴合成分组控件。 */
@Composable
internal fun MediaSearchAndFilterButtons(
    onSearch: () -> Unit,
    onFilter: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    MochiBarGroup(modifier = modifier) {
        MochiBarGroupItem(
            onClick = onSearch,
            enabled = enabled,
        ) {
            Icon(
                imageVector = checkNotNull(rememberMochiLucideIcon("search")),
                contentDescription = stringResource(R.string.media_picker_search),
            )
        }
        MochiBarGroupItem(
            onClick = onFilter,
            enabled = enabled,
        ) {
            Icon(
                imageVector = checkNotNull(rememberMochiLucideIcon("list-filter")),
                contentDescription = stringResource(R.string.media_picker_filter),
            )
        }
    }
}
