package heizige.kk.khatkit.app.core.data.db.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.File
import java.lang.reflect.Proxy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Capture actual migration SQL and compare it to Room's generated contract, without a device. */
class CodingRunSchemaTest {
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
