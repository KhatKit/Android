package heizige.kk.khatkit.app.feature.settings.data

import heizige.kk.khatkit.app.core.data.db.entity.ManagedFileEntity
import java.util.concurrent.TimeUnit

internal enum class StorageFileType(val icon: String) {
    ALL("folder-open-outline"),
    IMAGES("image-outline"),
    VIDEOS("videocam-outline"),
    AUDIO("musical-notes-outline"),
    DOCUMENTS("document-text-outline");

    fun matches(file: ManagedFileEntity): Boolean = this == ALL || this == fromMimeType(file.mimeType)

    companion object {
        fun fromMimeType(mimeType: String): StorageFileType = when {
            mimeType.startsWith("image/", ignoreCase = true) -> IMAGES
            mimeType.startsWith("video/", ignoreCase = true) -> VIDEOS
            mimeType.startsWith("audio/", ignoreCase = true) -> AUDIO
            else -> DOCUMENTS
        }
    }
}

internal enum class CleanRange(val days: Int?) {
    DAYS_7(7),
    DAYS_14(14),
    DAYS_30(30),
    ALL(null),
}

/** Search registered metadata only; every token must match the name or MIME type. */
internal fun searchStorageFiles(
    files: List<ManagedFileEntity>,
    type: StorageFileType,
    query: String,
): List<ManagedFileEntity> {
    val terms = query.trim().split(Regex("[\\s\\u3000]+")).filter(String::isNotBlank)
    return files.filter { file ->
        type.matches(file) && terms.all { term ->
            file.displayName.contains(term, ignoreCase = true) ||
                file.mimeType.contains(term, ignoreCase = true)
        }
    }
}

internal data class StorageCleanup(
    val cutoffMillis: Long?,
    val fileIds: List<Long>,
    val totalBytes: Long,
) {
    val fileCount: Int get() = fileIds.size
}

/** Preview and deletion share these registered IDs; later uploads and untracked files stay intact. */
internal fun storageCleanup(
    files: List<ManagedFileEntity>,
    range: CleanRange,
    referenceMillis: Long,
): StorageCleanup {
    val cutoff = range.days?.let { referenceMillis - TimeUnit.DAYS.toMillis(it.toLong()) }
    val matching = files.filter { cutoff == null || it.createdAt < cutoff }
    return StorageCleanup(cutoff, matching.map { it.id }, matching.sumOf { it.sizeBytes.coerceAtLeast(0L) })
}
