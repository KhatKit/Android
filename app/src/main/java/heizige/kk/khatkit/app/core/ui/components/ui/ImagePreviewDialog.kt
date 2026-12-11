package heizige.kk.khatkit.app.core.ui.components.ui

import androidx.compose.ui.platform.LocalResources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import coil3.compose.rememberAsyncImagePainter
import coil3.compose.AsyncImagePainter
import heizige.kk.khatkit.uikit.mochi.KkSkeletonBlock
import heizige.kk.khatkit.uikit.mochi.KkCard
import heizige.kk.khatkit.uikit.mochi.MochiButton
import ui.feice.mochi.theme.MochiTheme
import com.jvziyaoyao.scale.image.pager.ImagePager
import com.jvziyaoyao.scale.zoomable.pager.rememberZoomablePagerState
import kotlinx.coroutines.launch
import heizige.kk.khatkit.uikit.mochi.Toast
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.files.FilesManager
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import heizige.kk.khatkit.app.core.ui.icons.files.download
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.mochiBackdropSource
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import androidx.compose.foundation.layout.navigationBarsPadding

@Composable
fun ImagePreviewDialog(
    images: List<String>,
    initialPage: Int = 0,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val filesManager: FilesManager = rememberAppEntryPoint().filesManager()
    val state = rememberZoomablePagerState(initialPage.coerceIn(0, images.lastIndex.coerceAtLeast(0))) { images.size }
    val pageStates = remember(images) { mutableStateMapOf<Int, AsyncImagePainter.State>() }
    val pagePainters = remember(images) { mutableStateMapOf<Int, AsyncImagePainter>() }

    val lifecycleOwner = LocalLifecycleOwner.current
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        val imageBackdrop = rememberMochiBackdrop(background = MochiTheme.colorScheme.background)
        Box {
            ImagePager(
                modifier = Modifier.fillMaxSize().mochiBackdropSource(imageBackdrop),
                pagerState = state,
                imageLoader = { index ->
                    val painter = rememberAsyncImagePainter(images[index])
                    val imageState by painter.state.collectAsStateWithLifecycle()
                    SideEffect {
                        pageStates[index] = imageState
                        pagePainters[index] = painter
                    }
                    return@ImagePager Pair(painter, painter.intrinsicSize)
                },
            )

            val currentImageState = pageStates[state.currentPage]
            if (currentImageState is AsyncImagePainter.State.Error) {
                KkCard(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(stringResource(R.string.image_preview_load_failed))
                        MochiButton(onClick = { pagePainters[state.currentPage]?.restart() }) {
                            Text(stringResource(R.string.setting_about_retry_action))
                        }
                    }
                }
            } else if (currentImageState !is AsyncImagePainter.State.Success) {
                Box(
                    Modifier.align(Alignment.Center).semantics {
                        progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                    },
                ) {
                    KkSkeletonBlock(
                        Modifier.fillMaxWidth(0.85f).aspectRatio(1f),
                        shape = MochiTheme.shapes.extraLarge,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(1f)
                    .navigationBarsPadding()
                    .padding(24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompositionLocalProvider(LocalMochiBackdrop provides imageBackdrop) {
                MochiBarIconButton(
                    onClick = {
                        lifecycleOwner.lifecycleScope.launch {
                            // 保存完成前一直显示这条「进行中」提示，结束后先收起再给结果
                            // （对应上游 96a9bed4d：进度提示与结果提示不再叠在一起）。
                            val saving = Toast.showProgress(resources.getString(R.string.image_preview_saving))
                            runCatching {
                                val imgUrl = images[state.currentPage]
                                filesManager.saveMessageImage(context, imgUrl)
                            }.onSuccess {
                                saving.dismiss()
                                Toast.show(
                                    message = resources.getString(R.string.image_preview_saved),
                                    isError = false,
                                )
                            }.onFailure {
                                saving.dismiss()
                                it.printStackTrace()
                                Toast.show(
                                    message = it.toString(),
                                    isError = true
                                )
                            }
                        }
                    },
                ) {
                    Icon(download, stringResource(R.string.image_preview_save))
                }
                }
            }
        }
    }
}
