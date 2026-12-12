package heizige.kk.khatkit.app.core.data.db.migrations

import android.app.Application
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import heizige.kk.khatkit.app.core.data.db.AppDatabase
import heizige.kk.khatkit.app.feature.chat.data.CodingRunRepository
import java.io.File
import java.lang.reflect.Proxy
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Capture actual migration SQL and compare it to Room's generated contract, without a device. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class CodingRunSchemaTest {
    @Test
    fun `Room upgrades completed and pending branches without claiming verification`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val name = "coding-upgrade.db"
        val schema = Json.parseToJsonElement(
            File("schemas/heizige.kk.khatkit.app.core.data.db.AppDatabase/40.json").readText(),
        ).jsonObject.getValue("database").jsonObject
        context.openOrCreateDatabase(name, 0, null).use { db ->
            for (entry in schema.getValue("entities").jsonArray) {
                val entity = entry.jsonObject
                val table = entity.getValue("tableName").jsonPrimitive.content
                fun create(sql: String) = db.execSQL(sql.replace("\${TABLE_NAME}", table))
                create(entity.getValue("createSql").jsonPrimitive.content)
                entity["indices"]?.jsonArray?.forEach { create(it.jsonObject.getValue("createSql").jsonPrimitive.content) }
            }
            for ((id, status) in listOf("a" to "completed", "b" to "waiting_approval")) {
                db.execSQL(
                    """INSERT INTO coding_runs (id, conversation_id, branch_id, assistant_id, workspace_id,
                       project_root, cwd, goal, status, verification_json, created_at, updated_at)
                       VALUES (?, 'chat', ?, 'assistant', 'ws', '/workspace', '/workspace', 'fix', ?, '["test"]', 1, 2)""",
                    arrayOf(id, "branch-$id", status),
                )
                db.execSQL(
                    """INSERT INTO coding_run_tools (run_id, tool_call_id, name, state, created_at)
                       VALUES (?, 'shared', ?, ?, 1)""",
                    arrayOf(id, "tool-$id", if (id == "a") "completed" else "not_started"),
                )
            }
            db.version = 40
        }
        val database = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(Migration_40_41).build()
        try {
                val runs = CodingRunRepository(database)
                for (id in listOf("a", "b")) {
                    val run = requireNotNull(runs.latestForBranch("chat", "branch-$id"))
                    assertEquals(id, run.id)
                    assertEquals(listOf("test"), run.verificationCriteria)
                    assertEquals("NOT_RUN", run.verification.status.name)
                    assertEquals(if (id == "a") "completed" else "waiting_approval", run.status.wireName)
                    assertEquals("tool-$id", run.tools.single().name)
                    assertEquals("shared", run.tools.single().toolCallId)
                    assertEquals(if (id == "a") "completed" else "not_started", run.tools.single().state.wireName)
                }
        } finally {
            database.close()
        }
        val factory = File("src/main/java/heizige/kk/khatkit/app/core/data/db/AppDatabaseFactory.kt").readText()
        assertTrue(factory.substringAfter(".addMigrations(").contains("Migration_40_41"))
    }

    @Test
    fun `explicit migration exactly matches Room tables and indexes`() {
        val statements = mutableListOf<String>()
        val database = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            if (method.name == "execSQL") {
                statements += args!![0] as String
                null
            } else error("Unexpected database call: ${method.name}")
        } as SupportSQLiteDatabase
        Migration_38_39.migrate(database)
        val schema = Json.parseToJsonElement(
            File("schemas/heizige.kk.khatkit.app.core.data.db.AppDatabase/39.json").readText(),
        ).jsonObject.getValue("database").jsonObject
        val tables = schema.getValue("entities").jsonArray.map { it.jsonObject }
            .filter { it.getValue("tableName").jsonPrimitive.content.startsWith("coding_") }
        assertEquals(2, tables.size)
        val expected = tables.flatMap { entity ->
            val table = entity.getValue("tableName").jsonPrimitive.content
            listOf(entity.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table)) +
                entity.getValue("indices").jsonArray.map { index ->
                    index.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table)
                }
        }
        assertEquals(expected.map(::canonical).toSet(), statements.map(::canonical).toSet())
        assertEquals(expected.size, statements.size)
        assertFalse(statements.any { Regex("DROP|ALTER|DELETE", RegexOption.IGNORE_CASE).containsMatchIn(it.substringBefore("FOREIGN KEY")) })
        assertTrue(statements.any { it.contains("CREATE UNIQUE INDEX") && it.contains("conversation_id") && it.contains("branch_id") })
        assertTrue(statements.any { it.contains("ON DELETE CASCADE") && it.contains("coding_run_tools") })
    }

    @Test
    fun `factory registers explicit migration without changing previous schema`() {
        assertEquals(38, Migration_38_39.startVersion)
        assertEquals(39, Migration_38_39.endVersion)
        val factory = File("src/main/java/heizige/kk/khatkit/app/core/data/db/AppDatabaseFactory.kt").readText()
        assertTrue(factory.substringAfter(".addMigrations(").contains("Migration_38_39"))
        val old = File("schemas/heizige.kk.khatkit.app.core.data.db.AppDatabase/38.json").readText()
        assertFalse(old.contains("\"tableName\": \"coding_runs\""))
    }

    private fun canonical(sql: String): String =
        sql.replace("`", "").replace(Regex("\\s+"), "").lowercase()
}
