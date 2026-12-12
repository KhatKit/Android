package heizige.kk.khatkit.app.feature.genui

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.*
import org.junit.Test

class GenerativeUiStateTest {
    @Test fun editedFieldTypesAndSelectionsSurviveSavedState() {
        val values = mutableStateMapOf<String, Any?>(
            "bill" to 268.0, "tip" to 18f, "people" to "3",
            "notify" to false, "tags" to listOf("一", "二"), "draft" to "",
        )
        val saved = with(GenerativeUiValuesSaver) { SaverScope { true }.save(values) }
        val restored = requireNotNull(GenerativeUiValuesSaver.restore(requireNotNull(saved)))
        assertEquals(268.0, (restored["bill"] as Number).toDouble(), 0.0)
        assertEquals(18.0, (restored["tip"] as Number).toDouble(), 0.0)
        assertEquals("3", restored["people"])
        assertEquals(false, restored["notify"])
        assertEquals(listOf("一", "二"), restored["tags"])
        assertEquals("", restored["draft"])
        val spec = tipPrototype()
        assertEquals("105.41", spec.bindings.resolve(spec.root, restored).children[5].props["text"])
    }

    @Test fun invalidSavedStateFallsBackToFreshFields() {
        listOf("", "null", "[]", "invalid").forEach { raw ->
            assertNull(GenerativeUiValuesSaver.restore(raw))
        }
    }

    @Test fun invalidNumericInputStillHasRestorableState() {
        val values = mutableStateMapOf<String, Any?>("bill" to Double.POSITIVE_INFINITY)
        val saved = with(GenerativeUiValuesSaver) { SaverScope { true }.save(values) }
        val restored = requireNotNull(GenerativeUiValuesSaver.restore(requireNotNull(saved)))
        assertEquals("Infinity", restored["bill"])
        val spec = tipPrototype()
        assertEquals("请输入金额", spec.bindings.resolve(spec.root, restored).children[3].props["text"])
    }
}
