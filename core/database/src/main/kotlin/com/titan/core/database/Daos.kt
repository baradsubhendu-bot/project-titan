package com.titan.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<ConversationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(c: ConversationEntity)

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAtMs ASC")
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(m: MessageEntity)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversation(id: String)

    @Query("DELETE FROM messages WHERE conversationId = :id")
    suspend fun deleteMessagesFor(id: String)

    @Query("DELETE FROM messages")
    suspend fun clearAllMessages()

    @Query("DELETE FROM conversations")
    suspend fun clearAllConversations()
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memory_entities ORDER BY createdAtMs DESC")
    fun observeEntities(): Flow<List<MemoryNodeEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEntity(node: MemoryNodeEntity)

    @Query("SELECT * FROM memory_entities WHERE kind = :kind AND normName = :norm LIMIT 1")
    suspend fun findEntity(kind: String, norm: String): MemoryNodeEntity?

    @Query("SELECT * FROM memory_facts WHERE replacedBy IS NULL ORDER BY updatedAtMs DESC")
    fun observeActiveFacts(): Flow<List<MemoryFactEntity>>

    @Query("SELECT * FROM memory_facts WHERE entityId = :entityId AND keyNorm = :keyNorm AND replacedBy IS NULL LIMIT 1")
    suspend fun currentFact(entityId: String, keyNorm: String): MemoryFactEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFact(fact: MemoryFactEntity)

    @Query("UPDATE memory_facts SET replacedBy = :byId, replacedWhy = :why WHERE id = :id")
    suspend fun markReplaced(id: String, byId: String, why: String)

    @Query("SELECT * FROM memory_facts WHERE replacedBy IS NULL AND (keyNorm LIKE '%' || :q || '%' OR value LIKE '%' || :q || '%') LIMIT :limit")
    suspend fun searchFacts(q: String, limit: Int = 20): List<MemoryFactEntity>

    @Query("DELETE FROM memory_facts WHERE entityId = :entityId AND keyNorm = :keyNorm")
    suspend fun forgetFactKey(entityId: String, keyNorm: String)

    @Query("DELETE FROM memory_facts WHERE id = :id")
    suspend fun deleteFactById(id: String)

    @Query("DELETE FROM memory_facts")
    suspend fun clearAllFacts()

    @Query("DELETE FROM memory_entities")
    suspend fun clearAllEntities()

    @Query("DELETE FROM memory_links")
    suspend fun clearAllLinks()

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLink(link: MemoryLinkEntity)
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY CASE status WHEN 'DOING' THEN 0 WHEN 'TODO' THEN 1 WHEN 'WAITING' THEN 2 ELSE 3 END, priority DESC, dueAtMs ASC")
    fun observeTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks")
    suspend fun getAllTasks(): List<TaskEntity>

    @Query("SELECT * FROM task_deps")
    suspend fun getAllDeps(): List<TaskDepEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: TaskEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun upsertDep(dep: TaskDepEntity)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteTask(id: String)

    @Query("DELETE FROM tasks")
    suspend fun clearAll()

    @Query("UPDATE tasks SET status = :status, updatedAtMs = :now WHERE id = :id")
    suspend fun setStatus(id: String, status: String, now: Long)

    @Query("UPDATE tasks SET dueAtMs = :newDueMs, updatedAtMs = :now WHERE status != 'DONE' AND dueAtMs IS NOT NULL AND dueAtMs < :beforeMs")
    suspend fun moveOverdueTo(beforeMs: Long, newDueMs: Long, now: Long): Int
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY updatedAtMs DESC")
    fun observeNotes(): Flow<List<NoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface RoutineDao {
    @Query("SELECT * FROM routines ORDER BY createdAtMs DESC")
    fun observeRoutines(): Flow<List<RoutineEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(routine: RoutineEntity)

    @Query("DELETE FROM routines WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM routines")
    suspend fun clearAll()
}

@Dao
interface ResearchDao {
    @Query("SELECT * FROM research_items ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<ResearchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ResearchEntity)

    @Query("DELETE FROM research_items WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM research_items")
    suspend fun clearAll()
}

@Dao
interface AuditDao {
    @Query("SELECT * FROM audit_ledger ORDER BY seq DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<AuditLedgerEntity>>

    @Insert
    suspend fun append(entry: AuditLedgerEntity): Long

    @Query("DELETE FROM audit_ledger")
    suspend fun clearAll()
}

@Dao
interface CompanionDao {
    @Query("SELECT * FROM paired_devices ORDER BY pairedAtMs DESC")
    fun observeDevices(): Flow<List<PairedDeviceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(device: PairedDeviceEntity)

    @Query("UPDATE paired_devices SET revoked = 1 WHERE id = :id")
    suspend fun revoke(id: String)

    @Query("DELETE FROM paired_devices WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface ProviderUsageDao {
    @Query("SELECT * FROM provider_usage")
    fun observeAll(): Flow<List<ProviderUsageEntity>>

    @Query("SELECT * FROM provider_usage WHERE providerId = :providerId LIMIT 1")
    suspend fun getById(providerId: String): ProviderUsageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(usage: ProviderUsageEntity)

    @Query("DELETE FROM provider_usage")
    suspend fun clearAll()
}

@Dao
interface TaskHistoryDao {
    @Query("SELECT * FROM task_history ORDER BY startedAtMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<TaskHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: TaskHistoryEntity)

    @Query("DELETE FROM task_history WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM task_history")
    suspend fun clearAll()
}
