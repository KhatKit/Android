package heizige.kk.khatkit.app.core.ui.guards

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Prevent cross-module UI migrations from silently regressing in a secondary surface. */
class MochiDesignSourceGuardTest {
    private val sources: List<Pair<File, String>> by lazy {
        val project = File("..").canonicalFile
        listOf("app", "khatkit-ui", "mediapicker", "search").flatMap { module ->
            val main = File(project, "$module/src/main")
            check(main.isDirectory) { "Missing module source directory: $main" }
            main.walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .map { it to codeOnly(it.readText()) }
                .toList()
        }
    }

    @Test
    fun roundedSurfacesAndSpringsComeFromMochi() {
        val forbidden = Regex("""\b(?:RoundedCornerShape|drawRoundRect|spring)\s*(?:<[^>]+>)?\s*\(""")
        val failures = sources.flatMap { (file, code) ->
            forbidden.findAll(code).map { "${file.name}:${lineAt(code, it.range.first)} ${it.value}" }.toList()
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun customScrollersSpecifyMochiInertia() {
        val calls = Regex("""(?:\.verticalScroll|\.horizontalScroll|\bLazyColumn|\bLazyRow|\bLazyVerticalGrid|\bLazyHorizontalGrid)\s*\(""")
        val failures = sources.flatMap { (file, code) ->
            calls.findAll(code).mapNotNull { match ->
                val open = code.indexOf('(', match.range.first)
                val close = matchingParen(code, open)
                val arguments = code.substring(open + 1, close)
                if (Regex("""\bflingBehavior\s*=\s*MochiScrollDefaults\.flingBehavior\s*\(""").containsMatchIn(arguments)) {
                    null
                } else {
                    "${file.name}:${lineAt(code, match.range.first)} ${match.value}"
                }
            }.toList()
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun ordinaryControlsDoNotUseTheMaterialImplementation() {
        val controls = "Button|TextButton|OutlinedButton|RadioButton|SegmentedButton|" +
            "ExtendedFloatingActionButton|FloatingActionButton|Checkbox|Switch|Slider|" +
            "IconButton|FilledIconButton|FilledTonalIconButton|FilterChip|AssistChip|" +
            "Card|OutlinedCard|Surface|Tab|SecondaryTabRow|SecondaryScrollableTabRow|ripple"
        val imports = Regex(
            """(?m)^import androidx\.compose\.material3\.($controls)(?: as (\w+))?\s*$"""
        )
        val directCalls = Regex("""\bandroidx\.compose\.material3\.(?:$controls)\s*\(""")
        val failures = sources.flatMap { (file, code) ->
            val qualified = directCalls.findAll(code).map { "${file.name}:${lineAt(code, it.range.first)} ${it.value}" }
            qualified.toList() + imports.findAll(code).flatMap { imported ->
                val name = imported.groupValues[2].ifEmpty { imported.groupValues[1] }
                Regex("""\b${Regex.escape(name)}\s*\(""").findAll(code).map {
                    "${file.name}:${lineAt(code, it.range.first)} ${imported.groupValues[1]}"
                }
            }.toList()
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun hapticsUseTheSharedMochiPolicy() {
        val forbidden = Regex("""\b(?:LocalHapticFeedback|performHapticFeedback)\b""")
        val failures = sources.flatMap { (file, code) ->
            forbidden.findAll(code).map { "${file.name}:${lineAt(code, it.range.first)} ${it.value}" }.toList()
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    private fun matchingParen(code: String, start: Int): Int {
        var depth = 1
        var index = start + 1
        while (index < code.length && depth > 0) {
            when (code[index]) {
                '(' -> depth++
                ')' -> depth--
            }
            index++
        }
        check(depth == 0) { "Unbalanced Kotlin call at $start" }
        return index - 1
    }

    private fun lineAt(code: String, index: Int) = code.take(index).count { it == '\n' } + 1

    /** Mask comments and strings without changing offsets, including nested Kotlin comments. */
    private fun codeOnly(source: String): String {
        val code = source.toCharArray()
        fun blank(start: Int, end: Int) {
            for (index in start until end.coerceAtMost(code.size)) {
                if (code[index] != '\n') code[index] = ' '
            }
        }
        var index = 0
        while (index < source.length) {
            val start = index
            when {
                source.startsWith("//", index) -> {
                    index = source.indexOf('\n', index).takeIf { it >= 0 } ?: source.length
                    blank(start, index)
                }
                source.startsWith("/*", index) -> {
                    index += 2
                    var depth = 1
                    while (index < source.length && depth > 0) {
                        when {
                            source.startsWith("/*", index) -> { depth++; index += 2 }
                            source.startsWith("*/", index) -> { depth--; index += 2 }
                            else -> index++
                        }
                    }
                    blank(start, index)
                }
                source.startsWith("\"\"\"", index) -> {
                    index = source.indexOf("\"\"\"", index + 3).takeIf { it >= 0 }?.plus(3)
                        ?: source.length
                    blank(start, index)
                }
                source[index] == '"' || source[index] == '\'' -> {
                    val quote = source[index++]
                    while (index < source.length) {
                        if (source[index] == '\\') {
                            index += 2
                        } else if (source[index++] == quote) {
                            break
                        }
                    }
                    blank(start, index)
                }
                else -> index++
            }
        }
        return code.concatToString()
    }
}
