package heizige.kk.khatkit.app.feature.orca.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class CliHistoryReaderTest {
    @get:Rule val temp = TemporaryFolder()
    private val linux get() = temp.root.resolve("linux")
    private val files get() = temp.root.resolve("files")
    private val reader get() = ArchiveFixture(linux, files)

    private fun history(name: String, contents: String): File = linux.resolve("root/$name").apply {
        parentFile!!.mkdirs()
        writeText(contents.trimIndent())
    }

    @Test fun claudeKeepsMarkdownAndRepeatedQuestionsButNotSyntheticRows() {
        val file = history(".claude/projects/-workspace/a.jsonl", """
            {"type":"user","sessionId":"native-a","message":{"role":"user","content":"repeat"}}
            {"type":"assistant","message":{"content":[{"type":"text","text":"checking"},{"type":"tool_use","name":"read"}]}}
            {"type":"user","message":{"content":[{"type":"tool_result","content":"secret"}]}}
            {"type":"user","isMeta":true,"message":{"content":"meta"}}
            {"type":"user","message":{"content":"<local-command-stdout>echo</local-command-stdout>"}}
            {"type":"assistant","message":{"content":[{"type":"thinking","thinking":"thought"},{"type":"text","text":"**ok**\n```kt\n    val n = 1\n```"}]}}
            {"type":"assistant","message":{"model":"<synthetic>","content":"error"}}
            {"type":"user","message":{"content":[{"type":"text","text":"repeat"}]}}
            {"type":"user","isSidechain":true,"message":{"content":"worker"}}
            {"type":"assistant","message":{"content":[{"type":"thinking","text":"hidden"}]}}
            {"type":"assistant","message":{"content":"writing
        """)
        val entry = reader.read(OrcaCli.Claude).single()
        assertEquals("native-a", entry.id)
        assertEquals("repeat", entry.title)
        assertEquals(listOf(
            CliHistoryTurn("repeat", "**ok**\n```kt\n    val n = 1\n```"),
            CliHistoryTurn("repeat", ""),
        ), entry.turns)
        file.appendText("\"}}\n")
        assertEquals("writing", reader.read(OrcaCli.Claude, sessionId = entry.id).single().turns.last().reply)
    }

    @Test fun codexKeepsOnlyTheRealQuestionAcrossMixedContextBlocks() {
        history(".codex/sessions/rollout-context.jsonl", """
            {"type":"response_item","payload":{"type":"message","role":"user","content":[{"type":"input_text","text":"<environment_context>internal</environment_context>"},{"type":"input_text","text":"问题"},{"type":"input_text","text":"# AGENTS.md instructions for /workspace"}]}}
            {"type":"event_msg","payload":{"type":"user_message","message":"问题"}}
            {"type":"event_msg","payload":{"type":"agent_message","message":"<think>private</think>回答"}}
        """)
        assertEquals(listOf(CliHistoryTurn("问题", "回答")), reader.read(OrcaCli.Codex).single().turns)
    }

    @Test fun codexFoldsBothRecordOrdersWithoutMergingRealTurnsOrWorkers() {
        val base = ".codex/sessions/2026/01/02"
        history("$base/rollout-main.jsonl", """
            {"type":"session_meta","payload":{"id":"native","source":"cli"}}
            {"type":"response_item","payload":{"type":"message","role":"developer","content":"system"}}
            {"type":"response_item","payload":{"type":"message","role":"user","content":"# AGENTS.md instructions for /workspace"}}
            {"type":"response_item","payload":{"type":"message","role":"user","content":[{"type":"input_text","text":"<environment_context>internal</environment_context>"}]}}
            {"type":"response_item","payload":{"type":"message","role":"user","content":[{"type":"input_text","text":"# IDE\n## My request for Codex:\nagain"}]}}
            {"type":"event_msg","payload":{"type":"user_message","message":"again"}}
            {"type":"event_msg","payload":{"type":"agent_message","phase":"commentary","message":"checking"}}
            {"type":"response_item","payload":{"type":"reasoning","content":"private"}}
            {"type":"event_msg","payload":{"type":"agent_message","message":"first"}}
            {"type":"response_item","payload":{"type":"message","role":"assistant","phase":"final_answer","content":[{"type":"output_text","text":"first"}]}}
            {"type":"event_msg","payload":{"type":"user_message","message":"again"}}
            {"type":"response_item","payload":{"type":"message","role":"user","content":"again"}}
            {"type":"response_item","payload":{"type":"message","role":"assistant","content":"second"}}
            {"type":"event_msg","payload":{"type":"agent_message","message":"second"}}
            {"type":"event_msg","payload":{"type":"user_message","message":"again"}}
            {"type":"response_item","payload":{"type":"message","role":"assistant","phase":"commentary","content":"later"}}
            {"type":"event_msg","payload":{"type":"task_complete","last_agent_message":"not another turn"}}
        """)
        history("$base/rollout-worker.jsonl", """
            {"type":"session_meta","payload":{"id":"worker","source":{"subagent":{"thread_spawn":{}}}}}
            {"type":"event_msg","payload":{"type":"user_message","message":"worker input"}}
        """)
        val entry = reader.read(OrcaCli.Codex).single()
        assertEquals("native", entry.id)
        assertEquals(listOf("first", "second", "").map { CliHistoryTurn("again", it) }, entry.turns)
    }

    @Test fun geminiUnderstandsOldDocumentsAndAppendOnlyReplacements() {
        val dir = ".gemini/tmp/hash/chats"
        history("$dir/session-old.json", """
            {"sessionId":"old-uuid","messages":[
              {"type":"user","content":[{"text":"<session_context>ignore</session_context>"}]},
              {"type":"user","content":[{"text":"expanded file contents"}],"displayContent":"show file"},
              {"type":"gemini","content":[{"text":"scratch","thought":true},{"text":"actual"}],"thoughts":[{"text":"scratch"}]}
            ]}
        """)
        history("$dir/session-new.jsonl", """
            {"sessionId":"full-native-id","kind":"main"}
            {"id":"0","type":"user","content":[{"text":"<hook_context>context</hook_context>"}]}
            {"id":"1","type":"user","content":[{"text":"why?"}]}
            {"id":"1","type":"user","content":[{"text":"why?"}]}
            {"id":"2","type":"gemini","content":"","toolCalls":[{"name":"read"}]}
            {"id":"2","type":"gemini","content":"progress"}
            {"${'$'}patch":{"id":"2","content":[{"text":"final"}]}}
            {"id":"3","type":"user","content":"rewound"}
            {"${'$'}rewindTo":"3"}
            {"${'$'}set":{"lastUpdated":"2026-12-01T00:00:00Z"}}
        """)
        history("$dir/session-sub.jsonl", """
            {"sessionId":"sub","kind":"subagent"}
            {"type":"user","content":"ignored"}
        """)
        history("$dir/session-damaged.json", "{\"sessionId\":\"broken\"")
        val byId = reader.read(OrcaCli.Gemini).associateBy { it.id }
        assertEquals(setOf("old-uuid", "full-native-id"), byId.keys)
        assertEquals(CliHistoryTurn("show file", "actual"), byId.getValue("old-uuid").turns.single())
        assertEquals(CliHistoryTurn("why?", "final"), byId.getValue("full-native-id").turns.single())
    }

    @Test fun aiderPreservesStatusLikeLinesInsideFencesAndUsesStableSegments() {
        files.mkdirs()
        val file = files.resolve(".aider.chat.history.md")
        file.writeText("""
            # aider chat started at 2024-01-01 00:00:00
            > model and startup
            #### /add input.kt
            > added
            #### first line
            #### second line

            ```md
            #### not a question
            > not a status
            # aider chat started at 2024-01-01 00:00:00
            ```
            > Tokens: 1k, cost: $1
            # aider chat started at 2024-01-01 00:00:00
            #### first line
        """.trimIndent())
        val (latest, old) = reader.read(OrcaCli.Aider)
        assertTrue(old.id != latest.id)
        assertEquals(CliHistoryTurn("first line", ""), latest.turns.single())
        assertEquals(CliHistoryTurn("first line\nsecond line", "```md\n#### not a question\n> not a status\n# aider chat started at 2024-01-01 00:00:00\n```"), old.turns.single())
        file.appendText("\n\n```kt\n  val x = 1\n```\n> Cost: 1\n")
        val current = reader.read(OrcaCli.Aider, since = old.updatedAt + 1).single()
        assertEquals(latest.id, current.id)
        assertEquals("```kt\n  val x = 1\n```", current.turns.single().reply)
        assertEquals(old, reader.read(OrcaCli.Aider, sessionId = old.id).single())
    }

    @Test fun boundsLargeLogsAndKeepsLookupIndependentOfLimitAndTitle() {
        val dir = ".codex/sessions/2026/01/03"
        val prompt = """{"type":"event_msg","payload":{"type":"user_message","message":"same"}}"""
        val file = history("$dir/rollout-long.jsonl", buildString {
            appendLine("""{"type":"session_meta","payload":{"id":"native-from-head"}}""")
            appendLine("x".repeat(2 * 1024 * 1024))
            appendLine("not json}")
            repeat(44) { i ->
                appendLine(prompt)
                appendLine("""{"type":"event_msg","payload":{"type":"agent_message","message":"$i"}}""")
            }
        })
        check(file.setLastModified(1_700_000_000_000))
        history("$dir/rollout-new.jsonl", prompt)
        assertEquals("new", reader.read(OrcaCli.Codex, limit = 1).single().id)
        val old = reader.read(OrcaCli.Codex, limit = 1, sessionId = "native-from-head").single()
        assertEquals((4..43).map(Int::toString), old.turns.map { it.reply })
        assertEquals(listOf("new"), reader.read(OrcaCli.Codex, since = old.updatedAt + 1).map { it.id })
        assertTrue(reader.read(OrcaCli.Codex, limit = 0).isEmpty())
        assertTrue(reader.read(OrcaCli.Codex, sessionId = "../long").isEmpty())
    }

    @Test fun doesNotFollowFilesOrProjectLinksAndNeverScansUnrelatedJsonl() {
        val data = """{"type":"user","message":{"content":"outside"}}"""
        val target = history("elsewhere/a.jsonl", data)
        val project = history(".claude/projects/-workspace/subagents/sub.jsonl", data).parentFile!!.parentFile!!
        Files.createSymbolicLink(project.resolve("file.jsonl").toPath(), target.toPath())
        Files.createSymbolicLink(project.parentFile!!.resolve("-other").toPath(), target.parentFile!!.toPath())
        history(".claude/history.jsonl", data)
        assertTrue(reader.read(OrcaCli.Claude).isEmpty())
        files.mkdirs()
        Files.createSymbolicLink(files.resolve(".aider.chat.history.md").toPath(), target.toPath())
        target.writeText("# aider chat started\n#### linked")
        assertTrue(reader.read(OrcaCli.Aider).isEmpty())
    }

    @Test fun legacyOpenCodeJoinsMessagePartsByKeysAndIgnoresBadIds() {
        val root = ".local/share/opencode/storage"
        history("$root/session/project/session.json", """{"id":"s","title":"project"}""")
        history("$root/session/project/bad.json", """{"id":"../bad"}""")
        history("$root/message/s/m2.json", """{"role":"user","time":{"created":1}}""")
        history("$root/message/s/m1.json", """{"role":"assistant","time":{"created":2}}""")
        history("$root/part/m2/p1.json", """{"type":"text","text":"q"}""")
        history("$root/part/m2/p2.json", """{"type":"text","text":"file context","synthetic":true}""")
        history("$root/part/m1/p1.json", """{"type":"reasoning","text":"ignore"}""")
        history("$root/part/m1/p2.json", """{"type":"text","text":"a"}""")
        val entry = reader.read(OrcaCli.OpenCode).single()
        assertEquals("project", entry.title)
        assertEquals(CliHistoryTurn("q", "a"), entry.turns.single())
    }
}
