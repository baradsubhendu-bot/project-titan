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
    val imageBase64: String? = null,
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
 * TITAN CORE — multi-provider AI client with automatic fallback, multimodal Vision,
 * real /models key verification (ITACHI Cloud.cs pattern), redirect-free HTTPS security,
 * secret redaction, and explicit paid-provider gating.
 */
class TitanAiClient(
    private val vault: KeystoreVault,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build(),
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val healthMap = mutableMapOf<String, ProviderHealth>()

    fun healthSnapshot(): Map<String, ProviderHealth> = healthMap.toMap()

    suspend fun getApiKey(providerId: String): String? = vault.getSecret("api_key_$providerId")

    suspend fun fetchModels(spec: AiProviderSpec, apiKey: String, baseOverride: String = ""): TitanResult<List<String>> = withContext(Dispatchers.IO) {
        if (spec.dialect == ApiDialect.LOCAL) {
            return@withContext TitanResult.Success(spec.suggestedModels)
        }
        try {
            val base = baseOverride.trim().ifBlank { spec.defaultBaseUrl }.trimEnd('/')
            if (base.isBlank()) {
                return@withContext TitanResult.Error("Enter a valid API endpoint URL for ${spec.displayName}.")
            }
            val url = when (spec.dialect) {
                ApiDialect.GEMINI -> "$base/models?key=${apiKey.trim()}"
                ApiDialect.ANTHROPIC -> "$base/models?limit=50"
                else -> "$base/models"
            }
            val req = Request.Builder().url(url).apply {
                when (spec.dialect) {
                    ApiDialect.ANTHROPIC -> {
                        header("x-api-key", apiKey.trim())
                        header("anthropic-version", "2023-06-01")
                    }
                    ApiDialect.OPENAI_COMPATIBLE -> {
                        if (apiKey.isNotBlank()) header("Authorization", "Bearer ${apiKey.trim()}")
                    }
                    else -> Unit
                }
            }.build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext TitanResult.Error(friendlyError(res.code, "HTTP ${res.code} from ${spec.displayName}"), code = res.code)
                }
                val root = JSONObject(body)
                val models = mutableListOf<String>()
                if (spec.dialect == ApiDialect.GEMINI) {
                    val arr = root.optJSONArray("models") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val name = arr.getJSONObject(i).optString("name").removePrefix("models/")
                        if (name.contains("gemini") && !name.contains("embedding") && !name.contains("imagen")) {
                            models.add(name)
                        }
                    }
                } else {
                    val arr = root.optJSONArray("data") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val id = arr.getJSONObject(i).optString("id")
                        if (id.isNotBlank()) models.add(id)
                    }
                }
                TitanResult.Success(models.distinct().ifEmpty { spec.suggestedModels })
            }
        } catch (e: Exception) {
            TitanResult.Error("Could not reach ${spec.displayName}: ${e.message}", e)
        }
    }

    suspend fun chatWithFallback(
        messages: List<ChatMessage>,
        preferredProviderId: String,
        preferredModelId: String,
        paidAllowed: Boolean,
        offlineOnly: Boolean,
        requireVision: Boolean = false,
        customBaseUrl: String = "",
    ): TitanResult<AiResponse> = withContext(Dispatchers.IO) {
        if (offlineOnly) {
            return@withContext TitanResult.Error(
                "Offline mode is enabled. Instant commands, memory, planner, tasks, and notes still work without internet.",
            )
        }

        val safeMessages = messages.map { it.copy(content = PrivacyRedactor.redact(it.content)) }

        val candidates = buildList {
            ProviderRegistry.byId(preferredProviderId)?.let { add(it to preferredModelId.ifBlank { it.defaultModel }) }
            for (spec in ProviderRegistry.providers) {
                if (spec.id != preferredProviderId && spec.dialect != ApiDialect.LOCAL && spec.requiresApiKey) {
                    if (!requireVision || spec.supportsVision) add(spec to spec.defaultModel)
                }
            }
        }.filter { (spec, _) -> spec.costTier != CostTier.PAID || paidAllowed }

        var lastError = "No AI provider key is configured yet. Open AI Keys to paste a free Gemini, OpenRouter, Groq, or NVIDIA key."
        var lastCode = 0

        for ((spec, model) in candidates) {
            val apiKey = if (spec.requiresApiKey) vault.getSecret("api_key_${spec.id}") else vault.getSecret("api_key_${spec.id}")
            if (spec.requiresApiKey && apiKey.isNullOrBlank()) continue

            val baseOverride = if (spec.id == preferredProviderId) customBaseUrl.trim() else ""
            val start = System.currentTimeMillis()
            val result = callProvider(spec, model, apiKey.orEmpty(), safeMessages, baseOverride)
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

    suspend fun testProviderKey(spec: AiProviderSpec, apiKey: String, model: String = spec.defaultModel, baseOverride: String = ""): TitanResult<String> =
        withContext(Dispatchers.IO) {
            callProvider(spec, model.ifBlank { spec.defaultModel }, apiKey.trim(), listOf(ChatMessage("user", "Reply with only: OK")), baseOverride)
        }

    /** Direct single-shot OpenAI-compatible call helper for Titan Pilot's screen automation loop. */
    suspend fun pilotStep(
        providerId: String,
        modelId: String,
        systemPrompt: String,
        userPrompt: String,
        paidAllowed: Boolean,
        customBaseUrl: String = "",
    ): TitanResult<AiResponse> = chatWithFallback(
        messages = listOf(ChatMessage("system", systemPrompt), ChatMessage("user", userPrompt)),
        preferredProviderId = providerId,
        preferredModelId = modelId,
        paidAllowed = paidAllowed,
        offlineOnly = false,
        customBaseUrl = customBaseUrl,
    )

    /**
     * Freefall-style SSE line-by-line streaming Pilot call.
     * Fires `onLine` the instant each complete command line arrives; falls back to `pilotStep` if unsupported.
     */
    suspend fun pilotStepStream(
        providerId: String,
        modelId: String,
        systemPrompt: String,
        userPrompt: String,
        paidAllowed: Boolean,
        customBaseUrl: String = "",
        onLine: (String) -> Unit,
    ): String? = withContext(Dispatchers.IO) {
        val spec = ProviderRegistry.byId(providerId)
        val key = if (spec != null) getApiKey(spec.id)?.trim().orEmpty() else ""
        if (spec != null && (!spec.requiresApiKey || key.isNotBlank()) && (spec.dialect == ApiDialect.OPENAI_COMPATIBLE || spec.dialect == ApiDialect.GEMINI)) {
            val baseUrl = customBaseUrl.trim().ifBlank { spec.defaultBaseUrl }.trimEnd('/')
            val useModel = modelId.ifBlank { spec.defaultModel }
            val messages = listOf(ChatMessage("system", systemPrompt), ChatMessage("user", userPrompt))
            val req = runCatching {
                when (spec.dialect) {
                    ApiDialect.OPENAI_COMPATIBLE -> {
                        val json = JSONObject().apply {
                            put("model", useModel)
                            put("stream", true)
                            put("temperature", 0)
                            put("max_tokens", 360)
                            put("messages", JSONArray().apply {
                                messages.forEach { put(JSONObject().put("role", it.role).put("content", it.content)) }
                            })
                        }
                        Request.Builder()
                            .url("$baseUrl/chat/completions")
                            .post(json.toString().toRequestBody(jsonMedia))
                            .header("Content-Type", "application/json")
                            .apply { if (key.isNotBlank()) header("Authorization", "Bearer $key") }
                            .build()
                    }
                    ApiDialect.GEMINI -> {
                        val clean = useModel.removePrefix("models/")
                        val json = JSONObject().apply {
                            put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
                            put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))))
                        }
                        Request.Builder()
                            .url("$baseUrl/models/$clean:streamGenerateContent?alt=sse&key=$key")
                            .post(json.toString().toRequestBody(jsonMedia))
                            .build()
                    }
                    else -> return@runCatching null
                }
            }.getOrNull()

            if (req != null) {
                val streamResult = runCatching {
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val source = resp.body?.source() ?: return@use null
                        val buffer = SseLineBuffer(onLine)
                        while (!source.exhausted()) {
                            val line = source.readUtf8Line() ?: break
                            if (line.startsWith("data:")) {
                                val payload = line.removePrefix("data:").trim()
                                val delta = if (spec.dialect == ApiDialect.GEMINI) {
                                    SseLineBuffer.extractGeminiDelta(payload)
                                } else {
                                    SseLineBuffer.extractOpenAiDelta(payload)
                                }
                                buffer.feedDelta(delta)
                            }
                        }
                        buffer.finish().takeIf { it.isNotBlank() }
                    }
                }.getOrNull()
                if (streamResult != null) return@withContext streamResult
            }
        }
        // Fallback to standard chatWithFallback
        when (val r = pilotStep(providerId, modelId, systemPrompt, userPrompt, paidAllowed, customBaseUrl)) {
            is TitanResult.Success -> {
                r.data.text.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach(onLine)
                r.data.text
            }
            else -> null
        }
    }

    private fun callProvider(
        spec: AiProviderSpec,
        model: String,
        apiKey: String,
        messages: List<ChatMessage>,
        baseOverride: String,
    ): TitanResult<String> {
        val baseUrl = baseOverride.ifBlank { spec.defaultBaseUrl }.trimEnd('/')
        if (baseUrl.isBlank()) return TitanResult.Error("Server URL is empty for ${spec.displayName}.")
        return try {
            val (request, parser) = when (spec.dialect) {
                ApiDialect.GEMINI -> buildGeminiRequest(baseUrl, model, apiKey, messages)
                ApiDialect.ANTHROPIC -> buildAnthropicRequest(baseUrl, model, apiKey, messages)
                ApiDialect.OPENAI_COMPATIBLE -> buildOpenAiCompatRequest(baseUrl, model, apiKey, messages)
                ApiDialect.LOCAL -> return TitanResult.Error("No local model runtime is loaded yet.")
            }
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return TitanResult.Error("HTTP ${response.code}: ${body.take(200)}", code = response.code)
                }
                val text = parser(body).replace(Regex("""(?s)<think>.*?</think>"""), "").trim()
                if (text.isBlank()) TitanResult.Error("Provider returned an empty response.", code = response.code)
                else TitanResult.Success(text)
            }
        } catch (e: IOException) {
            TitanResult.Error("Network error contacting ${spec.displayName}: ${e.message}", e)
        } catch (e: Exception) {
            TitanResult.Error("Error parsing response from ${spec.displayName}: ${e.message}", e)
        }
    }

    private fun buildOpenAiCompatRequest(baseUrl: String, model: String, apiKey: String, messages: List<ChatMessage>): Pair<Request, (String) -> String> {
        val json = JSONObject().apply {
            put("model", model)
            put("messages", JSONArray().apply {
                messages.forEach { m ->
                    if (!m.imageBase64.isNullOrBlank()) {
                        val content = JSONArray()
                            .put(JSONObject().put("type", "text").put("text", m.content))
                            .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,${m.imageBase64}")))
                        put(JSONObject().put("role", m.role).put("content", content))
                    } else {
                        put(JSONObject().put("role", m.role).put("content", m.content))
                    }
                }
            })
        }
        val reqBuilder = Request.Builder()
            .url("$baseUrl/chat/completions")
            .post(json.toString().toRequestBody(jsonMedia))
            .header("Content-Type", "application/json")
        if (apiKey.isNotBlank()) reqBuilder.header("Authorization", "Bearer $apiKey")
        return reqBuilder.build() to { body ->
            JSONObject(body).getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").optString("content", "")
        }
    }

    private fun buildGeminiRequest(baseUrl: String, model: String, apiKey: String, messages: List<ChatMessage>): Pair<Request, (String) -> String> {
        val cleanModel = model.removePrefix("models/")
        val url = "$baseUrl/models/$cleanModel:generateContent?key=$apiKey"
        val systemText = messages.filter { it.role == "system" }.joinToString("\n") { it.content }
        val contents = JSONArray().apply {
            messages.filter { it.role != "system" }.forEach { m ->
                val parts = JSONArray().put(JSONObject().put("text", m.content))
                if (!m.imageBase64.isNullOrBlank()) {
                    parts.put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", m.imageBase64)))
                }
                put(JSONObject().put("role", if (m.role == "assistant") "model" else "user").put("parts", parts))
            }
        }
        val json = JSONObject().apply {
            if (systemText.isNotBlank()) {
                put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemText))))
            }
            put("contents", contents)
        }
        return Request.Builder().url(url).post(json.toString().toRequestBody(jsonMedia)).build() to { body ->
            val candidates = JSONObject(body).optJSONArray("candidates") ?: return@to ""
            candidates.getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).optString("text", "")
        }
    }

    private fun buildAnthropicRequest(baseUrl: String, model: String, apiKey: String, messages: List<ChatMessage>): Pair<Request, (String) -> String> {
        val systemText = messages.filter { it.role == "system" }.joinToString("\n") { it.content }
        val msgArray = JSONArray().apply {
            messages.filter { it.role != "system" }.forEach { m ->
                if (!m.imageBase64.isNullOrBlank()) {
                    val content = JSONArray()
                        .put(JSONObject().put("type", "image").put("source", JSONObject().put("type", "base64").put("media_type", "image/jpeg").put("data", m.imageBase64)))
                        .put(JSONObject().put("type", "text").put("text", m.content))
                    put(JSONObject().put("role", m.role).put("content", content))
                } else {
                    put(JSONObject().put("role", m.role).put("content", m.content))
                }
            }
        }
        val json = JSONObject().apply {
            put("model", model)
            put("max_tokens", 1024)
            if (systemText.isNotBlank()) put("system", systemText)
            put("messages", msgArray)
        }
        val req = Request.Builder()
            .url("$baseUrl/messages")
            .post(json.toString().toRequestBody(jsonMedia))
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .build()
        return req to { body ->
            JSONObject(body).getJSONArray("content").getJSONObject(0).optString("text", "")
        }
    }

    private fun friendlyError(code: Int, fallback: String): String = when (code) {
        401, 403 -> "Your API key was rejected ($code). Please verify it in AI Keys."
        402, 429 -> "Rate limit or quota reached ($code). Try again shortly or add another free key."
        301, 302, 307, 308 -> "Provider attempted a redirect ($code), blocked to protect your API key."
        else -> fallback
    }
}
