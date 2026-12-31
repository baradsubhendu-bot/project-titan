package com.titan.core.security

/** Redacts sensitive secrets before content leaves the device or enters conversational memory. */
object PrivacyRedactor {
    private val CARD_PATTERN = Regex("""\b\d(?:[ -]?\d){12,18}\b""")
    private val SECRET_CONTEXT = Regex(
        """\b(otp|code|pin|passcode|password|cvv|cvc|verification|2fa|mfa|recovery key|seed phrase|secret key|bearer)\b|कोड|ओटीपी|पासवर्ड""",
        RegexOption.IGNORE_CASE,
    )
    private val DIGITS_TOKEN = Regex("""\d(?:[ -]?\d){2,9}""")
    private val API_KEY_PATTERNS = listOf(
        Regex("""sk-[A-Za-z0-9_\-]{16,}"""),
        Regex("""sk-ant-[A-Za-z0-9_\-]{16,}"""),
        Regex("""sk-or-v1-[A-Za-z0-9]{16,}"""),
        Regex("""AIza[0-9A-Za-z_\-]{20,}"""),
        Regex("""nvapi-[A-Za-z0-9_\-]{20,}"""),
        Regex("""gsk_[A-Za-z0-9]{20,}"""),
    )

    fun redact(text: String): String {
        var cleaned = text.replace(CARD_PATTERN, "[REDACTED_CARD]")
        for (pattern in API_KEY_PATTERNS) {
            cleaned = cleaned.replace(pattern, "[REDACTED_API_KEY]")
        }
        if (SECRET_CONTEXT.containsMatchIn(cleaned)) {
            cleaned = cleaned.replace(DIGITS_TOKEN, "[REDACTED_CODE]")
        }
        return cleaned
    }

    fun containsSensitiveSecret(text: String): Boolean {
        if (CARD_PATTERN.containsMatchIn(text)) return true
        if (API_KEY_PATTERNS.any { it.containsMatchIn(text) }) return true
        return SECRET_CONTEXT.containsMatchIn(text) && DIGITS_TOKEN.containsMatchIn(text)
    }

    fun isSecretField(label: String, resourceName: String = ""): Boolean {
        val normalized = "$label ${resourceName.substringAfterLast('/').replace(Regex("[_.-]"), " ")}"
        return SECRET_CONTEXT.containsMatchIn(normalized)
    }

    fun isTypableSafely(text: String): Boolean = !CARD_PATTERN.containsMatchIn(text) && API_KEY_PATTERNS.none { it.containsMatchIn(text) }
}
