package heizige.kk.khatkit.app.feature.announcements.data

import kotlinx.serialization.Serializable

/** Wire contract shared with KodeHeapServer's GET /api/app/announcements. */
@Serializable
data class AppAnnouncement(
    val id: UInt,
    val title: String,
    val content: String,
    val displayMode: String,
    val enabled: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)
