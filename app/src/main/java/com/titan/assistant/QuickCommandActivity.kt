package com.titan.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.titan.core.ai.TitanAiClient
import com.titan.core.commands.InstantCommand
import com.titan.core.commands.InstantCommandExecutor
import com.titan.core.commands.InstantCommandParser
import com.titan.core.common.Origin
import com.titan.core.common.TitanResult
import com.titan.core.database.PreferencesRepository
import com.titan.core.pilot.AppNotesStore
import com.titan.core.pilot.OrbVisualState
import com.titan.core.pilot.PilotAccessibilityService
import com.titan.core.pilot.PilotMode
import com.titan.core.security.GuardEngine
import com.titan.core.voice.TitanVoiceEngine
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

/**
 * Freefall-style floating quick command box that opens right over whatever app you are using
 * when you tap 🎙 or ⌨ on the Floating Companion Orb.
 * Captures voice or text, dismisses back to the underlying app immediately, and executes
 * instant commands or Pilot automation with the flying companion cursor.
 */
@AndroidEntryPoint
class QuickCommandActivity : ComponentActivity() {
    @Inject lateinit var guard: GuardEngine
    @Inject lateinit var prefsRepo: PreferencesRepository
    @Inject lateinit var aiClient: TitanAiClient
    @Inject lateinit var commandExecutor: InstantCommandExecutor
    @Inject lateinit var voiceEngine: TitanVoiceEngine

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var statusView: TextView
    private lateinit var inputBox: EditText

    private val micPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startVoice() else {
            statusView.text = "Mic permission denied — type your command below."
            inputBox.requestFocus()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window?.apply {
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(16), px(14), px(16), px(16))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F5081020"))
                cornerRadius = 24 * d
                setStroke(px(1), Color.parseColor("#992EE6D6"))
            }
        }
        statusView = TextView(this).apply {
            text = "TITAN · Tell me what to do on this app"
            setTextColor(Color.parseColor("#2EE6D6"))
            textSize = 13f
            setPadding(0, 0, 0, px(8))
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        inputBox = EditText(this).apply {
            hint = "e.g., scroll down, search lofi, tap Like…"
            setHintTextColor(Color.parseColor("#7D8DA6"))
            setTextColor(Color.WHITE)
            textSize = 15f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEND
            setBackgroundColor(Color.TRANSPARENT)
            setOnEditorActionListener { _, id, _ ->
                if (id == EditorInfo.IME_ACTION_SEND) {
                    dispatchAndClose(text.toString())
                    true
                } else false
            }
        }
        val goBtn = Button(this).apply {
            text = "Go"
            isAllCaps = false
            setOnClickListener { dispatchAndClose(inputBox.text.toString()) }
        }
        val micBtn = Button(this).apply {
            text = "🎙"
            setOnClickListener { triggerVoiceFlow() }
        }
        row.addView(inputBox, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(micBtn)
        row.addView(goBtn)
        root.addView(statusView)
        root.addView(row)
        setContentView(root)

        if (intent.getBooleanExtra(EXTRA_START_VOICE, false)) {
            triggerVoiceFlow()
        } else {
            inputBox.requestFocus()
        }
    }

    private fun triggerVoiceFlow() {
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            micPerm.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            startVoice()
        }
    }

    private fun startVoice() {
        statusView.text = "Listening… speak your command"
        PilotAccessibilityService.instance?.setOrbState(OrbVisualState.LISTENING)
        val lang = runBlocking { prefsRepo.preferences.first().voiceLanguage }
        voiceEngine.startListening(
            localeTag = lang,
            onResult = { spoken ->
                PilotAccessibilityService.instance?.setOrbState(OrbVisualState.IDLE)
                dispatchAndClose(spoken)
            },
            onError = { err ->
                PilotAccessibilityService.instance?.setOrbState(OrbVisualState.IDLE)
                statusView.text = "Mic: $err — type below or tap 🎙"
            },
        )
    }

    private fun dispatchAndClose(raw: String) {
        val cmdText = raw.trim()
        if (cmdText.isEmpty()) {
            finish()
            return
        }
        voiceEngine.stopListening()
        // Dismiss immediately so Pilot acts directly over the underlying app!
        finish()
        overridePendingTransition(0, 0)

        val ctx = applicationContext
        val notesStore = AppNotesStore(ctx)
        appScope.launch {
            val prefs = prefsRepo.preferences.first()
            val svc = PilotAccessibilityService.instance
            // 1. Instant zero-API commands (nav, torch, call, play, settings, alarm, open app)
            InstantCommandParser.parse(cmdText)?.let { parsed ->
                val msg = if (parsed is InstantCommand.PhoneNav) {
                    svc?.performQuickNav(parsed.action) ?: "Enable Titan Pilot in Accessibility settings."
                } else {
                    when (val r = commandExecutor.execute(parsed, Origin.OWNER)) {
                        is TitanResult.Success -> r.data
                        is TitanResult.Error -> r.message
                        is TitanResult.Denied -> r.reason
                        is TitanResult.NeedsApproval -> r.reason
                    }
                }
                showToast(msg)
                return@launch
            }
            // 2. Full Pilot AI loop with Freefall streaming + animated flying companion cursor
            if (svc == null) {
                showToast("Enable 'Titan Pilot' in Accessibility settings first.")
                return@launch
            }
            val mode = PilotMode.fromStored(prefs.pilotMode)
            val result = svc.runGoal(
                goal = cmdText,
                mode = mode,
                appNotes = notesStore.getAll(),
                askAi = { sys, user ->
                    runBlocking {
                        aiClient.pilotStepStream(
                            providerId = prefs.activeProviderId,
                            modelId = prefs.activeModelId,
                            systemPrompt = sys,
                            userPrompt = user,
                            paidAllowed = prefs.paidProvidersAllowed,
                            onLine = { /* buffered for multi-step safety gate */ },
                        )
                    }
                },
            )
            showToast(result)
        }
    }

    private fun showToast(msg: String) {
        runOnUiThread {
            Toast.makeText(applicationContext, msg.take(120), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroy() {
        voiceEngine.stopListening()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_START_VOICE = "extra_start_voice"

        fun launchIntent(context: android.content.Context, startVoice: Boolean): Intent =
            Intent(context, QuickCommandActivity::class.java).apply {
                putExtra(EXTRA_START_VOICE, startVoice)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
    }
}
