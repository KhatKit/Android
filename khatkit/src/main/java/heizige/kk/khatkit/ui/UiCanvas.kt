package heizige.kk.khatkit.ui

/** Validated, data-only drawing instructions; all geometry uses view-box units. */
data class UiCanvas(
    val viewBoxWidth: Float,
    val viewBoxHeight: Float,
    val height: Float,
    val contentDescription: String?,
    val backgroundColor: String?,
    val commands: List<UiDrawCommand>,
)

enum class UiCanvasStyle { FILL, STROKE }

sealed interface UiDrawCommand {
    val color: String

    data class Line(val x1: Float, val y1: Float, val x2: Float, val y2: Float,
        override val color: String, val strokeWidth: Float) : UiDrawCommand
    data class Rect(val x: Float, val y: Float, val width: Float, val height: Float,
        override val color: String, val style: UiCanvasStyle, val strokeWidth: Float) : UiDrawCommand
    data class Circle(val cx: Float, val cy: Float, val radius: Float,
        override val color: String, val style: UiCanvasStyle, val strokeWidth: Float) : UiDrawCommand
    data class Path(val segments: List<UiPathSegment>, override val color: String,
        val style: UiCanvasStyle, val strokeWidth: Float) : UiDrawCommand
    /** x/y locate the top-left of the text; fontSize is logical, with system font scaling. */
    data class Text(val x: Float, val y: Float, val text: String, val fontSize: Float,
        override val color: String) : UiDrawCommand
}

sealed interface UiPathSegment {
    data class MoveTo(val x: Float, val y: Float) : UiPathSegment
    data class LineTo(val x: Float, val y: Float) : UiPathSegment
    data class QuadraticTo(val x1: Float, val y1: Float, val x: Float, val y: Float) : UiPathSegment
    data class CubicTo(val x1: Float, val y1: Float, val x2: Float, val y2: Float,
        val x: Float, val y: Float) : UiPathSegment
    data object Close : UiPathSegment
}

/** Reject malformed operands before dispatch and snapshot nested commands away from bridge maps. */
object UiCanvasParser {
    const val MAX_COMMANDS = 256
    const val MAX_PATH_SEGMENTS = 256
    const val MAX_TOTAL_PATH_SEGMENTS = 2048
    const val MAX_TEXT_LENGTH = 512
    const val MAX_DESCRIPTION_LENGTH = 1024
    const val MAX_COORDINATE = 10_000.0

    private val paintKeys = setOf("color", "style", "strokeWidth")
    private val commandKeys = mapOf(
        "line" to setOf("op", "x1", "y1", "x2", "y2", "color", "strokeWidth"),
        "rect" to setOf("op", "x", "y", "width", "height") + paintKeys,
        "circle" to setOf("op", "cx", "cy", "radius") + paintKeys,
        "path" to setOf("op", "segments") + paintKeys,
        "text" to setOf("op", "x", "y", "text", "fontSize", "color"),
    )
    private val segmentKeys = mapOf(
        "moveTo" to setOf("op", "x", "y"),
        "lineTo" to setOf("op", "x", "y"),
        "quadraticTo" to setOf("op", "x1", "y1", "x", "y"),
        "cubicTo" to setOf("op", "x1", "y1", "x2", "y2", "x", "y"),
        "close" to setOf("op"),
    )

    /** Top-level property names/types and children are checked by UiNodeParser. */
    fun parse(props: Map<String, Any?>): UiCanvas {
        fun size(key: String, default: Float, max: Double) =
            optionalNumber(props, key, "Canvas", default, 1.0, max)
        val rawCommands = array(props["commands"], "Canvas.commands")
        if (rawCommands.size > MAX_COMMANDS) fail("Canvas.commands", "at most $MAX_COMMANDS commands")
        var totalSegments = 0
        val commands = rawCommands.mapIndexed { index, value ->
            val where = "Canvas.commands[$index]"
            val raw = value as? Map<*, *> ?: fail(where, "expected command object")
            val op = raw["op"] as? String ?: fail("$where.op", "required operation")
            keys(raw, commandKeys[op] ?: fail("$where.op", "unknown operation $op"), where)
            fun coordinate(key: String) = number(raw[key], "$where.$key", -MAX_COORDINATE, MAX_COORDINATE)
            fun dimension(key: String) = number(raw[key], "$where.$key", 0.0, MAX_COORDINATE)
            fun stroke() = optionalNumber(raw, "strokeWidth", where, 1f, 0.1, 100.0)
            val color = if ("color" in raw) color(raw["color"], "$where.color") else "on_surface"
            when (op) {
                "line" -> UiDrawCommand.Line(coordinate("x1"), coordinate("y1"),
                    coordinate("x2"), coordinate("y2"), color, stroke())
                "rect" -> UiDrawCommand.Rect(coordinate("x"), coordinate("y"),
                    dimension("width"), dimension("height"), color, style(raw, where), stroke())
                "circle" -> UiDrawCommand.Circle(coordinate("cx"), coordinate("cy"),
                    dimension("radius"), color, style(raw, where), stroke())
                "path" -> {
                    val segments = array(raw["segments"], "$where.segments")
                    if (segments.size !in 1..MAX_PATH_SEGMENTS)
                        fail("$where.segments", "expected 1..$MAX_PATH_SEGMENTS segments")
                    totalSegments += segments.size
                    if (totalSegments > MAX_TOTAL_PATH_SEGMENTS)
                        fail("Canvas.commands", "at most $MAX_TOTAL_PATH_SEGMENTS total path segments")
                    val parsed = segments.mapIndexed { i, value -> segment(value, "$where.segments[$i]") }
                    if (parsed.first() !is UiPathSegment.MoveTo)
                        fail("$where.segments[0].op", "path must start with moveTo")
                    UiDrawCommand.Path(parsed, color, style(raw, where), stroke())
                }
                "text" -> UiDrawCommand.Text(coordinate("x"), coordinate("y"),
                    text(raw["text"], "$where.text", MAX_TEXT_LENGTH),
                    optionalNumber(raw, "fontSize", where, 12f, 1.0, 100.0), color)
                else -> fail("$where.op", "unknown operation")
            }
        }
        return UiCanvas(
            viewBoxWidth = size("viewBoxWidth", 100f, MAX_COORDINATE),
            viewBoxHeight = size("viewBoxHeight", 100f, MAX_COORDINATE),
            height = size("height", 200f, 420.0),
            contentDescription = if ("contentDescription" in props)
                text(props["contentDescription"], "Canvas.contentDescription", MAX_DESCRIPTION_LENGTH) else null,
            backgroundColor = if ("backgroundColor" in props) color(props["backgroundColor"], "Canvas.backgroundColor") else null,
            commands = commands,
        )
    }

    private fun segment(value: Any?, where: String): UiPathSegment {
        val raw = value as? Map<*, *> ?: fail(where, "expected segment object")
        val op = raw["op"] as? String ?: fail("$where.op", "required operation")
        keys(raw, segmentKeys[op] ?: fail("$where.op", "unknown operation $op"), where)
        fun n(key: String) = number(raw[key], "$where.$key", -MAX_COORDINATE, MAX_COORDINATE)
        return when (op) {
            "moveTo" -> UiPathSegment.MoveTo(n("x"), n("y"))
            "lineTo" -> UiPathSegment.LineTo(n("x"), n("y"))
            "quadraticTo" -> UiPathSegment.QuadraticTo(n("x1"), n("y1"), n("x"), n("y"))
            "cubicTo" -> UiPathSegment.CubicTo(n("x1"), n("y1"), n("x2"), n("y2"), n("x"), n("y"))
            "close" -> UiPathSegment.Close
            else -> fail("$where.op", "unknown operation")
        }
    }

    private fun keys(raw: Map<*, *>, allowed: Set<String>, where: String) {
        raw.keys.forEach { if (it !in allowed) fail("$where.$it", "unknown property") }
    }

    // The Lua encoder uses {} for an empty array, matching the rest of the node DSL.
    private fun array(raw: Any?, where: String): List<*> = when {
        raw is List<*> -> raw
        raw is Map<*, *> && raw.isEmpty() -> emptyList<Any?>()
        else -> fail(where, "expected array")
    }

    private fun optionalNumber(raw: Map<*, *>, key: String, where: String, default: Float, min: Double, max: Double): Float =
        if (key in raw) number(raw[key], "$where.$key", min, max) else default

    private fun number(raw: Any?, where: String, min: Double, max: Double): Float {
        val value = (raw as? Number)?.toDouble() ?: fail(where, "required number")
        if (!value.isFinite() || value !in min..max) fail(where, "expected finite number in $min..$max")
        return value.toFloat()
    }

    private fun text(raw: Any?, where: String, max: Int): String {
        val value = raw as? String ?: fail(where, "required string")
        if (value.length > max) fail(where, "at most $max characters")
        return value
    }

    private fun color(raw: Any?, where: String): String =
        (raw as? String)?.takeIf(UiColors::isValid) ?: fail(where, "expected theme color or #RRGGBB/#AARRGGBB")

    private fun style(raw: Map<*, *>, where: String): UiCanvasStyle = when {
        "style" !in raw || raw["style"] == "fill" -> UiCanvasStyle.FILL
        raw["style"] == "stroke" -> UiCanvasStyle.STROKE
        else -> fail("$where.style", "expected fill|stroke")
    }

    private fun fail(where: String, why: String): Nothing = throw UiNodeException("ui.$where: $why")
}
