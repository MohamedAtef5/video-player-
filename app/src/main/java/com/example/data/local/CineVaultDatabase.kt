package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        VideoEntity::class,
        VideoOverrideEntity::class,
        SeriesOverrideEntity::class,
        WatchProgressEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class CineVaultDatabase : RoomDatabase() {
    abstract fun dao(): CineVaultDao

    companion object {
        @Volatile
        private var INSTANCE: CineVaultDatabase? = null

        fun getInstance(context: Context): CineVaultDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CineVaultDatabase::class.java,
                    "cinevault.db",
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
