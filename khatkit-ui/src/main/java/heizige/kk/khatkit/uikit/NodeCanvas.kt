package heizige.kk.khatkit.uikit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heizige.kk.khatkit.ui.UiCanvas
import heizige.kk.khatkit.ui.UiCanvasStyle
import heizige.kk.khatkit.ui.UiDrawCommand
import heizige.kk.khatkit.ui.UiPathSegment

/** Native data-only drawing surface. The view box fits uniformly, centered inside the viewport. */
@Composable
internal fun NodeCanvas(canvas: UiCanvas, modifier: Modifier = Modifier) {
    val colors = canvas.commands.map { nodeColor(it.color) ?: Color.Unspecified }
    val background = canvas.backgroundColor?.let { nodeColor(it) }
    val paths = remember(canvas.commands) {
        canvas.commands.map { command -> (command as? UiDrawCommand.Path)?.let { canvasPath(it.segments) } }
    }
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val density = LocalDensity.current
    val textStyle = StyleResolvers.current().textStyle("body")
    val textLayouts = remember(canvas, measurer, density, textStyle) {
        canvas.commands.map { command ->
            (command as? UiDrawCommand.Text)?.let {
                measurer.measure(
                    text = AnnotatedString(it.text),
                    // Text is measured in logical pixels before the uniform canvas transform.
                    style = textStyle.copy(fontSize = (it.fontSize / density.density).sp, lineHeight = TextUnit.Unspecified),
                    softWrap = false,
                    // Bound the text layout even for a long line or extreme system font scale.
                    constraints = Constraints(maxWidth = 20_000, maxHeight = 20_000),
                )
            }
        }
    }
    val description = canvas.contentDescription
    Canvas(
        modifier = Modifier
            .heightIn(min = 1.dp, max = 420.dp)
            .then(modifier)
            .fillMaxWidth()
            .height(canvas.height.dp)
            .clipToBounds()
            .semantics { if (description != null) contentDescription = description },
    ) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        background?.let { drawRect(it) }
        val factor = minOf(size.width / canvas.viewBoxWidth, size.height / canvas.viewBoxHeight)
        withTransform({
            translate((size.width - canvas.viewBoxWidth * factor) / 2f, (size.height - canvas.viewBoxHeight * factor) / 2f)
            scale(factor, factor, pivot = Offset.Zero)
        }) {
            clipRect(0f, 0f, canvas.viewBoxWidth, canvas.viewBoxHeight) {
                canvas.commands.forEachIndexed { index, command ->
                    val color = colors[index]
                    when (command) {
                        is UiDrawCommand.Line -> drawLine(color, Offset(command.x1, command.y1),
                            Offset(command.x2, command.y2), strokeWidth = command.strokeWidth)
                        is UiDrawCommand.Rect -> drawRect(color, Offset(command.x, command.y),
                            Size(command.width, command.height), style = command.style.drawStyle(command.strokeWidth))
                        is UiDrawCommand.Circle -> drawCircle(color, command.radius, Offset(command.cx, command.cy),
                            style = command.style.drawStyle(command.strokeWidth))
                        is UiDrawCommand.Path -> drawPath(checkNotNull(paths[index]), color,
                            style = command.style.drawStyle(command.strokeWidth))
                        is UiDrawCommand.Text -> drawText(checkNotNull(textLayouts[index]),
                            color = color, topLeft = Offset(command.x, command.y))
                    }
                }
            }
        }
    }
}

private fun UiCanvasStyle.drawStyle(width: Float): DrawStyle =
    if (this == UiCanvasStyle.STROKE) Stroke(width) else Fill

private fun canvasPath(segments: List<UiPathSegment>): Path = Path().apply {
    segments.forEach { segment ->
        when (segment) {
            is UiPathSegment.MoveTo -> moveTo(segment.x, segment.y)
            is UiPathSegment.LineTo -> lineTo(segment.x, segment.y)
            is UiPathSegment.QuadraticTo -> quadraticTo(segment.x1, segment.y1, segment.x, segment.y)
            is UiPathSegment.CubicTo -> cubicTo(segment.x1, segment.y1, segment.x2, segment.y2, segment.x, segment.y)
            UiPathSegment.Close -> close()
        }
    }
}
