package heizige.kk.khatkit.app.core.data.db

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import heizige.kk.khatkit.app.core.data.db.migrations.Migration_6_7
import heizige.kk.khatkit.app.core.data.db.migrations.Migration_11_12
import java.io.File
import heizige.kk.khatkit.app.core.data.db.migrations.Migration_13_14
import heizige.kk.khatkit.app.core.data.db.migrations.Migration_14_15
import heizige.kk.khatkit.app.core.data.db.migrations.Migration_15_16
import heizige.kk.khatkit.app.core.data.db.migrations.Migration_25_26
import heizige.kk.khatkit.app.core.data.db.migrations.Migration_27_28
import heizige.kk.khatkit.app.core.data.db.migrations.Migration_30_31
import heizige.kk.khatkit.app.core.data.db.migrations.Migration_31_32
import heizige.kk.khatkit.app.core.data.db.migrations.Migration_32_33
import heizige.kk.khatkit.app.core.data.db.migrations.Migration_33_34
import heizige.kk.khatkit.app.core.data.db.migrations.Migration_34_35
import heizige.kk.khatkit.app.core.data.db.migrations.Migration_35_36
import heizige.kk.khatkit.app.core.data.db.migrations.Migration_36_37
import heizige.kk.khatkit.app.core.data.db.migrations.Migration_38_39
import heizige.kk.khatkit.app.core.data.db.migrations.Migration_39_40
import heizige.kk.khatkit.app.core.data.db.migrations.Migration_40_41

/** Shared schema, migrations and extensions for the app and staged backup validation. */
internal object AppDatabaseFactory {
    fun create(context: Context, name: String = SQLiteConfiguration.DATABASE_NAME): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, name)
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addMigrations(
                Migration_6_7, Migration_11_12, Migration_13_14,
                Migration_14_15, Migration_15_16, Migration_25_26, Migration_27_28,
                // C1-D 30→31：新建 group_runs + memory_chunks 增 role_id（显式迁移，见 Migration_30_31.kt）
                Migration_30_31,
                // C1-P 31→32：ConversationEntity 增 group_cards（导入的角色卡元数据，见 Migration_31_32.kt）
                Migration_31_32,
                Migration_32_33,
                Migration_33_34,
                Migration_34_35,
                Migration_35_36,
                Migration_36_37,
                Migration_38_39,
                Migration_39_40,
                Migration_40_41,
            )
            .addCallback(object : RoomDatabase.Callback() {
                override fun onOpen(db: SupportSQLiteDatabase) {
                    // 旧版本搜索用 jieba 分词，会把词典解压到这里（约 14MB），现在不再需要
                    File(context.filesDir, "simple_dict").takeIf { it.exists() }?.deleteRecursively()
                    db.execSQL(
                        """
                        CREATE VIRTUAL TABLE IF NOT EXISTS message_fts USING fts5(
                            text,
                            node_id UNINDEXED,
                            message_id UNINDEXED,
                            conversation_id UNINDEXED,
                            title UNINDEXED,
                            update_at UNINDEXED,
                            tokenize = 'simple'
                        )
                        """.trimIndent()
                    )
                    // A2: 外部内容 FTS5 + 触发器同步（旧 memory_fts 随 MemoryEntity 一起废弃）
                    db.execSQL("DROP TABLE IF EXISTS memory_fts")
                    db.execSQL(
                        """
                        CREATE VIRTUAL TABLE IF NOT EXISTS memory_chunk_fts USING fts5(
                            content,
                            content='memory_chunks', content_rowid='id',
                            tokenize='unicode61 remove_diacritics 2'
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TRIGGER IF NOT EXISTS memory_chunks_ai AFTER INSERT ON memory_chunks BEGIN
                          INSERT INTO memory_chunk_fts(rowid, content) VALUES (new.id, new.content);
                        END
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TRIGGER IF NOT EXISTS memory_chunks_ad AFTER DELETE ON memory_chunks BEGIN
                          INSERT INTO memory_chunk_fts(memory_chunk_fts, rowid, content)
                          VALUES ('delete', old.id, old.content);
                        END
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TRIGGER IF NOT EXISTS memory_chunks_au AFTER UPDATE OF content ON memory_chunks BEGIN
                          INSERT INTO memory_chunk_fts(memory_chunk_fts, rowid, content)
                          VALUES ('delete', old.id, old.content);
                          INSERT INTO memory_chunk_fts(rowid, content) VALUES (new.id, new.content);
                        END
                        """.trimIndent()
                    )
                    // 确保 FTS 覆盖迁移过来的历史行（触发器只管迁移后的增量）
                    db.execSQL(
                        """
                        INSERT INTO memory_chunk_fts(rowid, content)
                        SELECT id, content FROM memory_chunks
                        WHERE id NOT IN (SELECT rowid FROM memory_chunk_fts)
                        """.trimIndent()
                    )
                    // sqlite-vector：注册向量列（失败静默，检索层有 Kotlin 暴力余弦兜底）
                    MemoryVectorIndex.ensure(db, context)
                }
            })
            .openHelperFactory(SQLiteConfiguration.openHelperFactory(context))
            .build()
}
