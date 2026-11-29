package heizige.kk.khatkit.uikit.mochi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamingTextRangeTest {
    @Test
    fun `only appended text enters including characters across a line break`() {
        val previous = "已经读过的正文"
        val current = "$previous\n新的一行 and English"
        val range = requireNotNull(streamingAppendRange(previous, current))
        assertEquals("\n新的一行 and English", current.substring(range))
    }

    @Test
    fun `edits deletions and identical snapshots do not replay existing text`() {
        assertNull(streamingAppendRange("hello", "hello"))
        assertNull(streamingAppendRange("hello", "hell"))
        assertNull(streamingAppendRange("hello", "a longer replacement"))
        assertNull(streamingAppendRange("正文", "正文中间".replace("正", "新")))
    }

    @Test
    fun `combining marks enter together with their base glyph`() {
        val range = requireNotNull(streamingAppendRange("Cafe", "Cafe\u0301"))
        assertEquals("e\u0301", "Cafe\u0301".substring(range))
    }

    @Test
    fun `large first chunks animate a bounded tail without splitting an emoji`() {
        val current = "x".repeat(500) + "🙂".repeat(130)
        val range = requireNotNull(streamingAppendRange("", current))
        assertTrue(range.first > 0)
        assertTrue(range.count() <= 257)
        assertFalse(Character.isLowSurrogate(current[range.first]))
        assertEquals(current.lastIndex, range.last)
    }

    @Test
    fun `later chunks start where the previous chunk ended`() {
        val first = "第一批"
        val second = "$first🙂"
        val third = "$second，第三批"
        assertEquals("🙂", second.substring(requireNotNull(streamingAppendRange(first, second))))
        assertEquals("，第三批", third.substring(requireNotNull(streamingAppendRange(second, third))))
    }
}
