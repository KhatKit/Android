package heizige.kk.khatkit.app.core.ui.components.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import heizige.kk.khatkit.uikit.mochi.Toast
import heizige.kk.khatkit.uikit.mochi.kkAnimateContentSize
import heizige.kk.khatkit.app.core.ui.context.LocalTTSState
import heizige.kk.khatkit.app.core.ui.hooks.CustomTtsState
import heizige.kk.khatkit.tts.model.PlaybackState
import heizige.kk.khatkit.tts.model.PlaybackStatus
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

@Composable
fun TTSController() {
    val ttsState = LocalTTSState.current
    val isSpeaking by ttsState.isSpeaking.collectAsState()
    var isVisible by remember { mutableStateOf(false) }

    LaunchedEffect(ttsState) {
        ttsState.error.collect { error ->
            if (error != null) Toast.show(message = error, isError = true)
        }
    }
    LaunchedEffect(isSpeaking) {
        if (isSpeaking) isVisible = true
    }

    FloatingWindow(tag = "tts_controller", visibility = isVisible) {
        val playbackState by ttsState.playbackState.collectAsState()
        var expand by remember { mutableStateOf(false) }

        // Mochi 胶囊浮层：groupedContainer 底 + CapsuleShape + 8dp 外边距（同心）
        Box(
            modifier = Modifier
                .padding(8.dp)
                .background(MochiDefaults.groupedContainer(), MochiCapsule),
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .kkAnimateContentSize(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 播放/暂停：Filled 配色 + 进度环覆盖（位置/chunk 合并成均值）
                TtsPlayPauseButton(playbackState = playbackState, ttsState = ttsState)

                // 停止
                MochiIconButton(
                    onClick = {
                        ttsState.stop()
                        isVisible = false
                    },
                    style = MochiButtonStyle.Tonal,
                ) {
                    MochiLucideIcon("square", size = 18.dp)
                }

                // 展开后出现：倍速 + 快进
                if (expand) {
                    TtsSpeedButton(playbackState = playbackState, ttsState = ttsState)
                    MochiIconButton(
                        onClick = { ttsState.fastForward(5000) },
                        style = MochiButtonStyle.Tonal,
                    ) {
                        MochiLucideIcon("fast-forward", size = 18.dp)
                    }
                }

                // 展开收起
                MochiIconButton(
                    onClick = { expand = !expand },
                    style = MochiButtonStyle.Text,
                ) {
                    MochiLucideIcon(
                        name = if (expand) "chevron-left" else "chevron-right",
                        size = 18.dp,
                        tint = MochiTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun TtsPlayPauseButton(playbackState: PlaybackState, ttsState: CustomTtsState) {
    val isPlaying = playbackState.status == PlaybackStatus.Playing
    val hasProgress = playbackState.status == PlaybackStatus.Playing ||
        playbackState.status == PlaybackStatus.Paused ||
        playbackState.status == PlaybackStatus.Buffering

    // 进度：位置进度与 chunk 进度取平均，避免两圈竞争视觉焦点
    val progress: Float? = if (hasProgress && playbackState.durationMs > 0 && playbackState.totalChunks > 0) {
        val positionProgress = (playbackState.positionMs.toFloat() / playbackState.durationMs).coerceIn(0f, 1f)
        val chunkProgress = (playbackState.currentChunkIndex.toFloat() / playbackState.totalChunks).coerceIn(0f, 1f)
        (positionProgress + chunkProgress) / 2f
    } else if (hasProgress) {
        null // 不确定进度：转圈
    } else {
        null
    }

    MochiIconButton(
        onClick = {
            if (isPlaying) ttsState.pause() else ttsState.resume()
        },
        style = MochiButtonStyle.Filled,
    ) {
        // 进度环套在图标外层
        if (hasProgress) {
            MochiProgressRing(
                progress = progress,
                modifier = Modifier.size(MochiButtonDefaults.IconSize),
                strokeWidth = 2.dp,
                color = MochiTheme.colorScheme.onPrimary.copy(alpha = 0.5f),
                trackColor = MochiTheme.colorScheme.onPrimary.copy(alpha = 0.15f),
            ) {
                MochiLucideIcon(
                    name = if (isPlaying) "pause" else "play",
                    size = 18.dp,
                )
            }
        } else {
            MochiLucideIcon(name = if (isPlaying) "pause" else "play", size = 18.dp)
        }
    }
}

@Composable
private fun TtsSpeedButton(playbackState: PlaybackState, ttsState: CustomTtsState) {
    val nextSpeed = when (playbackState.speed) {
        0.8f -> 1.0f
        1.0f -> 1.2f
        1.2f -> 1.5f
        else -> 0.8f
    }
    MochiButton(
        onClick = { ttsState.setSpeed(nextSpeed) },
        style = MochiButtonStyle.Tonal,
    ) {
        MochiLucideIcon("gauge", size = 14.dp, tint = MochiTheme.colorScheme.onSurface)
        // speed 是运行时数字，不是用户可见文案，不进 R.string
        Text(
            text = "${"%.1f".format(playbackState.speed)}×",
            style = MochiTheme.textStyles.footnote,
            color = MochiTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

