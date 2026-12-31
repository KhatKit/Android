package heizige.kk.khatkit.app.core.ui.components.richtext

import org.junit.Assert.assertEquals
import org.junit.Test

class DiffViewTest {
    @Test
    fun previewKeepsShortLinesAndNeverSplitsSurrogatePair() {
        assertEquals(0, diffPreviewEnd(""))
        assertEquals(1000, diffPreviewEnd("a".repeat(1000)))
        assertEquals(1000, diffPreviewEnd("a".repeat(500_000)))
        assertEquals(999, diffPreviewEnd("a".repeat(999) + "\uD83D\uDE00" + "more"))
    }
}
