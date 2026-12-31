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
    @Test fun stopBeforeTurnIdPausesDeliveryUntilExplicitResume() = runBlocking {
        val release = CliRelease(CliDescriptor("codex", "codex", "2.0.0", 2, "wasm",
            CliInstall("npm", "codex", "2.0.0"), CliTransport("stdio", listOf("app-server")),
            setOf("cancel")), "hash", "signature", "published")
        val chat = CliChatSession("workspace", "root", Uuid.random(), release, null)
        val process = ProcessBuilder("cat").start()
        fun parse(raw: String): String {
            val input = Json.parseToJsonElement(raw).jsonObject
            return when (input.string("type")) {
                "start" -> """{"ready":true,"session":"s"}"""
                "send" -> """{"write":[{"action":"${input.string("text")}"}]}"""
                "cancel" -> {
                    check(input.string("turn") == "turn-1")
                    """{"write":[{"action":"cancel"}]}"""
                }
                else -> when (input.getValue("line").jsonObject.string("action")) {
                    "first" -> {
                        check(chat.enqueue("second"))
                        chat.cancel()
                        """{"turn":"turn-1"}"""
                    }
                    "cancel" -> """{"done":true,"status":"interrupted"}"""
                    else -> """{"delta":"resumed","done":true}"""
                }
            }
        }
        val job = launch(Dispatchers.IO) { chat.run(process, ::parse, null) {} }
        try {
            withTimeout(5000) {
                chat.state.first { it.chat.ready }
                assertTrue(chat.send("first", emptyList()))
                val interrupted = chat.state.first { it.chat.canControl && it.queuePaused }
                assertEquals(listOf("second"), interrupted.queued)
                chat.resumeQueue()
                val resumed = chat.state.first { it.chat.canControl && it.queued.isEmpty() }
                assertEquals("resumed", resumed.chat.conversation.messageNodes.last().currentMessage.toText())
            }
        } finally {
            job.cancelAndJoin()
            process.destroy()
        }
    }

    @Test fun explicitAnswersSteeringAndQueuedTurnStayWithOneProcess() = runBlocking {
        val release = CliRelease(CliDescriptor("codex", "codex", "2.0.0", 2, "wasm",
            CliInstall("npm", "codex", "2.0.0"), CliTransport("stdio", listOf("app-server")),
            setOf("questions", "steer", "timeline")), "hash", "signature", "published")
        val chat = CliChatSession("workspace", "root", Uuid.random(), release, null)
        val process = ProcessBuilder("cat").start()
        val inputs = mutableListOf<String>()
        fun parse(raw: String): String {
            val input = Json.parseToJsonElement(raw).jsonObject
            return when (input.string("type")) {
                "start" -> """{"ready":true,"session":"s"}"""
                "send" -> """{"write":[{"action":"${input.string("text")}"}]}"""
                "steer" -> {
                    check(input.string("turn") == "turn-1")
                    """{"write":[{"action":"steer"}]}"""
                }
                "answer" -> {
                    check(input.string("requestId") == "2")
                    check(input.getValue("answers").jsonObject["q"] != null)
                    """{"write":[{"action":"answer","id":2}]}"""
                }
                else -> {
                    val action = input.getValue("line").jsonObject.string("action")!!
                    inputs.add(action)
                    when (action) {
                        "first" -> """{"turn":"turn-1","question":{"id":1,"questions":[{"id":"q"}]},
                            "event":{"id":"tool1","kind":"fileChange","detail":{"changes":[{"path":"a","diff":"@@\n-old\n+new"}]}}}"""
                        "steer" -> """{"steered":true,"resolved":1,"question":{"id":2,"questions":[{"id":"q"}]}}"""
                        "answer" -> """{"resolved":2,"delta":"reply","done":true,"status":"completed"}"""
                        "second" -> """{"delta":"two","status":"completed","done":true}"""
                        else -> error("Unexpected action")
                    }
                }
            }
        }
        val job = launch(Dispatchers.IO) { chat.run(process, ::parse, null) {} }
        try {
            withTimeout(5000) {
                chat.state.first { it.chat.ready }
                assertTrue(chat.send("first", emptyList()))
                val original = chat.state.first { it.question != null }.question!!
                assertTrue(chat.enqueue("withdrawn"))
                assertTrue(chat.enqueue("second"))
                chat.withdraw(0, "withdrawn")
                assertTrue(chat.steer("change"))
                val current = chat.state.first { it.question?.string("id") == "2" }.question!!
                val answer = Json.parseToJsonElement("""{"q":{"answers":["A","B"]}}""").jsonObject
                chat.answer(original, answer)
                chat.answer(current, answer)
                chat.answer(current, answer)
                val result = chat.state.first { !it.chat.busy && it.chat.conversation.messageNodes.size == 4 }
                assertEquals(listOf("first", "steer", "answer", "second"), inputs)
                val first = result.chat.conversation.messageNodes.first()
                val timeline = CliArchiveCodec.decode(CliArchiveCodec.encode(1, 0, first)).single().timeline()!!
                assertEquals("completed", timeline.status)
                val file = timeline.events.first().files.single()
                assertEquals("a", file.path)
                assertEquals(1, file.added)
                assertEquals(1, file.removed)
                assertEquals("two", result.chat.conversation.messageNodes.last().currentMessage.toText())
                assertFalse(chat.steer("stale"))
            }
        } finally {
            job.cancelAndJoin()
            process.destroy()
        }
    }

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
