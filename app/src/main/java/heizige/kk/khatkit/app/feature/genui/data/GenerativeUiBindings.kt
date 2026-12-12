package heizige.kk.khatkit.app.feature.genui.data

import heizige.kk.khatkit.ui.UiNode
import kotlinx.serialization.json.*
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * A bounded data expression language for inline prototypes. It can read declared
 * fields and change presentation properties; it cannot run code or dispatch actions.
 */
data class GenerativeUiBindings internal constructor(
    val source: JsonObject,
    private val targets: Map<String, Map<String, GenerativeUiExpression>>,
) {
    fun resolve(root: UiNode, values: Map<String, Any?>): UiNode {
        if (targets.isEmpty()) return root
        val fields = root.collect(values)
        fun visit(node: UiNode): UiNode {
            val bindings = targets[node.props["key"]]
            val props = if (bindings == null) node.props else node.props.toMutableMap().apply {
                bindings.forEach { (property, expression) ->
                    val result = expression.evaluate(fields)
                    when {
                        property == "disabled" -> put(property, result as? Boolean ?: true)
                        property == "ratio" && result is Number && result.toDouble() in 0.0..1.0 ->
                            put(property, result.toDouble())
                        property != "ratio" && result is String && result.length <= MAX_TEXT ->
                            put(property, result)
                        // Invalid or unfinished input uses the original placeholder,
                        // never a stale calculation from the previous input.
                    }
                    // These values track typing and dragging directly; a counter
                    // animation would keep chasing the user's current input.
                    if (node.type == "Text" && property == "text") put("counter", false)
                }
            }
            val children = node.children.map(::visit)
            return if (props == node.props && children == node.children) node else node.copy(props = props, children = children)
        }
        return visit(root)
    }

    companion object {
        val Empty = GenerativeUiBindings(JsonObject(emptyMap()), emptyMap())
        private const val MAX_TEXT = 4000

        fun parse(raw: JsonElement?, root: UiNode): GenerativeUiBindings {
            if (raw == null) return Empty
            val source = raw as? JsonObject ?: invalid("bindings must be an object")
            require(source.size <= 128) { "bindings exceeds 128 targets" }
            val nodes = root.walk().filter { "key" in it.props }.groupBy { it.props["key"] }
            val fields = root.fields().associate { field ->
                field.props["id"] as String to when (field.type) {
                    "NumberField", "Slider", "CounterButton", "Stepper" -> GenerativeUiValueType.NUMBER
                    "Switch", "Checkbox" -> GenerativeUiValueType.BOOLEAN
                    "ChipRow" -> if (field.props["multiple"] == true) GenerativeUiValueType.OTHER else GenerativeUiValueType.STRING
                    else -> GenerativeUiValueType.STRING
                }
            }
            var expressionCount = 0
            fun expression(rawExpression: JsonElement, depth: Int): GenerativeUiExpression {
                require(depth <= 16 && ++expressionCount <= 2048) { "bindings expression depth/count exceeds 16/2048" }
                if (rawExpression is JsonPrimitive) {
                    val value = rawExpression.toGenerativeValue()
                    require(value !is String || value.length <= MAX_TEXT) { "bindings text exceeds 4000 characters" }
                    require(value !is Number || value.toDouble().isFinite()) { "bindings number must be finite" }
                    return GenerativeUiExpression.Literal(value)
                }
                val obj = rawExpression as? JsonObject ?: invalid("bindings expression must be a literal or object")
                if ("field" in obj) {
                    require(obj.keys == setOf("field")) { "bindings field only supports field" }
                    val id = (obj["field"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                    val type = fields[id] ?: invalid("bindings references unknown field $id")
                    return GenerativeUiExpression.Field(id!!, type)
                }
                require(obj.keys == setOf("op", "args")) { "bindings operation requires only op and args" }
                val op = (obj["op"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                val arity = operationArity[op] ?: invalid("bindings unknown operation $op")
                val args = obj["args"] as? JsonArray ?: invalid("bindings args must be an array")
                require(args.size in arity) { "bindings $op expects ${arity.first}..${arity.last} arguments" }
                if (op == "fixed") {
                    val digits = (args[1] as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull
                    require(digits in 0..8) { "bindings fixed decimals must be a literal integer 0..8" }
                }
                return GenerativeUiExpression.Operation(op!!, args.map { expression(it, depth + 1) }).also {
                    it.validateTypes()
                }
            }
            val targets = source.mapValues { (key, rawProperties) ->
                val node = nodes[key]?.singleOrNull() ?: invalid("bindings target $key must match exactly one node key")
                val allowed = properties[node.type] ?: invalid("bindings target ${node.type} is not supported")
                val props = rawProperties as? JsonObject ?: invalid("bindings target $key must be an object")
                require(props.isNotEmpty() && props.keys.all { it in allowed }) { "bindings target $key has unsupported properties" }
                props.mapValues { (property, value) ->
                    expression(value, 1).also { parsed ->
                        val expected = when (property) {
                            "disabled" -> GenerativeUiValueType.BOOLEAN
                            "ratio" -> GenerativeUiValueType.NUMBER
                            else -> GenerativeUiValueType.STRING
                        }
                        require(parsed.types.all { it == expected || it == GenerativeUiValueType.NULL }) {
                            "bindings $key.$property requires ${expected.name.lowercase()} output"
                        }
                    }
                }
            }
            return GenerativeUiBindings(source, targets)
        }

        private fun invalid(message: String): Nothing = throw IllegalArgumentException(message)

        private val properties = mapOf(
            "Text" to setOf("text"),
            "Markdown" to setOf("text"),
            "Badge" to setOf("text"),
            "ListRow" to setOf("value", "caption"),
            "ProgressBar" to setOf("ratio", "label"),
            "Button" to setOf("label", "disabled"),
            "IconButton" to setOf("disabled"),
        )
        private val operationArity = mapOf(
            "number" to 1..1, "not" to 1..1,
            "add" to 2..32, "mul" to 2..32, "min" to 2..32, "max" to 2..32,
            "sub" to 2..2, "div" to 2..2, "fixed" to 2..2,
            "eq" to 2..2, "gt" to 2..2, "gte" to 2..2, "lt" to 2..2, "lte" to 2..2,
            "and" to 2..32, "or" to 2..32, "if" to 3..3, "concat" to 1..32,
        )
    }
}

internal enum class GenerativeUiValueType { NUMBER, STRING, BOOLEAN, NULL, OTHER }

internal sealed interface GenerativeUiExpression {
    val types: Set<GenerativeUiValueType>
    fun evaluate(fields: Map<String, Any?>): Any?

    data class Literal(val value: Any?) : GenerativeUiExpression {
        override val types = setOf(when (value) {
            is Number -> GenerativeUiValueType.NUMBER
            is String -> GenerativeUiValueType.STRING
            is Boolean -> GenerativeUiValueType.BOOLEAN
            else -> GenerativeUiValueType.NULL
        })
        override fun evaluate(fields: Map<String, Any?>): Any? = value
    }

    data class Field(val id: String, val type: GenerativeUiValueType) : GenerativeUiExpression {
        override val types = setOf(type)
        override fun evaluate(fields: Map<String, Any?>): Any? =
            fields[id].takeUnless { it is String && it.length > 4000 || it is Number && !it.toDouble().isFinite() }
    }

    data class Operation(val op: String, val args: List<GenerativeUiExpression>) : GenerativeUiExpression {
        override val types: Set<GenerativeUiValueType> = when (op) {
            "if" -> args[1].types + args[2].types
            "fixed", "concat" -> setOf(GenerativeUiValueType.STRING)
            "eq", "gt", "gte", "lt", "lte", "and", "or", "not" -> setOf(GenerativeUiValueType.BOOLEAN)
            else -> setOf(GenerativeUiValueType.NUMBER)
        }

        fun validateTypes() {
            val number = setOf(GenerativeUiValueType.NUMBER)
            val boolean = setOf(GenerativeUiValueType.BOOLEAN)
            fun accepts(argument: GenerativeUiExpression, expected: Set<GenerativeUiValueType>) {
                require(argument.types.all { it in expected || it == GenerativeUiValueType.NULL }) {
                    "bindings $op has incompatible argument types"
                }
            }
            when (op) {
                "if" -> accepts(args[0], boolean)
                "eq" -> Unit
                "and", "or", "not" -> args.forEach { accepts(it, boolean) }
                "concat" -> args.forEach { accepts(it, number + boolean + GenerativeUiValueType.STRING) }
                "number" -> accepts(args.single(), number + GenerativeUiValueType.STRING)
                else -> args.forEach { accepts(it, number) }
            }
        }

        override fun evaluate(fields: Map<String, Any?>): Any? {
            // Only the selected branch is evaluated, so an empty/zero denominator
            // can have an explicit placeholder instead of an invalid calculation.
            if (op == "if") {
                val condition = args[0].evaluate(fields) as? Boolean ?: return null
                return args[if (condition) 1 else 2].evaluate(fields)
            }
            val values = args.map { it.evaluate(fields) }
            if (op == "number") return when (val value = values.single()) {
                is Number -> value.toDouble().takeIf { it.isFinite() }
                is String -> value.toDoubleOrNull()?.takeIf { it.isFinite() }
                else -> null
            }
            if (op == "eq") {
                val (left, right) = values
                return if (left is Number && right is Number) left.toDouble() == right.toDouble() else left == right
            }
            if (values.any { it == null }) return null
            if (op == "concat") {
                if (values.any { it !is String && it !is Number && it !is Boolean }) return null
                return values.joinToString("").takeIf { it.length <= 4000 }
            }
            if (op in setOf("and", "or", "not")) {
                val booleans = values.map { it as? Boolean ?: return null }
                return when (op) {
                    "and" -> booleans.all { it }
                    "or" -> booleans.any { it }
                    else -> !booleans.single()
                }
            }
            val numbers = values.map { (it as? Number)?.toDouble()?.takeIf(Double::isFinite) ?: return null }
            if (op == "fixed") {
                return BigDecimal.valueOf(numbers[0]).setScale(numbers[1].toInt(), RoundingMode.HALF_UP).toPlainString()
            }
            when (op) {
                "gt" -> return numbers[0] > numbers[1]
                "gte" -> return numbers[0] >= numbers[1]
                "lt" -> return numbers[0] < numbers[1]
                "lte" -> return numbers[0] <= numbers[1]
            }
            return when (op) {
                "add" -> numbers.sum()
                "sub" -> numbers[0] - numbers[1]
                "mul" -> numbers.reduce(Double::times)
                "div" -> if (numbers[1] == 0.0) return null else numbers[0] / numbers[1]
                "min" -> numbers.min()
                "max" -> numbers.max()
                else -> return null
            }.takeIf(Double::isFinite)
        }
    }
}
