package heizige.kk.khatkit.app.feature.settings.data

import heizige.kk.khatkit.app.core.data.db.entity.ManagedFileEntity
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageFilesTest {
    private val now = TimeUnit.DAYS.toMillis(100)

    @Test
    fun cleanupExcludesExactCutoffAndUsesCreatedTime() {
        val cutoff = now - TimeUnit.DAYS.toMillis(7)
        val files = listOf(
            file(id = 1, createdAt = cutoff - 1, updatedAt = now, bytes = 1024),
            file(id = 2, createdAt = cutoff, bytes = 2048),
            file(id = 3, createdAt = now, updatedAt = cutoff - 1, bytes = 4096),
        )
        val cleanup = storageCleanup(files, CleanRange.DAYS_7, now)
        assertEquals(cutoff, cleanup.cutoffMillis)
        assertEquals(1, cleanup.fileCount)
        assertEquals(listOf(1L), cleanup.fileIds)
        assertEquals(1024L, cleanup.totalBytes)
    }

    @Test
    fun allFilesIncludesRecentUploadsAndIgnoresInvalidNegativeSizes() {
        val cleanup = storageCleanup(listOf(file(bytes = -1), file(bytes = 512)), CleanRange.ALL, now)
        assertEquals(null, cleanup.cutoffMillis)
        assertEquals(2, cleanup.fileCount)
        assertEquals(512L, cleanup.totalBytes)
    }

    @Test
    fun noMatchingFilesReportsZeroBytes() {
        val cleanup = storageCleanup(listOf(file(createdAt = now)), CleanRange.DAYS_30, now)
        assertEquals(0, cleanup.fileCount)
        assertEquals(0L, cleanup.totalBytes)
    }

    @Test
    fun cleanupSnapshotExcludesLaterUploadsAndNeverMutatesTheInput() {
        val registered = mutableListOf(file(id = 1, bytes = 512))
        val snapshot = storageCleanup(registered, CleanRange.ALL, now)
        registered.add(file(id = 2, bytes = 1024))
        assertEquals(listOf(1L), snapshot.fileIds)
        assertEquals(1, snapshot.fileCount)
        assertEquals(512L, snapshot.totalBytes)
        assertEquals(2, registered.size)
    }

    @Test
    fun mediaFiltersAreCaseInsensitiveAndDocumentsIncludeOtherTypes() {
        assertTrue(StorageFileType.IMAGES.matches(file(mime = "IMAGE/PNG")))
        assertTrue(StorageFileType.VIDEOS.matches(file(mime = "video/mp4")))
        assertTrue(StorageFileType.AUDIO.matches(file(mime = "audio/ogg")))
        assertTrue(StorageFileType.DOCUMENTS.matches(file(mime = "application/pdf")))
        assertTrue(StorageFileType.DOCUMENTS.matches(file(mime = "text/plain")))
        assertTrue(StorageFileType.ALL.matches(file(mime = "application/octet-stream")))
        assertFalse(StorageFileType.DOCUMENTS.matches(file(mime = "image/png")))
    }

    private fun file(
        id: Long = 1,
        createdAt: Long = now,
        updatedAt: Long = createdAt,
        bytes: Long = 100,
        mime: String = "image/png",
    ) = ManagedFileEntity(id, "upload", "upload/test.png", "test.png", mime, bytes, createdAt, updatedAt)
}
