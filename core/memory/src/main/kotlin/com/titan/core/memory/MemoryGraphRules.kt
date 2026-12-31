package com.titan.core.memory

import com.titan.core.common.Certainty
import com.titan.core.common.Origin
import com.titan.core.security.PrivacyRedactor

data class MemoryFactRecord(
    val id: String,
    val entityName: String,
    val key: String,
    val value: String,
    val certainty: Certainty,
    val confidence: Double,
    val origin: Origin,
    val source: String,
    val updatedAtMs: Long,
    val expiresAtMs: Long? = null,
    val replacedBy: String? = null,
    val replacedWhy: String? = null,
)

sealed interface LearnDecision {
    data class Save(val normalizedKey: String, val effectiveCertainty: Certainty) : LearnDecision
    data class HoldContradiction(val existing: MemoryFactRecord, val reason: String) : LearnDecision
    data class RejectSecret(val reason: String) : LearnDecision
}

/** Pure-Kotlin memory authority and contradiction rules adapted from ITACHI Memory.cs. */
object MemoryGraphRules {
    private val NON_ALNUM = Regex("""[^\p{L}\p{M}\p{N}]+""")

    fun normalize(input: String): String = NON_ALNUM.replace(input.trim().lowercase(), " ").trim()

    fun rank(certainty: Certainty, origin: Origin): Int {
        val originScore = if (origin == Origin.OWNER) 100 else 0
        val certaintyScore = when (certainty) {
            Certainty.CONFIRMED -> 30
            Certainty.OBSERVED -> 20
            Certainty.PROPOSED -> 10
            Certainty.ASSUMED -> 0
        }
        return originScore + certaintyScore
    }

    fun evaluateLearn(
        existing: MemoryFactRecord?,
        key: String,
        value: String,
        requestedCertainty: Certainty,
        origin: Origin,
        nowMs: Long,
    ): LearnDecision {
        // Hard privacy rule: never store passwords, OTPs, payment cards, or API keys in memory.
        if (PrivacyRedactor.isSecretField(key) || PrivacyRedactor.containsSensitiveSecret("$key $value")) {
            return LearnDecision.RejectSecret("Passwords, OTP codes, payment cards, and API keys are never saved to memory.")
        }
        val normKey = normalize(key)
        if (normKey.isEmpty() || value.isBlank()) {
            return LearnDecision.RejectSecret("Memory key and value cannot be empty.")
        }
        // External content or AI guesses can never self-promote to CONFIRMED facts.
        val effectiveCertainty = if (origin != Origin.OWNER && requestedCertainty == Certainty.CONFIRMED) {
            Certainty.PROPOSED
        } else {
            requestedCertainty
        }
        val stale = existing?.expiresAtMs?.let { it < nowMs } ?: false
        if (existing != null && !stale && origin != Origin.OWNER && normalize(existing.value) != normalize(value)) {
            if (rank(existing.certainty, existing.origin) > rank(effectiveCertainty, origin)) {
                return LearnDecision.HoldContradiction(existing, "Held back: disagrees with a better-supported fact.")
            }
        }
        return LearnDecision.Save(normKey, effectiveCertainty)
    }

    fun formatMarkdownExport(facts: List<MemoryFactRecord>): String {
        val sb = StringBuilder("# PROJECT TITAN — Saved Memory Export\n\n")
        if (facts.isEmpty()) {
            sb.append("_No memories saved._\n")
            return sb.toString()
        }
        for ((entity, list) in facts.groupBy { it.entityName }.toSortedMap()) {
            sb.append("## ").append(entity).append("\n")
            for (f in list) {
                sb.append("- **").append(f.key).append("**: ").append(f.value)
                    .append(" _(${f.certainty.name.lowercase()}, ${f.origin.name.lowercase()})_\n")
            }
            sb.append("\n")
        }
        return sb.toString()
    }
}
