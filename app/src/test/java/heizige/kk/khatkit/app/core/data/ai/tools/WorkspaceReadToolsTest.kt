package heizige.kk.khatkit.app.core.data.ai.tools

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.charset.CharacterCodingException
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.coroutines.EmptyCoroutineContext

class WorkspaceReadToolsTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `rootfs path aliases apply project validation to the actual normalized project path`() = runBlocking {
        val validated = mutableListOf<String>()
        val path = resolveWorkspaceReadPath("//other/../workspace/src/../server/main.kt") { validated.add(it) }
        assertEquals("/workspace/server/main.kt", path)
        assertEquals(listOf(path), validated)
    }

    @Test
    fun `non project mounted reads remain available without project validation`() = runBlocking {
        listOf("/skills/builtin/SKILL.md", "/upload/image.png", "/tool_outputs/result.txt", "/root/.agents/AGENTS.md")
            .forEach { path ->
                assertEquals(path, resolveWorkspaceReadPath(path) { fail("Unexpected project validation: $it") })
            }
    }

    @Test
    fun `project path validation failure rejects the read before export`() = runBlocking {
        try {
            resolveWorkspaceReadPath("/workspace/alias/file.kt") {
                throw IllegalArgumentException("Symbolic project paths are unsupported")
            }
            fail("Project path validation was bypassed")
        } catch (error: IllegalArgumentException) {
            assertEquals("Symbolic project paths are unsupported", error.message)
        }
    }

    @Test
    fun `ambiguous rootfs separators controls and escape paths are rejected`() = runBlocking {
        listOf("/workspace/src\\..\\server/main.kt", "/workspace/file\n", "/../workspace/a", "/upload/file.txt ")
            .forEach { path ->
                try {
                    resolveWorkspaceReadPath(path) { fail("Invalid path reached project validation") }
                    fail("Accepted invalid Rootfs path: $path")
                } catch (_: IllegalArgumentException) {
                    // Expected.
                }
            }
    }

    @Test
    fun `read pages preserve utf8 boundaries and hash the full small file`() = runBlocking {
        val content = "中中🙂尾".toByteArray(Charsets.UTF_8)
        val first = readWorkspaceFileSlice(content.size.toLong(), 0, 4) { it.write(content) }
        assertEquals("中", first.text)
        assertEquals(3L, first.nextOffset)
        assertTrue(first.hasMore)
        assertEquals(fullHash(content), first.fileSha256)
        val second = readWorkspaceFileSlice(content.size.toLong(), first.nextOffset, 4) { it.write(content) }
        assertEquals("中", second.text)
        assertEquals(6L, second.nextOffset)
        val third = readWorkspaceFileSlice(content.size.toLong(), second.nextOffset, 4) { it.write(content) }
        assertEquals("🙂", third.text)
        assertEquals(10L, third.nextOffset)
        val last = readWorkspaceFileSlice(content.size.toLong(), third.nextOffset, 4) { it.write(content) }
        assertEquals("尾", last.text)
        assertFalse(last.hasMore)
    }

    @Test
    fun `offset inside a multibyte codepoint advances to a valid boundary`() = runBlocking {
        val bytes = "🙂abcd".toByteArray()
        val slice = readWorkspaceFileSlice(bytes.size.toLong(), 1, 4) { it.write(bytes) }
        assertEquals(4L, slice.offset)
        assertEquals("a", slice.text)
        assertEquals(5L, slice.nextOffset)
    }

    @Test
    fun `large file export stops after page and does not claim a full file hash`() = runBlocking {
        var writes = 0
        val page = readWorkspaceFileSlice(10L * 1024 * 1024, 16, 8) { output ->
            repeat(1000) {
                writes++
                output.write(ByteArray(8) { 'a'.code.toByte() })
            }
        }
        assertEquals(3, writes)
        assertEquals("aaaaaaaa", page.text)
        assertNull(page.fileSha256)
        assertNotNull(page.sliceSha256)
        assertTrue(page.hasMore)
    }

    @Test
    fun `changed size is rejected rather than returning stale version`() = runBlocking {
        try {
            readWorkspaceFileSlice(4, 0, 4) { it.write("changed".toByteArray()) }
            fail("Changed file was accepted")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }

    @Test
    fun `invalid utf8 at eof is rejected instead of returning a non advancing page`() = runBlocking {
        try {
            readWorkspaceFileSlice(2, 0, 4) { it.write(byteArrayOf('a'.code.toByte(), 0xE4.toByte())) }
            fail("Malformed UTF-8 accepted")
        } catch (_: CharacterCodingException) {
            // Expected.
        }
    }

    @Test
    fun `empty file has an empty page and known content version`() = runBlocking {
        val empty = readWorkspaceFileSlice(0, 0, 4) { }
        assertEquals("", empty.text)
        assertEquals(0L, empty.nextOffset)
        assertFalse(empty.hasMore)
        assertEquals(fullHash(byteArrayOf()), empty.fileSha256)
    }

    @Test
    fun `listing returns stable bounded pages and marks symlinks without traversing them`() {
        val root = temporaryFolder.newFolder("listing")
        File(root, "b.txt").writeText("b")
        File(root, "a.txt").writeText("a")
        File(root, "directory").mkdir()
        Files.createSymbolicLink(File(root, "link").toPath(), File(root, "directory").toPath())
        val first = listWorkspaceFiles(root, 0, 2, EmptyCoroutineContext)
        assertEquals(listOf("directory", "a.txt"), first.entries.map { it.name })
        assertEquals(2, first.nextOffset)
        val second = listWorkspaceFiles(root, first.nextOffset!!, 2, EmptyCoroutineContext)
        assertEquals(listOf("b.txt", "link"), second.entries.map { it.name })
        assertTrue(second.entries.last().isSymlink)
        assertFalse(second.entries.last().isDirectory)
        assertFalse(second.hasMore)
    }

    @Test
    fun `search pages literal matches in deterministic paths and real line numbers`() {
        val root = temporaryFolder.newFolder("search")
        File(root, "b.kt").writeText("needle\nneedle\n")
        File(root, "a.kt").writeText("skip\nneedle\n")
        val first = search(root, "needle", limit = 2)
        assertEquals(listOf("a.kt", "b.kt"), first.matches.map { it.path })
        assertEquals(listOf(2, 1), first.matches.map { it.line })
        assertTrue(first.hasMore)
        val second = search(root, "needle", offset = first.nextOffset!!, limit = 2)
        assertEquals(listOf("b.kt"), second.matches.map { it.path })
        assertEquals(listOf(2), second.matches.map { it.line })
        assertFalse(second.hasMore)
    }

    @Test
    fun `glob includes root matches while search skips excluded dirs and symlinks`() {
        val root = temporaryFolder.newFolder("glob")
        File(root, "a.kt").writeText("needle")
        File(root, "a.py").writeText("needle")
        File(root, "src").mkdir()
        File(root, "src/b.kt").writeText("needle")
        File(root, ".git").mkdir()
        File(root, ".git/secret.kt").writeText("needle")
        val outside = temporaryFolder.newFile("outside.kt").apply { writeText("needle") }
        Files.createSymbolicLink(File(root, "outside.kt").toPath(), outside.toPath())
        val page = search(root, "needle", glob = "**/*.kt")
        assertEquals(listOf("a.kt", "src/b.kt"), page.matches.map { it.path })
    }

    @Test
    fun `literal metacharacters are not regex and ignore case is opt in`() {
        val root = temporaryFolder.newFolder("literal")
        File(root, "a.txt").writeText("A+B\nAAAB\na+b")
        assertEquals(listOf(1), search(root, "A+B").matches.map { it.line })
        assertEquals(listOf(1, 3), search(root, "A+B", ignoreCase = true).matches.map { it.line })
    }

    @Test
    fun `very long lines are bounded without dropping a match beyond the preview`() {
        val root = temporaryFolder.newFolder("long")
        File(root, "a.txt").writeText("x".repeat(20_000) + "needle")
        val match = search(root, "needle").matches.single()
        assertEquals(1, match.line)
        assertTrue(match.truncated)
        assertEquals(4096, match.text.length)
    }

    @Test
    fun `malformed utf8 produces an unreadable count rather than fabricated replacement text`() {
        val root = temporaryFolder.newFolder("binary")
        File(root, "a.txt").writeBytes(byteArrayOf(0xE4.toByte()))
        val result = search(root, "needle")
        assertTrue(result.matches.isEmpty())
        assertEquals(1, result.unreadableFiles)
    }

    @Test
    fun `cancelled scan throws before visiting files`() {
        val job = Job().apply { cancel() }
        try {
            searchWorkspaceFiles(temporaryFolder.root, "needle", null, false, 0, 10, job)
            fail("Cancellation was swallowed")
        } catch (_: CancellationException) {
            // Expected.
        }
    }

    private fun search(
        root: File,
        query: String,
        glob: String? = null,
        ignoreCase: Boolean = false,
        offset: Int = 0,
        limit: Int = 50,
    ) = searchWorkspaceFiles(root, query, glob, ignoreCase, offset, limit, EmptyCoroutineContext)

    private fun fullHash(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
