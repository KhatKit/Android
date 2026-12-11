package heizige.kk.khatkit.uikit

import heizige.kk.khatkit.ui.UiNodeParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageScrollRootTest {
    @Test
    fun explicitScrollablePageRootsUseThePageLazyScroller() {
        val variants = listOf(
            mapOf("scrollable" to true),
            mapOf("modifier" to mapOf("__mod" to listOf("scrollable"))),
        )
        for (props in variants) {
            val root = UiNodeParser.parse(
                mapOf("__ui" to "Column", "props" to props, "children" to emptyList<Any>()),
            )
            assertTrue("Explicit page root must not create a second bounded scroller: $props", root.lazyScreenRoot())
        }
    }

    @Test
    fun pageRootSelectionPreservesNestedScrollAndFormData() {
        val root = UiNodeParser.parse(
            mapOf(
                "__ui" to "Column",
                "props" to mapOf("scrollable" to true),
                "children" to listOf(
                    mapOf(
                        "__ui" to "Column",
                        "props" to mapOf("scrollable" to true),
                        "children" to listOf(
                            mapOf(
                                "__ui" to "TextField",
                                "props" to mapOf("id" to "query", "value" to "saved input"),
                                "children" to emptyList<Any>(),
                            ),
                        ),
                    ),
                ),
            ),
        )
        assertTrue(root.lazyScreenRoot())
        assertEquals(true, root.children.single().props["scrollable"])
        assertEquals(mapOf("query" to "saved input"), root.initialValues())
    }

    @Test
    fun hiddenAndNonColumnRootsAreNotFlattenedIntoPageLists() {
        val hidden = UiNodeParser.parse(
            mapOf(
                "__ui" to "Column",
                "props" to mapOf("modifier" to mapOf("__mod" to listOf(listOf("visible", false)))),
                "children" to emptyList<Any>(),
            ),
        )
        val row = UiNodeParser.parse(
            mapOf("__ui" to "Row", "props" to emptyMap<String, Any>(), "children" to emptyList<Any>()),
        )
        assertFalse(hidden.lazyScreenRoot())
        assertFalse(row.lazyScreenRoot())
    }
}
