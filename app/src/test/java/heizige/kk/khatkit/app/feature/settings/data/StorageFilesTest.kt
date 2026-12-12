package heizige.kk.khatkit.app.feature.settings.data

import heizige.kk.khatkit.app.core.data.db.entity.ManagedFileEntity
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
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

    @Test
    fun searchMatchesEveryTokenAcrossFileNameAndMimeWithoutChangingOrder() = runBlocking {
        val files = listOf(
            file(id = 1, mime = "image/png").copy(displayName = "Weekend PHOTO.PNG"),
            file(id = 2, mime = "image/jpeg").copy(displayName = "Weekend photo.jpg"),
            file(id = 3, mime = "application/pdf").copy(displayName = "Weekend notes.pdf"),
        )
        assertEquals(listOf(1L), searchStorageFiles(files, StorageFileType.ALL, "PHOTO png").map { it.id })
        assertEquals(listOf(1L, 2L), searchStorageFiles(files, StorageFileType.ALL, "weekend image").map { it.id })
        assertEquals(3, files.size)
    }

    @Test
    fun searchCombinesTheActiveTypeFilterWithUnicodeWhitespace() = runBlocking {
        val files = listOf(
            file(id = 1).copy(displayName = "旅行 照片.png"),
            file(id = 2, mime = "application/pdf").copy(displayName = "旅行 照片.pdf"),
        )
        assertEquals(
            listOf(1L),
            searchStorageFiles(files, StorageFileType.IMAGES, " \t旅行　照片\n").map { it.id },
        )
        assertEquals(emptyList<ManagedFileEntity>(), searchStorageFiles(files, StorageFileType.VIDEOS, "旅行"))
    }

    @Test
    fun blankSearchReturnsTheSelectedTypeAndMissingSearchReturnsNoFiles() = runBlocking {
        val files = listOf(file(id = 1), file(id = 2, mime = "audio/ogg"))
        assertEquals(listOf(2L), searchStorageFiles(files, StorageFileType.AUDIO, "　 ").map { it.id })
        assertEquals(files, searchStorageFiles(files, StorageFileType.ALL, ""))
        assertEquals(emptyList<ManagedFileEntity>(), searchStorageFiles(files, StorageFileType.ALL, "not found"))
    }

    @Test
    fun overviewReusesDaoOrderAndBoundsTheGalleryWithoutLosingBrowserImages() = runBlocking {
        val files = (1L..12L).map { id -> file(id = id, createdAt = now - id, bytes = id) } +
            file(id = 13, bytes = -1, mime = "application/pdf")
        val overview = storageFileOverview(files)
        assertEquals(files, overview.files)
        assertEquals((1L..12L).toList(), overview.images.map { it.id })
        assertEquals((1L..8L).toList(), overview.recentImages.map { it.id })
        assertEquals(78L, overview.totalBytes)
    }

    @Test
    fun staleSearchStopsReadingTheListWhenItsJobIsCancelled() = runBlocking {
        val scanJob = Job()
        var reads = 0
        val files = object : AbstractList<ManagedFileEntity>() {
            override val size = 100_000
            override fun get(index: Int): ManagedFileEntity {
                reads++
                if (reads == 4) scanJob.cancel()
                return file(id = index.toLong())
            }
        }
        var cancelled = false
        try {
            withContext(scanJob) { searchStorageFiles(files, StorageFileType.ALL, "missing") }
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
        assertEquals(4, reads)
    }

    private fun file(
        id: Long = 1,
        createdAt: Long = now,
        updatedAt: Long = createdAt,
        bytes: Long = 100,
        mime: String = "image/png",
    ) = ManagedFileEntity(id, "upload", "upload/test.png", "test.png", mime, bytes, createdAt, updatedAt)
}
