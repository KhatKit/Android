package heizige.kk.khatkit.app.core.data.ai.transformers

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.nio.charset.MalformedInputException

class WorkspaceInstructionExtensionsTest {
    @Test
    fun `sources include every ancestor exactly once in precedence order`() {
        assertEquals(
            listOf(
                "/root/.agents/AGENTS.md",
                "/workspace/AGENTS.md",
                "/workspace/project/AGENTS.md",
                "/workspace/project/src/AGENTS.md",
                "/workspace/project/src/main/AGENTS.md",
            ),
            workspaceInstructionSources("/workspace/project/src/main").map { it.path },
        )
        assertEquals(
            listOf("/root/.agents/AGENTS.md", "/workspace/AGENTS.md"),
            workspaceInstructionSources(".").map { it.path },
        )
    }

    @Test
    fun `target file follows its own ancestors without sibling rules`() {
        val sources = workspaceInstructionSources("/workspace/project/android", "../server/main.kt")
        assertEquals("/workspace/project/server/AGENTS.md", sources.last().path)
        assertEquals("/workspace/project/server", sources.last().scopeDirectory)
        assertFalse(sources.any { "/android/" in it.path })
        assertNull(sources.first().scopeDirectory)
    }

    @Test
    fun `relative absolute unicode and normalized directories share the same resolution`() {
        assertEquals("/workspace/项目/src", normalizeWorkspaceDirectory("项目/./test/../src"))
        assertEquals("/workspace/项目/src", normalizeWorkspaceDirectory("/workspace/项目/src/"))
        assertEquals("/workspace", normalizeWorkspaceDirectory(null))
        assertEquals("/workspace/file.kt", normalizeWorkspacePath("../file.kt", "src"))
    }

    @Test
    fun `paths outside workspace control characters and alternative separators are rejected`() {
        listOf(
            "/root", "/workspace-other/a", "../root", "src/../../root", "a\nb",
            "/workspace/../workspace/a", "/workspace/src\\..\\server/main.kt", "src\\main.kt",
        )
            .forEach { path ->
                try {
                    normalizeWorkspaceDirectory(path)
                    fail("Accepted invalid directory: $path")
                } catch (_: IllegalArgumentException) {
                    // Expected.
                }
            }
    }

    @Test
    fun `missing files differ from unreadable sources and do not leak exception details`() = runBlocking {
        val report = readWorkspaceInstructions(
            cwd = "project/src",
            fileSize = { path ->
                when (path) {
                    "/workspace/AGENTS.md" -> throw SecurityException("private host location")
                    "/workspace/project/AGENTS.md" -> 4L
                    else -> null
                }
            },
            readFile = { _, _ -> "rule" },
        )
        assertFalse(report.complete)
        assertEquals(WorkspaceInstructionIssueKind.UNREADABLE, report.issues.single().kind)
        assertEquals(listOf("/root/.agents/AGENTS.md", "/workspace/project/src/AGENTS.md"), report.missingPaths)
        assertEquals("/workspace/project", report.instructions.single().source.scopeDirectory)
        assertTrue(report.toPrompt().contains("UNREADABLE: /workspace/AGENTS.md"))
        assertFalse(report.toPrompt().contains("private host location"))
    }

    @Test
    fun `byte budget accounts for utf8 and never reads an oversized source`() = runBlocking {
        val files = mapOf(
            "/workspace/AGENTS.md" to "中中",
            "/workspace/project/AGENTS.md" to "next",
            "/workspace/project/src/AGENTS.md" to "x".repeat(11),
        )
        val reads = mutableListOf<String>()
        val report = readWorkspaceInstructions(
            cwd = "project/src",
            fileSize = { files[it]?.toByteArray(Charsets.UTF_8)?.size?.toLong() },
            readFile = { path, _ -> reads.add(path); files.getValue(path) },
            maxFileBytes = 10,
            maxTotalBytes = 8,
        )
        assertEquals(listOf("/workspace/AGENTS.md"), reads)
        assertEquals(6L, report.instructions.single().sizeBytes)
        assertEquals(
            listOf(WorkspaceInstructionIssueKind.TOTAL_BUDGET_EXCEEDED, WorkspaceInstructionIssueKind.FILE_TOO_LARGE),
            report.issues.map { it.kind },
        )
    }

    @Test
    fun `changing file cannot evade total budget between size check and read`() = runBlocking {
        val report = readWorkspaceInstructions(
            cwd = null,
            fileSize = { if (it == "/workspace/AGENTS.md") 1L else null },
            readFile = { _, _ -> "changed".repeat(2) },
            maxFileBytes = 20,
            maxTotalBytes = 10,
        )
        assertTrue(report.instructions.isEmpty())
        assertFalse(report.complete)
        assertEquals(WorkspaceInstructionIssueKind.TOTAL_BUDGET_EXCEEDED, report.issues.single().kind)
    }

    @Test
    fun `fresh read refreshes content version without caching another project`() = runBlocking {
        var content = "first"
        suspend fun read(cwd: String) = readWorkspaceInstructions(
            cwd = cwd,
            fileSize = { path -> if (path == "/workspace/$cwd/AGENTS.md") content.length.toLong() else null },
            readFile = { _, _ -> content },
        )
        val first = read("one")
        content = "second"
        val second = read("one")
        val other = read("two")
        assertFalse(first.instructions.single().sha256 == second.instructions.single().sha256)
        assertEquals("second", second.instructions.single().content)
        assertEquals("/workspace/two/AGENTS.md", other.instructions.single().source.path)
        assertFalse(other.toPrompt().contains("/workspace/one"))
    }

    @Test
    fun `invalid directory produces explicit report without reading unrelated files`() = runBlocking {
        val report = readWorkspaceInstructions(
            cwd = "/root",
            fileSize = { fail("Should not read rules outside the selected workspace"); null },
            readFile = { _, _ -> fail("Should not read content"); "" },
        )
        assertEquals(WorkspaceInstructionIssueKind.INVALID_DIRECTORY, report.issues.single().kind)
        assertNull(report.workingDirectory)
        assertFalse(report.complete)
    }

    @Test
    fun `malformed and binary content produces a visible invalid content issue`() = runBlocking {
        val binary = readWorkspaceInstructions(
            cwd = null,
            fileSize = { if (it == "/workspace/AGENTS.md") 4L else null },
            readFile = { _, _ -> "a\u0000b" },
        )
        assertEquals(WorkspaceInstructionIssueKind.INVALID_CONTENT, binary.issues.single().kind)
        val malformed = readWorkspaceInstructions(
            cwd = null,
            fileSize = { if (it == "/workspace/AGENTS.md") 4L else null },
            readFile = { _, _ -> throw MalformedInputException(1) },
        )
        assertEquals(WorkspaceInstructionIssueKind.INVALID_CONTENT, malformed.issues.single().kind)
    }

    @Test
    fun `cancellation propagates instead of being represented as a failed rule`() = runBlocking {
        try {
            readWorkspaceInstructions(
                cwd = null,
                fileSize = { throw CancellationException("cancelled") },
                readFile = { _, _ -> fail("Should not read after cancellation"); "" },
            )
            fail("Cancellation was swallowed")
        } catch (_: CancellationException) {
            // Expected.
        }
    }
}
