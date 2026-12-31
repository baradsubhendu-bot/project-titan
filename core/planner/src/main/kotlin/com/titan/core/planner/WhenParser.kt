package com.titan.core.planner

import java.util.Calendar
import java.util.Locale

data class ParsedTime(
    val epochMs: Long,
    val cleanedText: String,
    val hasExplicitTime: Boolean,
)

/**
 * Natural-language date & time parser for English, Hindi, and Hinglish.
 * Inspired by ITACHI's When.Parse (MIT).
 */
object WhenParser {
    private val SMALL_NUMS = mapOf(
        "a" to 1, "an" to 1, "one" to 1, "ek" to 1, "एक" to 1,
        "two" to 2, "do" to 2, "दो" to 2,
        "three" to 3, "teen" to 3, "तीन" to 3,
        "four" to 4, "char" to 4, "चार" to 4,
        "five" to 5, "paanch" to 5, "panch" to 5, "पांच" to 5,
        "ten" to 10, "das" to 10, "दस" to 10,
        "fifteen" to 15, "pandrah" to 15,
        "twenty" to 20, "bees" to 20,
        "thirty" to 30, "tees" to 30,
    )

    private val CLOCK_RX = Regex("""\b(\d{1,2})(?::(\d{2}))?\s*(am|pm|baje|बजे|o'?clock)\b""", RegexOption.IGNORE_CASE)
    private val REL_RX = Regex(
        """\b(?:in\s+|after\s+)?(\d+|a|an|one|two|three|four|five|ten|fifteen|twenty|thirty|ek|do|teen|char|paanch|panch|das)\s+(minutes?|mins?|minat|hours?|hrs?|ghante|days?|din|weeks?|hafte)\b(?:\s+(?:mein|me|baad))?""",
        RegexOption.IGNORE_CASE,
    )
    private val WEEK_DAYS = listOf(
        listOf("sunday", "ravivar", "raviwar", "रविवार") to Calendar.SUNDAY,
        listOf("monday", "somvar", "somwar", "सोमवार") to Calendar.MONDAY,
        listOf("tuesday", "mangalvar", "mangalwar", "मंगलवार") to Calendar.TUESDAY,
        listOf("wednesday", "budhvar", "budhwar", "बुधवार") to Calendar.WEDNESDAY,
        listOf("thursday", "guruvar", "guruwar", "गुरुवार") to Calendar.THURSDAY,
        listOf("friday", "shukravar", "shukrawar", "शुक्रवार") to Calendar.FRIDAY,
        listOf("saturday", "shanivar", "shaniwar", "शनिवार") to Calendar.SATURDAY,
    )

    fun parse(input: String, nowMs: Long = System.currentTimeMillis()): ParsedTime? {
        var rest = input.trim()
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        var hasDate = false
        var hasTime = false
        var explicitHour = 9
        var explicitMinute = 0

        // Relative time ("in 20 minutes", "2 hours", "das minute baad")
        REL_RX.find(rest)?.let { m ->
            val rawNum = m.groupValues[1].lowercase(Locale.ROOT)
            val amount = rawNum.toIntOrNull() ?: SMALL_NUMS[rawNum] ?: return@let
            val unit = m.groupValues[2].lowercase(Locale.ROOT)
            when {
                unit.startsWith("m") -> cal.add(Calendar.MINUTE, amount)
                unit.startsWith("h") || unit.startsWith("g") -> cal.add(Calendar.HOUR_OF_DAY, amount)
                unit.startsWith("d") -> cal.add(Calendar.DAY_OF_YEAR, amount)
                unit.startsWith("w") || unit.startsWith("haf") -> cal.add(Calendar.DAY_OF_YEAR, amount * 7)
            }
            rest = rest.removeRange(m.range).trim()
            return ParsedTime(cal.timeInMillis, cleanGlue(rest), hasExplicitTime = true)
        }

        // Clock time ("7:30 am", "5 baje")
        CLOCK_RX.find(rest)?.let { m ->
            var h = m.groupValues[1].toIntOrNull() ?: return@let
            val min = m.groupValues[2].toIntOrNull() ?: 0
            val half = m.groupValues[3].lowercase(Locale.ROOT)
            if (half == "pm" && h < 12) h += 12
            else if (half == "am" && h == 12) h = 0
            else if ((half == "baje" || half == "बजे") && h < 8) h += 12
            if (h in 0..23 && min in 0..59) {
                explicitHour = h
                explicitMinute = min
                hasTime = true
                rest = rest.removeRange(m.range).trim()
            }
        }

        // Day words
        val lower = rest.lowercase(Locale.ROOT)
        when {
            Regex("""\b(day after tomorrow|parso|परसों)\b""").containsMatchIn(lower) -> {
                cal.add(Calendar.DAY_OF_YEAR, 2)
                hasDate = true
                rest = rest.replace(Regex("""\b(day after tomorrow|parso|परसों)\b""", RegexOption.IGNORE_CASE), "")
            }
            Regex("""\b(tomorrow|tmrw|kal|कल)\b""").containsMatchIn(lower) -> {
                cal.add(Calendar.DAY_OF_YEAR, 1)
                hasDate = true
                rest = rest.replace(Regex("""\b(tomorrow|tmrw|kal|कल)\b""", RegexOption.IGNORE_CASE), "")
            }
            Regex("""\b(today|tonight|aaj|आज)\b""").containsMatchIn(lower) -> {
                hasDate = true
                rest = rest.replace(Regex("""\b(today|tonight|aaj|आज)\b""", RegexOption.IGNORE_CASE), "")
            }
            else -> {
                for ((words, targetDow) in WEEK_DAYS) {
                    val rx = Regex("""\b(?:next\s+)?(?:${words.joinToString("|")})\b""", RegexOption.IGNORE_CASE)
                    if (rx.containsMatchIn(rest)) {
                        val diff = (targetDow - cal.get(Calendar.DAY_OF_WEEK) + 7) % 7
                        cal.add(Calendar.DAY_OF_YEAR, if (diff == 0) 7 else diff)
                        hasDate = true
                        rest = rest.replace(rx, "")
                        break
                    }
                }
            }
        }

        if (!hasDate && !hasTime) return null

        cal.set(Calendar.HOUR_OF_DAY, explicitHour)
        cal.set(Calendar.MINUTE, explicitMinute)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (!hasDate && cal.timeInMillis <= nowMs) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return ParsedTime(cal.timeInMillis, cleanGlue(rest), hasExplicitTime = hasTime)
    }

    private fun cleanGlue(s: String): String =
        s.replace(Regex("""\s{2,}"""), " ")
            .replace(Regex("""^(remind me to|remind me|yaad dilana|by|at|on|for|ko|tak)\s+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+(by|at|on|for|ko|tak)$""", RegexOption.IGNORE_CASE), "")
            .trim(' ', ',', '.', '!')
}
