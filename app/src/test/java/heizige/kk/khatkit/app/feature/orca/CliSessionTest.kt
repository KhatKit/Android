package heizige.kk.khatkit.app.feature.orca

import heizige.kk.khatkit.app.feature.orca.data.*
import heizige.kk.khatkit.app.feature.orca.helper.CliChatSession
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.uuid.Uuid

class CliSessionTest {
    @Test fun streamAndAnswerOnlyThePendingRequestOnce() = runBlocking {
        val release = CliRelease(CliDescriptor("sample", "sample", "1.0.0", 1, "wasm",
            CliInstall("npm", "sample", "2.0.0"), CliTransport("stdio", listOf("acp")), setOf("approval")),
            "hash", "signature", "published")
        val chat = CliChatSession("workspace", "root", Uuid.random(), release, null)
        val process = ProcessBuilder("cat").start()
        var bound: String? = null
        var answers = 0
        fun parse(raw: String): String {
            val event = Json.parseToJsonElement(raw).jsonObject
            return when (event["type"]?.jsonPrimitive?.content) {
                "start" -> """{"ready":true,"session":"thread-1"}"""
                "send" -> """{"write":[{"prompt":true}]}"""
                else -> if ("prompt" in event.getValue("line").jsonObject) {
                    """{"delta":"hel","approval":{"id":"one","description":"list","allow":{"yes":true},"deny":{"no":true}}}"""
                } else {
                    answers++
                    check("no" in event.getValue("line").jsonObject)
                    """{"delta":"lo","done":true}"""
                }
            }
        }
        val job = launch(Dispatchers.IO) { chat.run(process, ::parse, null) { bound = it } }
        try {
            withTimeout(5000) {
                chat.state.first { it.chat.ready }
                assertTrue(chat.send("hi", emptyList()))
                assertFalse(chat.send("double tap", emptyList()))
                val request = chat.state.first { it.approval != null }.approval!!
                assertEquals(0, answers)
                chat.decide(request, false)
                chat.decide(request, true)
                val result = chat.state.first { !it.chat.busy && it.approval == null }
                assertEquals("thread-1", bound)
                assertEquals("hello", result.chat.conversation.messageNodes.last().currentMessage.toText())
                assertEquals(1, answers)
            }
        } finally {
            job.cancelAndJoin()
            process.destroy()
        }
        assertFalse(process.isAlive)
    }
}
