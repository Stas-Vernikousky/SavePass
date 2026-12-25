package com.example.savepass.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [EntryEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class VaultDatabase : RoomDatabase() {

    abstract fun entryDao(): EntryDao

    companion object {
        const val NAME = "vault.db"

        /** v2: adds the local favicon path (icons are device-only files). */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN iconPath TEXT DEFAULT NULL")
            }
        }
    }
}
