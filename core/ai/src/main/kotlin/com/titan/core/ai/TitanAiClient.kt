package com.titan.core.ai

import com.titan.core.common.TitanResult
import com.titan.core.security.KeystoreVault
import com.titan.core.security.PrivacyRedactor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class ChatMessage(
    val role: String, // system, user, assistant
    val content: String,
)

data class AiResponse(
    val text: String,
    val providerId: String,
    val modelId: String,
    val latencyMs: Long,
)

data class ProviderHealth(
    val providerId: String,
    val healthy: Boolean,
    val lastCode: Int,
    val lastLatencyMs: Long,
    val message: String,
)

/**
 * TITAN CORE — multi-provider AI client with automatic fallback, timeout handling,
 * retry logic, key redaction, and honest paid-provider gating.
 */
class TitanAiClient(
    private val vault: KeystoreVault,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build(),
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val healthMap = mutableMapOf<String, ProviderHealth>()

    fun healthSnapshot(): Map<String, ProviderHealth> = healthMap.toMap()

    suspend fun chatWithFallback(
        messages: List<ChatMessage>,
        preferredProviderId: String,
        preferredModelId: String,
        paidAllowed: Boolean,
        offlineOnly: Boolean,
    ): TitanResult<AiResponse> = withContext(Dispatchers.IO) {
        if (offlineOnly) {
            return@withContext TitanResult.Error(
                "Offline mode is enabled. Instant commands, memory, planner, and notes remain available without internet.",
            )
        }

        // Redact obvious sensitive secrets before sending anything to a cloud model.
        val safeMessages = messages.map { it.copy(content = PrivacyRedactor.redact(it.content)) }

        val candidates = buildList {
            ProviderRegistry.byId(preferredProviderId)?.let { add(it to preferredModelId.ifBlank { it.defaultModel }) }
            for (spec in ProviderRegistry.providers) {
                if (spec.id != preferredProviderId && spec.dialect != ApiDialect.LOCAL && spec.requiresApiKey) {
                    add(spec to spec.defaultModel)
                }
            }
        }.filter { (spec, _) -> spec.costTier != CostTier.PAID || paidAllowed }

        var lastError = "No AI provider key is configured yet. Open Settings → AI Providers to add a key."
        var lastCode = 0

        for ((spec, model) in candidates) {
            val apiKey = if (spec.requiresApiKey) vault.getSecret("api_key_${spec.id}") else null
            if (spec.requiresApiKey && apiKey.isNullOrBlank()) continue

            val start = System.currentTimeMillis()
            val result = callProvider(spec, model, apiKey.orEmpty(), safeMessages)
            val latency = System.currentTimeMillis() - start

            when (result) {
                is TitanResult.Success -> {
                    healthMap[spec.id] = ProviderHealth(spec.id, true, 200, latency, "OK")
                    return@withContext TitanResult.Success(AiResponse(result.data, spec.id, model, latency))
                }
                is TitanResult.Error -> {
                    lastError = result.message
                    lastCode = result.code
                    healthMap[spec.id] = ProviderHealth(spec.id, false, result.code, latency, result.message)
                }
                else -> Unit
            }
        }
        TitanResult.Error(friendlyError(lastCode, lastError), code = lastCode)
    }

    suspend fun testProviderKey(spec: AiProviderSpec, apiKey: String, model: String = spec.defaultModel): TitanResult<String> =
        withContext(Dispatchers.IO) {
            val testMsg = listOf(ChatMessage("user", "Reply with only: OK"))
            callProvider(spec, model, apiKey.trim(), testMsg)
        }

    private fun callProvider(
        spec: AiProviderSpec,
        model: String,
        apiKey: String,
        messages: List<ChatMessage>,
    ): TitanResult<String> {
        return try {
            val (request, parser) = when (spec.dialect) {
                ApiDialect.GEMINI -> buildGeminiRequest(spec, model, apiKey, messages)
                ApiDialect.ANTHROPIC -> buildAnthropicRequest(spec, model, apiKey, messages)
                ApiDialect.OPENAI_COMPATIBLE -> buildOpenAiCompatRequest(spec, model, apiKey, messages)
                ApiDialect.LOCAL -> return TitanResult.Error("No local model runtime is loaded on this device yet.")
            }
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return TitanResult.Error("HTTP ${response.code}: ${body.take(200)}", code = response.code)
                }
                val text = parser(body)
                if (text.isBlank()) {
                    TitanResult.Error("Provider returned an empty response.", code = response.code)
                } else {
                    TitanResult.Success(text.trim())
                }
            }
        } catch (e: IOException) {
            TitanResult.Error("Network error contacting ${spec.displayName}: ${e.message}", e)
        } catch (e: Exception) {
            TitanResult.Error("Error parsing response from ${spec.displayName}: ${e.message}", e)
        }
    }

    private fun buildOpenAiCompatRequest(
        spec: AiProviderSpec,
        model: String,
        apiKey: String,
        messages: List<ChatMessage>,
    ): Pair<Request, (String) -> String> {
        val url = "${spec.defaultBaseUrl.trimEnd('/')}/chat/completions"
        val json = JSONObject().apply {
            put("model", model)
            put("messages", JSONArray().apply {
                messages.forEach { m ->
                    put(JSONObject().put("role", m.role).put("content", m.content))
                }
            })
        }
        val reqBuilder = Request.Builder()
            .url(url)
            .post(json.toString().toRequestBody(jsonMedia))
            .header("Content-Type", "application/json")
        if (apiKey.isNotBlank()) reqBuilder.header("Authorization", "Bearer $apiKey")
        return reqBuilder.build() to { body ->
            JSONObject(body).getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").optString("content", "")
        }
    }

    private fun buildGeminiRequest(
        spec: AiProviderSpec,
        model: String,
        apiKey: String,
        messages: List<ChatMessage>,
    ): Pair<Request, (String) -> String> {
        val url = "${spec.defaultBaseUrl.trimEnd('/')}/models/$model:generateContent?key=$apiKey"
        val systemText = messages.filter { it.role == "system" }.joinToString("\n") { it.content }
        val contents = JSONArray().apply {
            messages.filter { it.role != "system" }.forEach { m ->
                val role = if (m.role == "assistant") "model" else "user"
                put(JSONObject().put("role", role).put("parts", JSONArray().put(JSONObject().put("text", m.content))))
            }
        }
        val json = JSONObject().apply {
            if (systemText.isNotBlank()) {
                put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemText))))
            }
            put("contents", contents)
        }
        val req = Request.Builder()
            .url(url)
            .post(json.toString().toRequestBody(jsonMedia))
            .build()
        return req to { body ->
            val candidates = JSONObject(body).optJSONArray("candidates") ?: return@to ""
            val parts = candidates.getJSONObject(0).getJSONObject("content").getJSONArray("parts")
            parts.getJSONObject(0).optString("text", "")
        }
    }

    private fun buildAnthropicRequest(
        spec: AiProviderSpec,
        model: String,
        apiKey: String,
        messages: List<ChatMessage>,
    ): Pair<Request, (String) -> String> {
        val url = "${spec.defaultBaseUrl.trimEnd('/')}/messages"
        val systemText = messages.filter { it.role == "system" }.joinToString("\n") { it.content }
        val msgArray = JSONArray().apply {
            messages.filter { it.role != "system" }.forEach { m ->
                put(JSONObject().put("role", m.role).put("content", m.content))
            }
        }
        val json = JSONObject().apply {
            put("model", model)
            put("max_tokens", 1024)
            if (systemText.isNotBlank()) put("system", systemText)
            put("messages", msgArray)
        }
        val req = Request.Builder()
            .url(url)
            .post(json.toString().toRequestBody(jsonMedia))
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .build()
        return req to { body ->
            JSONObject(body).getJSONArray("content").getJSONObject(0).optString("text", "")
        }
    }

    private fun friendlyError(code: Int, fallback: String): String = when (code) {
        401, 403 -> "Your API key was rejected ($code). Please double-check it in Settings → AI Providers."
        402, 429 -> "Provider rate limit or quota reached ($code). Try again shortly or add a backup free key."
        else -> fallback
    }
}
