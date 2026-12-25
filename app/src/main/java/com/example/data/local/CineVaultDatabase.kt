package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        VideoEntity::class,
        VideoOverrideEntity::class,
        SeriesOverrideEntity::class,
        WatchProgressEntity::class,
        FavoriteEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class CineVaultDatabase : RoomDatabase() {
    abstract fun dao(): CineVaultDao

    companion object {
        @Volatile
        private var INSTANCE: CineVaultDatabase? = null

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `favorites` (
                        `contentUri` TEXT NOT NULL,
                        `favoritedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`contentUri`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): CineVaultDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CineVaultDatabase::class.java,
                    "cinevault.db",
                )
                    .addMigrations(MIGRATION_3_4)
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
