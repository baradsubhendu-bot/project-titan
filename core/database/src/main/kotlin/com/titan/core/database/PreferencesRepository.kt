package com.titan.core.database

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.titanPrefsStore by preferencesDataStore(name = "titan_preferences")

data class TitanPreferences(
    val onboardingCompleted: Boolean = false,
    val darkTheme: Boolean = true,
    val memoryEnabled: Boolean = true,
    val activeProviderId: String = "gemini",
    val activeModelId: String = "gemini-2.0-flash",
    val offlineModeOnly: Boolean = false,
    val paidProvidersAllowed: Boolean = false,
    val dailyRequestLimit: Int = 200,
    val voiceLanguage: String = "en-IN",
    val voiceSpeechRate: Float = 1.0f,
    val voicePreferMale: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val handsFreeInApp: Boolean = false,
    val allowCloudNotifications: Boolean = false,
    val autonomyMode: String = "BALANCED",
    val defaultCity: String = "",
    val workStartHour: Int = 9,
    val workEndHour: Int = 21,
    val pilotMode: String = "DRIVE",
    val accentHex: String = "#2EE6D6",
    val orbStyle: String = "NEURAL",
    val lowRamSaver: Boolean = true,
    val localDeciderEnabled: Boolean = true,
    val deepFocusMode: Boolean = false,
    val callMeName: String = "",
    val activeConversationId: String = "default",
    val floatingOrbEnabled: Boolean = true,
    val operatingMode: String = "BALANCED",
    val dataSaverEnabled: Boolean = false,
    val customEndpoints: String = "",
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val ONBOARDING = booleanPreferencesKey("onboarding_done")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        val PROVIDER = stringPreferencesKey("active_provider")
        val MODEL = stringPreferencesKey("active_model")
        val OFFLINE_ONLY = booleanPreferencesKey("offline_only")
        val PAID_ALLOWED = booleanPreferencesKey("paid_allowed")
        val DAILY_LIMIT = intPreferencesKey("daily_limit")
        val VOICE_LANG = stringPreferencesKey("voice_lang")
        val VOICE_RATE = floatPreferencesKey("voice_rate")
        val VOICE_MALE = booleanPreferencesKey("voice_male")
        val WAKE_WORD = booleanPreferencesKey("wake_word")
        val HANDS_FREE = booleanPreferencesKey("hands_free")
        val CLOUD_NOTIF = booleanPreferencesKey("cloud_notif")
        val AUTONOMY = stringPreferencesKey("autonomy_mode")
        val CITY = stringPreferencesKey("default_city")
        val WORK_START = intPreferencesKey("work_start_hour")
        val WORK_END = intPreferencesKey("work_end_hour")
        val PILOT_MODE = stringPreferencesKey("pilot_mode")
        val ACCENT_HEX = stringPreferencesKey("accent_hex")
        val ORB_STYLE = stringPreferencesKey("orb_style")
        val LOW_RAM = booleanPreferencesKey("low_ram_saver")
        val LOCAL_DECIDER = booleanPreferencesKey("local_decider_enabled")
        val DEEP_FOCUS = booleanPreferencesKey("deep_focus_mode")
        val CALL_ME = stringPreferencesKey("call_me_name")
        val ACTIVE_CONV = stringPreferencesKey("active_conversation_id")
        val FLOATING_ORB = booleanPreferencesKey("floating_orb_enabled")
        val OPERATING_MODE = stringPreferencesKey("operating_mode")
        val DATA_SAVER = booleanPreferencesKey("data_saver_enabled")
        val CUSTOM_ENDPOINTS = stringPreferencesKey("custom_endpoints")
    }

    val preferences: Flow<TitanPreferences> = context.titanPrefsStore.data.map { p ->
        TitanPreferences(
            onboardingCompleted = p[Keys.ONBOARDING] ?: false,
            darkTheme = p[Keys.DARK_THEME] ?: true,
            memoryEnabled = p[Keys.MEMORY_ENABLED] ?: true,
            activeProviderId = p[Keys.PROVIDER] ?: "gemini",
            activeModelId = p[Keys.MODEL] ?: "gemini-2.0-flash",
            offlineModeOnly = p[Keys.OFFLINE_ONLY] ?: false,
            paidProvidersAllowed = p[Keys.PAID_ALLOWED] ?: false,
            dailyRequestLimit = p[Keys.DAILY_LIMIT] ?: 200,
            voiceLanguage = p[Keys.VOICE_LANG] ?: "en-IN",
            voiceSpeechRate = p[Keys.VOICE_RATE] ?: 1.0f,
            voicePreferMale = p[Keys.VOICE_MALE] ?: false,
            wakeWordEnabled = p[Keys.WAKE_WORD] ?: false,
            handsFreeInApp = p[Keys.HANDS_FREE] ?: false,
            allowCloudNotifications = p[Keys.CLOUD_NOTIF] ?: false,
            autonomyMode = p[Keys.AUTONOMY] ?: "BALANCED",
            defaultCity = p[Keys.CITY] ?: "",
            workStartHour = p[Keys.WORK_START] ?: 9,
            workEndHour = p[Keys.WORK_END] ?: 21,
            pilotMode = p[Keys.PILOT_MODE] ?: "DRIVE",
            accentHex = p[Keys.ACCENT_HEX] ?: "#2EE6D6",
            orbStyle = p[Keys.ORB_STYLE] ?: "NEURAL",
            lowRamSaver = p[Keys.LOW_RAM] ?: true,
            localDeciderEnabled = p[Keys.LOCAL_DECIDER] ?: true,
            deepFocusMode = p[Keys.DEEP_FOCUS] ?: false,
            callMeName = p[Keys.CALL_ME] ?: "",
            activeConversationId = p[Keys.ACTIVE_CONV] ?: "default",
            floatingOrbEnabled = p[Keys.FLOATING_ORB] ?: true,
            operatingMode = p[Keys.OPERATING_MODE] ?: "BALANCED",
            dataSaverEnabled = p[Keys.DATA_SAVER] ?: false,
            customEndpoints = p[Keys.CUSTOM_ENDPOINTS] ?: "",
        )
    }

    suspend fun setOnboardingCompleted(done: Boolean) = context.titanPrefsStore.edit { it[Keys.ONBOARDING] = done }
    suspend fun setDarkTheme(dark: Boolean) = context.titanPrefsStore.edit { it[Keys.DARK_THEME] = dark }
    suspend fun setMemoryEnabled(enabled: Boolean) = context.titanPrefsStore.edit { it[Keys.MEMORY_ENABLED] = enabled }
    suspend fun setActiveModel(providerId: String, modelId: String) = context.titanPrefsStore.edit {
        it[Keys.PROVIDER] = providerId
        it[Keys.MODEL] = modelId
    }
    suspend fun setOfflineModeOnly(offline: Boolean) = context.titanPrefsStore.edit { it[Keys.OFFLINE_ONLY] = offline }
    suspend fun setPaidProvidersAllowed(allowed: Boolean) = context.titanPrefsStore.edit { it[Keys.PAID_ALLOWED] = allowed }
    suspend fun setVoiceConfig(lang: String, rate: Float, male: Boolean) = context.titanPrefsStore.edit {
        it[Keys.VOICE_LANG] = lang
        it[Keys.VOICE_RATE] = rate.coerceIn(0.6f, 2.0f)
        it[Keys.VOICE_MALE] = male
    }
    suspend fun setWakeWord(enabled: Boolean) = context.titanPrefsStore.edit { it[Keys.WAKE_WORD] = enabled }
    suspend fun setHandsFree(enabled: Boolean) = context.titanPrefsStore.edit { it[Keys.HANDS_FREE] = enabled }
    suspend fun setAutonomyMode(mode: String) = context.titanPrefsStore.edit { it[Keys.AUTONOMY] = mode }
    suspend fun setDefaultCity(city: String) = context.titanPrefsStore.edit { it[Keys.CITY] = city.trim() }
    suspend fun setCloudNotificationsAllowed(allowed: Boolean) = context.titanPrefsStore.edit { it[Keys.CLOUD_NOTIF] = allowed }
    suspend fun setPilotMode(mode: String) = context.titanPrefsStore.edit { it[Keys.PILOT_MODE] = mode }
    suspend fun setAccentHex(hex: String) = context.titanPrefsStore.edit { it[Keys.ACCENT_HEX] = hex }
    suspend fun setOrbStyle(style: String) = context.titanPrefsStore.edit { it[Keys.ORB_STYLE] = style }
    suspend fun setLowRamSaver(enabled: Boolean) = context.titanPrefsStore.edit { it[Keys.LOW_RAM] = enabled }
    suspend fun setLocalDeciderEnabled(enabled: Boolean) = context.titanPrefsStore.edit { it[Keys.LOCAL_DECIDER] = enabled }
    suspend fun setDeepFocusMode(enabled: Boolean) = context.titanPrefsStore.edit { it[Keys.DEEP_FOCUS] = enabled }
    suspend fun setCallMeName(name: String) = context.titanPrefsStore.edit { it[Keys.CALL_ME] = name.trim() }
    suspend fun setActiveConversationId(id: String) = context.titanPrefsStore.edit { it[Keys.ACTIVE_CONV] = id }
    suspend fun setFloatingOrbEnabled(enabled: Boolean) = context.titanPrefsStore.edit { it[Keys.FLOATING_ORB] = enabled }
    suspend fun setOperatingMode(mode: String) = context.titanPrefsStore.edit { it[Keys.OPERATING_MODE] = mode }
    suspend fun setDataSaverEnabled(enabled: Boolean) = context.titanPrefsStore.edit { it[Keys.DATA_SAVER] = enabled }
    suspend fun setCustomEndpoints(encoded: String) = context.titanPrefsStore.edit { it[Keys.CUSTOM_ENDPOINTS] = encoded }
}
