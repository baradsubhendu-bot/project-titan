package com.titan.core.pilot

import com.titan.core.security.PrivacyRedactor

data class TaughtAct(
    val cmd: String, // open, click, type, press
    val pkg: String,
    val label: String = "",
    val code: String = "",
    val text: String = "",
    val on: Boolean? = null,
    val title: String = "",
    val near: String = "",
)

data class ScreenSpot(
    val pkg: String,
    val label: String,
    val code: String,
    val editable: Boolean,
    val title: String = "",
    val near: String = "",
)

/**
 * Teach-Titan-a-Routine step matcher.
 * Adapted from OpenUltron Lessons.kt (Apache-2.0): never guesses ambiguous elements,
 * tolerates changing unread counts, distinguishes rows by nearby numbers, rejects secrets.
 */
object LessonsMatcher {
    const val MAX_STEPS = 60

    private val COUNT_SUFFIX = Regex("""(?<![\w:.])\d[\d,.]*\+?(?=\s+(?:unread|new|missed|notifications?)\b)""")
    private val ROW_MARKER = Regex("""(?:\p{L}+ )?#?\d{1,3}(?:[:.]\d{1,2})*(?:\s?[ap]\.?m\.?)?""", RegexOption.IGNORE_CASE)

    private fun norm(s: String) = s.trim().lowercase()
    private fun noCounts(s: String) = norm(s).replace(COUNT_SUFFIX, "0")

    fun recordStep(steps: MutableList<TaughtAct>, act: TaughtAct): Boolean {
        if (isSecret(act.label, act.code, act.text)) return false
        if (steps.size >= MAX_STEPS) return false
        val last = steps.lastOrNull()
        if (act.cmd == "type" && last?.cmd == "type" && last.pkg == act.pkg && last.label == act.label && last.code == act.code) {
            steps.removeAt(steps.lastIndex)
        }
        steps.add(act)
        return true
    }

    fun isSecret(label: String, code: String, text: String): Boolean =
        !PrivacyRedactor.isTypableSafely(text) ||
            PrivacyRedactor.isSecretField(label, code) ||
            PrivacyRedactor.redact(text) != text

    fun nearMarkers(words: List<String>): String {
        if (words.any { PrivacyRedactor.isSecretField(it) }) return ""
        return words.map { it.trim() }
            .filter { ROW_MARKER.matches(it) && !isSecret("", "", it) }
            .distinct()
            .takeIf { it.size <= 2 }
            ?.joinToString("\n")
            .orEmpty()
    }

    fun findMatch(spots: List<ScreenSpot>, act: TaughtAct): Pair<Int?, String> {
        val candidates = spots.indices.filter {
            spots[it].pkg == act.pkg && (act.cmd != "type" || spots[it].editable)
        }
        val predicates = listOf<(ScreenSpot) -> Boolean>(
            { act.label.isNotBlank() && norm(it.label) == norm(act.label) && it.code == act.code },
            { act.label.isBlank() && act.code.isNotBlank() && it.code == act.code },
            { act.label.isNotBlank() && act.code.isNotBlank() && it.code == act.code && noCounts(it.label) == noCounts(act.label) },
            { act.label.isNotBlank() && norm(it.label) == norm(act.label) },
            { act.title.any(Char::isLetter) && act.title.length > 1 && norm(it.title) == norm(act.title) && it.code == act.code },
            { act.cmd == "type" && act.label.isBlank() && act.code.isBlank() },
        )
        for (pred in predicates) {
            val hits = candidates.filter { idx ->
                pred(spots[idx]) && (act.near.isBlank() || norm(spots[idx].near) == norm(act.near))
            }
            if (hits.size == 1) return hits[0] to ""
            if (hits.size > 1) return null to "Found ${hits.size} matching controls for '${friendlyName(act)}'. Stopping instead of guessing."
        }
        return null to "Could not find '${friendlyName(act)}' on the current screen."
    }

    fun friendlyName(act: TaughtAct): String =
        act.title.ifBlank { act.label }.ifBlank { act.code.replace('_', ' ') }.ifBlank { "text field" }.take(60)
}
