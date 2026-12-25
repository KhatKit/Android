package heizige.kk.khatkit.app.feature.orca.data

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class CliHistoryOpenCodeTest {
    @get:Rule val temp = TemporaryFolder()
    private val reader get() = CliHistoryReader(temp.root, temp.root.resolve("files"))
    private val dbFile get() = temp.root.resolve("root/.local/share/opencode/opencode.db").apply { parentFile!!.mkdirs() }

    @Test fun ordersAndBoundsPartsWithoutExposingToolCallsOrChangingDatabase() {
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { db ->
            db.execSQL("CREATE TABLE session (id TEXT PRIMARY KEY, title TEXT, parent_id TEXT, time_updated INTEGER)")
            db.execSQL("CREATE TABLE message (id TEXT PRIMARY KEY, session_id TEXT, data TEXT, time_created INTEGER)")
            db.execSQL("CREATE TABLE part (id TEXT PRIMARY KEY, message_id TEXT, data TEXT, time_created INTEGER)")
            db.execSQL("INSERT INTO session VALUES ('main','Main',NULL,150),('child','Child','main',200)")
            fun message(id: String, role: String, time: Int, session: String = "main") {
                db.execSQL("INSERT INTO message VALUES (?, ?, ?, ?)", arrayOf<Any>(id, session, """{"role":"$role"}""", time))
            }
            fun part(id: String, message: String, text: String, time: Int, type: String = "text") {
                db.execSQL("INSERT INTO part VALUES (?, ?, ?, ?)", arrayOf<Any>(id, message, """{"type":"$type","text":"$text"}""", time))
            }
            message("u", "user", 1)
            message("a", "assistant", 2)
            message("u2", "user", 3)
            message("agent", "user", 4, "child")
            part("1", "u", "ask", 1)
            part("2", "a", "second", 4)
            part("3", "a", "first", 3)
            part("4", "a", "scratch", 5, "reasoning")
            part("5", "a", "output", 6, "tool")
            part("6", "u2", "ask", 7)
            part("7", "agent", "worker", 8)
            db.execSQL("INSERT INTO part VALUES ('8','a',zeroblob(3000000),9),('9','a','{',10)")
        }
        val original = dbFile.readBytes()
        val entry = reader.read(OrcaCli.OpenCode, since = 150L).single()
        assertEquals("main", entry.id)
        assertEquals("Main", entry.title)
        assertEquals(150L, entry.updatedAt)
        assertEquals(listOf(CliHistoryTurn("ask", "first\nsecond"), CliHistoryTurn("ask", "")), entry.turns)
        assertTrue(reader.read(OrcaCli.OpenCode, since = 151L).isEmpty())
        assertTrue(reader.read(OrcaCli.OpenCode, sessionId = "missing").isEmpty())
        assertArrayEquals(original, dbFile.readBytes())
        Files.createSymbolicLink(dbFile.toPath().resolveSibling("opencode.db-wal"), temp.root.resolve("elsewhere").toPath())
        assertTrue(reader.read(OrcaCli.OpenCode).isEmpty())
    }

    @Test fun readsOpenCodeV2WithInlineUserAndSplitAssistant() {
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { db ->
            db.execSQL("CREATE TABLE session_v2 (id TEXT, time_updated INTEGER)")
            db.execSQL("CREATE TABLE session_message (id TEXT, session_id TEXT, type TEXT, data TEXT, time_created INTEGER, seq INTEGER)")
            db.execSQL("CREATE TABLE session_part (message_id TEXT, session_id TEXT, data TEXT, ordinal INTEGER)")
            db.execSQL("INSERT INTO session_v2 VALUES ('new', 200)")
            db.execSQL("""INSERT INTO session_message VALUES ('a','new','assistant','{"content":[]}',1,2), ('u','new','user','{"text":["go"]}',1,1)""")
            db.execSQL("""INSERT INTO session_part VALUES ('a','new','{"type":"text","text":"done"}',0)""")
        }
        assertEquals(CliHistoryTurn("go", "done"), reader.read(OrcaCli.OpenCode, sessionId = "new").single().turns.single())
    }

    @Test fun corruptionNeverDeletesTheOriginal() {
        val original = "not a SQLite database".repeat(64).toByteArray()
        dbFile.writeBytes(original)
        assertTrue(reader.read(OrcaCli.OpenCode).isEmpty())
        assertArrayEquals(original, dbFile.readBytes())
    }
}
