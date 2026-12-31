package com.titan.core.pilot

import com.titan.core.security.PrivacyRedactor

data class PilotStep(
    val cmd: String,
    val id: Int? = null,
    val text: String = "",
)

/**
 * Pure-Kotlin safety & parsing rules for TITAN PILOT.
 * Adapted from OpenUltron PilotRules.kt (Apache-2.0) and OpenPhoneUse (MIT).
 */
object PilotRules {
    private val LINE = Regex("""^(open|click|type|press|scroll|swipe|wait|done)\b\s*(.*)$""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val QUOTED = Regex(""""((?:[^"\\]|\\.)*)"""")
    private val NUM = Regex("""#(\d{1,4})""")
    private val KEYS = setOf("back", "home", "enter", "notifications")

    private val RISKY = Regex(
        """\b(delete|remove|erase|clear all|format|uninstall|install|update|send|post|publish|submit|reply|share|tweet|forward|buy|pay|purchase|""" +
            """order|checkout|check out|subscribe|unsubscribe|donate|book|transfer|withdraw|deposit|confirm|accept|agree|allow|grant|""" +
            """approve|call|dial|block|report|reset|sign out|log ?out|turn off|disable|power off|restart)\b|भेज|हटा|मिटा|खरीद|भुगतान|कॉल""",
        RegexOption.IGNORE_CASE,
    )
    private val TRIAL = Regex("""\bfree trial\b|^\s*(try|get|start)\b.{0,25}(\bfree\b|\btrial\b|[₹$€£]\s?\d)""", RegexOption.IGNORE_CASE)
    private val THEIR_POST = Regex("""\S+['’]s (post|update)\b""", RegexOption.IGNORE_CASE)

    private val BLOCKED_APPS = Regex(
        """bank|wallet|upi\b|\bbhim|paytm|phonepe|paisa|paypal|(^|[._ ])[gs]?pay\b|\bsbi|yono|hdfc|icici|axis\.?mobile|kotak|""" +
            """authenticator|password|1password|bitwarden|lastpass|keepass|dashlane|proton\.?pass|coinbase|binance|metamask|crypto|""" +
            """zerodha|kite|groww|upstox|robinhood|revolut|venmo|cash ?app|permissioncontroller|packageinstaller""",
        RegexOption.IGNORE_CASE,
    )

    fun isBlockedApp(vararg identifiers: String?): Boolean =
        identifiers.any { !it.isNullOrBlank() && BLOCKED_APPS.containsMatchIn(it) }

    fun isRiskyControl(label: String, resourceName: String = "", drafted: Boolean = false): Boolean {
        val codeWords = resourceName.substringAfterLast('/').replace(Regex("([a-z])([A-Z])"), "$1 $2").replace(Regex("[_.-]"), " ")
        return (label.isBlank() && resourceName.isBlank()) ||
            RISKY.containsMatchIn(label.replace(THEIR_POST, "")) ||
            RISKY.containsMatchIn(codeWords) ||
            TRIAL.containsMatchIn(label) ||
            (drafted && Regex("""\bcomment\b""", RegexOption.IGNORE_CASE).containsMatchIn("$label $codeWords"))
    }

    fun isEnterSafe(label: String, resourceName: String = ""): Boolean {
        val codeWords = resourceName.substringAfterLast('/').replace(Regex("[_.-]"), " ")
        return Regex("""\b(search|find|address|url|filter|web address)\b|खोज""", RegexOption.IGNORE_CASE)
            .containsMatchIn("$label $codeWords")
    }

    fun pickControlIndex(names: List<String>, id: Int?, name: String): Pair<Int?, String> {
        val at = id?.minus(1)
        if (name.isBlank()) {
            return when {
                at == null || at !in names.indices -> null to "There is no control #$id."
                names[at].isNotBlank() && names.count { it == names[at] } == 1 -> null to "Use its exact name: click \"${names[at]}\"."
                else -> at to ""
            }
        }
        val want = name.trim().lowercase()
        val hits = names.indices.filter { names[it].trim().lowercase() == want }
            .ifEmpty { names.indices.filter { want.length >= 4 && names[it].trim().lowercase().startsWith(want) } }
        return when {
            hits.isEmpty() -> null to "There is no \"$name\" on this screen."
            hits.size == 1 -> hits[0] to ""
            at in hits -> at to ""
            else -> null to "Ambiguous: ${hits.size} elements are named \"$name\". Stopping instead of guessing."
        }
    }

    fun parseCommand(line: String): PilotStep? {
        val m = LINE.find(line.trim().trim('`').trim()) ?: return null
        val cmd = m.groupValues[1].lowercase()
        val rest = m.groupValues[2].trim()
        val q = QUOTED.find(rest)
        val text = q?.groupValues?.get(1)?.replace("\\\"", "\"") ?: ""
        val id = NUM.find(if (q == null) rest else rest.substring(0, q.range.first))?.groupValues?.get(1)?.toInt()
        return when (cmd) {
            "click" -> if (id != null || text.isNotBlank()) PilotStep(cmd, id, text) else null
            "type" -> if (id != null && q != null) PilotStep(cmd, id, text) else null
            "press" -> rest.trim('"').lowercase().takeIf { it in KEYS }?.let { PilotStep(cmd, null, it) }
            "scroll" -> PilotStep(cmd, id, if (Regex("""\bup\b""").containsMatchIn(rest.lowercase())) "up" else "down")
            "swipe" -> PilotStep("scroll", id, if (Regex("""\bdown\b""").containsMatchIn(rest.lowercase())) "up" else "down")
            "wait" -> PilotStep(cmd, null, (Regex("""\d{1,6}""").find(rest)?.value?.toInt() ?: 500).coerceAtMost(3000).toString())
            else -> (if (q != null) text else rest).takeIf { it.isNotBlank() }?.let { PilotStep(cmd, null, it) }
        }
    }

    fun redactScreenText(text: String): String = PrivacyRedactor.redact(text)

    fun isResultUnproved(summary: String, screenText: String): String? {
        val resultPattern = Regex("""(?:=|\b(?:is|equals|shows?))\s*(-?\d[\d,.]*)""", RegexOption.IGNORE_CASE)
        val keyButton = Regex("""^(#\d+ )?(button|switch) "\d+"""")
        val idPrefix = Regex("""^#\d+ """)
        val normalizeNum = { t: String -> t.replace(",", "").trimEnd('.') }
        val claimed = resultPattern.findAll(summary).lastOrNull()?.groupValues?.get(1)?.let(normalizeNum) ?: return null
        val visible = screenText.lines()
            .filterNot { keyButton.containsMatchIn(it.trim()) }
            .flatMap { line ->
                Regex("""-?\d[\d,.]*""").findAll(line.trim().replace(idPrefix, "")).map { normalizeNum(it.value) }
            }.toSet()
        return claimed.takeIf { it !in visible }
    }

    /** Matches OpenUltron PilotRules.firstApp: immediately opens the app named first in a request. */
    fun firstApp(request: String, installedAppLabels: List<String>): String? {
        val low = request.trim().lowercase()
        val afterOpen = Regex("""(?:open|launch|start|in|on)\s+([a-z0-9][a-z0-9 ._-]{1,28})""").find(low)?.groupValues?.get(1)
            ?: Regex("""^([a-z0-9][a-z0-9 ._-]{1,24})\s+(?:mein|me|kholo|pe|par)\b""").find(low)?.groupValues?.get(1)
        val candidates = installedAppLabels.filter { it.length >= 3 && !isBlockedApp(it) }
        if (afterOpen != null) {
            val clean = afterOpen.trim()
            candidates.firstOrNull { clean == it.lowercase() || clean.startsWith("${it.lowercase()} ") }?.let { return it }
        }
        return candidates.sortedByDescending { it.length }.firstOrNull { label ->
            Regex("""\b${Regex.escape(label.lowercase())}\b""").containsMatchIn(low)
        }
    }

    /** Checks if the set of visible controls stayed unchanged (e.g. calculator keypad). */
    fun sameControls(before: List<String>, after: List<String>): Boolean =
        before.size == after.size && before.zip(after).all { (a, b) -> a == b }
}
