package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.ui.StreamChunk
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CompressionSummaryTest {
    private val model = Model(modelId = "summary")

    private fun summary(text: String, reason: String?) = runBlocking {
        flow {
            emit(StreamChunk.TextStart("s"))
            emit(StreamChunk.TextDelta("s", text))
            emit(StreamChunk.TextEnd("s"))
            emit(StreamChunk.Finish(reason))
        }.completeSummary(model)
    }

    @Test
    fun acceptsCompletedSummariesAcrossProviders() {
        for (reason in listOf("STOP", "stop", "end_turn", "completed")) {
            assertEquals("summary", summary(" summary ", reason))
        }
    }

    @Test
    fun doesNotReplaceHistoryWithPartialOrBlankSummaries() {
        for (reason in listOf(null, "length", "MAX_TOKENS", "incomplete:max_output_tokens", "in_progress")) {
            assertNull(summary("partial", reason))
        }
        assertNull(summary(" ", "stop"))
    }
}
