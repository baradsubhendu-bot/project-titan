package com.titan.core.memory

import com.titan.core.common.Certainty
import com.titan.core.common.Clock
import com.titan.core.common.Origin
import com.titan.core.common.TitanCrypto
import com.titan.core.common.TitanResult
import com.titan.core.database.MemoryDao
import com.titan.core.database.MemoryFactEntity
import com.titan.core.database.MemoryNodeEntity
import kotlinx.coroutines.flow.Flow

/** Local-first personal memory repository backed by Room. */
class TitanMemoryRepository(
    private val dao: MemoryDao,
    private val clock: Clock = Clock.System,
) {
    val activeFacts: Flow<List<MemoryFactEntity>> = dao.observeActiveFacts()
    val entities: Flow<List<MemoryNodeEntity>> = dao.observeEntities()

    suspend fun remember(
        entityName: String = "User",
        entityKind: String = "person",
        key: String,
        value: String,
        certainty: Certainty = Certainty.CONFIRMED,
        confidence: Double = 1.0,
        origin: Origin = Origin.OWNER,
        source: String = "chat",
    ): TitanResult<MemoryFactEntity> {
        val normEntity = MemoryGraphRules.normalize(entityName).ifBlank { "user" }
        val node = dao.findEntity(entityKind, normEntity) ?: MemoryNodeEntity(
            id = TitanCrypto.newId("ent"),
            kind = entityKind,
            name = entityName.trim().ifBlank { "User" },
            normName = normEntity,
            createdAtMs = clock.nowMillis(),
        ).also { dao.insertEntity(it) }

        val normKey = MemoryGraphRules.normalize(key)
        val existingEntity = dao.currentFact(node.id, normKey)
        val existingRecord = existingEntity?.let {
            MemoryFactRecord(
                id = it.id,
                entityName = node.name,
                key = it.keyNorm,
                value = it.value,
                certainty = runCatching { Certainty.valueOf(it.certainty) }.getOrDefault(Certainty.PROPOSED),
                confidence = it.confidence,
                origin = runCatching { Origin.valueOf(it.origin) }.getOrDefault(Origin.MODEL),
                source = it.source,
                updatedAtMs = it.updatedAtMs,
                expiresAtMs = it.expiresAtMs,
            )
        }
        val now = clock.nowMillis()
        return when (val decision = MemoryGraphRules.evaluateLearn(existingRecord, key, value, certainty, origin, now)) {
            is LearnDecision.RejectSecret -> TitanResult.Denied(decision.reason)
            is LearnDecision.HoldContradiction -> TitanResult.Error(decision.reason)
            is LearnDecision.Save -> {
                val fresh = MemoryFactEntity(
                    id = TitanCrypto.newId("fct"),
                    entityId = node.id,
                    keyNorm = decision.normalizedKey,
                    value = value.trim(),
                    certainty = decision.effectiveCertainty.name,
                    confidence = confidence.coerceIn(0.0, 1.0),
                    origin = origin.name,
                    source = source,
                    createdAtMs = now,
                    updatedAtMs = now,
                )
                dao.upsertFact(fresh)
                if (existingEntity != null) {
                    dao.markReplaced(existingEntity.id, fresh.id, "Updated by $origin")
                }
                TitanResult.Success(fresh)
            }
        }
    }

    suspend fun search(query: String, limit: Int = 15): List<MemoryFactEntity> {
        val norm = MemoryGraphRules.normalize(query)
        return if (norm.isBlank()) emptyList() else dao.searchFacts(norm, limit)
    }

    suspend fun forgetById(id: String) = dao.deleteFactById(id)

    suspend fun clearAll() {
        dao.clearAllLinks()
        dao.clearAllFacts()
        dao.clearAllEntities()
    }

    suspend fun buildContextSnippet(query: String, maxFacts: Int = 8): String {
        val matches = search(query, maxFacts)
        if (matches.isEmpty()) return ""
        return matches.joinToString("\n") { "- ${it.keyNorm}: ${it.value}" }
    }
}
