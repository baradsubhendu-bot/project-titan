package com.titan.core.common

import java.security.MessageDigest
import java.util.UUID

/** Origin of a request or fact. External content (web, docs, notifications) never has authority. */
enum class Origin {
    OWNER,
    MODEL,
    EXTERNAL,
}

/** Three-level risk taxonomy enforced by TITAN GUARD. */
enum class ActionLevel {
    /** Level 1: Low-risk information reads and harmless navigation. */
    LEVEL_1_LOW,
    /** Level 2: Actions with visible side effects requiring user confirmation. */
    LEVEL_2_CONFIRM,
    /** Level 3: High-impact or irreversible actions requiring explicit approval + biometric/PIN auth. */
    LEVEL_3_HIGH_IMPACT,
}

enum class Certainty {
    CONFIRMED,
    OBSERVED,
    PROPOSED,
    ASSUMED,
}

enum class AutonomyMode {
    OBSERVER,
    BALANCED,
    AUTONOMOUS,
}

sealed interface TitanResult<out T> {
    data class Success<T>(val data: T, val verified: Boolean = true) : TitanResult<T>
    data class Error(val message: String, val cause: Throwable? = null, val code: Int = 0) : TitanResult<Nothing>
    data class NeedsApproval(val approvalId: String, val summary: String, val reason: String, val level: ActionLevel) : TitanResult<Nothing>
    data class Denied(val reason: String) : TitanResult<Nothing>
}

object TitanCrypto {
    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun newId(prefix: String): String = "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(12)}"
}

fun interface Clock {
    fun nowMillis(): Long

    companion object {
        val System: Clock = Clock { java.lang.System.currentTimeMillis() }
    }
}
