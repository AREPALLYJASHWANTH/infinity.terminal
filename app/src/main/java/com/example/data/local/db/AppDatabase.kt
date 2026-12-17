package com.example.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DistroEnvironmentEntity::class,
        TerminalSessionEntity::class,
        PackageCacheEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun distroEnvironmentDao(): DistroEnvironmentDao
    abstract fun terminalSessionDao(): TerminalSessionDao
    abstract fun packageCacheDao(): PackageCacheDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "infinity_terminal.db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
