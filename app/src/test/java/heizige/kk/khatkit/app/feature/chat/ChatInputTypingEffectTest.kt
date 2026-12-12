package heizige.kk.khatkit.app.feature.chat

import androidx.compose.ui.text.TextRange
import heizige.kk.khatkit.app.feature.chat.components.ai.ChatTypingTracker
import heizige.kk.khatkit.app.feature.chat.components.ai.typingCharacterRanges
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatInputTypingEffectTest {
    @Test
    fun typingKeepsEarlierAnimationsAndOnlyRevealsTheInsertion() {
        val tracker = ChatTypingTracker("")
        val first = tracker.update("a", null, TextRange(1), true).single()
        val second = tracker.update("ab", null, TextRange(2), true)
        assertSame(first.animation, second.first().animation)
        assertEquals(listOf(0..0, 1..1), second.map { it.range })
        second.forEach { it.animation.finished = true }
        assertEquals(listOf(1..1), tracker.update("a中b", null, TextRange(2), true).map { it.range })
    }

    @Test
    fun chineseCompositionOnlyAnimatesAfterCommit() {
        val tracker = ChatTypingTracker("前后")
        assertTrue(tracker.update("前ni后", TextRange(1, 3), TextRange(3), true).isEmpty())
        assertTrue(tracker.update("前你好后", TextRange(1, 3), TextRange(1, 3), true).isEmpty())
        assertEquals(listOf(1..1, 2..2), tracker.update("前你好后", null, TextRange(3), true).map { it.range })
    }

    @Test
    fun deletionAndReplacementNeverReplayTheUnchangedSuffix() {
        val tracker = ChatTypingTracker("hello world")
        assertTrue(tracker.update("hello orld", null, TextRange(6), true).isEmpty())
        assertEquals(listOf(6..6), tracker.update("hello World", null, TextRange(7), true).map { it.range })
    }

    @Test
    fun selectionRestoredDraftsAndDisabledEffectsSettleImmediately() {
        val tracker = ChatTypingTracker("draft")
        assertTrue(tracker.update("draft", null, TextRange(5), true).isEmpty())
        assertTrue(tracker.update("restored", null, TextRange(8), false).isEmpty())
        assertTrue(tracker.update("restored", null, TextRange(8), true).isEmpty())
        assertTrue(tracker.update("restored", null, TextRange(0, 8), true).isEmpty())
        assertEquals(listOf(0..0), tracker.update("新", null, TextRange(1), true).map { it.range })
    }

    @Test
    fun movingTheCursorAndClearingTheDraftCancelActiveLayers() {
        val tracker = ChatTypingTracker("")
        assertEquals(2, tracker.update("ab", null, TextRange(2), true).size)
        assertTrue(tracker.update("ab", null, TextRange(1), true).isEmpty())
        assertTrue(tracker.update("", null, TextRange(0), true).isEmpty())
    }

    @Test
    fun wrappingWhitespaceAndGraphemesKeepTheirOriginalTextOffsets() {
        val text = "a\n😀e\u0301👩‍💻"
        val glyphs = typingCharacterRanges(text, 1, text.length).map { text.substring(it) }
        assertEquals(listOf("😀", "e\u0301", "👩‍💻"), glyphs)
        assertEquals(listOf(0..1), typingCharacterRanges("e\u0301", 1, 2))
        assertEquals(listOf(0..1), typingCharacterRanges("😀", 1, 2))
    }

    @Test
    fun largePastesDoNotCreateUnboundedAnimationWork() {
        val text = "中".repeat(10000)
        val tracker = ChatTypingTracker("")
        assertTrue(tracker.update(text, null, TextRange(text.length), true).isEmpty())
        assertEquals(listOf(text.length..text.length),
            tracker.update(text + "字", null, TextRange(text.length + 1), true).map { it.range })
    }
}
