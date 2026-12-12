package heizige.kk.khatkit.app.feature.genui

import heizige.kk.khatkit.app.feature.genui.data.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

internal fun tipPrototype(): GenerativeUiSpec = parseGenerativeUiSpec(Json.parseToJsonElement("""
    {"title":"小费分账","tree":{"kind":"Column","spacing":8,"children":[
      {"kind":"NumberField","id":"bill","label":"金额","value":200,"min":0,"step":0.01},
      {"kind":"Slider","id":"tip","label":"小费（%）","value":15,"min":0,"max":30,"step":1},
      {"kind":"Select","id":"people","label":"人数","options":["1","2","3","4"],"value":"2"},
      {"kind":"Text","key":"tip_amount","text":"请输入金额"},
      {"kind":"Text","key":"total","text":"请输入金额"},
      {"kind":"Text","key":"per_person","text":"请选择人数"},
      {"kind":"Button","key":"send","label":"请助手检查","action":"check"}
    ]},"bindings":{
      "tip_amount":{"text":{"op":"concat","args":["小费 ",{"op":"fixed","args":[
        {"op":"div","args":[{"op":"mul","args":[{"field":"bill"},{"field":"tip"}]},100]},2]}]}},
      "total":{"text":{"op":"fixed","args":[{"op":"mul","args":[{"field":"bill"},
        {"op":"add","args":[1,{"op":"div","args":[{"field":"tip"},100]}]}]},2]}},
      "per_person":{"text":{"op":"fixed","args":[{"op":"div","args":[
        {"op":"mul","args":[{"field":"bill"},{"op":"add","args":[1,{"op":"div","args":[{"field":"tip"},100]}]}]},
        {"op":"number","args":[{"field":"people"}]}]},2]}},
      "send":{"disabled":{"op":"lte","args":[{"field":"bill"},0]}}
    }}
""".trimIndent()))

class GenerativeUiBindingsTest {
    private fun parse(tree: String, bindings: JsonElement) = parseGenerativeUiSpec(buildJsonObject {
        put("tree", Json.parseToJsonElement(tree))
        put("bindings", bindings)
    })

    private val tree = """{"kind":"Column","children":[
        {"kind":"NumberField","id":"amount","value":2},
        {"kind":"Text","key":"result","text":"Placeholder"},
        {"kind":"Button","key":"send","label":"Send","action":"send"}]}"""

    private fun spec(expression: JsonElement, property: String = "text", key: String = "result") =
        parse(tree, buildJsonObject { put(key, buildJsonObject { put(property, expression) }) })

    private fun evaluate(raw: String, values: Map<String, Any?> = emptyMap()): String {
        val spec = spec(Json.parseToJsonElement(raw))
        return spec.bindings.resolve(spec.root, values).children[1].props["text"] as String
    }

    @Test fun editingFieldsImmediatelyUpdatesTheTipTotalAndShareWithoutChangingTheSourceTree() {
        val spec = tipPrototype()
        val edited = mapOf("bill" to 268.0, "tip" to 18.0, "people" to "3")
        val outputs = spec.bindings.resolve(spec.root, edited).children.drop(3).take(3).map { it.props["text"] }
        assertEquals(listOf("小费 48.24", "316.24", "105.41"), outputs)
        assertEquals("请输入金额", spec.root.children[3].props["text"])
        assertEquals("200.00", spec.bindings.resolve(spec.root, mapOf("tip" to 0)).children[4].props["text"])
        assertEquals(spec, parseGenerativeUiSpec(spec.output()))
    }

    @Test fun unfinishedInputDivisionByZeroAndOverflowRestorePlaceholders() {
        val spec = tipPrototype()
        listOf("", "not a number", Double.NaN, Double.POSITIVE_INFINITY).forEach { bill ->
            val output = spec.bindings.resolve(spec.root, mapOf("bill" to bill))
            assertEquals("请输入金额", output.children[3].props["text"])
        }
        assertEquals("Placeholder", evaluate("""{"op":"fixed","args":[{"op":"div","args":[1,0]},2]}"""))
        assertEquals("Placeholder", evaluate("""{"op":"fixed","args":[{"op":"mul","args":[1e308,1e308]},2]}"""))
        assertEquals("Placeholder", evaluate("""{"op":"fixed","args":[{"op":"number","args":["invalid"]},2]}"""))
        assertEquals("Placeholder", evaluate("""{"op":"concat","args":[{"field":"amount"}]}""",
            mapOf("amount" to "x".repeat(4001))))
        assertEquals("Placeholder", evaluate("""{"op":"concat","args":["Value ",{"field":"amount"}]}""",
            mapOf("amount" to Double.NaN)))
    }

    @Test fun conditionalExpressionsConvertChoicesAndEvaluateOnlyTheSelectedBranch() {
        assertEquals("Choose an amount", evaluate("""
            {"op":"if","args":[{"op":"gt","args":[{"field":"amount"},0]},
                {"op":"concat","args":["Value ",{"op":"fixed","args":[{"field":"amount"},2]}]},
                "Choose an amount"]}
        """.trimIndent(), mapOf("amount" to 0)))
        assertEquals("Value 2.00", evaluate("""
            {"op":"if","args":[true,{"op":"concat","args":["Value ",{"op":"fixed","args":[{"field":"amount"},2]}]},
                {"op":"fixed","args":[{"op":"div","args":[1,0]},2]}]}
        """.trimIndent()))
        assertEquals("2.68", evaluate("""{"op":"fixed","args":[2.675,2]}"""))
        assertEquals("3.00", evaluate("""{"op":"fixed","args":[{"op":"number","args":["3"]},2]}"""))
        assertEquals("equal", evaluate("""{"op":"if","args":[{"op":"eq","args":[2,2.0]},"equal","unexpected"]}"""))
    }

    @Test fun localDisabledStateIsAlsoEnforcedWhenDispatchingTheAction() {
        val spec = tipPrototype()
        assertThrows(IllegalArgumentException::class.java) {
            generativeUiActionMessage(spec.output().toString(), "tip", "check", mapOf("bill" to 0))
        }
        val action = Json.parseToJsonElement(generativeUiActionMessage(
            spec.output().toString(), "tip", "check", mapOf("bill" to 268, "unknown" to 1),
        )).jsonObject
        assertFalse("unknown" in action.getValue("values").jsonObject)
        val unresolved = spec.bindings.resolve(spec.root, mapOf("bill" to ""))
        assertEquals(true, unresolved.children.last().props["disabled"])
    }

    @Test fun bindingsCannotChangeControlStateActionsUrlsOrReferenceUnknownFieldsAndKeys() {
        listOf("value", "action", "key", "src", "icon", "modifier").forEach { property ->
            assertThrows(IllegalArgumentException::class.java) { spec(JsonPrimitive("Changed"), property) }
        }
        assertThrows(IllegalArgumentException::class.java) { spec(JsonPrimitive("Changed"), key = "unknown") }
        assertThrows(IllegalArgumentException::class.java) {
            spec(buildJsonObject { put("field", "unknown") })
        }
        assertThrows(IllegalArgumentException::class.java) {
            parse(
                """{"kind":"Column","children":[{"kind":"Text","key":"same"},{"kind":"Row","children":[{"kind":"Text","key":"same"}]}]}""",
                Json.parseToJsonElement("""{"same":{"text":"Ambiguous"}}"""),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            parse(
                """{"kind":"TextField","id":"name","key":"field"}""",
                Json.parseToJsonElement("""{"field":{"value":"Overwritten"}}"""),
            )
        }
    }

    @Test fun malformedOperationsAndUnboundedExpressionsAreRejectedBeforeRendering() {
        listOf(
            """{"op":"eval","args":["code"]}""",
            """{"op":"add","args":[1]}""",
            """{"op":"div","args":[1,2,3]}""",
            """{"op":"fixed","args":[1,-1]}""",
            """{"op":"fixed","args":[1,9]}""",
            """{"op":"fixed","args":[1,{"field":"amount"}]}""",
            """{"op":"add","args":[1,2],"script":"run"}""",
            """{"field":"amount","path":"private"}""",
            """{"op":"add","args":[1e999,2]}""",
            "[]",
        ).forEach { raw ->
            assertThrows(raw, IllegalArgumentException::class.java) { spec(Json.parseToJsonElement(raw)) }
        }
        val deep = (1..17).fold(JsonPrimitive(true) as JsonElement) { value, _ ->
            buildJsonObject { put("op", "not"); put("args", JsonArray(listOf(value))) }
        }
        assertThrows(IllegalArgumentException::class.java) { spec(deep) }
        val wide = buildJsonObject {
            put("op", "concat")
            put("args", JsonArray(List(32) {
                buildJsonObject { put("op", "concat"); put("args", JsonArray(List(32) {
                    buildJsonObject { put("op", "concat"); put("args", JsonArray(List(3) { JsonPrimitive("x") })) }
                })) }
            }))
        }
        assertThrows(IllegalArgumentException::class.java) { spec(wide) }
    }

    @Test fun invalidOutputTypesAreRejectedAndProgressNeverEscapesItsRange() {
        listOf("123", "true", """{"field":"amount"}""",
            """{"op":"add","args":["2",3]}""",
            """{"op":"if","args":[true,"text",2]}""",
        ).forEach { raw ->
            assertThrows(IllegalArgumentException::class.java) { evaluate(raw) }
        }
        val progress = """{"kind":"ProgressBar","key":"progress","ratio":0.25}"""
        val spec = parse(progress, Json.parseToJsonElement("""{"progress":{"ratio":2}}"""))
        assertEquals(0.25, spec.bindings.resolve(spec.root, emptyMap()).props["ratio"])
        assertThrows(IllegalArgumentException::class.java) {
            spec(JsonPrimitive("invalid"), property = "disabled", key = "send")
        }
    }

    @Test fun continuousValuesDoNotUseTrailingCounterAnimationsAndMetadataCannotReplaceABridgeTree() {
        val spec = parse(
            """{"kind":"Text","key":"result","counter":true,"text":"Original"}""",
            Json.parseToJsonElement("""{"result":{"text":"Updated"}}"""),
        )
        assertEquals(false, spec.bindings.resolve(spec.root, emptyMap()).props["counter"])
        assertThrows(IllegalArgumentException::class.java) {
            spec.root.copy(type = "Button").restoreGenerativeKeys(spec.root)
        }
    }

    @Test fun comparisonsLogicAndNumericOperationsCanDriveConditionalLabels() {
        listOf(
            """{"op":"and","args":[true,{"op":"not","args":[false]}]}""",
            """{"op":"or","args":[false,true]}""",
            """{"op":"gt","args":[{"op":"max","args":[1,3]},2]}""",
            """{"op":"gte","args":[2,2]}""",
            """{"op":"lt","args":[{"op":"min","args":[1,3]},2]}""",
            """{"op":"lte","args":[{"op":"sub","args":[4,2]},2]}""",
        ).forEach { condition ->
            assertEquals(condition, "Yes", evaluate("""{"op":"if","args":[$condition,"Yes","No"]}"""))
        }
        val oversized = JsonArray(List(32) { JsonPrimitive("x".repeat(4000)) })
        assertEquals("Placeholder", evaluate("""{"op":"concat","args":$oversized}"""))
    }
}
