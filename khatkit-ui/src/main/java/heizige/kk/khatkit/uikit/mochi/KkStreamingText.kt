package heizige.kk.khatkit.uikit.mochi

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ui.feice.mochi.anim.MochiSprings
import ui.feice.mochi.effect.content.mochiBlur
import ui.feice.mochi.effect.content.mochiBlurAlpha
import java.text.BreakIterator
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val MaxStreamingBatches = 24
private const val MaxAnimatedCharacters = 256

private class StreamingBatch(val range: IntRange) {
    val progress = Animatable(0f)
    var job: Job? = null
}

/**
 * 用完整 Text 的排版绘制新字，保留 Markdown 样式、链接、字距、双向文字与读屏语义。
 * 每批追加只建一个局部模糊图层；后续 token 不会取消上一批，换行也不截断进场。
 * 静止正文仍是普通 Text，既不逐字组合，也不为历史段落保留模糊图层。
 */
@Composable
fun KkStreamingText(
    text: AnnotatedString,
    style: TextStyle,
    color: Color,
    animateNewText: Boolean,
    modifier: Modifier = Modifier,
) {
    val effectsEnabled = LocalKkEffectsEnabled.current && !rememberKkReduceMotion()
    val scope = rememberCoroutineScope()
    val batches = remember { mutableStateListOf<StreamingBatch>() }
    var previousText by remember { mutableStateOf(if (animateNewText) "" else text.text) }
    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }

    LaunchedEffect(text.text, animateNewText, effectsEnabled) {
        val appended = streamingAppendRange(previousText, text.text)
        val replaced = !text.text.startsWith(previousText)
        previousText = text.text
        if (!effectsEnabled || replaced) {
            batches.toList().forEach { it.job?.cancel() }
            batches.clear()
        }
        if (!effectsEnabled || !animateNewText || appended == null) return@LaunchedEffect

        // 组合字符可能把上一批的最后一个字形纳入本批，避免同一个字形叠画两次。
        batches.filter { it.range.last >= appended.first }.forEach {
            it.job?.cancel()
            batches.remove(it)
        }
        // 高频流式输入时仍限制同时存在的图层；更早的字直接落定，正文始终完整。
        while (batches.size >= MaxStreamingBatches) {
            batches.removeAt(0).job?.cancel()
        }
        val batch = StreamingBatch(appended)
        batches.add(batch)
        batch.job = scope.launch {
            try {
                batch.progress.animateTo(
                    1f,
                    MochiSprings.smooth(KkMotionSpecs.StreamingTextDurationMs, visibilityThreshold = 0.001f),
                )
            } finally {
                batches.remove(batch)
            }
        }
    }

    if (!effectsEnabled || (!animateNewText && batches.isEmpty())) {
        Text(text = text, style = style, color = color, overflow = TextOverflow.Visible, modifier = modifier)
        return
    }

    Box(modifier) {
        Text(
            text = text,
            style = style,
            color = color,
            overflow = TextOverflow.Visible,
            onTextLayout = { textLayout = it },
            modifier = Modifier.drawWithContent {
                val layout = textLayout
                if (!effectsEnabled || batches.isEmpty() || layout?.layoutInput?.text != text) {
                    drawContent()
                } else {
                    val hidden = Path()
                    batches.forEach { batch ->
                        hidden.addPath(layout.streamingPath(batch.range))
                    }
                    clipPath(hidden, ClipOp.Difference) { this@drawWithContent.drawContent() }
                }
            },
        )
        val layout = textLayout?.takeIf { it.layoutInput.text == text }
        if (layout != null && effectsEnabled) {
            batches.forEach { batch ->
                key(batch) { StreamingTextLayer(layout, batch) }
            }
        }
    }
}

@Composable
private fun StreamingTextLayer(layout: TextLayoutResult, batch: StreamingBatch) {
    val path = remember(layout, batch) {
        layout.streamingPath(batch.range)
    }
    val bounds = remember(path) { path.getBounds() }
    val density = LocalDensity.current
    if (bounds.isEmpty) return
    val width = with(density) { ceil(bounds.width).toDp() }
    val height = with(density) { ceil(bounds.height).toDp() }
    fun blur() = 6.dp * sqrt(1f - batch.progress.value.coerceIn(0f, 1f))

    Canvas(
        Modifier
            .offset { IntOffset(bounds.left.roundToInt(), bounds.top.roundToInt()) }
            .size(width, height)
            .graphicsLayer {
                val p = batch.progress.value.coerceIn(0f, 1f)
                translationX = bounds.left - bounds.left.roundToInt() + 6.dp.toPx() * (1f - p)
                translationY = bounds.top - bounds.top.roundToInt() + 14.dp.toPx() * (1f - p)
                mochiBlurAlpha(p * p * (3f - 2f * p), blur())
            }
            .mochiBlur { blur() },
    ) {
        // 只录新增范围的墨迹，整段文字始终使用同一份 shaping 与换行结果。
        translate(-bounds.left, -bounds.top) {
            clipPath(path) { drawText(layout) }
        }
    }
}

private fun TextLayoutResult.streamingPath(range: IntRange): Path {
    val length = layoutInput.text.length
    return getPathForRange(range.first.coerceIn(0, length), (range.last + 1).coerceIn(0, length))
}

/** 只处理追加；重写或删除不会把已读文字整段重播，也不拆开代理对和组合字符。 */
internal fun streamingAppendRange(previous: String, current: String): IntRange? {
    if (current.length <= previous.length || !current.startsWith(previous)) return null
    val characters = BreakIterator.getCharacterInstance(Locale.ROOT).apply { setText(current) }
    val candidate = maxOf(previous.length, current.length - MaxAnimatedCharacters)
    val start = if (characters.isBoundary(candidate)) candidate else characters.preceding(candidate)
    return start until current.length
}
