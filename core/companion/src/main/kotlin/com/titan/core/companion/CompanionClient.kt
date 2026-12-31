package com.titan.core.companion

import com.titan.core.common.TitanResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class PairingPayload(
    val hostUrl: String,
    val pairingToken: String,
    val pcName: String,
)

/**
 * Optional PC companion pairing over an authenticated private network (e.g., Tailscale).
 * Never exposes an unauthenticated server on the phone; auto-falls back to standalone mode.
 */
object CompanionPairingParser {
    private fun extractString(json: String, key: String): String? =
        Regex(""""$key"\s*:\s*"((?:[^"\\]|\\.)*)"""").find(json)?.groupValues?.get(1)

    fun parseQrJson(raw: String): TitanResult<PairingPayload> {
        return try {
            val host = extractString(raw, "url")?.trim()?.trimEnd('/').orEmpty()
            val token = extractString(raw, "token")?.trim().orEmpty()
            val name = extractString(raw, "name")?.trim().takeUnless { it.isNullOrBlank() } ?: "My PC"
            if (!raw.trim().startsWith("{")) {
                return TitanResult.Error("Invalid pairing QR payload: expected JSON object.")
            }
            if (!host.startsWith("https://") && !host.startsWith("http://100.")) {
                return TitanResult.Denied("Only HTTPS or private Tailscale (100.x.x.x) addresses are allowed for security.")
            }
            if (token.length < 16) {
                return TitanResult.Denied("Pairing token is missing or too short.")
            }
            TitanResult.Success(PairingPayload(host, token, name))
        } catch (e: Exception) {
            TitanResult.Error("Invalid pairing QR payload: ${e.message}", e)
        }
    }
}

class CompanionHealthChecker(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build(),
) {
    suspend fun ping(hostUrl: String, token: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("${hostUrl.trimEnd('/')}/api/health")
                .header("Authorization", "Bearer $token")
                .build()
            client.newCall(req).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }
}
