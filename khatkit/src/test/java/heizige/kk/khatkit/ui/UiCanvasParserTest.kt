package heizige.kk.khatkit.ui

import org.junit.Assert.*
import org.junit.Test

class UiCanvasParserTest {
    private fun node(props: Map<String, Any?>, children: List<Any?> = emptyList()) =
        mapOf("__ui" to "Canvas", "props" to props, "children" to children)
    private fun parse(commands: Any? = emptyList<Any?>(), props: Map<String, Any?> = emptyMap()) =
        UiNodeParser.parse(node(props + ("commands" to commands)))
    private fun command(op: String, vararg pairs: Pair<String, Any?>) = mapOf("op" to op, *pairs)
    private val line get() = command("line", "x1" to 0, "y1" to 1, "x2" to 100, "y2" to 99)
    private val move get() = command("moveTo", "x" to 0, "y" to 0)
    private fun path(segments: List<Any?>) = command("path", "segments" to segments)

    private fun rejects(where: String, body: () -> Unit) {
        try { body(); fail("Expected rejection: $where") }
        catch (error: UiNodeException) { assertTrue(error.message, error.message!!.contains(where)) }
    }

    @Test fun defaultsAndLuaEmptyArrayProduceAnEmptyDrawingWithoutFormFields() {
        val tree = parse()
        val canvas = requireNotNull(tree.canvas)
        assertTrue("Canvas" in UiNodeParser.components)
        assertEquals(100f, canvas.viewBoxWidth)
        assertEquals(100f, canvas.viewBoxHeight)
        assertEquals(200f, canvas.height)
        assertNull(canvas.contentDescription)
        assertNull(canvas.backgroundColor)
        assertTrue(canvas.commands.isEmpty())
        assertTrue(tree.initialValues().isEmpty())
        assertTrue(parse(emptyMap<String, Any?>()).canvas!!.commands.isEmpty())
    }

    @Test fun parsesEveryCommandAndPathSegmentWithCustomAndThemeColors() {
        val segments = listOf(move, command("lineTo", "x" to 5, "y" to 6),
            command("quadraticTo", "x1" to 7, "y1" to 8, "x" to 9, "y" to 10),
            command("cubicTo", "x1" to 11, "y1" to 12, "x2" to 13, "y2" to 14, "x" to 15, "y" to 16),
            command("close"))
        val canvas = parse(listOf(line,
            command("rect", "x" to -10, "y" to 2, "width" to 30, "height" to 40, "color" to "#80FF0000", "style" to "stroke"),
            command("circle", "cx" to 50, "cy" to 60, "radius" to 20, "color" to "primary"),
            path(segments), command("text", "x" to 1, "y" to 2, "text" to "Chart", "fontSize" to 10)),
            mapOf("viewBoxWidth" to 200, "viewBoxHeight" to 120, "height" to 240,
                "contentDescription" to "Custom chart", "backgroundColor" to "surface_container")).canvas!!
        assertEquals(5, canvas.commands.size)
        assertEquals(200f, canvas.viewBoxWidth)
        assertEquals("Custom chart", canvas.contentDescription)
        assertEquals("surface_container", canvas.backgroundColor)
        assertEquals("on_surface", canvas.commands[0].color)
        assertEquals(1f, (canvas.commands[0] as UiDrawCommand.Line).strokeWidth)
        assertEquals(UiCanvasStyle.STROKE, (canvas.commands[1] as UiDrawCommand.Rect).style)
        assertEquals(UiCanvasStyle.FILL, (canvas.commands[2] as UiDrawCommand.Circle).style)
        assertEquals(listOf(UiPathSegment.MoveTo(0f, 0f), UiPathSegment.LineTo(5f, 6f),
            UiPathSegment.QuadraticTo(7f, 8f, 9f, 10f), UiPathSegment.CubicTo(11f, 12f, 13f, 14f, 15f, 16f),
            UiPathSegment.Close), (canvas.commands[3] as UiDrawCommand.Path).segments)
        assertEquals(10f, (canvas.commands[4] as UiDrawCommand.Text).fontSize)
    }

    @Test fun requiresEveryOperandInsteadOfSilentlySubstitutingZero() {
        val examples = listOf(line,
            command("rect", "x" to 0, "y" to 0, "width" to 10, "height" to 10),
            command("circle", "cx" to 0, "cy" to 0, "radius" to 1),
            path(listOf(move)), command("text", "x" to 0, "y" to 0, "text" to "a"))
        for (example in examples) for (key in example.keys) {
            rejects("Canvas.commands[0].$key") { parse(listOf(example - key)) }
        }
        val segments = listOf(move, command("lineTo", "x" to 1, "y" to 2),
            command("quadraticTo", "x1" to 1, "y1" to 2, "x" to 3, "y" to 4),
            command("cubicTo", "x1" to 1, "y1" to 2, "x2" to 3, "y2" to 4, "x" to 5, "y" to 6))
        for (segment in segments) for (key in segment.keys) {
            rejects("segments[1].$key") { parse(listOf(path(listOf(move, segment - key)))) }
        }
        rejects("Canvas.commands") { UiNodeParser.parse(node(emptyMap())) }
    }

    @Test fun rejectsUnknownPropertiesAtEveryObjectLevelAndChildren() {
        rejects("Canvas.script") { parse(props = mapOf("script" to "alert(1)")) }
        rejects("Canvas.commands[0].script") { parse(listOf(line + ("script" to "alert(1)"))) }
        rejects("segments[0].radius") { parse(listOf(path(listOf(move + ("radius" to 1))))) }
        rejects("Canvas.commands[0].op") { parse(listOf(command("image", "src" to "https://example.com"))) }
        rejects("segments[1].op") { parse(listOf(path(listOf(move, command("arcTo"))))) }
        rejects("Canvas.children") { UiNodeParser.parse(node(mapOf("commands" to emptyList<Any?>()), listOf(node(emptyMap())))) }
        rejects("Canvas.commands[0].style") { parse(listOf(line + ("style" to "fill"))) }
        rejects("Canvas.commands[0].null") { parse(listOf(line + mapOf(null to 1))) }
    }

    @Test fun rejectsMalformedArraysObjectsAndNullOperands() {
        for (invalid in listOf(null, "line", 1, mapOf("op" to "line")))
            rejects("Canvas.commands") { parse(invalid) }
        for (invalid in listOf(null, "line", emptyList<Any?>(), 1))
            rejects("Canvas.commands[0]") { parse(listOf(invalid)) }
        for (invalid in listOf(null, "M0,0", 1, mapOf("op" to "moveTo")))
            rejects("segments") { parse(listOf(command("path", "segments" to invalid))) }
        for (invalid in listOf(null, "moveTo", 1, emptyList<Any?>()))
            rejects("segments[1]") { parse(listOf(path(listOf(move, invalid)))) }
        rejects("x1") { parse(listOf(line + ("x1" to null))) }
        rejects("x1") { parse(listOf(line + ("x1" to "0"))) }
        rejects("text") { parse(listOf(command("text", "x" to 0, "y" to 0, "text" to 4))) }
    }

    @Test fun rejectsNonFiniteAndOverflowingCoordinatesBeforeFloatConversion() {
        for (invalid in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.MAX_VALUE,
            -Double.MAX_VALUE, Long.MAX_VALUE, 10_000.01, -10_000.01)) {
            rejects("x1") { parse(listOf(line + ("x1" to invalid))) }
            rejects("segments[0].x") { parse(listOf(path(listOf(move + ("x" to invalid))))) }
        }
        parse(listOf(line + mapOf("x1" to -10_000, "x2" to 10_000)))
        for (key in listOf("width", "height")) for (invalid in listOf(-0.1, 10_001, Double.NaN)) {
            rejects(key) { parse(listOf(command("rect", "x" to 0, "y" to 0, "width" to 0, "height" to 0) + (key to invalid))) }
        }
        rejects("radius") { parse(listOf(command("circle", "cx" to 0, "cy" to 0, "radius" to -1))) }
    }

    @Test fun enforcesViewportAndHeightBoundsIncludingExactEndpoints() {
        for (key in listOf("viewBoxWidth", "viewBoxHeight", "height")) {
            val max = if (key == "height") 420 else 10_000
            parse(props = mapOf(key to 1))
            parse(props = mapOf(key to max))
            for (invalid in listOf(0, -1, max + 1, Double.MAX_VALUE, Double.NaN, null))
                rejects("Canvas.$key") { parse(props = mapOf(key to invalid)) }
        }
    }

    @Test fun preservesExistingHexAndThemeColorSemantics() {
        for (color in UiColors.roles + setOf("#123ABC", "#00123456", "#ffabcdef")) {
            assertEquals(color, parse(listOf(line + ("color" to color)), mapOf("backgroundColor" to color)).canvas!!.commands[0].color)
        }
        for (invalid in listOf(null, "#fff", "#GG0000", "red", "on_surfce", "url(javascript:bad)")) {
            rejects("color") { parse(listOf(line + ("color" to invalid))) }
            rejects("backgroundColor") { parse(props = mapOf("backgroundColor" to invalid)) }
        }
    }

    @Test fun boundsStrokeFontSizeAndRejectsInvalidPaintModes() {
        for (width in listOf(0.1, 100)) parse(listOf(line + ("strokeWidth" to width)))
        for (invalid in listOf(null, 0, -1, 0.09, 101, Double.NaN, Double.MAX_VALUE))
            rejects("strokeWidth") { parse(listOf(line + ("strokeWidth" to invalid))) }
        val rect = command("rect", "x" to 0, "y" to 0, "width" to 1, "height" to 1)
        for (invalid in listOf(null, true, "both", "none"))
            rejects("style") { parse(listOf(rect + ("style" to invalid))) }
        val text = command("text", "x" to 0, "y" to 0, "text" to "Text")
        assertEquals(12f, (parse(listOf(text)).canvas!!.commands[0] as UiDrawCommand.Text).fontSize)
        for (fontSize in listOf(1, 100)) parse(listOf(text + ("fontSize" to fontSize)))
        for (invalid in listOf(null, 0, 101, Double.NaN, Double.MAX_VALUE))
            rejects("fontSize") { parse(listOf(text + ("fontSize" to invalid))) }
    }

    @Test fun boundsCommandsAndPerPathAndAggregateSegmentCounts() {
        parse(List(256) { line })
        rejects("256 commands") { parse(List(257) { line }) }
        val maxPath = path(List(256) { move })
        parse(listOf(maxPath))
        rejects("1..256 segments") { parse(listOf(path(List(257) { move }))) }
        rejects("1..256 segments") { parse(listOf(path(emptyList()))) }
        parse(List(8) { maxPath })
        rejects("2048 total path segments") { parse(List(9) { maxPath }) }
    }

    @Test fun pathsMustBeginWithMoveToAndCloseHasNoOperands() {
        rejects("must start with moveTo") { parse(listOf(path(listOf(command("lineTo", "x" to 0, "y" to 0))))) }
        rejects("must start with moveTo") { parse(listOf(path(listOf(command("close"))))) }
        rejects("segments[1].x") { parse(listOf(path(listOf(move, command("close", "x" to 0))))) }
        parse(listOf(path(listOf(move, command("close"), move, command("lineTo", "x" to 2, "y" to 3)))))
    }

    @Test fun boundsTextAndAccessibilityDescriptionLengths() {
        val text = command("text", "x" to 0, "y" to 0, "text" to "x".repeat(512))
        parse(listOf(text), mapOf("contentDescription" to "d".repeat(1024)))
        rejects("512 characters") { parse(listOf(text + ("text" to "x".repeat(513)))) }
        rejects("1024 characters") { parse(props = mapOf("contentDescription" to "d".repeat(1025))) }
    }

    @Test fun validatedDrawingDoesNotAliasMutableBridgeCommandsOrSegments() {
        val mutableMove = move.toMutableMap()
        val segments = mutableListOf<Any?>(mutableMove)
        val mutablePath = path(segments).toMutableMap()
        val commands = mutableListOf<Any?>(mutablePath)
        val canvas = parse(commands).canvas!!
        mutableMove["x"] = Double.NaN
        segments.clear()
        mutablePath["color"] = "invalid"
        commands.clear()
        val result = canvas.commands.single() as UiDrawCommand.Path
        assertEquals("on_surface", result.color)
        assertEquals(listOf(UiPathSegment.MoveTo(0f, 0f)), result.segments)
    }
}
