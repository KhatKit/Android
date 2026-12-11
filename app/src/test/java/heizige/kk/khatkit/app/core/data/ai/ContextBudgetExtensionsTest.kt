package heizige.kk.khatkit.app.core.data.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContextBudgetExtensionsTest {
    @Test
    fun `recognizes provider context errors through wrapped causes`() {
        assertTrue(IllegalStateException("context_length_exceeded").isContextBudgetFailure())
        assertTrue(RuntimeException("request failed", Exception("Prompt is too long")).isContextBudgetFailure())
    }

    @Test
    fun `network failures and unrelated limits do not trigger destructive compression`() {
        listOf("HTTP 429", "timeout", "file is too long", "quota exceeded", "HTTP 413").forEach {
            assertFalse(Exception(it).isContextBudgetFailure())
        }
    }
}
