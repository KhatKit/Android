package heizige.kk.khatkit.app.core.data.db.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.File
import java.lang.reflect.Proxy
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class CardRunSourceMigrationTest {
    @Test fun sourceMigrationPreservesHistoricalRecordsAndAddsRoomIndex() {
        val statements = mutableListOf<String>()
        val database = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader, arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            check(method.name == "execSQL")
            statements += args!![0] as String
            null
        } as SupportSQLiteDatabase
        Migration_39_40.migrate(database)
        assertEquals(listOf(
            "ALTER TABLE `card_runs` ADD COLUMN `conversation_id` TEXT",
            "CREATE INDEX IF NOT EXISTS `index_card_runs_conversation_id_started_at` ON `card_runs` (`conversation_id`, `started_at`)",
        ), statements)
        val schema = Json.parseToJsonElement(File("schemas/heizige.kk.khatkit.app.core.data.db.AppDatabase/40.json").readText())
            .jsonObject.getValue("database").jsonObject
        val table = schema.getValue("entities").jsonArray.map { it.jsonObject }
            .single { it.getValue("tableName").jsonPrimitive.content == "card_runs" }
        val source = table.getValue("fields").jsonArray.map { it.jsonObject }
            .single { it.getValue("columnName").jsonPrimitive.content == "conversation_id" }
        assertFalse(source["notNull"]?.jsonPrimitive?.boolean ?: false)
        assertTrue(table.getValue("indices").jsonArray.any {
            it.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", "card_runs") == statements[1]
        })
        assertTrue(File("src/main/java/heizige/kk/khatkit/app/core/data/db/AppDatabaseFactory.kt").readText()
            .substringAfter(".addMigrations(").contains("Migration_39_40"))
    }
}
