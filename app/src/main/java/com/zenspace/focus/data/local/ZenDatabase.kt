package com.zenspace.focus.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.zenspace.focus.data.local.dao.FocusSessionDao
import com.zenspace.focus.data.local.dao.QuoteDao
import com.zenspace.focus.data.local.dao.WhitelistDao
import com.zenspace.focus.data.local.entity.FocusSessionEntity
import com.zenspace.focus.data.local.entity.QuoteEntity
import com.zenspace.focus.data.local.entity.WhitelistSpaceAppEntity
import com.zenspace.focus.data.local.entity.WhitelistSpaceEntity

@Database(
    entities = [
        FocusSessionEntity::class,
        WhitelistSpaceEntity::class,
        WhitelistSpaceAppEntity::class,
        QuoteEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class ZenDatabase : RoomDatabase() {
    abstract fun focusSessionDao(): FocusSessionDao
    abstract fun whitelistDao(): WhitelistDao
    abstract fun quoteDao(): QuoteDao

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

        fun create(context: Context): ZenDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                ZenDatabase::class.java,
                "zen_focus.db",
            ).build()
        }
    }
}
