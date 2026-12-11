package heizige.kk.khatkit.app.feature.announcements.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import heizige.kk.khatkit.app.core.data.ai.tools.KhatKitToolProvider
import heizige.kk.khatkit.common.http.okhttp.OkHttpClient
import heizige.kk.khatkit.common.http.okhttp.Request
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AnnouncementRepository @Inject constructor(
    @ApplicationContext context: Context,
    client: OkHttpClient,
    private val provider: KhatKitToolProvider,
) {
    private val preferences = context.getSharedPreferences("khatkit_announcements", Context.MODE_PRIVATE)
    private val client = client.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()
    private val source = AnnouncementDataSource(
        readSeen = { base -> preferences.getStringSet(base, emptySet()).orEmpty().toSet() },
        writeSeen = { base, ids -> preferences.edit().putStringSet(base, ids).apply() },
        fetch = { url ->
            client.newCall(Request.Builder().url(url).get().build()).await().use { response ->
                if (!response.isSuccessful) throw IOException("Announcement endpoint returned HTTP ${response.code}")
                response.body.string()
            }
        },
    )

    internal fun baseUrl(): String = provider.hubBaseUrl.trim().trimEnd('/')

    internal suspend fun pending(base: String): List<AppAnnouncement> =
        withContext(Dispatchers.IO) { source.pending(base) }

    internal fun confirm(base: String, announcement: AppAnnouncement) {
        source.confirm(base, announcement)
    }
}

/** The transport and read receipts can be exercised on the JVM without Android. */
internal class AnnouncementDataSource(
    private val readSeen: (String) -> Set<String>,
    private val writeSeen: (String, Set<String>) -> Unit,
    private val fetch: suspend (String) -> String,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun pending(base: String): List<AppAnnouncement> {
        val endpoint = endpoint(base)
        val announcements = json.decodeFromString<List<AppAnnouncement>>(
            fetch(endpoint),
        )
        val seen = readSeen(endpoint)
        return announcements
            .filter {
                it.enabled && it.title.isNotBlank() && it.content.isNotBlank() &&
                    (it.displayMode == "always" || (it.displayMode == "once" && it.id.toString() !in seen))
            }
            .sortedByDescending { it.createdAt }
            .distinctBy { it.id }
    }

    fun confirm(base: String, announcement: AppAnnouncement) {
        if (announcement.displayMode != "once") return
        val endpoint = endpoint(base)
        writeSeen(endpoint, readSeen(endpoint) + announcement.id.toString())
    }

    // Include the product path so legacy community receipts cannot hide KhatKit notices.
    private fun endpoint(base: String): String =
        "${base.trim().trimEnd('/')}/api/khatkit/app/announcements"
}
