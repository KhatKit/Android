package heizige.kk.khatkit.app.core.data.ai.tools

import android.app.Application
import androidx.room.Room
import heizige.kk.khatkit.app.AppScope
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.data.db.AppDatabase
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.feature.chat.data.*
import heizige.kk.khatkit.bridge.BridgeRegistry
import heizige.kk.khatkit.bridge.UiBridge
import heizige.kk.khatkit.bridge.impl.HostBridgeImpl
import heizige.kk.khatkit.bridge.impl.TimeBridgeImpl
import heizige.kk.khatkit.card.CardManifest
import heizige.kk.khatkit.engine.WasmScriptEngine
import heizige.kk.khatkit.ui.HeadlessUiBridge
import heizige.kk.khatkit.workspace.RootfsInstaller
import heizige.kk.khatkit.workspace.WorkspaceManager
import io.pebbletemplates.pebble.PebbleEngine
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Real release guests and JNI, with a scripted answer in place of touches on a phone. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ProjectCardsWasmTest {
    @get:Rule val temp = TemporaryFolder()
    private val json = Json { ignoreUnknownKeys = true }
    private var answer: (String) -> Boolean = { error("Unexpected confirmation: $it") }
    private val ui = object : UiBridge by HeadlessUiBridge {
        override fun confirm(title: String, message: String, danger: Boolean): Boolean {
            check(title.isNotBlank() && danger)
            return answer(message)
        }
    }

    private suspend fun CardWorkspace.call(name: String, input: String): ProjectResult {
        val root = File(System.getenv("KHATKIT_P0_TOOLBOX")!!)
        val raw = root.resolve("cards/$name/manifest.json").readText()
        val manifest = json.decodeFromString<CardManifest>(raw)
        val args = json.parseToJsonElement(input).jsonObject
        val fs = checkNotNull(prepare(manifest, args, interactive = true).fs)
        val wasm = root.resolve("_build/wasm/release/build/cards/$name/$name.wasm")
        val engine = WasmScriptEngine.create(wasm.readBytes(), raw)
        return try {
            val registry = BridgeRegistry(fs = fs, ui = ui, localeTags = { listOf("zh") },
                time = TimeBridgeImpl(), host = HostBridgeImpl(RuntimeEnvironment.getApplication(), { null }) { manifest })
            check(registry.inject(engine, manifest, projectFs = fs))
            engine.eval("", jsonToMap(args) + ("__khatkit_trigger" to "AI")).getOrThrow()
        } finally {
            engine.close()
        }
    }

    @Test fun projectCardsAcrossRoomReopen() = runBlocking(Dispatchers.IO) {
        val native = System.getenv("KHATKIT_P0_NATIVE")
        assumeNotNull(native, System.getenv("KHATKIT_P0_TOOLBOX"))
        System.load(File(native!!).copyTo(temp.root.resolve("libkhatkit_core.so")).absolutePath)
        val context = RuntimeEnvironment.getApplication()
        val scope = AppScope()
        val settings = SettingsRepository(context, scope) { PebbleEngine.Builder().build() }
        suspend fun open(block: suspend (WorkspaceRepository, CodingRunRepository) -> Unit) {
            val db = Room.databaseBuilder(context, AppDatabase::class.java, "project-cards.db").build()
            try {
                val manager = WorkspaceManager(temp.root.resolve("private"))
                block(WorkspaceRepository(db.workspaceDao(), manager, RootfsInstaller(manager), settings),
                    CodingRunRepository(db.codingRunDao()))
            } finally {
                db.close()
            }
        }
        val a = "// 中文🌙\nlet n = 1\n"
        val b = "// 中文🌙\r\nlet k = 1\r\n"
        lateinit var task: CodingRun
        lateinit var batch: String
        lateinit var snapshot: String
        fun apply(id: Any?) = """{"mode":"apply","preview_id":"$id"}"""
        fun preview(id: String) = """{"mode":"preview","batch_id":"$id"}"""
        val edit = """{"mode":"preview","edits":[
            {"path":"src/a.mbt","old_text":"let n = 1","new_text":"let n = 2"},
            {"path":"src/b.mbt","old_text":"let k = 1","new_text":"let k = 2"}]}"""
        try {
            open { repo, runs ->
                val id = repo.create("p0").id
                val src = repo.resolveProjectPath(id, "src").apply { mkdirs() }
                val first = src.resolve("a.mbt").apply { writeText(a) }
                val second = src.resolve("b.mbt").apply { writeText(b) }
                val checks = listOf(VerificationCheck("moon test", VerificationKind.TEST, "project"),
                    VerificationCheck("moon test > out", VerificationKind.TEST, "instructions"))
                task = runs.start(CodingRunBinding("chat", "branch", "assistant", id), "Edit both",
                    verification = CodingVerification(checks))
                runs.updatePlan(task.id, listOf(CodingPlanStep("one", "test")))
                val host = CardWorkspace(id, null, task.id, repo, CodingChangeRepository(context, repo),
                    runs, "assistant", "chat", context::getString)
                val verify = "vibe_verify"
                val checklist = host.call(verify, """{"action":"plan"}""")
                assertEquals(checks.map { it.command }, checklist["not_executed"])
                assertEquals("PERMISSION_DENIED", host.call(verify, """{"action":"run","command":"moon test > out"}""")["code"])
                assertEquals("PERMISSION_DENIED", host.call(verify, """{"action":"cancel","session_id":"foreign"}""")["code"])
                answer = { assertEquals("moon test", it); false }
                assertEquals("CANCELLED", host.call(verify, """{"action":"run","command":"moon test"}""")["code"])
                src.resolve("main.kt").writeText("fun paint() = 1\n// paint()\nval repaint = paint()\n")
                val lookup = """{"query":"paint","path":"src"}"""
                fun line(result: ProjectResult) = ((result["matches"] as List<*>).single() as Map<*, *>)["line"]
                assertEquals(1L, line(host.call("vibe_symbol_search", lookup)))
                assertEquals(3L, line(host.call("vibe_references", lookup)))
                val saved = host.call("vibe_snapshot", """{"paths":["src/a.mbt","src/b.mbt"]}""")
                assertEquals(saved.toString(), true, saved["ok"])
                snapshot = saved["snapshot_id"] as String
                val patch = host.call("vibe_apply_patch",
                    """{"path":"src/a.mbt","mode":"preview","patch":"--- a/src/a.mbt\n+++ b/src/a.mbt\n@@ -2 +2 @@\n-let n = 1\n+let n = 2\n"}""")
                assertEquals(patch.toString(), true, patch["ok"])
                answer = { false }
                assertEquals("CANCELLED", host.call("vibe_apply_patch", apply(patch["preview_id"]))["code"])
                val plan = host.call("vibe_multi_edit", edit)
                assertEquals(plan.toString(), true, plan["ok"])
                assertEquals(a, first.readText())
                assertEquals(b, second.readText())
                val move = "vibe_file_move"
                val delete = "vibe_file_delete"
                val source = src.resolve("move.mbt").apply { writeText(b) }
                val rename = """{"mode":"preview","path":"src/move.mbt","target":"src/c.mbt"}"""
                val target = repo.resolveProjectPath(id, "src/c.mbt")
                val stale = host.call(move, rename)
                answer = { source.writeText("manual"); true }
                assertEquals("CONFLICT", host.call(move, apply(stale["preview_id"]))["code"])
                assertFalse(target.exists())
                assertEquals("manual", source.readText())
                source.writeText(b)
                val proposal = host.call(move, rename)
                assertEquals(b, source.readText())
                answer = { it.contains("c.mbt") }
                val moved = host.call(move, apply(proposal["preview_id"]))
                assertEquals(moved.toString(), true, moved["ok"])
                assertFalse(source.exists())
                assertEquals(b, target.readText())
                val trash = host.call(delete, """{"mode":"preview","path":"src/c.mbt"}""")
                val deleted = host.call(delete, apply(trash["preview_id"]))
                assertFalse(target.exists())
                val undo = host.call("vibe_rollback", preview(deleted["batch_id"] as String))
                assertEquals(true, host.call("vibe_rollback", apply(undo["preview_id"]))["ok"])
                assertEquals(b, target.readText())
                val back = host.call("vibe_rollback", preview(moved["batch_id"] as String))
                answer = { target.writeText("manual"); true }
                assertEquals("CONFLICT", host.call("vibe_rollback", apply(back["preview_id"]))["code"])
                assertFalse(source.exists())
                assertEquals("manual", target.readText())
                target.writeText(b)
                source.writeText("occupied")
                assertEquals("CONFLICT", host.call("vibe_rollback", preview(moved["batch_id"] as String))["code"])
                assertEquals(b, target.readText())
                var prompts = 0
                answer = { prompts++; it.contains("+let n = 2") && it.contains("+let k = 2") }
                val applied = host.call("vibe_multi_edit", apply(plan["preview_id"]))
                assertEquals(applied.toString(), true, applied["ok"])
                assertEquals(1, prompts)
                batch = applied["batch_id"] as String
                assertEquals("EXPIRED", host.call("vibe_multi_edit", apply(plan["preview_id"]))["code"])
                assertEquals(a.replace('1', '2'), first.readText())
                assertEquals(b.replace('1', '2'), second.readText())
                answer = { it.contains("本项目使用 Mochi") }
                val memory = host.call("ai_memory_save", """{"key":"ui","value":"本项目使用 Mochi"}""")
                assertEquals(memory.toString(), true, memory["ok"])
            }
            open { repo, runs ->
                val id = task.binding.workspaceId
                val host = CardWorkspace(id, null, task.id, repo, CodingChangeRepository(context, repo),
                    runs, "assistant", "chat", context::getString)
                val summary = host.call("ai_task_resume", "{}")
                assertTrue(summary.toString(), summary.toString().contains("本项目使用 Mochi"))
                val found = host.call("ai_memory_search", """{"query":"moCHI","limit":1}""")
                assertEquals(found.toString(), "ui", ((found["memories"] as List<*>).single() as Map<*, *>)["key"])
                assertEquals(emptyList<Any>(), host.call("ai_memory_search", """{"query":"missing"}""")["memories"])
                assertEquals(listOf("test"), summary["pending"])
                assertEquals("unverified", (summary["verification"] as Map<*, *>)["status"])
                assertTrue(summary["changes"].toString().contains("+let n = 2"))
                val second = repo.resolveProjectPath(id, "src/b.mbt").apply { writeText("manual") }
                val rollback = host.call("vibe_rollback", preview(batch))
                assertEquals(listOf("/workspace/src/b.mbt"), rollback["conflicts"])
                answer = { it.contains("a.mbt") }
                val partial = host.call("vibe_rollback", apply(rollback["preview_id"]))
                assertEquals("CONFLICT", partial["code"])
                assertEquals(1, (partial["files"] as List<*>).size)
                assertEquals("manual", second.readText())
                assertEquals(a, repo.resolveProjectPath(id, "src/a.mbt").readText())
                val restore = host.call("vibe_rollback", """{"mode":"preview","snapshot_id":"$snapshot"}""")
                answer = { it.contains("b.mbt") }
                assertEquals(true, host.call("vibe_rollback", apply(restore["preview_id"]))["ok"])
                assertEquals(b, second.readText())
            }
        } finally {
            scope.cancel()
        }
    }
}
