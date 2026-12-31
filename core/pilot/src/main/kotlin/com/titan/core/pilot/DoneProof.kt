package com.titan.core.pilot

/**
 * Post-action verification adapted from Freefall's `brain/done_proof.py` (MIT).
 * Stops Pilot from prematurely claiming "done" when the run history or screen
 * shows clear evidence the task is still incomplete.
 */
object DoneProofVerifier {
    data class VerificationResult(
        val proved: Boolean,
        val reason: String = "",
    )

    private val QUESTION_WORD = Regex(
        """\?|\b(what|when|where|who|why|how many|how much|kya|kitna|kitne|kab|kahan|kaun|batao)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val TOGGLE_ON_GOAL = Regex("""\b(turn on|enable|switch on|on karo|chalu karo)\b""", RegexOption.IGNORE_CASE)
    private val TOGGLE_OFF_GOAL = Regex("""\b(turn off|disable|switch off|off karo|band karo)\b""", RegexOption.IGNORE_CASE)

    fun verifyDone(
        goal: String,
        summary: String,
        didSteps: List<String>,
        screenText: String,
        lastTypedPairs: List<Pair<String, String>> = emptyList(), // expectedText to fieldValueAfter
        toggledLabels: List<String> = emptyList(),
    ): VerificationResult {
        // 1. Existing numeric proof check (from OpenUltron / PilotRules)
        PilotRules.isResultUnproved(summary, screenText)?.let { missing ->
            return VerificationResult(false, "Result '$missing' is not visible on screen yet.")
        }

        // 2. Question task must actually provide an answer summary
        if (QUESTION_WORD.containsMatchIn(goal) && summary.trim().length < 4) {
            return VerificationResult(false, "Your request asked a question, but no answer was produced.")
        }

        // 3. Only opened an app when task looks multi-step
        if (didSteps.isNotEmpty() && didSteps.all { it.trim().startsWith("open ", ignoreCase = true) }) {
            val words = goal.trim().split(Regex("\\s+")).size
            if (words >= 4) {
                return VerificationResult(false, "Only opened the app — nothing inside it was completed yet.")
            }
        }

        // 4. Repeated identical type step suggests the first try didn't land
        val typeLines = didSteps.filter { it.trim().startsWith("type ", ignoreCase = true) }
        if (typeLines.size >= 2 && typeLines.last().substringBefore("->").trim() == typeLines[typeLines.size - 2].substringBefore("->").trim()) {
            return VerificationResult(false, "The same text was typed twice — please verify the field landed properly.")
        }

        // 5. Switch toggled an even number of times returns to original state
        val counts = toggledLabels.filter { it.isNotBlank() }.groupingBy { it.lowercase() }.eachCount()
        counts.entries.firstOrNull { it.value >= 2 && it.value % 2 == 0 }?.let { (label, n) ->
            return VerificationResult(false, "Switch '$label' was tapped $n times, returning to its starting state.")
        }

        // 6. Glued text field detection (e.g. "0.01.0" after typing "1.0" into "0.0")
        lastTypedPairs.forEach { (typed, actual) ->
            if (typed.isNotBlank() && actual.contains(typed) && actual.length > typed.length &&
                (actual.startsWith(typed).not() && actual.endsWith(typed))
            ) {
                return VerificationResult(false, "Field value '$actual' appears glued to earlier text instead of '$typed'.")
            }
        }

        // 7. Contradictory switch hint in screen dump
        if (TOGGLE_ON_GOAL.containsMatchIn(goal) && screenText.contains("(off)", ignoreCase = true) && !screenText.contains("(on)", ignoreCase = true)) {
            return VerificationResult(false, "Goal asked to turn ON, but screen still shows switch OFF.")
        }
        if (TOGGLE_OFF_GOAL.containsMatchIn(goal) && screenText.contains("(on)", ignoreCase = true) && !screenText.contains("(off)", ignoreCase = true)) {
            return VerificationResult(false, "Goal asked to turn OFF, but screen still shows switch ON.")
        }

        return VerificationResult(true, "Verified.")
    }
}
