package heizige.kk.khatkit.app.feature.workspace.helper

import com.google.re2j.Pattern
import heizige.kk.khatkit.app.feature.orca.data.flag
import heizige.kk.khatkit.app.feature.orca.data.str
import kotlinx.serialization.json.*

/** Compiled once, off the UI thread. Never pass downloaded expressions to java.util.regex. */
internal class TerminalProfile(raw: String) {
    private val spec = Json.parseToJsonElement(raw.also { require(it.length <= 16384) }).jsonObject
    private fun rule(key: String, groups: Int = 0) = spec.str(key)?.let { expression ->
        require(expression.length <= 1024)
        Pattern.compile(expression).also { require(it.matcher("").groupCount() >= groups) }
    }
    val markers = requireNotNull(spec.str("markers")).also { require(it.isNotBlank() && it.length <= 12) }
    val rail = spec.flag("rail")
    val requireMode = spec.flag("requireMode")
    val editor = rule("editor", 2)
    val model = rule("model", 1)
    val mode = rule("mode", 1)
    val status = rule("status")
    val overlay = rule("overlay")
    val modelInBody = spec.flag("modelInBody")
    val modelSuffix = spec.str("modelSuffix").orEmpty()
    val modes = spec["modes"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content }
    val blockedMode = spec.str("blockedMode")
    val replyPrefix = spec.str("replyPrefix")
    val hideUntilAnswer = spec.flag("hideUntilAnswer")
}

internal fun Pattern.capture(text: String, last: Boolean = false): String? {
    val match = matcher(text)
    var result: String? = null
    while (match.find()) {
        result = match.group(1)
        if (!last) break
    }
    return result
}
