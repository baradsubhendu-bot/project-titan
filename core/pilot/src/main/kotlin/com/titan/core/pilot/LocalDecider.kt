package com.titan.core.pilot

/**
 * Fast offline heuristic decider adapted from Freefall's `decide/local.py` (MIT).
 * Zero network, zero API cost, instant on low-RAM phones (English + Hindi + Hinglish).
 */
object LocalDecider {
    data class RiskAssessment(
        val score: Float,          // 0.0 (safe) .. 1.0 (always confirm)
        val requiresConfirm: Boolean,
        val reason: String,
    )

    private val STOP_WORDS = Regex(
        """^\s*(stop|cancel|abort|halt|pause|freeze|enough|quit|ruko|ruk jao|band karo|bas karo|roko|mat karo)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val RISKY_VERB = Regex(
        """\b(send(?:s|ing)?|sent|submit(?:s|ting)?|repl(?:y|ies|ying)|post(?:s|ing)?|publish(?:es|ing)?|""" +
            """tweet|forward|delete(?:s|d|ing)?|remove(?:s|d|ing)?|erase|wipe|format|uninstall|clear\s+all|""" +
            """pay(?:s|ing|ment)?|buy(?:s|ing)?|purchase(?:s|d|ing)?|order(?:s|ing)?|checkout|subscribe|unsubscribe|""" +
            """donate|transfer|withdraw|deposit|confirm|approve|password|passcode|pin|otp|cvv|sign\s?out|log\s?out|""" +
            """factory\s*reset|call|dial|block|report)\b|भेज|हटा|मिटा|खरीद|भुगतान|कॉल|bhejo|hatao|mitao|khareedo|band\s+kar""",
        RegexOption.IGNORE_CASE,
    )

    private val HANDS_OVER = Regex(
        """\b(shar(?:e|es|ing)|upload(?:s|ing)?|grant|allow(?:\s+access)?|give\s+access|send\s+my)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val PERSONAL_DATA = Regex(
        """\b(contacts?|address\s*book|locations?|photos?|pictures?|gallery|files?|documents?|personal\s+data|phone\s+numbers?|e-?mail\s+address|calendar|health\s+data|messages?|sms)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val SYSTEM_CRITICAL = Regex(
        """\b(restart|reboot|shutdown|shut\s+down|power\s+off|lock\s+screen|factory\s+reset|airplane\s+mode|disable\s+wifi|turn\s+off\s+wifi|revoke|permission)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val SAFE_CANCEL = Regex(
        """^\s*(cancel|no|not now|skip|dismiss|close|back|later|nahi|ruko)\s*$""",
        RegexOption.IGNORE_CASE,
    )

    fun isStopCommand(text: String): Boolean = STOP_WORDS.containsMatchIn(text.trim())

    fun isPersonalDataHandoff(text: String): Boolean =
        HANDS_OVER.containsMatchIn(text) && PERSONAL_DATA.containsMatchIn(text)

    fun isSystemCritical(action: String, targetLabel: String = ""): Boolean =
        SYSTEM_CRITICAL.containsMatchIn("$action $targetLabel")

    /**
     * Evaluates whether a planned Pilot command should execute automatically or ask Yes/No first.
     */
    fun assessRisk(
        commandLine: String,
        targetLabel: String,
        targetResourceId: String = "",
        userGoal: String = "",
    ): RiskAssessment {
        val cleanTarget = targetLabel.trim()
        val combined = "$commandLine $cleanTarget $targetResourceId"

        if (cleanTarget.isNotBlank() && SAFE_CANCEL.matches(cleanTarget)) {
            return RiskAssessment(0.05f, false, "Safe cancel/dismiss action.")
        }

        if (isPersonalDataHandoff(combined)) {
            return RiskAssessment(0.95f, true, "Shares personal data (contacts, location, photos, or files).")
        }

        if (isSystemCritical(commandLine, cleanTarget)) {
            val userNamed = SYSTEM_CRITICAL.find(userGoal)?.value
            return if (userNamed == null) {
                RiskAssessment(0.98f, true, "System-level action not explicitly requested.")
            } else {
                RiskAssessment(0.85f, true, "System-level action requires final Yes/No confirmation.")
            }
        }

        if (RISKY_VERB.containsMatchIn(cleanTarget) || RISKY_VERB.containsMatchIn(targetResourceId)) {
            return RiskAssessment(0.90f, true, "Target \"$cleanTarget\" looks irreversible (send/delete/pay/account).")
        }

        if (commandLine.trim().startsWith("type ", ignoreCase = true) && commandLine.contains("\\n")) {
            return RiskAssessment(0.82f, true, "Multi-line text may submit or send automatically.")
        }

        // Unlabeled interactive button = conservative ask in Drive mode
        if (commandLine.trim().startsWith("click", ignoreCase = true) && cleanTarget.isBlank() && targetResourceId.isBlank()) {
            return RiskAssessment(0.70f, true, "Button has no readable label on screen.")
        }

        return RiskAssessment(0.15f, false, "Routine navigation step.")
    }

    /** Quickly checks if user's text looks like a direct UI automation / Pilot request (English + Hindi + Hinglish). */
    fun looksLikePilotTask(text: String): Boolean {
        val lower = text.trim().lowercase()
        return lower.startsWith("pilot:") ||
            lower.startsWith("pilot ") ||
            Regex("""\b(click|tap|press|scroll|swipe|open\s+.+\s+and\s+|go\s+to\s+.+\s+and\s+|type\s+|search\s+.+\s+in\s+|like\s+.+\s+post|add\s+\d+\s+and\s+\d+|multiply\s+\d+)\b""").containsMatchIn(lower) ||
            Regex("""\b(jaake|jake|par\s+click|pe\s+click|pe\s+tap|par\s+tap|kholke|khol\s+ke|daba|dabao|mein\s+search|me\s+search|mein\s+jao|me\s+jao|like\s+karo|comment\s+karo)\b""").containsMatchIn(lower)
    }
}
