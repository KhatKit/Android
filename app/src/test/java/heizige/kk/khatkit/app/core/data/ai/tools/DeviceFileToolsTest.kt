package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.ai.AgentToolRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files

class DeviceFileToolsTest {
    @get:Rule val temporary = TemporaryFolder()
    private val shared by lazy { temporary.newFolder("primary") }
    private val privateDir by lazy { temporary.newFolder("private") }
    private var granted = true
    private val registry by lazy {
        AgentToolRegistry(createDeviceFileTools(shared, listOf(privateDir), { granted }, { "localized" }))
    }

    private suspend fun call(name: String, path: String, options: JsonObjectBuilder.() -> Unit = {}): JsonObject {
        val tool = registry.visible().single { it.name == name }
        val input = buildJsonObject { put("path", path); options() }
        assertTrue(tool.needsApproval(input))
        assertFalse(registry.needsProject(listOf(UIMessagePart.Tool("id", name, input.toString()))))
        val result = tool.execute(input).single() as UIMessagePart.Text
        return Json.parseToJsonElement(result.text).jsonObject
    }

    @Test fun listsAndroidAliasesAndContinuesPagesWithoutAWorkspace() = runBlocking {
        shared.resolve("Download").mkdir()
        shared.resolve("a.txt").writeText("hello")
        val first = call(DEVICE_FILE_LIST, "/sdcard/") { put("limit", 1) }
        assertEquals("/sdcard/Download", first.getValue("entries").jsonArray.single().jsonObject.string("path"))
        assertEquals("true", first.string("has_more"))
        val second = call(DEVICE_FILE_LIST, "/sdcard") { put("offset", first.getValue("next_offset")) }
        assertEquals("a.txt", second.getValue("entries").jsonArray.single().jsonObject.string("name"))
        assertEquals("false", second.string("has_more"))
        assertEquals("hello", call(DEVICE_FILE_READ, "/storage/self/primary/a.txt").string("text"))
    }

    @Test fun readsAbsolutePathsOutsideSharedStorageAndPreservesUtf8Boundaries() = runBlocking {
        val file = temporary.newFile("白 纸.txt").apply { writeText("猫😀ab") }
        val first = call(DEVICE_FILE_READ, file.path) { put("limit", 5) }
        assertEquals("猫", first.string("text"))
        assertEquals("3", first.string("next_offset"))
        val second = call(DEVICE_FILE_READ, file.path) { put("offset", 3) }
        assertEquals("😀ab", second.string("text"))
        assertEquals("false", second.string("has_more"))
        assertEquals("", call(DEVICE_FILE_READ, temporary.newFile().path).string("text"))
    }

    @Test fun rejectsInvalidInputAndDistinguishesUnavailableStorage() = runBlocking {
        for (path in listOf("", "relative", "/sdcard/../private", "/sdcard/\u0000")) {
            assertEquals("INVALID_ARGUMENT", call(DEVICE_FILE_LIST, path).string("error"))
        }
        assertEquals("INVALID_ARGUMENT", call(DEVICE_FILE_LIST, "/sdcard") { put("limit", 101) }.string("error"))
        assertEquals("WRONG_PATH_TYPE", call(DEVICE_FILE_READ, "/sdcard").string("error"))
        assertEquals("NOT_FOUND", call(DEVICE_FILE_READ, "/sdcard/missing").string("error"))
        granted = false
        val missing = call(DEVICE_FILE_READ, "/sdcard/missing")
        assertEquals("SHARED_STORAGE_UNAVAILABLE", missing.string("error"))
        assertEquals("open_permissions", missing.string("next_action"))
    }

    @Test fun refusesPrivateAndSpecialPathsAndDoesNotFollowLinks() = runBlocking {
        assertEquals("PROTECTED_PATH", call(DEVICE_FILE_LIST, privateDir.path).string("error"))
        assertEquals("PROTECTED_PATH", call(DEVICE_FILE_READ, "/proc/self/status").string("error"))
        Files.createSymbolicLink(shared.resolve("other").toPath(), privateDir.toPath())
        assertEquals("SYMLINK_PATH", call(DEVICE_FILE_LIST, "/sdcard/other").string("error"))
        assertEquals("true", call(DEVICE_FILE_LIST, "/sdcard").getValue("entries").jsonArray.single().jsonObject.string("is_symlink"))
    }

    @Test fun binaryPagesRequireExplicitEncodingAndObeyLimits() = runBlocking {
        val file = temporary.newFile().apply { writeBytes(byteArrayOf(-1, 0, 1, 2, 3)) }
        assertEquals("INVALID_UTF8", call(DEVICE_FILE_READ, file.path).string("error"))
        val page = call(DEVICE_FILE_READ, file.path) { put("encoding", "base64"); put("limit", 4) }
        assertEquals("/wABAg==", page.string("base64"))
        assertEquals("4", page.string("next_offset"))
        assertEquals("INVALID_ARGUMENT", call(DEVICE_FILE_READ, file.path) { put("offset", 6) }.string("error"))
        assertEquals("INVALID_ARGUMENT", call(DEVICE_FILE_READ, file.path) { put("limit", 32769) }.string("error"))
    }
}
