package heizige.kk.khatkit.app.core.data.db.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Adds only task metadata and execution references; existing messages and FTS triggers stay intact. */
val Migration_38_39 = object : Migration(38, 39) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `coding_runs` (
                `id` TEXT NOT NULL,
                `conversation_id` TEXT NOT NULL,
                `branch_id` TEXT NOT NULL,
                `assistant_id` TEXT NOT NULL,
                `workspace_id` TEXT NOT NULL,
                `project_root` TEXT NOT NULL,
                `cwd` TEXT NOT NULL,
                `goal` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `plan_json` TEXT NOT NULL DEFAULT '[]',
                `constraints_json` TEXT NOT NULL DEFAULT '[]',
                `verification_json` TEXT NOT NULL DEFAULT '[]',
                `repository_state` TEXT,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                `ended_at` INTEGER,
                `reason` TEXT,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_coding_runs_conversation_id_branch_id` ON `coding_runs` (`conversation_id`, `branch_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_coding_runs_status` ON `coding_runs` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_coding_runs_updated_at` ON `coding_runs` (`updated_at`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `coding_run_tools` (
                `run_id` TEXT NOT NULL,
                `tool_call_id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `state` TEXT NOT NULL,
                `session_id` TEXT,
                `exit_code` INTEGER,
                `path` TEXT,
                `content_hash` TEXT,
                `log_path` TEXT,
                `failed` INTEGER NOT NULL DEFAULT 0,
                `error_code` TEXT,
                `created_at` INTEGER NOT NULL,
                `started_at` INTEGER,
                `finished_at` INTEGER,
                PRIMARY KEY(`run_id`, `tool_call_id`),
                FOREIGN KEY(`run_id`) REFERENCES `coding_runs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_coding_run_tools_run_id_created_at` ON `coding_run_tools` (`run_id`, `created_at`)")
    }
}
