package com.titan.core.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

enum class VoiceState {
    IDLE,
    LISTENING,
    PROCESSING,
    SPEAKING,
    ERROR,
}

/**
 * Android-native Voice Engine: explicit mic start/stop (never records secretly),
 * TTS with interruption, configurable speed/locale, and clear status flow.
 */
class TitanVoiceEngine(private val context: Context) {
    private val _state = MutableStateFlow(VoiceState.IDLE)
    val state: StateFlow<VoiceState> = _state.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var recognizer: SpeechRecognizer? = null

    fun initTts(onReady: (Boolean) -> Unit = {}) {
        if (tts != null) {
            onReady(ttsReady)
            return
        }
        tts = TextToSpeech(context.applicationContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _state.value = VoiceState.SPEAKING
                }
                override fun onDone(utteranceId: String?) {
                    if (_state.value == VoiceState.SPEAKING) _state.value = VoiceState.IDLE
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _state.value = VoiceState.ERROR
                }
            })
            onReady(ttsReady)
        }
    }

    fun speak(text: String, localeTag: String = "en-IN", speechRate: Float = 1.0f, preferMale: Boolean = false) {
        if (!ttsReady || text.isBlank()) return
        val locale = Locale.forLanguageTag(localeTag)
        val engine = tts ?: return
        engine.language = locale
        engine.setSpeechRate(speechRate.coerceIn(0.6f, 2.0f))
        val options = engine.voices?.map {
            VoiceOption(
                name = it.name,
                lang = it.locale.language,
                country = it.locale.country,
                quality = it.quality,
                isNetwork = it.isNetworkConnectionRequired,
                isInstalled = !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED),
            )
        }.orEmpty()
        VoiceSelector.pickBest(options, locale.language, locale.country, preferMale)?.let { best ->
            engine.voices?.firstOrNull { it.name == best.name }?.let { engine.voice = it }
        }
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        _state.value = VoiceState.SPEAKING
    }

    fun stopSpeaking() {
        tts?.stop()
        if (_state.value == VoiceState.SPEAKING) _state.value = VoiceState.IDLE
    }

    fun startListening(localeTag: String = "en-IN", onResult: (String) -> Unit, onError: (String) -> Unit) {
        stopSpeaking()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _state.value = VoiceState.ERROR
            onError("Speech recognition is not available on this device.")
            return
        }
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.value = VoiceState.LISTENING
                    _partialText.value = ""
                }
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() { _state.value = VoiceState.PROCESSING }
                override fun onError(error: Int) {
                    _state.value = VoiceState.IDLE
                    onError("Speech recognition stopped (code $error).")
                }
                override fun onResults(results: Bundle?) {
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
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        recognizer?.startListening(intent)
    }

    fun stopListening() {
        recognizer?.stopListening()
        if (_state.value == VoiceState.LISTENING) _state.value = VoiceState.IDLE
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
