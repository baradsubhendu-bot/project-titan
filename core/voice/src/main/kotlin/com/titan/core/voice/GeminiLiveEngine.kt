package com.titan.core.voice

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Real-time Gemini Live bidirectional voice WebSocket engine.
 * Adapted from OpenUltron's GeminiLivePlugin.kt (Apache-2.0):
 * 16 kHz mono PCM mic capture (with hardware AEC/NS) -> WebSocket -> 24 kHz PCM AudioTrack playback
 * with instant barge-in interrupt and live RMS level for the animated Titan Orb.
 */
class GeminiLiveEngine(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build(),
) {
    private val running = AtomicBoolean(false)
    private val setupDone = AtomicBoolean(false)
    private val trackLock = Any()

    @Volatile private var ws: WebSocket? = null
    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var aec: AcousticEchoCanceler? = null
    @Volatile private var ns: NoiseSuppressor? = null
    @Volatile private var track: AudioTrack? = null
    @Volatile private var trackRate = 24000

    private val _state = MutableStateFlow(VoiceState.IDLE)
    val state: StateFlow<VoiceState> = _state.asStateFlow()

    private val _rms = MutableStateFlow(0f)
    val rms: StateFlow<Float> = _rms.asStateFlow()

    private val _liveTranscript = MutableStateFlow("")
    val liveTranscript: StateFlow<String> = _liveTranscript.asStateFlow()

    fun start(
        apiKey: String,
        model: String = "models/gemini-2.0-flash-live-001",
        voiceName: String = "Charon",
        systemInstruction: String = "You are PROJECT TITAN, a concise, helpful Android voice assistant.",
        onStatus: (String) -> Unit,
    ) {
        if (apiKey.isBlank()) {
            onStatus("Add a Google Gemini API key in AI Keys first to use Gemini Live.")
            return
        }
        stop()
        running.set(true)
        setupDone.set(false)
        _state.value = VoiceState.PROCESSING
        onStatus("Connecting to Gemini Live...")

        val cleanModel = if (model.startsWith("models/")) model else "models/$model"
        val url = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContent?key=${URLEncoder.encode(apiKey.trim(), "UTF-8")}"
        val req = Request.Builder().url(url).build()

        ws = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (!running.get()) {
                    webSocket.close(1000, "Stopped")
                    return
                }
                val setup = JSONObject().put(
                    "setup",
                    JSONObject()
                        .put("model", cleanModel)
                        .put(
                            "generationConfig",
                            JSONObject()
                                .put("responseModalities", JSONArray().put("AUDIO"))
                                .put(
                                    "speechConfig",
                                    JSONObject().put(
                                        "voiceConfig",
                                        JSONObject().put(
                                            "prebuiltVoiceConfig",
                                            JSONObject().put("voiceName", voiceName),
                                        ),
                                    ),
                                ),
                        )
                        .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction))))
                        .put("outputAudioTranscription", JSONObject()),
                )
                webSocket.send(setup.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) = handleMessage(text, onStatus)
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) = handleMessage(bytes.utf8(), onStatus)

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                onStatus("Gemini Live failed (${response?.code ?: t.javaClass.simpleName}).")
                stop()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                onStatus("Gemini Live closed ($code).")
                stop()
            }
        })
    }

    private fun handleMessage(raw: String, onStatus: (String) -> Unit) {
        val msg = runCatching { JSONObject(raw) }.getOrNull() ?: return
        if (msg.has("setupComplete")) {
            if (setupDone.compareAndSet(false, true)) {
                _state.value = VoiceState.LISTENING
                onStatus("Gemini Live connected — speak naturally!")
                startMicLoop(onStatus)
            }
            return
        }
        val sc = msg.optJSONObject("serverContent") ?: return
        if (sc.optBoolean("interrupted", false)) {
            flushPlayback()
            _state.value = VoiceState.LISTENING
            return
        }
        sc.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let {
            _liveTranscript.value = it
        }
        val parts = sc.optJSONObject("modelTurn")?.optJSONArray("parts") ?: return
        for (i in 0 until parts.length()) {
            val inline = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
            val mime = inline.optString("mimeType")
            val b64 = inline.optString("data")
            if (mime.startsWith("audio/pcm") && b64.isNotBlank()) {
                val rate = Regex("rate=(\\d+)").find(mime)?.groupValues?.get(1)?.toIntOrNull() ?: 24000
                playPcm(b64, rate)
            }
        }
        if (sc.optBoolean("turnComplete", false)) {
            _state.value = VoiceState.LISTENING
        }
    }

    @SuppressLint("MissingPermission")
    private fun startMicLoop(onStatus: (String) -> Unit) {
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(3200)
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf * 2)
        } catch (e: Exception) {
            onStatus("Mic permission required for Gemini Live.")
            return
        }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            onStatus("Could not initialize microphone.")
            return
        }
        recorder = rec
        runCatching {
            if (AcousticEchoCanceler.isAvailable()) aec = AcousticEchoCanceler.create(rec.audioSessionId)?.apply { enabled = true }
            if (NoiseSuppressor.isAvailable()) ns = NoiseSuppressor.create(rec.audioSessionId)?.apply { enabled = true }
        }
        Thread({
            val buf = ByteArray(3200)
            try {
                rec.startRecording()
                while (running.get() && setupDone.get()) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    _rms.value = computeRms(buf, n)
                    val frame = JSONObject().put(
                        "realtimeInput",
                        JSONObject().put(
                            "mediaChunks",
                            JSONArray().put(
                                JSONObject()
                                    .put("mimeType", "audio/pcm;rate=16000")
                                    .put("data", Base64.encodeToString(buf, 0, n, Base64.NO_WRAP)),
                            ),
                        ),
                    )
                    ws?.send(frame.toString())
                }
            } catch (_: Exception) {
            }
        }, "TitanGeminiLiveMic").apply {
            isDaemon = true
            start()
        }
    }

    private fun playPcm(b64: String, sampleRate: Int) {
        if (!running.get()) return
        val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull() ?: return
        _state.value = VoiceState.SPEAKING
        synchronized(trackLock) {
            val t = track?.takeIf { trackRate == sampleRate && it.state == AudioTrack.STATE_INITIALIZED } ?: run {
                runCatching { track?.stop(); track?.release() }
                val minBuf = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(sampleRate / 2)
                AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(sampleRate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build().also {
                        trackRate = sampleRate
                        track = it
                        it.play()
                    }
            }
            t.write(bytes, 0, bytes.size)
        }
    }

    private fun flushPlayback() {
        synchronized(trackLock) {
            runCatching {
                track?.pause()
                track?.flush()
                track?.play()
            }
        }
    }

    private fun computeRms(buf: ByteArray, len: Int): Float {
        var sum = 0.0
        var samples = 0
        var i = 0
        while (i + 1 < len) {
            val sample = ((buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xFF)).toShort() / 32768.0
            sum += sample * sample
            samples++
            i += 2
        }
        return if (samples == 0) 0f else min(1f, (sqrt(sum / samples) * 4.5).toFloat())
    }

    fun stop() {
        running.set(false)
        setupDone.set(false)
        _state.value = VoiceState.IDLE
        _rms.value = 0f
        runCatching { ws?.close(1000, "Stopped") }
        ws = null
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        runCatching { aec?.release() }; aec = null
        runCatching { ns?.release() }; ns = null
        synchronized(trackLock) {
            runCatching { track?.stop(); track?.release() }
            track = null
        }
    }
}
