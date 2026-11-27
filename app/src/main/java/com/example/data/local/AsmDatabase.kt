package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        AsmProjectEntity::class,
        ProjectSnapshotEntity::class,
        SyncLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AsmDatabase : RoomDatabase() {
    abstract fun asmDao(): AsmDao

    companion object {
        @Volatile
        private var INSTANCE: AsmDatabase? = null

        fun getInstance(context: Context): AsmDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AsmDatabase::class.java,
                    "asm_studio.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
