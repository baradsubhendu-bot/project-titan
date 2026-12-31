package com.titan.core.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class VoiceState {
    IDLE,
    LISTENING,
    PROCESSING,
    SPEAKING,
    ERROR,
}

/**
 * Upgraded Android-native Voice Engine inspired by OpenUltron VoicePlugin.kt:
 * - Reuses ONE SpeechRecognizer to prevent Android ERROR_SERVER_DISCONNECTED (error 11)
 * - Auto-retries up to 3x with backoff on service disconnect
 * - Emits live mic RMS level (0..1) for the animated Titan Orb
 * - Caches TTS voices, skips broken/offline-unavailable voices, adjusts pitch fallback
 * - Android 13+ biasing strings for better wake/command recognition
 */
class TitanVoiceEngine(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(VoiceState.IDLE)
    val state: StateFlow<VoiceState> = _state.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var recognizer: SpeechRecognizer? = null
    private var disconnects = 0
    private val brokenVoices = ConcurrentHashMap.newKeySet<String>()
    private val voiceCache = ConcurrentHashMap<String, Voice>()
    private var onlineAgainAt = 0L

    fun initTts(onReady: (Boolean) -> Unit = {}) {
        if (tts != null) {
            onReady(ttsReady)
            return
        }
        tts = TextToSpeech(context.applicationContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { _state.value = VoiceState.SPEAKING }
                override fun onDone(utteranceId: String?) {
                    if (_state.value == VoiceState.SPEAKING) _state.value = VoiceState.IDLE
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _state.value = VoiceState.IDLE
                }
                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    if (_state.value == VoiceState.SPEAKING) _state.value = VoiceState.IDLE
                }
            })
            onReady(ttsReady)
        }
    }

    fun speak(text: String, localeTag: String = "en-IN", speechRate: Float = 1.0f, preferMale: Boolean = false) {
        if (!ttsReady || text.isBlank()) return
        val engine = tts ?: return
        val want = Locale.forLanguageTag(localeTag)
        val effectiveLocale = if (engine.setLanguage(want) >= TextToSpeech.LANG_AVAILABLE) want else Locale.US.also { engine.language = it }
        engine.setSpeechRate(speechRate.coerceIn(0.6f, 2.0f))

        val cacheKey = "${effectiveLocale.toLanguageTag()}_$preferMale"
        val pickedVoice = voiceCache[cacheKey] ?: findBestVoice(engine, effectiveLocale, preferMale)?.also {
            if (!it.isNetworkConnectionRequired) voiceCache[cacheKey] = it
        }
        if (pickedVoice != null && engine.setVoice(pickedVoice) == TextToSpeech.SUCCESS) {
            engine.setPitch(1.0f)
        } else {
            val inferred = runCatching { engine.voice?.name }.getOrNull()?.let { VoiceSelector.inferIsMale(it) }
            engine.setPitch(if (inferred == preferMale) 1.0f else if (preferMale) 0.78f else 1.18f)
        }

        val id = UUID.randomUUID().toString()
        val rc = engine.speak(text.take(4000), TextToSpeech.QUEUE_FLUSH, null, id)
        if (rc == TextToSpeech.SUCCESS) {
            _state.value = VoiceState.SPEAKING
        } else if (pickedVoice != null) {
            if (pickedVoice.isNetworkConnectionRequired) onlineAgainAt = System.currentTimeMillis() + 60_000L
            else brokenVoices.add(pickedVoice.name)
            voiceCache.remove(cacheKey)
            engine.speak(text.take(4000), TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        }
    }

    private fun findBestVoice(engine: TextToSpeech, locale: Locale, preferMale: Boolean): Voice? {
        val now = System.currentTimeMillis()
        val all = runCatching { engine.voices.orEmpty().filterNotNull() }.getOrDefault(emptyList())
            .filter { it.name !in brokenVoices && (!it.isNetworkConnectionRequired || now > onlineAgainAt) }
        val options = all.map {
            VoiceOption(
                name = it.name,
                lang = it.locale.language,
                country = it.locale.country,
                quality = it.quality,
                isNetwork = it.isNetworkConnectionRequired,
                isInstalled = !it.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED),
            )
        }
        val best = VoiceSelector.pickBest(options, locale.language, locale.country, preferMale) ?: return null
        return all.firstOrNull { it.name == best.name }
    }

    fun stopSpeaking() {
        tts?.stop()
        if (_state.value == VoiceState.SPEAKING) _state.value = VoiceState.IDLE
    }

    fun startListening(localeTag: String = "en-IN", onResult: (String) -> Unit, onError: (String) -> Unit) {
        mainHandler.post {
            stopSpeaking()
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                _state.value = VoiceState.ERROR
                onError("Speech recognition is not available on this phone.")
                return@post
            }
            beginListening(localeTag, onResult, onError)
        }
    }

    private fun beginListening(localeTag: String, onResult: (String) -> Unit, onError: (String) -> Unit) {
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also { recognizer = it }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.value = VoiceState.LISTENING
                _partialText.value = ""
                _rmsLevel.value = 0f
            }
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) {
                _rmsLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            }
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() {
                _state.value = VoiceState.PROCESSING
                _rmsLevel.value = 0f
            }
            override fun onError(error: Int) {
                _rmsLevel.value = 0f
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        _state.value = VoiceState.IDLE
                        onError("Didn't catch that. Tap Listen to try again.")
                    }
                    SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> {
                        recognizer?.destroy()
                        recognizer = null
                        if (++disconnects <= 3) {
                            mainHandler.postDelayed({ beginListening(localeTag, onResult, onError) }, 800L * disconnects)
                        } else {
                            disconnects = 0
                            _state.value = VoiceState.ERROR
                            onError("Speech service disconnected. Please tap Listen again.")
                        }
                    }
                    else -> {
                        _state.value = VoiceState.IDLE
                        onError("Speech recognition stopped (code $error).")
                    }
                }
            }
            override fun onResults(results: Bundle?) {
                disconnects = 0
                _rmsLevel.value = 0f
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                _partialText.value = spoken
                _state.value = VoiceState.IDLE
                if (spoken.isNotBlank()) onResult(spoken)
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (p.isNotBlank()) _partialText.value = p
            }
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putStringArrayListExtra("android.speech.extra.BIASING_STRINGS", arrayListOf("Titan", "Pilot", "Study time", "Morning brief", "STOP"))
            }
        }
        r.startListening(intent)
    }

    fun stopListening() {
        mainHandler.post {
            recognizer?.cancel()
            _rmsLevel.value = 0f
            if (_state.value == VoiceState.LISTENING) _state.value = VoiceState.IDLE
        }
    }

    fun release() {
        stopListening()
        recognizer?.destroy()
        recognizer = null
        tts?.shutdown()
        tts = null
        ttsReady = false
    }
}
