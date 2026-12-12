package heizige.kk.khatkit.ui

/** Kept in the runtime module so validation precedes UI dispatch without a module cycle. */
data class UiNode(
    val type: String,
    val props: Map<String, Any?>,
    val children: List<UiNode>,
    val canvas: UiCanvas? = null,
) {
    fun walk(): Sequence<UiNode> = sequence {
        yield(this@UiNode)
        children.forEach { yieldAll(it.walk()) }
    }

    fun fields(): List<UiNode> = walk().filter { it.type in UiNodeParser.fields }.toList()

    fun initialValues(): Map<String, Any?> = fields().associate { field ->
        val initial = field.props["value"]
        field.props["id"] as String to (if (field.type == "FilePicker" && initial is List<*>) initial.joinToString("\n") else initial ?: when (field.type) {
            "Switch", "Checkbox" -> false
            "Slider" -> field.props["min"] ?: 0.0
            "CounterButton" -> 0
            "Dropdown" -> (field.props["options"] as? List<*>)?.firstOrNull()
            else -> ""
        })
    }

    fun collect(values: Map<String, Any?>): Map<String, Any?> =
        initialValues().mapValues { (id, default) -> values[id] ?: default }

    /** Stable legacy diagnostics for script/protocol consumers; UI uses localizedErrors. */
    fun errors(values: Map<String, Any?>): Map<String, String> =
        validationIssues(values).mapValues { (_, issue) -> issue.diagnosticMessage() }

    fun validationIssues(values: Map<String, Any?>): Map<String, UiFieldIssue> = buildMap {
        val collected = collect(values)
        fields().forEach { field ->
            val p = field.props
            val id = p["id"] as String
            val value = collected[id]
            val empty = value == null || value is String && value.isBlank() || value is List<*> && value.isEmpty()
            if (p["required"] == true && empty) put(id, UiFieldIssue(UiFieldIssue.Code.REQUIRED))
            if (!empty && field.type in setOf("Switch", "Checkbox") && value !is Boolean) put(id, UiFieldIssue(UiFieldIssue.Code.BOOLEAN_REQUIRED))
            if (field.type == "CounterButton") {
                val n = (value as? Number)?.toDouble()
                if (n == null || !n.isFinite() || n !in 0.0..10.0 || n % 1 != 0.0) put(id, UiFieldIssue(UiFieldIssue.Code.COUNTER_RANGE))
            }
            if (!empty && field.type in setOf("TextField", "DirPicker") && value !is String) put(id, UiFieldIssue(UiFieldIssue.Code.TEXT_REQUIRED))
            if (!empty && field.type == "FilePicker" && value !is String &&
                !(value is List<*> && value.all { it is String })) put(id, UiFieldIssue(UiFieldIssue.Code.PATH_REQUIRED))
            if (!empty && field.type in setOf("NumberField", "Slider")) {
                val n = (value as? Number)?.toDouble()
                val min = (p["min"] as? Number)?.toDouble()
                val max = (p["max"] as? Number)?.toDouble()
                val step = (p["step"] as? Number)?.toDouble()
                if (n == null || !n.isFinite()) put(id, UiFieldIssue(UiFieldIssue.Code.NUMBER_REQUIRED))
                else if (min != null && n < min || max != null && n > max) put(id, UiFieldIssue(UiFieldIssue.Code.OUT_OF_RANGE))
                else if (step != null) {
                    val units = (n - (min ?: 0.0)) / step
                    if (kotlin.math.abs(units - kotlin.math.round(units)) > 1e-6) put(id, UiFieldIssue(UiFieldIssue.Code.STEP_MISMATCH, step))
                }
            }
            if (!empty && field.type in setOf("Select", "RadioGroup", "Dropdown") && value !in (p["options"] as? List<*>).orEmpty()) {
                put(id, UiFieldIssue(UiFieldIssue.Code.OPTION_REQUIRED))
            }
        }
    }
}

class UiNodeException(message: String) : IllegalArgumentException(message)

object UiNodeParser {
    val fields = setOf(
        "TextField", "NumberField", "Switch", "Checkbox", "Slider", "Select", "RadioGroup",
        "FilePicker", "DirPicker", "CounterButton", "Stepper", "Selector", "ChipRow", "Dropdown",
    )
    private val containers = setOf("Column", "Row", "Box", "Card", "Section", "Group")
    private fun schema(vararg entries: Pair<String, String>) = entries.toMap()
    private val schemas = mapOf(
        "Column" to schema("spacing" to "number", "hAlign" to "start|center|end", "scrollable" to "boolean", "modifier" to "modifier"),
        "Row" to schema("spacing" to "number", "vAlign" to "start|center|end|space_between", "modifier" to "modifier"),
        "Box" to schema("hAlign" to "start|center|end", "vAlign" to "start|center|end", "modifier" to "modifier"),
        "Spacer" to schema("height" to "number", "width" to "number"),
        "Divider" to emptyMap(),
        "Card" to schema("title" to "string", "modifier" to "modifier"),
        "Section" to schema("title" to "string", "modifier" to "modifier"),
        // 设置页那种「iOS inset grouped」的一整组行：组内行与行之间是分隔线，没有间距。
        "Group" to schema("modifier" to "modifier"),
        // 分组里的一行（设置项）：前导图标 + 标题 + 行尾值 + 可选对勾/箭头，点了回传 action。
        "ListRow" to schema(
            "label" to "string", "value" to "string", "icon" to "icon", "action" to "string",
            "chevron" to "boolean", "selected" to "boolean", "disabled" to "boolean",
            "caption" to "string", "tone" to "primary|warning|danger",
            "modifier" to "modifier",
        ),
        "Text" to schema(
            "text" to "string", "style" to "title|subtitle|body|label|code",
            "tone" to "default|muted|primary|error", "bold" to "boolean",
            "color" to "color", "size" to "number", "weight" to "normal|medium|semibold|bold",
            "counter" to "boolean",
            "modifier" to "modifier",
        ),
        "Icon" to schema(
            "name" to "icon", "tone" to "default|muted|primary|error|success|warning",
            "color" to "color", "size" to "number", "contentDescription" to "string",
            "modifier" to "modifier",
        ),
        "Markdown" to schema("text" to "string", "modifier" to "modifier"),
        "Image" to schema("src" to "string", "contentDescription" to "string", "modifier" to "modifier"),
        "Canvas" to schema(
            "viewBoxWidth" to "number", "viewBoxHeight" to "number", "height" to "number",
            "contentDescription" to "string", "backgroundColor" to "color",
            "commands" to "canvas_commands", "modifier" to "modifier",
        ),
        "Badge" to schema("text" to "string", "tone" to "default|primary|success|warning|error", "color" to "color"),
        "ProgressBar" to schema("ratio" to "number", "label" to "string"),
        "TextField" to schema("placeholder" to "string", "multiline" to "boolean", "lines" to "number"),
        "NumberField" to schema("min" to "number", "max" to "number", "step" to "number"),
        "Slider" to schema("min" to "number", "max" to "number", "step" to "number"),
        "Switch" to emptyMap(), "Checkbox" to emptyMap(),
        "Select" to schema("options" to "strings"), "RadioGroup" to schema("options" to "strings"),
        "FilePicker" to schema("filter" to "image|video|audio|document|any", "multiple" to "boolean"),
        "DirPicker" to emptyMap(),
        "CounterButton" to schema(
            "action" to "string", "count" to "number", "localCount" to "number",
            "caption" to "string", "revision" to "number", "disabled" to "boolean",
            "tone" to "primary|default", "icon" to "icon", "modifier" to "modifier",
        ),
        "Button" to schema(
            "label" to "string", "action" to "string", "tone" to "primary|default|danger",
            "disabled" to "boolean", "icon" to "icon", "color" to "color", "modifier" to "modifier",
        ),
        "IconButton" to schema(
            "action" to "string", "icon" to "icon",
            "tone" to "default|muted|primary|error|success|warning",
            "color" to "color",
            "disabled" to "boolean", "contentDescription" to "string", "modifier" to "modifier",
        ),
        // Mochi 步进器（iOS UIStepper 样式）：id/value 由 fields 机制补，min/max/step 做范围钳制。
        "Stepper" to schema(
            "action" to "string", "min" to "number", "max" to "number", "step" to "number",
            "showValue" to "boolean", "disabled" to "boolean", "revision" to "number",
            "modifier" to "modifier",
        ),
        // Mochi 分段选择器：id/value 由 fields 机制补，options 为等宽分段文案。
        "Selector" to schema(
            "action" to "string", "options" to "strings", "disabled" to "boolean",
            "modifier" to "modifier",
        ),
        // Mochi 芯片行：单选（value = 字符串）或多选（value = 字符串数组）。
        // icons 与 options 等长（空串表示该项无图标）；wrap 默认折行，false 时横向滚动。
        "ChipRow" to schema(
            "action" to "string", "options" to "strings", "icons" to "strings",
            "multiple" to "boolean", "wrap" to "boolean", "disabled" to "boolean",
            "modifier" to "modifier",
        ),
        // Mochi 下拉选择：按钮槽显示 label + 当前值，点开是菜单，原地回填 values[id]。
        "Dropdown" to schema(
            "action" to "string", "options" to "strings", "icon" to "icon",
            "disabled" to "boolean", "modifier" to "modifier",
        ),
    ).mapValues { (name, props) ->
        val keyed = props + schema("key" to "string")
        if (name !in fields) keyed else keyed + schema(
            "id" to "string", "label" to "string", "hint" to "string", "required" to "boolean",
            "value" to when (name) {
                "NumberField", "Slider", "CounterButton", "Stepper" -> "number"
                "Switch", "Checkbox" -> "boolean"
                "FilePicker" -> "paths"
                // 单选给字符串，多选给字符串数组。
                "ChipRow" -> "string_or_strings"
                else -> "string"
            },
        )
    }
    val components: Set<String> get() = schemas.keys

    fun parse(raw: Map<*, *>): UiNode {
        val ids = mutableSetOf<String>()
        var count = 0
        fun visit(value: Any?, depth: Int): UiNode {
            val node = value as? Map<*, *> ?: fail("node", "expected object")
            val name = node["__ui"] as? String ?: fail("__ui", "expected component name")
            val schema = schemas[name] ?: fail(name, "unknown component")
            if (depth > 32) fail(name, "tree depth exceeds 32")
            if (++count > 512) fail(name, "tree node count exceeds 512")
            node.keys.firstOrNull { it !in setOf("__ui", "props", "children") }?.let { fail("$name.$it", "unknown node property") }
            val props = node["props"] as? Map<*, *> ?: fail("$name.props", "expected object")
            val copy = linkedMapOf<String, Any?>()
            props.forEach { (key, v) ->
                val kind = schema[key] ?: fail("$name.$key", "unknown property")
                checkValue(v, kind, "$name.$key")
                copy[key as String] = when (v) {
                    is List<*> -> v.toList()
                    is Map<*, *> -> v.toMap()
                    else -> v
                }
            }
            if (name in fields) {
                val id = copy["id"] as? String
                if (id.isNullOrBlank()) fail("$name.id", "required")
                if (!ids.add(id)) fail("$name.id", "duplicate $id")
            }
            if (name == "Section" && copy["title"] == null) fail("$name.title", "required")
            if (name == "Image") {
                val src = copy["src"] as? String
                if (src.isNullOrEmpty() ||
                    !src.startsWith("/") && !src.startsWith("content://") && !src.startsWith("https://")
                ) {
                    fail("$name.src", "expected local path, content URI or https URL")
                }
            }
            if (name == "Button" && (copy["action"] as? String).isNullOrEmpty()) fail("$name.action", "required")
            if (name == "CounterButton") {
                if ((copy["action"] as? String).isNullOrBlank()) fail("$name.action", "required")
                for (key in listOf("count", "localCount", "revision", "value")) {
                    (copy[key] as? Number)?.toDouble()?.let {
                        if (it < 0 || it % 1 != 0.0 || it > if (key == "value") 10.0 else 9_007_199_254_740_991.0)
                            fail("$name.$key", "invalid count")
                    }
                }
            }
            if (name == "IconButton" &&
                ((copy["action"] as? String).isNullOrEmpty() || (copy["icon"] as? String).isNullOrEmpty())
            ) fail("$name.action", "action and icon are required")
            if (name == "Stepper" && (copy["action"] as? String).isNullOrBlank()) {
                fail("$name.action", "required")
            }
            if (name == "ChipRow") {
                val options = (copy["options"] as? List<*>)?.map { it.toString() }.orEmpty()
                if (options.size !in 2..24) fail("$name.options", "expected 2..24 items")
                val icons = (copy["icons"] as? List<*>)?.map { it.toString() }.orEmpty()
                if (icons.isNotEmpty() && icons.size != options.size) {
                    fail("$name.icons", "expected same length as options")
                }
                icons.filter { it.isNotBlank() }.forEach {
                    if (!UiIcons.isValid(it)) fail("$name.icons", "unknown icon $it")
                }
                val multiple = copy["multiple"] == true
                val value = copy["value"]
                if (multiple && value !is List<*>) fail("$name.value", "expected array when multiple")
                if (!multiple && value != null && value !is String) fail("$name.value", "expected string")
                (value as? List<*>)?.forEach {
                    if (it !is String || it !in options) fail("$name.value", "must be one of options")
                }
                (value as? String)?.let {
                    if (it !in options) fail("$name.value", "must be one of options")
                }
            }
            if (name == "Dropdown") {
                val options = (copy["options"] as? List<*>)?.map { it.toString() }.orEmpty()
                if (options.size !in 2..50) fail("$name.options", "expected 2..50 items")
                (copy["value"] as? String)?.let {
                    if (it !in options) fail("$name.value", "must be one of options")
                }
            }
            if (name == "Selector") {
                if ((copy["action"] as? String).isNullOrBlank()) fail("$name.action", "required")
                val options = copy["options"] as? List<*>
                if (options.isNullOrEmpty()) fail("$name.options", "required")
                val selected = copy["value"] as? String
                if (selected != null && selected !in options) fail("$name.value", "must be one of options")
            }
            if (name == "ListRow" && (copy["action"] as? String).isNullOrBlank() &&
                (copy["chevron"] == true || copy["selected"] != null)
            ) fail("$name.action", "required")
            if (name == "Icon" && (copy["name"] as? String).isNullOrEmpty()) fail("$name.name", "required")
            if (name == "Text" || name == "Icon") {
                (copy["size"] as? Number)?.toDouble()?.let { if (it < 6 || it > 64) fail("$name.size", "expected 6..64") }
            }
            if (name == "ProgressBar" && copy["ratio"] != null && (copy["ratio"] as Number).toDouble() !in 0.0..1.0) fail("$name.ratio", "expected 0..1")
            listOf("spacing", "width", "height", "lines").forEach { key ->
                (copy[key] as? Number)?.toDouble()?.let {
                    if (it < 0 || key == "lines" && (it < 1 || it % 1 != 0.0)) fail("$name.$key", "invalid size")
                }
            }
            val min = (copy["min"] as? Number)?.toDouble()
            val max = (copy["max"] as? Number)?.toDouble()
            if (min != null && max != null && min >= max) fail("$name.max", "must exceed min")
            if ((copy["step"] as? Number)?.toDouble()?.let { it <= 0 } == true) fail("$name.step", "must be positive")
            val children = array(node["children"], "$name.children")
            if (name !in containers && children.isNotEmpty()) fail("$name.children", "leaf cannot contain children")
            val parsedChildren = children.map { visit(it, depth + 1) }
            val keys = parsedChildren.mapNotNull { it.props["key"] as? String }
            if (keys.any { it.isBlank() || it.length > 128 } || keys.distinct().size != keys.size)
                fail("$name.children.key", "expected distinct nonblank keys up to 128 characters")
            val canvas = if (name == "Canvas") UiCanvasParser.parse(copy) else null
            return UiNode(name, copy, parsedChildren, canvas)
        }
        val root = visit(raw, 1)
        return root
    }

    // The existing Rust encoder serializes an empty Lua table as {}, including empty arrays.
    private fun array(value: Any?, where: String): List<*> = when {
        value is List<*> -> value
        value is Map<*, *> && value.isEmpty() -> emptyList<Any?>()
        else -> fail(where, "expected array")
    }

    private fun checkValue(v: Any?, kind: String, where: String) {
        val valid = when (kind) {
            "string" -> v is String
            "number" -> v is Number && v.toDouble().isFinite()
            "boolean" -> v is Boolean
            "strings" -> array(v, where).all { it is String }
            "string_or_strings" -> v is String || array(v, where).all { it is String }
            "paths" -> v is String || array(v, where).all { it is String }
            "modifier" -> { if (v == null) fail(where, "expected Modifier"); modifierOps(v, where); true }
            "canvas_commands" -> v is List<*> || v is Map<*, *> && v.isEmpty()
            "color" -> v is String && UiColors.isValid(v)
            "icon" -> v is String && UiIcons.isValid(v)
            else -> v is String && v in kind.split('|')
        }
        if (!valid) fail(where, "expected $kind")
    }

    fun modifierOps(value: Any?, where: String = "Modifier"): List<List<Any?>> {
        if (value == null) return emptyList()
        val map = value as? Map<*, *> ?: fail(where, "expected Modifier")
        if (map.keys != setOf("__mod")) fail(where, "invalid Modifier property")
        val ops = array(map["__mod"], where)
        if (ops.size > 64) fail(where, "too many Modifier operations")
        return ops.map { raw ->
            val op = if (raw is String) listOf(raw) else array(raw, where)
            val name = op.firstOrNull() as? String ?: fail(where, "invalid operation")
            val args = op.drop(1)
            val valid = when (name) {
                "fillMaxSize", "fillMaxWidth", "fillMaxHeight", "scrollable" -> args.isEmpty()
                "width", "height", "size", "weight", "padding" -> {
                    val arity = if (name == "padding") args.size in setOf(1, 2, 4) else args.size == 1
                    arity && args.all { it is Number && it.toDouble().isFinite() && it.toDouble() >= 0 && (name != "weight" || it.toDouble() > 0) }
                }
                "visible" -> args.size == 1 && args[0] is Boolean
                "clip" -> args.size in 1..2 && args[0] in setOf("rounded", "circle") &&
                    (args.size == 1 || args[1] is Number && (args[1] as Number).toDouble().let { it.isFinite() && it >= 0 })
                "background" -> args.size == 1 && (args[0] as? String)?.let {
                    UiColors.isValid(it)
                } == true
                else -> false
            }
            if (!valid) fail("$where.$name", "invalid operation or arguments")
            op.toList()
        }
    }

    private fun fail(where: String, why: String): Nothing = throw UiNodeException("ui.$where: $why")
}
