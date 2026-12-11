package heizige.kk.khatkit.app.feature.chat

import heizige.kk.khatkit.app.feature.chat.data.CODING_FILE_ABSENT_SHA256
import heizige.kk.khatkit.app.feature.chat.data.CodingChangeConflictException
import heizige.kk.khatkit.app.feature.chat.data.CodingChangeFileRepository
import heizige.kk.khatkit.app.feature.chat.data.CodingChangeState
import heizige.kk.khatkit.app.feature.chat.data.CodingFileChange
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission

class CodingChangeFileRepositoryTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val workspaceId = "workspace"
    private val runId = "run-with-existing-dirty-files"
    private val logicalPath = "/workspace/源码/main.kt"
    private val json = Json { encodeDefaults = true }

    @Test
    fun `undo preserves original dirty content and file permissions without git`() {
        val files = files()
        files.target.writeText("用户原有修改\n")
        val permissions = setOf(
            PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE,
            PosixFilePermission.OWNER_EXECUTE,
        )
        Files.setPosixFilePermissions(files.target.toPath(), permissions)
        val initial = files.store.snapshot(logicalPath, files.target)
        val change = files.write("用户原有修改\n助手修改\n", initial.sha256)
        assertEquals(CodingChangeState.APPLIED, change.state)
        assertNotEquals(change.beforeSha256, change.afterSha256)
        assertEquals(permissions, Files.getPosixFilePermissions(files.target.toPath()))
        val review = files.store.review(workspaceId, runId, change.id)
        assertTrue(review.inline)
        assertEquals(initial.text, review.beforeText)
        assertEquals("用户原有修改\n助手修改\n", review.afterText)
        assertFalse(File(files.project, "coding_changes").exists())
        assertEquals(CodingChangeState.REVERTED, files.store.revert(workspaceId, runId, change.id, files.target).state)
        assertEquals(initial.text, files.target.readText())
        assertEquals(permissions, Files.getPosixFilePermissions(files.target.toPath()))
    }

    @Test
    fun `creating then undoing removes only the created file and is idempotent`() {
        val files = files()
        val sibling = File(files.target.parentFile, "user.txt").apply { writeText("keep") }
        assertFalse(files.store.snapshot(logicalPath, files.target).exists)
        val change = files.write("new", CODING_FILE_ABSENT_SHA256)
        assertFalse(change.beforeExists)
        assertEquals("", files.store.review(workspaceId, runId, change.id).beforeText)
        files.store.revert(workspaceId, runId, change.id, files.target)
        assertFalse(files.target.exists())
        assertEquals("keep", sibling.readText())
        files.store.revert(workspaceId, runId, change.id, files.target)
        assertFalse(files.target.exists())
        assertTrue(files.target.parentFile.isDirectory)
    }

    @Test
    fun `stale expected content is rejected without modifying a newer user edit`() {
        val files = files()
        files.target.writeText("original")
        val initial = files.store.snapshot(logicalPath, files.target)
        files.target.writeText("user edited after read")
        val failure = expectConflict { files.write("assistant", initial.sha256) }
        assertEquals("content_changed", failure.code)
        assertEquals("user edited after read", files.target.readText())
        assertTrue(files.store.recorded(workspaceId, runId).isEmpty())
    }

    @Test
    fun `revert refuses later edits and retains private before and after evidence`() {
        val files = files()
        files.target.writeText("before")
        val change = files.write("assistant", files.store.snapshot(logicalPath, files.target).sha256)
        files.target.writeText("later user edit")
        val failure = expectConflict { files.store.revert(workspaceId, runId, change.id, files.target) }
        assertEquals("content_changed", failure.code)
        assertEquals("later user edit", files.target.readText())
        assertEquals(CodingChangeState.CONFLICT, files.store.recorded(workspaceId, runId).single().state)
        assertEquals("before", files.store.review(workspaceId, runId, change.id).beforeText)
        assertEquals("assistant", files.store.review(workspaceId, runId, change.id).afterText)
    }

    @Test
    fun `same file changes can only be undone from newest to oldest`() {
        val files = files()
        files.target.writeText("base")
        val first = files.write("first", files.store.snapshot(logicalPath, files.target).sha256)
        val second = files.write("second", first.afterSha256)
        assertEquals("newer_change_exists", expectConflict {
            files.store.revert(workspaceId, runId, first.id, files.target)
        }.code)
        assertEquals("second", files.target.readText())
        files.store.revert(workspaceId, runId, second.id, files.target)
        assertEquals("first", files.target.readText())
        files.store.revert(workspaceId, runId, first.id, files.target)
        assertEquals("base", files.target.readText())
    }

    @Test
    fun `prepared write is reconciled from content without replaying any mutation`() {
        val files = files()
        files.target.writeText("before")
        val change = files.write("after", files.store.snapshot(logicalPath, files.target).sha256)
        val prepared = change.copy(state = CodingChangeState.PREPARED, appliedAt = null, reason = null)
        files.persist(prepared)
        files.target.writeText("before")
        assertEquals(CodingChangeState.PREPARED, files.reconcile().single().state)
        assertEquals("before", files.target.readText())
        files.persist(prepared)
        files.target.writeText("after")
        assertEquals(CodingChangeState.APPLIED, files.reconcile().single().state)
        files.persist(prepared)
        files.target.writeText("unrelated")
        assertEquals(CodingChangeState.UNKNOWN, files.reconcile().single().state)
        assertEquals("unrelated", files.target.readText())
    }

    @Test
    fun `interrupted undo keeps its direction even while the project is unavailable`() {
        val files = files()
        files.target.writeText("before")
        val change = files.write("after", files.store.snapshot(logicalPath, files.target).sha256)
        files.persist(change.copy(state = CodingChangeState.PREPARED, reason = "revert_prepared"))
        val recorded = files.store.recorded(workspaceId, runId)
        val unavailable = files.store.reconcile(workspaceId, runId, recorded.map { it.id }, emptyMap()).single()
        assertEquals(CodingChangeState.UNKNOWN, unavailable.state)
        files.target.writeText("before")
        assertEquals(CodingChangeState.REVERTED, files.reconcile().single().state)
        assertEquals("before", files.target.readText())
    }

    @Test
    fun `journal is bound to its original workspace and rejects traversal IDs`() {
        val files = files()
        files.write("created", CODING_FILE_ABSENT_SHA256)
        assertEquals("workspace_mismatch", expectConflict {
            files.store.recorded("other", runId)
        }.code)
        expectFailure { files.store.recorded(workspaceId, "../escape") }
        expectFailure { files.store.recorded(workspaceId, "/absolute") }
        expectFailure { files.store.revert(workspaceId, runId, "../change", files.target) }
        assertEquals("created", files.target.readText())
    }

    @Test
    fun `entry and storage budgets reject further writes before project changes`() {
        val files = files(maxEntries = 1)
        val first = files.write("first", CODING_FILE_ABSENT_SHA256)
        expectFailure { files.write("second", first.afterSha256) }
        assertEquals("first", files.target.readText())
        val small = files(maxRunBytes = 600)
        expectFailure { small.write("new", CODING_FILE_ABSENT_SHA256) }
        assertFalse(small.target.exists())
    }

    @Test
    fun `oversized and binary files fail explicitly and large review is unavailable`() {
        val files = files()
        files.target.writeBytes(byteArrayOf(0, 1, 2))
        expectFailure { files.store.snapshot(logicalPath, files.target) }
        files.target.writeBytes(byteArrayOf(0xC3.toByte(), 0x28))
        expectFailure { files.store.snapshot(logicalPath, files.target) }
        files.target.writeBytes(ByteArray(2 * 1024 * 1024 + 1) { 65 })
        expectFailure { files.store.snapshot(logicalPath, files.target) }
        files.target.delete()
        val change = files.write("x".repeat(128 * 1024 + 1), CODING_FILE_ABSENT_SHA256)
        val review = files.store.review(workspaceId, runId, change.id)
        assertFalse(review.inline)
        assertEquals("review_size_limit", review.reason)
        assertEquals(null, review.beforeText)
        assertEquals(null, review.afterText)
    }

    @Test
    fun `missing snapshots are visible and never guessed from current content`() {
        val files = files()
        val change = files.write("created", CODING_FILE_ABSENT_SHA256)
        File(files.journal, "$runId/${change.id}/before.txt").delete()
        assertFalse(files.store.review(workspaceId, runId, change.id).inline)
        files.persist(change.copy(state = CodingChangeState.PREPARED, appliedAt = null))
        assertEquals(CodingChangeState.UNKNOWN, files.reconcile().single().state)
        assertEquals("created", files.target.readText())
        expectConflict { files.store.revert(workspaceId, runId, change.id, files.target) }
    }

    @Test
    fun `replacing a resolved parent with symlink cannot write to another directory`() {
        val files = files()
        val outside = temporary.newFolder("outside")
        val initial = files.store.snapshot(logicalPath, files.target)
        assertTrue(files.target.parentFile.delete())
        Files.createSymbolicLink(files.target.parentFile.toPath(), outside.toPath())
        expectFailure { files.write("escaped", initial.sha256) }
        assertFalse(File(outside, files.target.name).exists())
    }

    private fun files(
        maxRunBytes: Long = 32L * 1024 * 1024,
        maxEntries: Int = 128,
    ): Fixture {
        val project = temporary.newFolder()
        val journal = temporary.newFolder()
        val parent = File(project, "源码").apply { mkdir() }
        return Fixture(
            project, journal, File(parent, "main.kt"),
            CodingChangeFileRepository(journal, maxRunBytes = maxRunBytes, maxEntries = maxEntries),
        )
    }

    private inner class Fixture(
        val project: File,
        val journal: File,
        val target: File,
        val store: CodingChangeFileRepository,
    ) {
        fun write(text: String, expected: String): CodingFileChange =
            store.write(workspaceId, runId, logicalPath, target, text, expected)

        fun persist(change: CodingFileChange) {
            File(journal, "$runId/${change.id}/change.json").writeText(json.encodeToString(change))
        }

        fun reconcile(): List<CodingFileChange> {
            val recorded = store.recorded(workspaceId, runId)
            return store.reconcile(workspaceId, runId, recorded.map { it.id }, mapOf(logicalPath to target))
        }
    }

    private fun expectConflict(block: () -> Unit): CodingChangeConflictException {
        try {
            block()
            throw AssertionError("Expected a content/attribution conflict")
        } catch (e: CodingChangeConflictException) {
            return e
        }
    }

    private fun expectFailure(block: () -> Unit) {
        try {
            block()
            throw AssertionError("Expected operation to be rejected")
        } catch (_: IllegalStateException) {
        } catch (_: IllegalArgumentException) {
        } catch (_: java.nio.charset.CharacterCodingException) {
        }
    }
}
