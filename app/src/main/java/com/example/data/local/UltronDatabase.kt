package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CodexEntryEntity::class,
        ChatMessageEntity::class,
        WorkflowEntity::class,
        ActionLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class UltronDatabase : RoomDatabase() {
    abstract fun codexDao(): CodexDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun workflowDao(): WorkflowDao
    abstract fun actionLogDao(): ActionLogDao

    companion object {
        @Volatile
        private var INSTANCE: UltronDatabase? = null

        fun getInstance(context: Context): UltronDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    UltronDatabase::class.java,
                    "ultron_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
