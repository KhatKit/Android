package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.app.feature.chat.eval.snapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.lang.management.ManagementFactory
import java.lang.management.MemoryType
import kotlin.coroutines.EmptyCoroutineContext

class WorkspaceSearchCursorTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun fullQueueOfDirectoriesResumesDeferredChild() {
        val root = temporary.root
        repeat(9_999) { root.resolve("z$it").mkdir() }
        val src = root.resolve("src").apply { mkdir() }
        repeat(2_001) { src.resolve("d$it").mkdir() }
        val first = java.nio.file.Files.newDirectoryStream(src.toPath()).use { stream ->
            stream.take(2_000).minBy { it.fileName.toString() }.toFile()
        }
        first.resolve("target.kt").writeText("needle")
        var cursor: String? = null
        val hits = mutableListOf<String>()
        var pages = 0
        do {
            check(++pages <= 5)
            val page = searchWorkspaceFiles(root, "needle", "**/*.kt", false, 0, 20, EmptyCoroutineContext, cursor)
            hits += page.matches.map { it.path }
            cursor = page.scanCursor
            if (cursor == null) assertTrue(page.skipped.toString(), page.complete)
        } while (cursor != null)
        assertEquals(listOf("src/${first.name}/target.kt"), hits)
    }

    @Test fun fullQueueDrainsBeforeResumingItsDirectory() {
        val root = temporary.root
        repeat(9_999) { root.resolve("$it.txt").createNewFile() }
        val src = root.resolve("src").apply { mkdir() }
        repeat(2_001) { src.resolve("$it.kt").createNewFile() }
        val files = java.nio.file.Files.newDirectoryStream(src.toPath()).use { it.toList() }
        files.first().toFile().writeText("needle")
        files.last().toFile().writeText("needle")
        val hits = mutableListOf<String>()
        var cursor: String? = null
        var pages = 0
        do {
            check(++pages <= 5)
            val page = searchWorkspaceFiles(root, "needle", "**/*.kt", false, 0, 20, EmptyCoroutineContext, cursor)
            hits += page.matches.map { it.path }
            cursor = page.scanCursor
            if (cursor == null) assertTrue(page.skipped.toString(), page.complete)
        } while (cursor != null)
        assertEquals(listOf("src/${files.first().fileName}", "src/${files.last().fileName}"), hits)
    }

    @Test fun nestedDirectoriesShareOneEnumerationBudget() {
        val root = temporary.root
        val src = root.resolve("src").apply { mkdir() }
        repeat(5_001) {
            root.resolve("$it.txt").createNewFile()
            src.resolve("$it.kt").createNewFile()
        }
        val last = java.nio.file.Files.newDirectoryStream(src.toPath()).use { it.last().toFile() }
        last.writeText("needle")
        fun scan(cursor: String? = null) =
            searchWorkspaceFiles(root, "needle", "**/*.kt", false, 0, 20, EmptyCoroutineContext, cursor)
        val first = scan()
        assertTrue(first.matches.isEmpty())
        val next = scan(requireNotNull(first.scanCursor))
        assertEquals("src/${last.name}", next.matches.single().path)
        assertTrue(next.complete)
    }

    @Test fun binaryAndOversizedRulesDoNotHideIncompleteCoverage() {
        val root = temporary.root
        root.resolve("binary.kt").writeText("a\u0000needle")
        root.resolve("ok.kt").writeText("needle")
        fun scan() = searchWorkspaceFiles(root, "needle", "**/*.kt", false, 0, 20, EmptyCoroutineContext)
        assertEquals(1, scan().skipped["binary"])
        root.resolve(".gitignore").writeText("#".repeat(65537))
        val page = scan()
        assertEquals(listOf("ok.kt"), page.matches.map { it.path })
        assertEquals(1, page.skipped["oversized_rules"])
        assertTrue(!page.complete)
    }

    @Test fun ruleReadsShareTheByteBudget() {
        val root = temporary.root
        repeat(129) { root.resolve("dir$it").apply { mkdir() }.resolve(".gitignore").writeText("#".repeat(65536)) }
        fun scan(cursor: String? = null) =
            searchWorkspaceFiles(root, "needle", "**/*.kt", false, 0, 20, EmptyCoroutineContext, cursor)
        val first = scan()
        assertTrue(first.hasMore && first.scannedBytes in 1..8L * 1024 * 1024)
        val next = scan(first.scanCursor)
        assertTrue(next.complete)
        assertEquals(129L * 65536, first.scannedBytes + next.scannedBytes)
    }

    @Test fun escapedOutputFitsToolBudgetAndKeepsEveryLine() {
        val root = temporary.root
        root.resolve("长.kt").writeText(("x" + "\u0001".repeat(4095) + "\n").repeat(8))
        var cursor: String? = null
        val lines = mutableListOf<Int>()
        do {
            val page = searchWorkspaceFiles(root, "x", null, false, 0, 50, EmptyCoroutineContext, cursor)
            assertTrue(page.toToolJson("/workspace", false).toString().length <= 32 * 1024)
            lines += page.matches.map { it.line }
            cursor = page.scanCursor
            assertTrue(lines.size <= 8)
        } while (cursor != null)
        assertEquals((1..8).toList(), lines)
    }

    @Test fun explicitRegexAndSkippedFilesAreReported() {
        val root = temporary.root
        root.resolve("a.kt").writeText("a+b\nAAAb")
        java.io.RandomAccessFile(root.resolve("b.kt"), "rw").use { it.setLength(8L * 1024 * 1024 + 1) }
        val page = searchWorkspaceFiles(root, "a+b", null, true, 0, 20, EmptyCoroutineContext, regex = true)
        assertEquals(listOf(2), page.matches.map { it.line })
        assertEquals(1, page.skipped["oversized"])
        assertTrue(!page.complete && !page.hasMore)
        assertTrue(page.toToolJson("/workspace", false).containsKey("warning"))
    }

    @Test fun lineCursorRestartsOnMutationAndPreservesOffset() {
        val root = temporary.root
        val file = root.resolve("a.kt").apply { writeText("x\nx\nx\nx\nx") }
        fun page(cursor: String? = null, query: String = "x") =
            searchWorkspaceFiles(root, query, null, false, 1, 2, EmptyCoroutineContext, cursor)
        val first = page()
        assertEquals(3, first.nextOffset)
        val cursor = requireNotNull(first.scanCursor)
        assertEquals(listOf(4, 5), page(cursor).matches.map { it.line })
        assertEquals("restart_required", page(cursor).stopReason)
        assertEquals("restart_required", page(page().scanCursor, "other").stopReason)
        val stale = page().scanCursor
        file.appendText("\nx")
        assertEquals("restart_required", page(stale).stopReason)
        val renamed = page().scanCursor
        root.resolve("b.kt").writeText("x")
        assertEquals("restart_required", page(renamed).stopReason)
    }

    @Test fun ignoresGeneratedFilesAndPrioritizesRules() {
        val root = temporary.root
        root.resolve(".gitignore").writeText("*.tmp\n!keep.tmp\n")
        val src = root.resolve("src").apply { mkdir() }
        src.resolve(".gitignore").writeText("private.kt\n")
        for (name in listOf("AGENTS.md", "build.gradle.kts", "a.txt", "src/private.kt", "src/中文.kt", "keep.tmp", "drop.tmp")) {
            root.resolve(name).writeText("needle")
        }
        fun search(file: java.io.File) = searchWorkspaceFiles(file, "needle", null, false, 0, 20, EmptyCoroutineContext)
        assertEquals(listOf("AGENTS.md", "build.gradle.kts", "src/中文.kt", "a.txt", "keep.tmp"),
            search(root).matches.map { it.path })
        assertEquals("drop.tmp", search(root.resolve("drop.tmp")).matches.single().path)
    }

    @Test fun directoryBudgetKeepsAllRemainingEntries() {
        val root = temporary.root
        repeat(10_002) { root.resolve("$it.kt").createNewFile() }
        root.resolve("调用.kt").writeText("val x = WorkspaceCommandManager(1)")
        val target = java.nio.file.Files.newDirectoryStream(root.toPath()).use { stream ->
            stream.last { it.fileName.toString() != "调用.kt" }.toFile()
        }
        target.writeText("class WorkspaceCommandManager(val n: Int)")
        val before = root.snapshot()
        fun pages(query: String): List<WorkspaceSearchPage> {
            val pages = mutableListOf<WorkspaceSearchPage>()
            val pools = ManagementFactory.getMemoryPoolMXBeans().filter { it.type == MemoryType.HEAP }
            pools.forEach { it.resetPeakUsage() }
            val start = System.nanoTime()
            var firstHitUs: Long? = null
            do {
                check(pages.size < 5)
                pages += searchWorkspaceFiles(root, query, "**/*.kt", false, 0, 20,
                    EmptyCoroutineContext, scanCursor = pages.lastOrNull()?.scanCursor)
                if (firstHitUs == null && pages.last().matches.isNotEmpty()) firstHitUs = (System.nanoTime() - start) / 1000
            } while (pages.last().hasMore)
            println("query=$query firstHitUs=$firstHitUs totalUs=${(System.nanoTime() - start) / 1000} " +
                "bytes=${pages.sumOf { it.scannedBytes }} heapPoolPeaksBytes=${pools.sumOf { it.peakUsage.used }}")
            assertTrue("All directory entries must be accounted for", pages.last().complete)
            assertTrue(pages.size > 1)
            return pages
        }
        val definition = pages("class WorkspaceCommandManager(")
        assertTrue(definition.first().matches.isEmpty())
        assertEquals(listOf(target.name), definition.drop(1).flatMap { it.matches }.map { it.path })
        assertEquals(listOf(target.name, "调用.kt"), pages("WorkspaceCommandManager(").flatMap { it.matches }.map { it.path }.sorted())
        assertEquals(before, root.snapshot())
    }

    @Test fun byteBudgetAllowsContinuingAtTheDefinition() {
        val root = temporary.root
        root.resolve("a.kt").writeText("p".repeat(8 * 1024 * 1024))
        root.resolve("z.kt").writeText("package sample\nclass WorkspaceCommandManager(val n: Int)")
        val page = searchWorkspaceFiles(root, "class WorkspaceCommandManager(", "**/*.kt", false, 0, 20, EmptyCoroutineContext)
        assertTrue("Partial search should offer continuation", page.hasMore)
        val next = searchWorkspaceFiles(root, "class WorkspaceCommandManager(", "**/*.kt", false, 0, 20,
            EmptyCoroutineContext, scanCursor = requireNotNull(page.scanCursor))
        assertEquals(listOf("z.kt:2"), next.matches.map { "${it.path}:${it.line}" })
        assertTrue(next.complete)
    }
}
