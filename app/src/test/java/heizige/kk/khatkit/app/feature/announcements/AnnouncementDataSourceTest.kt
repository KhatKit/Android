package heizige.kk.khatkit.app.feature.announcements

import heizige.kk.khatkit.app.feature.announcements.data.AnnouncementDataSource
import heizige.kk.khatkit.app.feature.announcements.data.AppAnnouncement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class AnnouncementDataSourceTest {
    private val base = "https://hub.example"
    private val receiptKey = "$base/api/khatkit/app/announcements"
    private val once = AppAnnouncement(1u, "Service notice", "Details", "once", true, 10, 10)
    private val always = once.copy(id = 2u, displayMode = "always", createdAt = 20)

    @Test
    fun fetchingDoesNotAcknowledgeAndConfirmedOnceNoticeStaysReadAcrossSessions() = runBlocking {
        val receipts = mutableMapOf<String, Set<String>>()
        fun newSession() = source(receipts, listOf(once, always))
        val first = newSession()
        repeat(2) { assertEquals(listOf(2u, 1u), first.pending(base).map { it.id }) }
        assertTrue(receipts.isEmpty())

        first.confirm(base, once)
        assertEquals(listOf(always), newSession().pending(base))
        // Editing the same announcement does not create a new once-only notice.
        val edited = source(receipts, listOf(once.copy(content = "Edited", updatedAt = 30), always))
        assertEquals(listOf(always), edited.pending(base))
    }

    @Test
    fun alwaysNoticeReturnsOnNextStartupEvenWhenItsIdWasPreviouslyRead() = runBlocking {
        val receipts = mutableMapOf(receiptKey to setOf(once.id.toString()))
        val changedMode = once.copy(displayMode = "always")
        val session = source(receipts, listOf(changedMode))
        assertEquals(listOf(changedMode), session.pending(base))
        session.confirm(base, changedMode)
        assertEquals(listOf(changedMode), source(receipts, listOf(changedMode)).pending(base))
    }

    @Test
    fun confirmingOneNoticeDoesNotAcknowledgeOthersAndIsIdempotent() = runBlocking {
        val receipts = mutableMapOf<String, Set<String>>()
        val second = once.copy(id = 3u)
        val session = source(receipts, listOf(once, second))
        repeat(2) { session.confirm(base, once) }
        assertEquals(setOf("1"), receipts[receiptKey])
        assertEquals(listOf(second), session.pending(base))
    }

    @Test
    fun receiptsAreIsolatedByHubAndTrailingSlashesAreNormalized() = runBlocking {
        val receipts = mutableMapOf<String, Set<String>>()
        val session = source(receipts, listOf(once))
        session.confirm("  $base///  ", once)
        assertTrue(session.pending("$base/").isEmpty())
        assertEquals(listOf(once), session.pending("https://another-hub.example"))
        assertEquals(setOf(receiptKey), receipts.keys)
    }

    @Test
    fun legacyCommunityReceiptDoesNotHideAnIndependentKhatKitNoticeWithTheSameId() = runBlocking {
        val receipts = mutableMapOf(base to setOf("1"))
        val session = source(receipts, listOf(once))
        assertEquals(listOf(once), session.pending(base))
        session.confirm(base, once)
        assertTrue(session.pending(base).isEmpty())
        assertEquals(setOf("1"), receipts[receiptKey])
        assertEquals(setOf("1"), receipts[base])
    }

    @Test
    fun disabledBlankAndUnknownModeEntriesNeverBlockValidAnnouncements() = runBlocking {
        val entries = listOf(
            once.copy(id = 10u, enabled = false),
            once.copy(id = 11u, title = " "),
            once.copy(id = 12u, content = "\n"),
            once.copy(id = 13u, displayMode = "unsupported"),
            once,
            always,
            always,
        )
        assertEquals(listOf(always, once), source(mutableMapOf(), entries).pending(base))
    }

    @Test
    fun usesKhatKitPublicEndpointAndAcceptsTheServerWireFormat() = runBlocking {
        var requested = ""
        val session = AnnouncementDataSource(
            readSeen = { emptySet() },
            writeSeen = { _, _ -> fail("Fetching must not write receipts") },
            fetch = { url ->
                requested = url
                """[{"id":4294967295,"title":"公告","content":"第一行\n第二行","displayMode":"once","enabled":true,"createdAt":20,"updatedAt":30,"futureField":true}]"""
            },
        )
        val announcement = session.pending("  $base/  ").single()
        assertEquals("$base/api/khatkit/app/announcements", requested)
        assertEquals(UInt.MAX_VALUE, announcement.id)
        assertEquals("第一行\n第二行", announcement.content)
    }

    @Test
    fun emptyResponseDoesNotEraseExistingReceipts() = runBlocking {
        val receipts = mutableMapOf(receiptKey to setOf("1"))
        assertTrue(source(receipts, emptyList()).pending(base).isEmpty())
        assertEquals(setOf("1"), receipts[receiptKey])
    }

    @Test
    fun offlineAndMalformedResponsesDoNotAcknowledgeAnything() = runBlocking {
        var writes = 0
        for (response in listOf<suspend (String) -> String>(
            { throw IOException("offline") },
            { """{"error":"unavailable"}""" },
            { """[{"id":1}]""" },
        )) {
            val session = AnnouncementDataSource({ emptySet() }, { _, _ -> writes++ }, response)
            try {
                session.pending(base)
                fail("The startup host must receive the load failure")
            } catch (_: IOException) {
                // The ViewModel treats a failed startup fetch as no popup.
            } catch (_: SerializationException) {
                // Never turn a partial server response into a read receipt.
            }
        }
        assertEquals(0, writes)
    }

    @Test
    fun cancelledStartupDoesNotAcknowledgeAnnouncements() = runBlocking {
        var writes = 0
        val session = AnnouncementDataSource(
            { emptySet() },
            { _, _ -> writes++ },
            { throw CancellationException("Activity destroyed") },
        )
        try {
            session.pending(base)
            fail("Cancellation must propagate")
        } catch (_: CancellationException) {
            assertEquals(0, writes)
        }
    }

    private fun source(
        receipts: MutableMap<String, Set<String>>,
        announcements: List<AppAnnouncement>,
    ) = AnnouncementDataSource(
        readSeen = { receipts[it].orEmpty() },
        writeSeen = { hub, ids -> receipts[hub] = ids },
        fetch = { Json.encodeToString(announcements) },
    )
}
