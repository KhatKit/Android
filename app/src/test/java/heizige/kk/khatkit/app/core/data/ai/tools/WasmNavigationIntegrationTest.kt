package heizige.kk.khatkit.app.core.data.ai.tools

import android.app.Application
import androidx.room.Room
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.AppScope
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.data.db.AppDatabase
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.feature.chat.data.CodingChangeRepository
import heizige.kk.khatkit.workspace.RootfsInstaller
import heizige.kk.khatkit.workspace.WorkspaceManager
import io.pebbletemplates.pebble.PebbleEngine
import java.io.File
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class WasmNavigationIntegrationTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun onlyAnApprovedMatchingNativeResultReachesNavigationOnce() = runBlocking(Dispatchers.IO) {
        val moon = System.getenv("KHATKIT_MOON")
        val native = System.getenv("KHATKIT_NATIVE_LIB")
        assumeNotNull(moon, native)
        System.load(File(native!!).copyTo(temp.root.resolve("libkhatkit_core.so")).absolutePath)
        val context = RuntimeEnvironment.getApplication()
        val scope = AppScope()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val manager = WorkspaceManager(temp.newFolder())
            val settings = SettingsRepository(context, scope) { PebbleEngine.Builder().build() }
            val repo = WorkspaceRepository(db.workspaceDao(), manager, RootfsInstaller(manager), settings)
            val workspace = repo.create("Navigation").copy(shellStatus = "READY")
            db.workspaceDao().upsert(workspace)
            manager.linuxDir(workspace.root).resolve("bin/sh").apply { parentFile!!.mkdirs(); createNewFile() }
            val root = repo.resolveProjectPath(workspace.id, "trial")
            MoonBitTemplate.files.forEach { (path, text) ->
                val content = when (path) {
                    "manifest.json" -> text.dropLast(1) + ""","device_action":"home"}"""
                    "card/stats.mbt" -> text.replace(""""count": Json(count(text))""", """"device_action": Json::string(text)""")
                    else -> text
                }
                root.resolve(path).apply { parentFile!!.mkdirs(); writeText(content) }
            }
            val build = ProcessBuilder(moon!!, "build", "--target", "wasm", "--frozen", "--release")
                .directory(root).redirectErrorStream(true).start()
            assertEquals(build.inputStream.bufferedReader().readText(), 0, build.waitFor())
            val cache = temp.newFolder()
            val bytes = root.resolve("_build/wasm/release/build/card/card.wasm").readBytes()
            val ref = MoonBitSnapshot(cache, workspace.id, "run").store(moonSources(root), bytes, "moon")
            val actions = mutableListOf<String>()
            val device = WasmDeviceInputs({ "v1" }, { false }, ScriptNavigation({ null }, actions::add)) { error("unexpected read") }
            val tools = MoonBitTools(workspace.id, "/workspace", "run", repo,
                CodingChangeRepository(context, repo), { cache }, device).tools().associateBy { it.name }
            suspend fun call(name: String, args: JsonObject): JsonObject {
                val tool = tools.getValue(name)
                assertTrue(tool.needsApproval(args))
                return Json.parseToJsonElement((tool.execute(args).single() as UIMessagePart.Text).text).jsonObject
            }
            val base = buildJsonObject { put("project", "trial"); put("snapshot", ref.getValue("snapshot")) }
            assertEquals("home", call("wasm_validate", base).string("device_action"))
            fun request(value: String) = buildJsonObject {
                base.forEach { (key, item) -> put(key, item) }
                put("device_action", "home")
                putJsonObject("input") { put("text", value) }
                putJsonObject("expected") { put("device_action", "home") }
            }
            val wrong = request("back")
            withContext(ScriptActionApproval("wasm_run", wrong)) {
                assertEquals("ASSERTION_FAILED", call("wasm_run", wrong).string("error"))
            }
            val exact = request("home")
            assertEquals("APPROVAL_EXPIRED", call("wasm_run", exact).string("code"))
            assertTrue(actions.isEmpty())
            withContext(ScriptActionApproval("wasm_run", exact)) {
                assertEquals("accepted_not_verified", call("wasm_run", exact).string("status"))
                assertEquals("APPROVAL_EXPIRED", call("wasm_run", exact).string("code"))
            }
            assertEquals(listOf("home"), actions)
        } finally {
            db.close()
            scope.cancel()
        }
    }
}
