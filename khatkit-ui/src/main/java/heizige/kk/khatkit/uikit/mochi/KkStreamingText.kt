package heizige.kk.khatkit.uikit.mochi

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ui.feice.mochi.anim.MochiSprings
import ui.feice.mochi.effect.content.MochiFlyInText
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
    val laidOut = CompletableDeferred<Unit>()
    var job: Job? = null
    var finished by mutableStateOf(false)
}

private class StreamingTextLayout {
    var result by mutableStateOf<TextLayoutResult?>(null)
}

private class StreamingLayerGeometry {
    var layout by mutableStateOf<TextLayoutResult?>(null)
    var path by mutableStateOf(Path())
    var bounds by mutableStateOf(Rect.Zero)
}

/**
 * Keep the displayed baseline outside the selectable/streaming rendering branches.
 * Restored lazy items adopt their first snapshot without replaying it. Save only the keys,
 * so long replies do not duplicate message bodies in Android's saved-instance-state bundle.
 */
class StreamingTextHistory internal constructor(
    private val displayed: MutableMap<String, String> = mutableMapOf(),
    private val restoredKeys: MutableSet<String> = mutableSetOf(),
) {
    internal fun appendRange(key: String, text: String, animate: Boolean): IntRange? =
        if (animate && key !in restoredKeys) streamingAppendRange(displayed[key].orEmpty(), text) else null

    internal fun previous(key: String): String? = displayed[key]

    internal fun canStartFlyIn(key: String): Boolean = key !in restoredKeys && displayed[key].isNullOrEmpty()

    internal fun record(key: String, text: String) {
        displayed[key] = text
        restoredKeys.remove(key)
    }

    companion object {
        internal val StateSaver = Saver<StreamingTextHistory, ArrayList<String>>(
            save = { ArrayList(it.displayed.keys + it.restoredKeys) },
            restore = { StreamingTextHistory(restoredKeys = it.toMutableSet()) },
        )
    }
}

@Composable
fun rememberStreamingTextHistory(vararg inputs: Any?): StreamingTextHistory =
    rememberSaveable(*inputs, saver = StreamingTextHistory.StateSaver) { StreamingTextHistory() }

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
    history: StreamingTextHistory = rememberStreamingTextHistory(),
    textKey: String = "",
) {
    var canUseMochiFlyIn by remember(history, textKey) {
        mutableStateOf(history.canStartFlyIn(textKey))
    }
    val effectsEnabled = LocalKkEffectsEnabled.current && !rememberKkReduceMotion()
    val plainText = text.spanStyles.isEmpty() &&
        text.paragraphStyles.isEmpty() &&
        (text.isEmpty() || text.getLinkAnnotations(0, text.length).isEmpty()) &&
        text.text.none { it in "*_~`[]#>" }

    if (text.isEmpty() || !animateNewText || !effectsEnabled || !canUseMochiFlyIn || !plainText) {
        if (text.isNotEmpty() && canUseMochiFlyIn) {
            SideEffect { canUseMochiFlyIn = false }
        }
        KkStreamingTextFallback(text, style, color, animateNewText, modifier, history, textKey)
        return
    }

    // MochiFlyInText is intentionally a single visual line. Use it only while the full
    // streamed snapshot fits; wrapped Markdown, links and restored history keep the rich renderer.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier) {
        val boundedWidth = maxWidth != Dp.Infinity
        val maxWidthPx = if (boundedWidth) with(density) { maxWidth.roundToPx() } else 0
        val fitsOneLine = boundedWidth && maxWidthPx > 0 && remember(text, style, color, maxWidthPx) {
            val result = measurer.measure(
                text = text,
                style = style.copy(color = color),
                constraints = Constraints(maxWidth = maxWidthPx),
                maxLines = 1,
                softWrap = false,
            )
            result.lineCount == 1 && !result.hasVisualOverflow
        }
        if (fitsOneLine) {
            SideEffect { history.record(textKey, text.text) }
            MochiFlyInText(text = text.text, color = color, style = style)
        } else {
            SideEffect { canUseMochiFlyIn = false }
            KkStreamingTextFallback(text, style, color, animateNewText, Modifier, history, textKey)
        }
    }
}

@Composable
private fun KkStreamingTextFallback(
    text: AnnotatedString,
    style: TextStyle,
    color: Color,
    animateNewText: Boolean,
    modifier: Modifier,
    history: StreamingTextHistory,
    textKey: String,
) {
    val effectsEnabled = LocalKkEffectsEnabled.current && !rememberKkReduceMotion()
    val scope = rememberCoroutineScope()
    val batches = remember(history, textKey) { mutableStateListOf<StreamingBatch>() }
    val textLayout = remember { StreamingTextLayout() }
    DisposableEffect(history, textKey) {
        onDispose { batches.toList().forEach { it.job?.cancel() } }
    }
    // Compute the pending range in this composition, before Text can draw the new snapshot.
    // LaunchedEffect alone is too late: it allows one sharp frame before hiding the new glyphs.
    val pending = remember(text.text, animateNewText, effectsEnabled, history, textKey) {
        history.appendRange(textKey, text.text, animateNewText && effectsEnabled)?.let(::StreamingBatch)
    }
    val replaced = remember(text.text, history, textKey) {
        history.previous(textKey)?.let { !text.text.startsWith(it) } == true
    }
    val visibleBatches = if (effectsEnabled && !replaced) {
        (batches.filter { batch ->
            pending == null || batch === pending || batch.range.last < pending.range.first
        } + listOfNotNull(pending)).distinct().filterNot { it.finished }.takeLast(MaxStreamingBatches)
    } else {
        emptyList()
    }
    SideEffect { history.record(textKey, text.text) }

    LaunchedEffect(pending, effectsEnabled, replaced) {
        if (!effectsEnabled || replaced) {
            batches.toList().forEach { it.job?.cancel() }
            batches.clear()
        }
        val batch = pending ?: return@LaunchedEffect
        if (!effectsEnabled || batch.finished) return@LaunchedEffect

        // 组合字符可能把上一批的最后一个字形纳入本批，避免同一个字形叠画两次。
        batches.filter { it.range.last >= batch.range.first }.forEach {
            it.job?.cancel()
            batches.remove(it)
        }
        // 高频流式输入时仍限制同时存在的图层；更早的字直接落定，正文始终完整。
        while (batches.size >= MaxStreamingBatches) {
            batches.removeAt(0).job?.cancel()
        }
        batches.add(batch)
        batch.job = scope.launch {
            try {
                // Allow the matching text layout and blur layer to be installed at progress 0.
                batch.laidOut.await()
                withFrameNanos { }
                withFrameNanos { }
                batch.progress.animateTo(
                    1f,
                    MochiSprings.smooth(KkMotionSpecs.StreamingTextDurationMs, visibilityThreshold = 0.001f),
                )
            } finally {
                batch.finished = true
                batches.remove(batch)
            }
        }
    }

    // Measure Text first, then each small blur layer against that same layout result.
    // Feeding onTextLayout through composition state would put the layers a frame behind
    // every token and can starve them entirely when the stream updates each frame.
    Layout(
        modifier = modifier,
        content = {
            Text(
                text = text,
                style = style,
                color = color,
                overflow = TextOverflow.Visible,
                onTextLayout = { textLayout.result = it },
                modifier = Modifier.drawWithContent {
                    val layout = textLayout.result
                    if (visibleBatches.isEmpty()) {
                        drawContent()
                    } else if (layout?.layoutInput?.text?.text == text.text) {
                        val hidden = Path()
                        visibleBatches.forEach { batch ->
                            hidden.addPath(layout.streamingPath(batch.range))
                        }
                        clipPath(hidden, ClipOp.Difference) { this@drawWithContent.drawContent() }
                    }
                },
            )
            visibleBatches.forEach { batch ->
                key(batch) { StreamingTextLayer(textLayout, text, batch) }
            }
        },
    ) { measurables, constraints ->
        val body = measurables.first().measure(constraints)
        val layers = measurables.drop(1).map {
            it.measure(constraints.copy(minWidth = 0, minHeight = 0))
        }
        layout(body.width, body.height) {
            body.place(0, 0)
            layers.forEach { it.place(0, 0) }
        }
    }
}

@Composable
private fun StreamingTextLayer(textLayout: StreamingTextLayout, text: AnnotatedString, batch: StreamingBatch) {
    // A fresh geometry holder invalidates this layer's measure/draw when the text changes.
    // The result itself is filled during measurement, after the base Text has been measured.
    val geometry = remember(textLayout, text, batch) { StreamingLayerGeometry() }
    fun blur() = 6.dp * sqrt(1f - batch.progress.value.coerceIn(0f, 1f))

    Canvas(
        Modifier
            .layout { measurable, _ ->
                val result = textLayout.result?.takeIf { it.layoutInput.text.text == text.text }
                val path = result?.streamingPath(batch.range) ?: Path()
                val bounds = path.getBounds()
                geometry.layout = result
                geometry.path = path
                geometry.bounds = bounds
                val layer = measurable.measure(
                    Constraints.fixed(
                        ceil(bounds.width).toInt().coerceAtLeast(0),
                        ceil(bounds.height).toInt().coerceAtLeast(0),
                    ),
                )
                if (result != null) batch.laidOut.complete(Unit)
                layout(layer.width, layer.height) {
                    layer.place(bounds.left.roundToInt(), bounds.top.roundToInt())
                }
            }
            .graphicsLayer {
                val bounds = geometry.bounds
                val p = batch.progress.value.coerceIn(0f, 1f)
                translationX = bounds.left - bounds.left.roundToInt() + 6.dp.toPx() * (1f - p)
                translationY = bounds.top - bounds.top.roundToInt() + 14.dp.toPx() * (1f - p)
                mochiBlurAlpha(p * p * (3f - 2f * p), blur())
            }
            .mochiBlur { blur() },
    ) {
        // 只录新增范围的墨迹，整段文字始终使用同一份 shaping 与换行结果。
        val layout = geometry.layout ?: return@Canvas
        val bounds = geometry.bounds
        translate(-bounds.left, -bounds.top) {
            clipPath(geometry.path) { drawText(layout) }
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
