package heizige.kk.khatkit.app.feature.chat.components.ai

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import heizige.kk.khatkit.uikit.mochi.KkMotionSpecs
import heizige.kk.khatkit.uikit.mochi.LocalKkEffectsEnabled
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import java.text.BreakIterator
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import ui.feice.mochi.anim.MochiSprings
import ui.feice.mochi.effect.content.MochiBlurRevealDefaults
import ui.feice.mochi.effect.content.mochiBlurReveal

private const val MaxTypingCharacters = 32
private const val TypingStaggerMillis = 28L

internal class TypingAnimation(val delayMillis: Long) {
    val progress = Animatable(0f)
    var finished by mutableStateOf(false)
}

internal data class TypingCharacter(val range: IntRange, val animation: TypingAnimation)

/** Only committed edits create new characters; selection and IME composition stay native. */
internal class ChatTypingTracker(initialText: String) {
    private var previous = initialText
    private var selection: TextRange? = null
    private var characters = emptyList<TypingCharacter>()

    fun update(text: String, composing: TextRange?, cursor: TextRange, enabled: Boolean): List<TypingCharacter> {
        val cursorMoved = selection != null && selection != cursor && text == previous
        selection = cursor
        if (!enabled) {
            previous = text
            characters = emptyList()
        } else if (composing != null) {
            // Keep the last committed baseline, including when a candidate replaces selected text.
            characters = emptyList()
        } else if (!cursor.collapsed) {
            previous = text
            characters = emptyList()
        } else if (text != previous) {
            val old = previous
            previous = text
            var start = 0
            while (start < old.length && start < text.length && old[start] == text[start]) start++
            var oldEnd = old.length
            var newEnd = text.length
            while (oldEnd > start && newEnd > start && old[oldEnd - 1] == text[newEnd - 1]) {
                oldEnd--
                newEnd--
            }
            val inserted = typingCharacterRanges(text, start, newEnd)
            val delta = newEnd - oldEnd
            val kept = characters.filterNot { it.animation.finished }.mapNotNull { character ->
                val range = when {
                    character.range.last < start -> character.range
                    character.range.first >= oldEnd ->
                        (character.range.first + delta)..(character.range.last + delta)
                    else -> return@mapNotNull null
                }
                // A newly added combining mark can absorb a preceding character.
                if (inserted.any { range.first <= it.last && it.first <= range.last }) null
                else character.copy(range = range)
            }
            characters = (kept + inserted.mapIndexed { index, range ->
                TypingCharacter(range, TypingAnimation(index * TypingStaggerMillis))
            }).takeLast(MaxTypingCharacters)
        } else if (cursorMoved) {
            characters = emptyList()
        }
        return characters.filterNot { it.animation.finished }
    }
}

/** Grapheme boundaries keep accents, surrogate pairs and joined emoji together. Large pastes settle immediately. */
internal fun typingCharacterRanges(text: String, start: Int, end: Int): List<IntRange> {
    if (start >= end) return emptyList()
    val iterator = BreakIterator.getCharacterInstance(Locale.ROOT).apply { setText(text) }
    var from = if (iterator.isBoundary(start)) start else iterator.preceding(start)
    val ranges = mutableListOf<IntRange>()
    while (from < end) {
        val to = iterator.following(from)
        if (to == BreakIterator.DONE) break
        if (text.substring(from, to).any { !it.isWhitespace() }) ranges += from until to
        if (ranges.size > MaxTypingCharacters) return emptyList()
        from = to
    }
    return ranges
}

internal class TypingTextLayout {
    var result: () -> TextLayoutResult? = { null }
    var viewportWidth: Int = 0
    var viewportHeight: Int = 0
}

internal class ChatInputTypingEffect(
    val layout: TypingTextLayout,
    val characters: List<TypingCharacter>,
    val text: String,
    val cursor: Int,
)

@Composable
internal fun rememberChatInputTypingEffect(state: TextFieldState, focused: Boolean, singleLine: Boolean): ChatInputTypingEffect {
    val reduceMotion = rememberKkReduceMotion()
    val enabled = focused && LocalKkEffectsEnabled.current && !reduceMotion
    val text = state.text.toString()
    val composing = state.composition
    val selection = state.selection
    val tracker = remember(state) { ChatTypingTracker(text) }
    val layout = remember(state) { TypingTextLayout() }
    val characters = remember(tracker, text, composing, selection, enabled) {
        tracker.update(text, composing, selection, enabled)
    }.filterNot { it.animation.finished }
    return ChatInputTypingEffect(layout, characters, if (singleLine) text.replace('\n', ' ') else text, selection.end)
}

/** Adapt Mochi's blur reveal to the editor's existing shaping, wrapping and scrolling. */
@Composable
internal fun ChatInputTypingContent(
    effect: ChatInputTypingEffect,
    scroll: ScrollState,
    singleLine: Boolean,
    color: Color,
    innerTextField: @Composable () -> Unit,
) {
    Layout(
        modifier = Modifier.drawWithContent {
            // The platter already has 8dp padding: allow the rise without exposing scrolled text.
            val rise = MochiBlurRevealDefaults.SlideOffset.toPx()
            clipRect(top = -rise, bottom = size.height + rise) { this@drawWithContent.drawContent() }
        },
        content = {
            Box(Modifier.drawWithContent {
                val result = effect.layout.result()
                if (effect.characters.isEmpty() || result?.layoutInput?.text?.text != effect.text) {
                    drawContent()
                } else {
                    val hidden = Path()
                    effect.characters.forEach { hidden.addPath(result.getPathForRange(it.range.first, it.range.last + 1)) }
                    // Keep the native blinking caret when its stroke overlaps the glyph mask.
                    val caret = result.getCursorRect(effect.cursor)
                    val caretPath = Path().apply {
                        addRect(Rect(caret.left - 2.dp.toPx(), caret.top, caret.right + 2.dp.toPx(), caret.bottom))
                    }
                    hidden.op(hidden, caretPath, PathOperation.Difference)
                    hidden.translate(Offset(
                        if (singleLine) {
                            if (layoutDirection == LayoutDirection.Rtl) {
                                size.width - result.size.width + scroll.value
                            } else -scroll.value.toFloat()
                        } else 0f,
                        if (singleLine) 0f else -scroll.value.toFloat(),
                    ))
                    clipPath(hidden, ClipOp.Difference) { this@drawWithContent.drawContent() }
                }
            }) { innerTextField() }
            effect.characters.forEach { character ->
                key(character.animation) { TypingCharacterLayer(effect, character, scroll, singleLine, color) }
            }
        },
    ) { measurables, constraints ->
        val field = measurables.first().measure(constraints)
        effect.layout.viewportWidth = field.width
        effect.layout.viewportHeight = field.height
        val layers = measurables.drop(1).map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        layout(field.width, field.height) {
            field.place(0, 0)
            layers.forEach { it.place(0, 0) }
        }
    }
}

private class TypingGeometry {
    var result: TextLayoutResult? = null
    var path = Path()
    var bounds = Rect.Zero
}

@Composable
private fun TypingCharacterLayer(
    effect: ChatInputTypingEffect,
    character: TypingCharacter,
    scroll: ScrollState,
    singleLine: Boolean,
    color: Color,
) {
    val animation = character.animation
    val geometry = remember(effect.text, character.range, effect.layout) { TypingGeometry() }
    LaunchedEffect(animation) {
        withFrameNanos { }
        delay(animation.delayMillis)
        animation.progress.animateTo(1f, MochiSprings.smooth(KkMotionSpecs.OpenDurationMs, visibilityThreshold = 0.001f))
        animation.finished = true
    }
    Canvas(
        Modifier
            .clearAndSetSemantics { }
            .layout { measurable, _ ->
                val result = effect.layout.result()?.takeIf { it.layoutInput.text.text == effect.text }
                geometry.result = result
                geometry.path = result?.getPathForRange(character.range.first, character.range.last + 1) ?: Path()
                geometry.bounds = geometry.path.getBounds()
                val bounds = geometry.bounds
                val layer = measurable.measure(Constraints.fixed(
                    ceil(bounds.width).toInt().coerceAtLeast(0),
                    ceil(bounds.height).toInt().coerceAtLeast(0),
                ))
                layout(layer.width, layer.height) {
                    layer.place(
                        bounds.left.roundToInt() + if (singleLine) {
                            if (layoutDirection == LayoutDirection.Rtl) {
                                effect.layout.viewportWidth - (result?.size?.width ?: 0) + scroll.value
                            } else -scroll.value
                        } else 0,
                        bounds.top.roundToInt() - if (singleLine) 0 else scroll.value,
                    )
                }
            }
            .graphicsLayer {
                translationX = geometry.bounds.left - geometry.bounds.left.roundToInt()
                translationY = geometry.bounds.top - geometry.bounds.top.roundToInt()
            }
            .mochiBlurReveal(
                visible = { animation.progress.value },
                blur = MochiBlurRevealDefaults.MaxBlur,
                rise = MochiBlurRevealDefaults.SlideOffset,
            ),
    ) {
        val result = geometry.result ?: return@Canvas
        val scrollX = if (singleLine) {
            if (layoutDirection == LayoutDirection.Rtl) {
                effect.layout.viewportWidth - result.size.width + scroll.value
            } else -scroll.value
        } else 0
        val scrollY = if (singleLine) 0 else -scroll.value
        translate(-geometry.bounds.left, -geometry.bounds.top) {
            // Clip the source before Mochi moves/blurs it; offscreen text stays hidden.
            // Read scrolling during drawing, after the native field has placed its caret.
            clipRect(
                left = -scrollX.toFloat(), top = -scrollY.toFloat(),
                right = (effect.layout.viewportWidth - scrollX).toFloat(),
                bottom = (effect.layout.viewportHeight - scrollY).toFloat(),
            ) {
                clipPath(geometry.path) { drawText(result, color = color) }
            }
        }
    }
}
