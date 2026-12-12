package heizige.kk.khatkit.app.core.data.db.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val Migration_40_41 = object : Migration(40, 41) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // verification_json holds legacy acceptance notes, never proof of execution.
        db.execSQL("ALTER TABLE `coding_runs` ADD COLUMN `verification_report` TEXT")
    }
}
