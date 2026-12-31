package com.titan.core.commands

sealed interface InstantCommand {
    data class OpenApp(val appName: String) : InstantCommand
    data class OpenSettings(val page: String) : InstantCommand
    data object BatteryStatus : InstantCommand
    data object CurrentTime : InstantCommand
    data class Torch(val enabled: Boolean) : InstantCommand
    data class Volume(val percent: Int) : InstantCommand
    data class VolumeStep(val up: Boolean) : InstantCommand
    data class MediaControl(val action: String) : InstantCommand // play, pause, next, previous
    data class PlayMediaQuery(val query: String) : InstantCommand
    data class DialCall(val number: String) : InstantCommand
    data class WebSearch(val query: String) : InstantCommand
    data class SetAlarm(val hour: Int, val minute: Int, val label: String = "") : InstantCommand
    data class SetTimer(val seconds: Int, val label: String = "") : InstantCommand
    /** Direct zero-AI phone navigation executed via PilotAccessibilityService. */
    data class PhoneNav(val action: String) : InstantCommand // scroll_down, scroll_up, back, home, recents, notifications, quick_settings
}

/**
 * Natural language parser for zero-API-call instant phone commands.
 * Combines OpenUltron `CommandPlugin.kt` + Freefall `instant.py` + Hindi/Hinglish patterns.
 */
object InstantCommandParser {
    fun parse(rawInput: String): InstantCommand? {
        val text = rawInput.trim().lowercase().replace(Regex("[.?!]+$"), "")
        if (text.isBlank()) return null

        // Direct instant Phone Navigation (works even with ZERO API key when Pilot is enabled!)
        when {
            Regex("""^(scroll down|neeche scroll(?: karo)?|niche scroll(?: karo)?|page down|swipe up)$""").matches(text) ->
                return InstantCommand.PhoneNav("scroll_down")
            Regex("""^(scroll up|upar scroll(?: karo)?|page up|swipe down)$""").matches(text) ->
                return InstantCommand.PhoneNav("scroll_up")
            Regex("""^(go back|back|back jao|piche jao|peeche jao|wapas jao)$""").matches(text) ->
                return InstantCommand.PhoneNav("back")
            Regex("""^(go home|home|home screen|ghar jao|home jao)$""").matches(text) ->
                return InstantCommand.PhoneNav("home")
            Regex("""^(recents|recent apps|open recents|switch app|recent kholo)$""").matches(text) ->
                return InstantCommand.PhoneNav("recents")
            Regex("""^(open notifications?|show notifications?|notification shade|notifications? kholo)$""").matches(text) ->
                return InstantCommand.PhoneNav("notifications")
            Regex("""^(quick settings|control center|open quick settings|notification panel)$""").matches(text) ->
                return InstantCommand.PhoneNav("quick_settings")
        }

        // Battery & Time
        if (Regex("""\b(battery|charge|charging status|kitni battery)\b""").containsMatchIn(text)) return InstantCommand.BatteryStatus
        if (Regex("""\b(what time|current time|time now|kitne baje|time kya)\b""").containsMatchIn(text)) return InstantCommand.CurrentTime

        // Flashlight (English + Hinglish)
        if (Regex("""\b(turn on|switch on|enable|chalu karo|on karo)\b.*\b(flashlight|torch|light)\b|\b(torch|flashlight)\s+(on|chalu)\b""").containsMatchIn(text)) {
            return InstantCommand.Torch(true)
        }
        if (Regex("""\b(turn off|switch off|disable|band karo|off karo)\b.*\b(flashlight|torch|light)\b|\b(torch|flashlight)\s+(off|band)\b""").containsMatchIn(text)) {
            return InstantCommand.Torch(false)
        }

        // Phone dial ("call 9876543210") — opens dialer safely so user taps Call
        Regex("""^(?:call|dial|phone|ring)\s+(\+?\d[\d\s-]{2,15}\d)$""").find(text)?.let { m ->
            val digits = m.groupValues[1].replace(Regex("[\\s-]"), "")
            return InstantCommand.DialCall(digits)
        }

        // Volume step & exact percent (OpenUltron CommandPlugin)
        when {
            Regex("""^(louder|volume up|increase volume|awaz badhao|awaaz badhao|sound badhao)$""").matches(text) ->
                return InstantCommand.VolumeStep(true)
            Regex("""^(quieter|softer|volume down|decrease volume|awaz kam karo|awaaz kam karo|sound kam karo)$""").matches(text) ->
                return InstantCommand.VolumeStep(false)
            Regex("""^(mute|silent|awaz band karo)$""").matches(text) ->
                return InstantCommand.Volume(0)
        }
        Regex("""\bvolume\s+(?:to\s+)?(\d{1,3})\s*%?\b""").find(text)?.let { m ->
            return InstantCommand.Volume(m.groupValues[1].toInt().coerceIn(0, 100))
        }

        // Media controls
        when {
            Regex("""\b(pause|stop music|pause music|gaana roko|gana roko)\b""").containsMatchIn(text) -> return InstantCommand.MediaControl("pause")
            Regex("""\b(resume music|play music|gaana chalao|gana chalao)\b""").containsMatchIn(text) -> return InstantCommand.MediaControl("play")
            Regex("""\b(next song|next track|skip song|agla gaana|agla gana)\b""").containsMatchIn(text) -> return InstantCommand.MediaControl("next")
            Regex("""\b(previous song|previous track|last song|pichla gaana|pichla gana)\b""").containsMatchIn(text) -> return InstantCommand.MediaControl("previous")
        }

        // Play specific song/video ("play kesariya", "play lofi beats on youtube")
        Regex("""^play\s+(?!music\b)(.{2,80})$""").find(text)?.let { m ->
            val q = m.groupValues[1].replace(Regex("""\s+on\s+youtube$"""), "").trim()
            if (q.length >= 2) return InstantCommand.PlayMediaQuery(q)
        }

        // Search web ("search for ...", "google ...")
        Regex("""^(?:search\s+(?:for|the\s+web\s+for|google\s+for)?|google)\s+(.{2,100})$""").find(text)?.let { m ->
            return InstantCommand.WebSearch(m.groupValues[1].trim())
        }

        // Settings pages (full OpenUltron CommandPlugin PAGES map)
        val settingsMap = mapOf(
            "wi-fi" to "wifi", "wifi" to "wifi",
            "bluetooth" to "bluetooth",
            "sound" to "sound", "audio" to "sound",
            "display" to "display", "brightness" to "display",
            "battery settings" to "battery",
            "storage" to "storage",
            "apps" to "apps", "app settings" to "apps",
            "location" to "location", "gps" to "location",
            "notification settings" to "notifications",
            "settings" to "main",
        )
        for ((keyword, page) in settingsMap) {
            if (text == "open $keyword" || text == "open $keyword settings" || text == "$keyword settings") {
                return InstantCommand.OpenSettings(page)
            }
        }

        // Timer ("set timer for 10 minutes" / "10 min ka timer")
        Regex("""\btimer\s+(?:for\s+)?(\d+)\s*(second|sec|minute|min|hour|hr)s?\b""").find(text)?.let { m ->
            val value = m.groupValues[1].toIntOrNull() ?: return null
            val mult = when {
                m.groupValues[2].startsWith("h") -> 3600
                m.groupValues[2].startsWith("m") -> 60
                else -> 1
            }
            return InstantCommand.SetTimer((value * mult).coerceIn(1, 86_400))
        }
        Regex("""(\d+)\s*(sec|min|minute|hour|hr)s?\s+ka\s+timer""").find(text)?.let { m ->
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

        // Simple single-app open ONLY (avoid swallowing multi-step tasks like "open YouTube and search ...")
        Regex("""^(?:please\s+)?(?:open|launch|start)\s+([a-z0-9 ._-]{2,32})$""").find(text)?.let { m ->
            val app = m.groupValues[1].trim()
            if (!app.contains(" and ") && !app.contains(" then ") && !app.contains(" search ") && !app.contains(" click ") && !app.contains(" type ")) {
                return InstantCommand.OpenApp(app)
            }
        }
        Regex("""^([a-z0-9 ._-]{2,28})\s+(?:kholo|khol do|open karo)$""").find(text)?.let { m ->
            val app = m.groupValues[1].trim()
            if (!app.contains(" mein ") && !app.contains(" me ") && !app.contains(" aur ")) {
                return InstantCommand.OpenApp(app)
            }
        }
        return null
    }
}
