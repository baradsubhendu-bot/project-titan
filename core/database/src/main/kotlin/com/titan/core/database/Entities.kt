package com.titan.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val summary: String = "",
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(tableName = "messages", indices = [Index("conversationId")])
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String, // user, assistant, system
    val content: String,
    val providerId: String? = null,
    val modelId: String? = null,
    val createdAtMs: Long,
)

@Entity(tableName = "memory_entities", indices = [Index(value = ["kind", "normName"], unique = true)])
data class MemoryNodeEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val name: String,
    val normName: String,
    val createdAtMs: Long,
)

@Entity(tableName = "memory_facts", indices = [Index("entityId"), Index("keyNorm")])
data class MemoryFactEntity(
    @PrimaryKey val id: String,
    val entityId: String,
    val keyNorm: String,
    val value: String,
    val certainty: String,
    val confidence: Double,
    val origin: String,
    val source: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val expiresAtMs: Long? = null,
    val replacedBy: String? = null,
    val replacedWhy: String? = null,
)

@Entity(tableName = "memory_links", primaryKeys = ["srcId", "rel", "dstId"])
data class MemoryLinkEntity(
    val srcId: String,
    val rel: String,
    val dstId: String,
    val createdAtMs: Long,
)

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String = "",
    val project: String? = null,
    val status: String = "TODO", // TODO, DOING, WAITING, DONE
    val priority: Int = 2, // 1 low, 2 normal, 3 high, 4 urgent
    val estimateMinutes: Int = 30,
    val dueAtMs: Long? = null,
    val hardDeadline: Boolean = false,
    val recurrence: String? = null, // NONE, DAILY, WEEKLY, MONTHLY
    val category: String = "General", // General, Study, Goal, Personal, Work
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(tableName = "task_deps", primaryKeys = ["taskId", "needsTaskId"])
data class TaskDepEntity(
    val taskId: String,
    val needsTaskId: String,
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val body: String,
    val tags: String = "",
    val updatedAtMs: Long,
)

@Entity(tableName = "routines")
data class RoutineEntity(
    @PrimaryKey val id: String,
    val name: String,
    val triggerPhrase: String,
    val kind: String, // COMMAND_CHAIN, TAUGHT_UI
    val stepsJson: String,
    val scheduleCronOrTime: String? = null,
    val enabled: Boolean = true,
    val lastRunAtMs: Long? = null,
    val createdAtMs: Long,
)

@Entity(tableName = "research_items")
data class ResearchEntity(
    @PrimaryKey val id: String,
    val query: String,
    val summary: String,
    val sourcesJson: String,
    val createdAtMs: Long,
)

@Entity(tableName = "audit_ledger")
data class AuditLedgerEntity(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0L,
    val timestampMs: Long,
    val actionId: String,
    val phase: String,
    val capabilityId: String,
    val origin: String,
    val summary: String,
    val detail: String,
    val prevHash: String,
    val hash: String,
)

@Entity(tableName = "paired_devices")
data class PairedDeviceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val tailscaleAddress: String,
    val keyAlias: String,
    val pairedAtMs: Long,
    val lastSeenAtMs: Long? = null,
    val revoked: Boolean = false,
)

@Entity(tableName = "provider_usage")
data class ProviderUsageEntity(
    @PrimaryKey val providerId: String,
    val requestCount: Long = 0L,
    val estimatedTokens: Long = 0L,
    val errorCount: Long = 0L,
    val lastLatencyMs: Long = 0L,
    val lastStatusCode: Int = 0,
    val updatedAtMs: Long = 0L,
)

@Entity(tableName = "task_history", indices = [Index("startedAtMs")])
data class TaskHistoryEntity(
    @PrimaryKey val id: String,
    val goal: String,
    val mode: String,
    val status: String, // DONE, FAILED, CANCELLED
    val summary: String,
    val failureReason: String = "",
    val appName: String = "",
    val stepsCount: Int = 0,
    val stepsLog: String = "",
    val startedAtMs: Long,
    val durationMs: Long,
)
