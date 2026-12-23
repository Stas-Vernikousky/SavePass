package com.example.savepass.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [EntryEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class VaultDatabase : RoomDatabase() {

    abstract fun entryDao(): EntryDao

    companion object {
        const val NAME = "vault.db"
    }
}
