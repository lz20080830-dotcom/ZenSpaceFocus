package com.zenspace.focus.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.zenspace.focus.data.local.dao.FocusSessionDao
import com.zenspace.focus.data.local.dao.QuoteDao
import com.zenspace.focus.data.local.dao.ScheduledFocusDao
import com.zenspace.focus.data.local.dao.WhitelistDao
import com.zenspace.focus.data.local.entity.FocusSessionEntity
import com.zenspace.focus.data.local.entity.QuoteEntity
import com.zenspace.focus.data.local.entity.ScheduledFocusEntity
import com.zenspace.focus.data.local.entity.WhitelistSpaceAppEntity
import com.zenspace.focus.data.local.entity.WhitelistSpaceEntity

@Database(
    entities = [
        FocusSessionEntity::class,
        WhitelistSpaceEntity::class,
        WhitelistSpaceAppEntity::class,
        QuoteEntity::class,
        ScheduledFocusEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class ZenDatabase : RoomDatabase() {
    abstract fun focusSessionDao(): FocusSessionDao
    abstract fun whitelistDao(): WhitelistDao
    abstract fun quoteDao(): QuoteDao
    abstract fun scheduledFocusDao(): ScheduledFocusDao

    companion object {
        val BUILTIN_QUOTES: List<String> = listOf(
            "此刻只做一件事。",
            "放下手机，回到眼前。",
            "专注，是对自己的承诺。",
            "慢一点，也是在前进。",
            "把时间交给真正重要的事。",
            "心静下来，事情自然清楚。",
            "一段安静的时间，属于你自己。",
            "不被打扰，就是一种自由。",
            "先完成这一小段。",
            "你正在成为更好的自己。",
        )

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `scheduled_focus` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `mode` TEXT NOT NULL,
                        `startHour` INTEGER NOT NULL,
                        `startMinute` INTEGER NOT NULL,
                        `endHour` INTEGER NOT NULL,
                        `endMinute` INTEGER NOT NULL,
                        `daysMask` INTEGER NOT NULL,
                        `spaceId` INTEGER,
                        `remindBefore5Min` INTEGER NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `focus_sessions` ADD COLUMN `note_summary` TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        fun create(context: Context): ZenDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                ZenDatabase::class.java,
                "zen_focus.db",
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
        }
    }
}
