package com.titan.core.ai

/**
 * Pure-Kotlin SSE line-by-line command buffer inspired by Freefall's streaming executor (MIT).
 * Emits complete non-empty command lines the instant `\n` arrives so Pilot moves immediately
 * without waiting for the entire LLM response to finish.
 * Zero `org.json` dependency so it runs identically on Android and pure-JVM unit tests.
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
        private val OPENAI_DELTA = Regex(""""delta"\s*:\s*\{[^{}]*"content"\s*:\s*"((?:[^"\\]|\\.)*)"""")
        private val GEMINI_PART = Regex(""""parts"\s*:\s*\[\s*\{[^{}]*"text"\s*:\s*"((?:[^"\\]|\\.)*)"""")

        private fun unescapeJson(raw: String): String = buildString(raw.length) {
            var i = 0
            while (i < raw.length) {
                val c = raw[i]
                if (c == '\\' && i + 1 < raw.length) {
                    when (val n = raw[i + 1]) {
                        'n' -> append('\n')
                        'r' -> append('\r')
                        't' -> append('\t')
                        '"' -> append('"')
                        '\\' -> append('\\')
                        '/' -> append('/')
                        'u' -> {
                            if (i + 5 < raw.length) {
                                val code = raw.substring(i + 2, i + 6).toIntOrNull(16)
                                if (code != null) {
                                    append(code.toChar())
                                    i += 4
                                } else append(n)
                            } else append(n)
                        }
                        else -> append(n)
                    }
                    i += 2
                } else {
                    append(c)
                    i++
                }
            }
        }

        /** Extracts text delta from an OpenAI-compatible SSE `data:` JSON line. */
        fun extractOpenAiDelta(dataPayload: String): String {
            val trimmed = dataPayload.trim()
            if (trimmed.isEmpty() || trimmed == "[DONE]") return ""
            return OPENAI_DELTA.find(trimmed)?.groupValues?.get(1)?.let(::unescapeJson).orEmpty()
        }

        /** Extracts text delta from a Gemini `streamGenerateContent?alt=sse` JSON line. */
        fun extractGeminiDelta(dataPayload: String): String {
            val trimmed = dataPayload.trim()
            if (trimmed.isEmpty() || trimmed == "[DONE]") return ""
            return GEMINI_PART.find(trimmed)?.groupValues?.get(1)?.let(::unescapeJson).orEmpty()
        }
    }
}
