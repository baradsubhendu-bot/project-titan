package com.titan.core.commands

sealed interface InstantCommand {
    data class OpenApp(val appName: String) : InstantCommand
    data class OpenSettings(val page: String) : InstantCommand
    data object BatteryStatus : InstantCommand
    data object CurrentTime : InstantCommand
    data class Torch(val enabled: Boolean) : InstantCommand
    data class Volume(val percent: Int) : InstantCommand
    data class MediaControl(val action: String) : InstantCommand // play, pause, next, previous
    data class SetAlarm(val hour: Int, val minute: Int, val label: String = "") : InstantCommand
    data class SetTimer(val seconds: Int, val label: String = "") : InstantCommand
}

/**
 * Pure-Kotlin natural language parser for zero-API-call instant commands.
 * Supports English and common Hinglish patterns.
 */
object InstantCommandParser {
    fun parse(rawInput: String): InstantCommand? {
        val text = rawInput.trim().lowercase().replace(Regex("[.?!]+$"), "")
        if (text.isBlank()) return null

        // Battery & Time
        if (Regex("""\b(battery|charge|charging status)\b""").containsMatchIn(text)) return InstantCommand.BatteryStatus
        if (Regex("""\b(what time|current time|time now|kitne baje)\b""").containsMatchIn(text)) return InstantCommand.CurrentTime

        // Flashlight
        if (Regex("""\b(turn on|switch on|enable)\b.*\b(flashlight|torch)\b|\btorch on\b|\bflashlight on\b""").containsMatchIn(text)) {
            return InstantCommand.Torch(true)
        }
        if (Regex("""\b(turn off|switch off|disable)\b.*\b(flashlight|torch)\b|\btorch off\b|\bflashlight off\b""").containsMatchIn(text)) {
            return InstantCommand.Torch(false)
        }

        // Settings pages
        val settingsMap = mapOf(
            "wi-fi" to "wifi", "wifi" to "wifi",
            "bluetooth" to "bluetooth",
            "sound" to "sound", "audio" to "sound",
            "display" to "display", "brightness" to "display",
            "battery settings" to "battery",
            "settings" to "main",
        )
        for ((keyword, page) in settingsMap) {
            if (text == "open $keyword" || text == "open $keyword settings" || text == "$keyword settings") {
                return InstantCommand.OpenSettings(page)
            }
        }

        // Volume
        Regex("""\bvolume\s+(?:to\s+)?(\d{1,3})\b""").find(text)?.let { m ->
            return InstantCommand.Volume(m.groupValues[1].toInt().coerceIn(0, 100))
        }

        // Media
        when {
            Regex("""\b(pause|stop music|pause music)\b""").containsMatchIn(text) -> return InstantCommand.MediaControl("pause")
            Regex("""\b(resume|play music)\b""").containsMatchIn(text) -> return InstantCommand.MediaControl("play")
            Regex("""\b(next song|next track|skip song)\b""").containsMatchIn(text) -> return InstantCommand.MediaControl("next")
            Regex("""\b(previous song|previous track|last song)\b""").containsMatchIn(text) -> return InstantCommand.MediaControl("previous")
        }

        // Timer ("set timer for 10 minutes")
        Regex("""\btimer\s+(?:for\s+)?(\d+)\s*(second|sec|minute|min|hour|hr)s?\b""").find(text)?.let { m ->
            val value = m.groupValues[1].toIntOrNull() ?: return null
            val mult = when {
                m.groupValues[2].startsWith("h") -> 3600
                m.groupValues[2].startsWith("m") -> 60
                else -> 1
            }
            return InstantCommand.SetTimer((value * mult).coerceIn(1, 86_400))
        }

        // Alarm ("set alarm for 7:30 am" or "alarm for 7 pm")
        Regex("""\balarm\s+(?:for\s+)?(\d{1,2})(?::(\d{2}))?\s*(am|pm)?\b""").find(text)?.let { m ->
            var hour = m.groupValues[1].toIntOrNull() ?: return null
            val min = m.groupValues[2].toIntOrNull() ?: 0
            val meridiem = m.groupValues[3]
            if (meridiem == "pm" && hour < 12) hour += 12
            if (meridiem == "am" && hour == 12) hour = 0
            if (hour in 0..23 && min in 0..59) return InstantCommand.SetAlarm(hour, min)
        }

        // Open app (English & Hinglish)
        Regex("""^(?:please\s+)?(?:open|launch|start)\s+(.+)$""").find(text)?.let { m ->
            val app = m.groupValues[1].trim()
            if (app.length >= 2) return InstantCommand.OpenApp(app)
        }
        Regex("""^(.+?)\s+(?:kholo|khol do|open karo)$""").find(text)?.let { m ->
            val app = m.groupValues[1].trim()
            if (app.length >= 2) return InstantCommand.OpenApp(app)
        }
        return null
    }
}
