package heizige.kk.khatkit.uikit.mochi

import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamingTextHistoryTest {
    @Test
    fun `first chunk has a pending range before effects record the text`() {
        val history = StreamingTextHistory()
        assertEquals(0..2, history.appendRange("body:0", "新文字", animate = true))
        assertNull(history.previous("body:0"))
    }

    @Test
    fun `starting another turn cannot replay a completed reply`() {
        val history = StreamingTextHistory()
        history.record("body:0", "已经回答的内容")

        assertNull(history.appendRange("body:0", "已经回答的内容", animate = true))
        assertNull(history.appendRange("body:0", "已经回答的内容", animate = false))
    }

    @Test
    fun `remounting selectable text keeps its displayed baseline`() {
        val history = StreamingTextHistory()
        history.record("body:0", "已有")
        val range = requireNotNull(history.appendRange("body:0", "已有新字", animate = true))
        assertEquals("新字", "已有新字".substring(range))
        history.record("body:0", "已有新字")

        assertNull(history.appendRange("body:0", "已有新字", animate = true))
    }

    @Test
    fun `paragraphs and tool-separated parts have independent baselines`() {
        val history = StreamingTextHistory()
        history.record("0:0:0", "第一段")
        history.record("0:1:0", "第二段")
        history.record("3:0:0", "工具后的正文")

        assertNull(history.appendRange("0:0:0", "第一段", animate = true))
        assertEquals(3..3, history.appendRange("0:1:0", "第二段。", animate = true))
        assertEquals(6..6, history.appendRange("3:0:0", "工具后的正文。", animate = true))
    }

    @Test
    fun `static snapshots and rewritten markdown establish a fresh baseline`() {
        val history = StreamingTextHistory()
        assertNull(history.appendRange("body", "导入的历史", animate = false))
        history.record("body", "导入的历史")
        assertNull(history.appendRange("body", "重写后的历史内容", animate = true))
        history.record("body", "重写后的历史内容")

        val current = "重写后的历史内容，新增"
        assertEquals("，新增", current.substring(requireNotNull(history.appendRange("body", current, animate = true))))
    }

    @Test
    fun `lazy item restoration does not save bodies or replay the first snapshot`() {
        val history = StreamingTextHistory()
        history.record("body", "长回复".repeat(100_000))
        val saved = with(StreamingTextHistory.StateSaver) {
            SaverScope { true }.save(history)
        }
        assertEquals(arrayListOf("body"), saved)
        val restored = requireNotNull(StreamingTextHistory.StateSaver.restore(requireNotNull(saved)))

        assertNull(restored.appendRange("body", "长回复".repeat(100_000), animate = true))
        assertFalse(restored.canStartFlyIn("body"))
        restored.record("body", "当前正文")
        assertFalse(restored.canStartFlyIn("body"))
        assertTrue(restored.appendRange("body", "当前正文新字", animate = true) != null)
    }
}
