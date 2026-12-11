package heizige.kk.khatkit.app.core.data.db.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Add a nullable source link; standalone and historical runs retain their data and have no source. */
val Migration_39_40 = object : Migration(39, 40) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `card_runs` ADD COLUMN `conversation_id` TEXT")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_card_runs_conversation_id_started_at` ON `card_runs` (`conversation_id`, `started_at`)")
    }
}
