package heizige.kk.khatkit.app.feature.genui

import heizige.kk.khatkit.app.feature.genui.data.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class GenerativeUiSpecTest {
    private fun parse(tree: String) = parseGenerativeUiSpec(Json.parseToJsonElement("""{"tree":$tree}"""))

    @Test fun persistedOutputCanBeReplayedAndActionsCollectOnlyDeclaredFields() {
        val spec = parseGenerativeUiSpec(Json.parseToJsonElement("""
            {"title":"Choose","tree":{"kind":"Column","children":[
              {"kind":"TextField","id":"name","label":"Name","required":true},
              {"kind":"Switch","id":"updates","value":true},
              {"kind":"Button","label":"Save","action":"save"}
            ]},"actions":{"save":{"message":"Save my choice"}}}
        """.trimIndent()))
        val saved = spec.output().toString()
        assertEquals(spec, parseGenerativeUiSpec(Json.parseToJsonElement(saved)))
        val action = Json.parseToJsonElement(generativeUiActionMessage(
            saved, "call-1", "save", mapOf("name" to "Ada", "undeclared" to "ignored"),
        )).jsonObject
        assertEquals("call-1", action["tool_call_id"]?.jsonPrimitive?.content)
        assertEquals("Save my choice", action["message"]?.jsonPrimitive?.content)
        assertEquals(buildJsonObject { put("name", "Ada"); put("updates", true) }, action["values"])
        assertThrows(IllegalArgumentException::class.java) {
            generativeUiActionMessage(saved, "call-1", "save", emptyMap())
        }
        assertThrows(IllegalArgumentException::class.java) {
            generativeUiActionMessage(saved, "call-1", "forged", mapOf("name" to "Ada"))
        }
    }

    @Test fun customBackgroundAndCanvasSurvivePersistenceAndLegacySpecsKeepTheirDefault() {
        val spec = parseGenerativeUiSpec(Json.parseToJsonElement("""
            {"backgroundColor":"#FFE8F0","tree":{"kind":"Canvas","height":200,"commands":[
              {"op":"circle","cx":50,"cy":50,"radius":30,"color":"#3366FF"}
            ]}}
        """.trimIndent()))
        assertEquals("#FFE8F0", spec.backgroundColor)
        assertEquals(spec, parseGenerativeUiSpec(spec.output()))
        val legacy = parse("""{"kind":"Text","text":"Legacy"}""")
        assertNull(legacy.backgroundColor)
        assertFalse("Legacy outputs stay free of an optional color", "backgroundColor" in legacy.output())
        assertEquals("Canvas", parseGenerativeUiSpec(Json.parseToJsonElement("""
            {"backgroundColor":"primary_container","tree":{"kind":"Canvas","height":420,"commands":[]}}
        """.trimIndent())).root.type)
        listOf("null", "true", "123", "{}", "[]", "\"red\"", "\"#xyzxyz\"", "\"#fff\"").forEach { color ->
            assertThrows(IllegalArgumentException::class.java) {
                parseGenerativeUiSpec(Json.parseToJsonElement(
                    """{"backgroundColor":$color,"tree":{"kind":"Text","text":"Invalid"}}""",
                ))
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            parse("""{"kind":"Canvas","height":421,"commands":[]}""")
        }
    }

    @Test fun unknownKindsPropertiesDuplicateFieldsAndInvalidTypesAreRejected() {
        listOf(
            """{"kind":"WebView","url":"https://example.com"}""",
            """{"kind":"Text","text":"Hello","onclick":"script"}""",
            """{"kind":"Button","label":"Save","action":123}""",
            """{"kind":"Text","text":"Hello","children":[{"kind":"Text","text":"Nested"}]}""",
            """{"kind":"Column","children":[{"kind":"Switch","id":"same"},{"kind":"TextField","id":"same"}]}""",
            """{"kind":"ProgressBar","ratio":2}""",
        ).forEach { tree ->
            assertThrows(tree, IllegalArgumentException::class.java) { parse(tree) }
        }
    }

    @Test fun exactDepthAndCountLimitsAreAcceptedButOverflowIsRejected() {
        fun nested(columns: Int): String = (1..columns).fold("""{"kind":"Text","text":"Leaf"}""") { tree, _ ->
            """{"kind":"Column","children":[$tree]}"""
        }
        fun wide(leaves: Int) = """{"kind":"Column","children":[${
            List(leaves) { """{"kind":"Text","text":"Leaf"}""" }.joinToString(",")
        }]}"""
        assertEquals(32, parse(nested(31)).root.walk().count())
        assertThrows(IllegalArgumentException::class.java) { parse(nested(32)) }
        assertEquals(512, parse(wide(511)).root.walk().count())
        assertThrows(IllegalArgumentException::class.java) { parse(wide(512)) }
        assertThrows(IllegalArgumentException::class.java) {
            parse("""{"kind":"Text","text":"${"x".repeat(GENERATIVE_UI_MAX_BYTES)}"}""")
        }
    }

    @Test fun inlineUiCannotRequestFilesCustomStylesModifiersOrItsOwnScroll() {
        listOf(
            """{"kind":"Image","src":"content://private/image"}""",
            """{"kind":"FilePicker","id":"file"}""",
            """{"kind":"DirPicker","id":"directory"}""",
            """{"kind":"Text","text":"Custom","size":32}""",
            """{"kind":"Badge","text":"Custom","color":"#ff0000"}""",
            """{"kind":"Column","scrollable":true,"children":[{"kind":"Text","text":"Scrollable"}]}""",
            """{"kind":"Text","text":"Hidden","modifier":{"__mod":[["visible",false]]}}""",
            """{"kind":"Column","spacing":65,"children":[{"kind":"Text","text":"Gap"}]}""",
            """{"kind":"TextField","id":"long","lines":13}""",
            """{"kind":"Column","children":[]}""",
        ).forEach { tree -> assertThrows(tree, IllegalArgumentException::class.java) { parse(tree) } }
    }

    @Test fun disabledAndUndeclaredActionsCannotSendMessages() {
        val saved = parse("""{"kind":"Button","label":"Save","action":"save","disabled":true}""").output().toString()
        assertThrows(IllegalArgumentException::class.java) {
            generativeUiActionMessage(saved, "call", "save", emptyMap())
        }
        val enabled = parse("""{"kind":"Button","label":"Save","action":"save"}""").output().toString()
        val action = Json.parseToJsonElement(generativeUiActionMessage(enabled, "call", "save", emptyMap())).jsonObject
        assertEquals("save", action["message"]?.jsonPrimitive?.content)
    }

    @Test fun actionsCannotContainExecutableInstructionsOrUnknownProperties() {
        listOf(
            """{"save":{"script":"run()"}}""",
            """{"save":{"message":""}}""",
            """{"save":{"message":"Save","url":"https://example.com"}}""",
        ).forEach { actions ->
            assertThrows(IllegalArgumentException::class.java) {
                parseGenerativeUiSpec(Json.parseToJsonElement(
                    """{"tree":{"kind":"Button","label":"Save","action":"save"},"actions":$actions}""",
                ))
            }
        }
    }
}
