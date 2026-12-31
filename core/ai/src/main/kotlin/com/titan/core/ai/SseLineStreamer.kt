package com.titan.core.ai

import org.json.JSONObject

/**
 * Pure-Kotlin SSE line-by-line command buffer inspired by Freefall's streaming executor (MIT).
 * Emits complete non-empty command lines the instant `\n` arrives so Pilot moves immediately
 * without waiting for the entire LLM response to finish.
 */
class SseLineBuffer(private val onLine: (String) -> Unit) {
    private val pending = StringBuilder()
    private val fullText = StringBuilder()
    private var inThinkBlock = false

    fun feedDelta(chunk: String) {
        if (chunk.isEmpty()) return
        for (ch in chunk) {
            pending.append(ch)
            if (ch == '\n') {
                flushLine()
            }
        }
    }

    fun finish(): String {
        if (pending.isNotEmpty()) flushLine()
        return fullText.toString().trim()
    }

    private fun flushLine() {
        val raw = pending.toString().trim()
        pending.clear()
        if (raw.isEmpty()) return
        if (raw.contains("<think>", ignoreCase = true)) {
            inThinkBlock = true
        }
        if (inThinkBlock) {
            if (raw.contains("</think>", ignoreCase = true)) inThinkBlock = false
            return
        }
        fullText.append(raw).append('\n')
        onLine(raw)
    }

    companion object {
        /** Extracts text delta from an OpenAI-compatible SSE `data:` JSON line. */
        fun extractOpenAiDelta(dataPayload: String): String {
            val trimmed = dataPayload.trim()
            if (trimmed.isEmpty() || trimmed == "[DONE]") return ""
            return runCatching {
                val obj = JSONObject(trimmed)
                val choices = obj.optJSONArray("choices") ?: return ""
                val delta = choices.optJSONObject(0)?.optJSONObject("delta") ?: return ""
                delta.optString("content", "")
            }.getOrDefault("")
        }

        /** Extracts text delta from a Gemini `streamGenerateContent?alt=sse` JSON line. */
        fun extractGeminiDelta(dataPayload: String): String {
            val trimmed = dataPayload.trim()
            if (trimmed.isEmpty() || trimmed == "[DONE]") return ""
            return runCatching {
                val obj = JSONObject(trimmed)
                val candidates = obj.optJSONArray("candidates") ?: return ""
                val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: return ""
                parts.optJSONObject(0)?.optString("text", "").orEmpty()
            }.getOrDefault("")
        }
    }
}
