package heizige.kk.khatkit.app.feature.genui.data

import heizige.kk.khatkit.ui.UiColors
import heizige.kk.khatkit.ui.UiNode
import heizige.kk.khatkit.ui.UiNodeParser
import kotlinx.serialization.json.*

const val GENERATIVE_UI_TOOL_NAME = "render_generative_ui"
const val GENERATIVE_UI_MAX_BYTES = 131072

/** The persisted result contains only data. No script, URL handler or retained runtime. */
data class GenerativeUiSpec(
    val title: String,
    val root: UiNode,
    val actions: JsonObject,
    val backgroundColor: String? = null,
    val bindings: GenerativeUiBindings = GenerativeUiBindings.Empty,
) {
    fun output(): JsonObject = buildJsonObject {
        put("success", true)
        put("title", title)
        put("tree", root.toGenerativeJson())
        put("actions", actions)
        backgroundColor?.let { put("backgroundColor", it) }
        if (bindings.source.isNotEmpty()) put("bindings", bindings.source)
        put("runtime", "moonbit-wasm")
    }
}

/** Flattened MoonBit DSL -> the existing parser; it owns all kind/property/type rules. */
fun parseGenerativeUiSpec(raw: JsonElement): GenerativeUiSpec {
    require(raw.toString().toByteArray().size <= GENERATIVE_UI_MAX_BYTES) { "spec exceeds 128 KiB" }
    val spec = raw as? JsonObject ?: error("spec must be an object")
    require(spec.keys.all { it in setOf("title", "tree", "actions", "backgroundColor", "bindings", "success", "runtime") }) { "unknown spec property" }
    spec["success"]?.let {
        require((it as? JsonPrimitive)?.booleanOrNull == true) { "UI generation did not succeed" }
    }
    val title = spec["title"]?.let {
        require(it is JsonPrimitive && it.isString && it.content.length <= 200) { "invalid title" }
        it.content
    }.orEmpty()
    val backgroundColor = spec["backgroundColor"]?.let {
        require(it is JsonPrimitive && it.isString && UiColors.isValid(it.content)) { "invalid backgroundColor" }
        it.content
    }
    var count = 0
    fun node(rawNode: JsonElement, depth: Int): Map<String, Any?> {
        require(depth <= 32 && ++count <= 512) { "tree depth/count exceeds 32/512" }
        val obj = rawNode as? JsonObject ?: error("node must be an object")
        val internal = "__ui" in obj
        val kind = (obj[if (internal) "__ui" else "kind"] as? JsonPrimitive)
            ?.takeIf { it.isString }?.content ?: error("kind is required")
        val props = if (internal) {
            require(obj.keys.all { it in setOf("__ui", "props", "children") }) { "unknown node property" }
            obj["props"] as? JsonObject ?: error("props must be an object")
        } else JsonObject(obj.filterKeys { it !in setOf("kind", "children") })
        val children = obj["children"]?.let { it as? JsonArray ?: error("children must be an array") } ?: JsonArray(emptyList())
        return mapOf(
            "__ui" to kind,
            "props" to props.mapValues { it.value.toGenerativeValue() },
            "children" to children.map { node(it, depth + 1) },
        )
    }
    val root = UiNodeParser.parse(node(spec["tree"] ?: error("tree is required"), 1))
    require(root.walk().any { it.type !in setOf("Column", "Row", "Box", "Spacer", "Divider", "Group") }) { "empty UI" }
    val actions = spec["actions"]?.let { it as? JsonObject ?: error("actions must be an object") } ?: JsonObject(emptyMap())
    require(actions.size <= 128) { "too many actions" }
    actions.forEach { (id, rawAction) ->
        require(id.isNotBlank() && id.length <= 128) { "invalid action id" }
        val action = rawAction as? JsonObject ?: error("action must be an object")
        require(action.keys == setOf("message")) { "action only supports message" }
        val message = action["message"] as? JsonPrimitive
        require(message?.isString == true && message.content.isNotBlank() && message.content.length <= 4000) { "invalid action message" }
    }
    root.walk().forEach { n ->
        (n.props["action"] as? String)?.let {
            require(it.isNotBlank() && it.length <= 128) { "invalid action id" }
        }
        // Generated UI is not granted access to local files or arbitrary viewport dimensions.
        if (n.type == "Image") require((n.props["src"] as String).startsWith("https://")) { "images require https" }
        require(n.type !in setOf("FilePicker", "DirPicker")) { "file pickers are unavailable in chat" }
        require("color" !in n.props) { "use theme tone" }
        if (n.type in setOf("Text", "Icon")) require("size" !in n.props) { "use theme size" }
        require("modifier" !in n.props) { "modifiers are unavailable in chat" }
        if (n.type == "Column") require(n.props["scrollable"] != true) { "the inline host owns scrolling" }
        listOf("spacing", "height", "width").forEach { key ->
            val limit = if (n.type == "Canvas" && key == "height") 420 else 64
            (n.props[key] as? Number)?.let { require(it.toDouble() <= limit) { "$key exceeds $limit" } }
        }
        (n.props["lines"] as? Number)?.let { require(it.toDouble() <= 12) { "lines exceeds 12" } }
    }
    val bindings = GenerativeUiBindings.parse(spec["bindings"], root)
    return GenerativeUiSpec(title, root, actions, backgroundColor, bindings)
}

fun UiNode.toGenerativeJson(): JsonObject = buildJsonObject {
    put("__ui", type)
    put("props", generativeJson(props))
    put("children", JsonArray(children.map { it.toGenerativeJson() }))
}

/** Existing WASM ABI accepts the flat DSL; re-encoding avoids accepting two vocabularies. */
fun UiNode.toGenerativeFlatJson(includeKeys: Boolean = true): JsonObject = buildJsonObject {
    put("kind", type)
    props.forEach { (key, value) -> if (includeKeys || key != "key") put(key, generativeJson(value)) }
    if (children.isNotEmpty()) put("children", JsonArray(children.map { it.toGenerativeFlatJson(includeKeys) }))
}

/**
 * Keys identify host-side presentation, not a WASM capability. The shipped native
 * parser only accepts keys for Canvas. Keep them outside the ABI, restoring only
 * that validated metadata after checking the bridge returned the same structure.
 */
internal fun UiNode.restoreGenerativeKeys(source: UiNode): UiNode {
    require(type == source.type && children.size == source.children.size) { "WASM returned a different UI structure" }
    val keyedProps = source.props["key"]?.let { props + ("key" to it) } ?: props
    return copy(
        props = keyedProps,
        children = children.zip(source.children) { actual, original -> actual.restoreGenerativeKeys(original) },
    )
}

fun JsonElement.toGenerativeValue(): Any? = when (this) {
    JsonNull -> null
    is JsonObject -> mapValues { it.value.toGenerativeValue() }
    is JsonArray -> map { it.toGenerativeValue() }
    is JsonPrimitive -> if (isString) content else booleanOrNull ?: longOrNull ?: doubleOrNull ?: error("invalid primitive")
}

fun generativeJson(value: Any?): JsonElement = when (value) {
    null -> JsonNull
    is JsonElement -> value
    is String -> JsonPrimitive(value)
    is Boolean -> JsonPrimitive(value)
    is Number -> JsonPrimitive(value)
    is Map<*, *> -> JsonObject(value.entries.associate { it.key.toString() to generativeJson(it.value) })
    is Iterable<*> -> JsonArray(value.map(::generativeJson))
    else -> error("invalid JSON value")
}

fun generativeUiActionMessage(output: String, toolCallId: String, action: String, values: Map<String, Any?>): String {
    val spec = parseGenerativeUiSpec(Json.parseToJsonElement(output))
    val collected = spec.root.collect(values)
    require(spec.root.validationIssues(collected).isEmpty()) { "invalid field values" }
    val resolved = spec.bindings.resolve(spec.root, collected)
    require(resolved.walk().any { it.props["action"] == action && it.props["disabled"] != true }) { "unknown or disabled action" }
    return buildJsonObject {
        put("type", "generative_ui_action")
        put("tool_call_id", toolCallId)
        put("title", spec.title)
        put("action", action)
        put("message", (spec.actions[action] as? JsonObject)?.get("message") ?: JsonPrimitive(action))
        put("values", generativeJson(collected))
    }.toString()
}
