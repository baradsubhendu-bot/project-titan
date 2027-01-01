package com.titan.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        MemoryNodeEntity::class,
        MemoryFactEntity::class,
        MemoryLinkEntity::class,
        TaskEntity::class,
        TaskDepEntity::class,
        NoteEntity::class,
        RoutineEntity::class,
        ResearchEntity::class,
        AuditLedgerEntity::class,
        PairedDeviceEntity::class,
        ProviderUsageEntity::class,
        TaskHistoryEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class TitanDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
    abstract fun memoryDao(): MemoryDao
    abstract fun taskDao(): TaskDao
    abstract fun noteDao(): NoteDao
    abstract fun routineDao(): RoutineDao
    abstract fun researchDao(): ResearchDao
    abstract fun auditDao(): AuditDao
    abstract fun companionDao(): CompanionDao
    abstract fun providerUsageDao(): ProviderUsageDao
    abstract fun taskHistoryDao(): TaskHistoryDao

    companion object {
        fun build(context: Context): TitanDatabase = Room.databaseBuilder(
            context.applicationContext,
            TitanDatabase::class.java,
            "titan_local.db",
        ).fallbackToDestructiveMigration().build()
    }
}
