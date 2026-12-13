package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.bridge.UiBridge
import heizige.kk.khatkit.ui.HeadlessUiBridge
import java.nio.file.Files
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProjectCardFsTest {
    @get:Rule val temp = TemporaryFolder()
    private val cwd = "/workspace/src"

    @Test fun projectDiscoveryOnlyListsMetadata() {
        val root = temp.newFolder("src").canonicalFile
        root.resolve("main.mbt").writeText("fn main() {}")
        for (name in listOf("vibe_project_map", "vibe_find_files")) {
            val fs = ProjectCardFs(name, cwd, root, cwd)
            assertEquals("$cwd/main.mbt", fs.list(".", true, 100).single()["path"])
            assertThrows(IllegalArgumentException::class.java) { fs.read("main.mbt") }
        }
    }

    @Test fun analysisCardsOnlyReadTheSelectedFile() {
        val file = temp.newFile().canonicalFile
        file.writeText("sample")
        for (name in listOf("vibe_read_lines", "vibe_code_outline", "vibe_code_context",
            "vibe_edit_preview", "vibe_build_diagnostics")) {
            val fs = ProjectCardFs(name, "$cwd/a", file, cwd)
            assertEquals("sample", fs.read("a"))
            assertThrows(IllegalStateException::class.java) { fs.read("other") }
            assertThrows(IllegalArgumentException::class.java) { fs.write("a", "new", false) }
            assertThrows(IllegalArgumentException::class.java) { fs.list("a", true, 10) }
        }
    }

    @Test fun searchOnlyReadsListedFilesAndSkipsLinks() {
        val root = temp.newFolder("src").canonicalFile
        root.resolve("a").writeText("中文")
        Files.createSymbolicLink(root.resolve("link").toPath(), temp.newFile("outside").toPath())
        val fs = ProjectCardFs("vibe_code_search", cwd, root, cwd)
        assertThrows(IllegalStateException::class.java) { fs.read("a") }
        assertEquals("$cwd/a", fs.list(".", true, 100).single()["path"])
        assertEquals("中文", fs.read("a"))
        assertThrows(IllegalArgumentException::class.java) { fs.read("../../outside") }
        assertThrows(IllegalStateException::class.java) { fs.read("../outside") }
        assertThrows(IllegalStateException::class.java) { fs.delete("a", false) }
    }

    @Test fun readRejectsBinaryAndLargeFiles() {
        val file = temp.newFile().canonicalFile
        val fs = ProjectCardFs("vibe_file_read", "$cwd/nested/a", file, cwd)
        file.writeText("ok")
        assertEquals("ok", fs.read("nested/a"))
        file.writeBytes(byteArrayOf(0))
        assertThrows(IllegalArgumentException::class.java) { fs.read("nested/a") }
        file.writeBytes(ByteArray(262145) { 65 })
        assertThrows(IllegalArgumentException::class.java) { fs.read("nested/a") }
    }

    @Test fun confirmationIsSingleUseAndBoundToContent() {
        val saves = mutableListOf<Pair<String, String?>>()
        val file = temp.root.canonicalFile.resolve("new")
        val fs = ProjectCardFs("vibe_file_write", "$cwd/new", file, cwd) { text, old -> saves.add(text to old) }
        val args = buildJsonObject { put("content", "新内容") }
        assertFalse(fs.exists("new"))
        assertFalse(fs.confirmationUi(HeadlessUiBridge, "Write", args)!!.confirm("", "", false))
        assertThrows(IllegalStateException::class.java) { fs.write("new", "新内容", false) }
        val host = object : UiBridge by HeadlessUiBridge {
            override fun confirm(title: String, message: String, danger: Boolean): Boolean {
                assertEquals("Write", title)
                assertTrue(message.contains("$cwd/new") && message.contains("新内容") && danger)
                return true
            }
        }
        assertTrue(fs.confirmationUi(host, "Write", args)!!.confirm("ignored", "", false))
        assertThrows(IllegalStateException::class.java) { fs.write("new", "other", false) }
        fs.write("new", "新内容", false)
        assertThrows(IllegalArgumentException::class.java) { fs.write("new", "新内容", false) }
        assertEquals(listOf("新内容" to null), saves)
    }
}
