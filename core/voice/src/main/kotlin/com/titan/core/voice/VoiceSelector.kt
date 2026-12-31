package com.titan.core.voice

/** Plain TTS voice description without Android types for pure-JVM unit testing. */
data class VoiceOption(
    val name: String,
    val lang: String,
    val country: String,
    val quality: Int,
    val isNetwork: Boolean,
    val isInstalled: Boolean = true,
)

enum class SupportedVoiceLanguage(val code: String, val label: String, val note: String) {
    ENGLISH_IN("en-IN", "English (India)", "Supported on most Android devices"),
    ENGLISH_US("en-US", "English (US)", "Supported on most Android devices"),
    HINDI("hi-IN", "Hindi (हिन्दी)", "Requires Hindi speech/TTS pack for offline"),
    HINGLISH("hi-IN", "Hinglish", "Uses Hindi/English speech recognition + AI reply"),
    ODIA("or-IN", "Odia (ଓଡ଼ିଆ)", "Availability depends on installed Android speech engine and AI provider"),
}

/**
 * TTS voice selector adapted from OpenUltron's VoiceRules.kt (Apache-2.0).
 * Prefers matching country, offline availability, and highest voice quality.
 */
object VoiceSelector {
    private val MALE_CODES = setOf("end", "ene", "gbb", "gbd", "rjs", "iol", "iom", "tpd", "hid", "hie", "ptd")
    private val FEMALE_CODES = setOf("ena", "enc", "gba", "gbc", "gbg", "fis", "sfg", "iob", "iog", "tpc", "tpf", "hia", "hic", "cfn", "afs", "pte")

    fun inferIsMale(name: String): Boolean? {
        val lower = name.lowercase()
        val speakerCode = Regex("-x-([a-z]{3})").find(lower)?.groupValues?.get(1)
        return when {
            speakerCode in MALE_CODES -> true
            speakerCode in FEMALE_CODES -> false
            Regex("female|smtf\\d").containsMatchIn(lower) -> false
            Regex("male|smtm\\d").containsMatchIn(lower) -> true
            else -> null
        }
    }

    fun pickBest(
        voices: List<VoiceOption>,
        lang: String,
        country: String,
        preferMale: Boolean,
    ): VoiceOption? {
        val eligible = voices.filter { it.lang.equals(lang, ignoreCase = true) && (it.isInstalled || it.isNetwork) }
        val genderMatched = eligible.filter { inferIsMale(it.name) == preferMale }
        val pool = genderMatched.ifEmpty { eligible }
        return pool.sortedBy { it.name }
            .maxWithOrNull(compareBy({ it.country.equals(country, ignoreCase = true) }, { !it.isNetwork }, { it.quality }))
    }
}
