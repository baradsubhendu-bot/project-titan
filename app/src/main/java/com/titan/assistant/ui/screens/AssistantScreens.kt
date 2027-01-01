package com.titan.assistant.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.titan.assistant.ui.components.GlassCard
import com.titan.assistant.ui.components.TitanOrb
import com.titan.assistant.ui.theme.TitanColors
import com.titan.assistant.viewmodel.TitanViewModel
import com.titan.core.pilot.PilotAccessibilityService
import com.titan.core.pilot.PilotMode
import com.titan.core.pilot.TaughtAct
import com.titan.core.vision.VisionTask
import com.titan.core.voice.VoiceState
import java.io.ByteArrayOutputStream

@Composable
fun ChatScreen(vm: TitanViewModel, onNavigate: (String) -> Unit = {}) {
    val context = LocalContext.current
    val messages by vm.chatMessages.collectAsState()
    val isThinking by vm.isThinking.collectAsState()
    val pilotBusy by vm.pilotBusy.collectAsState()
    val runState by vm.pilotRunState.collectAsState()
    val prefs by vm.preferences.collectAsState()
    var input by remember { mutableStateOf("") }
    val fmt = remember { java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) {
            vm.voiceEngine.startListening(
                localeTag = prefs.voiceLanguage,
                onResult = { spoken -> vm.sendUserMessage(spoken, speakReply = true) },
                onError = {},
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("AI Chat", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isThinking || pilotBusy) {
                    OutlinedButton(onClick = { vm.triggerEmergencyStop() }) { Text("Stop") }
                }
                OutlinedButton(onClick = { vm.clearConversation() }) { Text("Clear") }
            }
        }
        if (pilotBusy || runState.goal.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Task: ${runState.status.name}", style = MaterialTheme.typography.labelMedium, color = TitanColors.CyanGlow)
                        Text(runState.currentAction.ifBlank { runState.goal }, style = MaterialTheme.typography.bodyMedium)
                    }
                    OutlinedButton(onClick = { onNavigate("live_automation") }) { Text("Open") }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(messages, key = { it.id }) { msg ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (msg.role == "user") "You" else "Titan${msg.providerId?.let { " · $it" }.orEmpty()}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (msg.role == "user") TitanColors.IndigoAccent else TitanColors.CyanGlow,
                        )
                        Text(fmt.format(java.util.Date(msg.createdAtMs)), style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(msg.content, style = MaterialTheme.typography.bodyMedium)
                    if (msg.role != "user") {
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                cm.setPrimaryClip(android.content.ClipData.newPlainText("Titan", msg.content))
                            }) { Text("Copy") }
                            OutlinedButton(onClick = { vm.retryLastMessage() }) { Text("Retry") }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                if (!granted) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                else vm.voiceEngine.startListening(
                    localeTag = prefs.voiceLanguage,
                    onResult = { spoken -> vm.sendUserMessage(spoken, speakReply = true) },
                    onError = {},
                )
            }) { Text("Mic") }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("battery, torch on, open Chrome…") },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            Button(onClick = { vm.sendUserMessage(input); input = "" }) { Text("Send") }
        }
    }
}

@Composable
fun VoiceScreen(vm: TitanViewModel) {
    val stdState by vm.voiceState.collectAsState()
    val liveState by vm.liveState.collectAsState()
    val stdRms by vm.voiceRms.collectAsState()
    val liveRms by vm.liveRms.collectAsState()
    val liveText by vm.liveTranscript.collectAsState()
    val stopped by vm.emergencyStopped.collectAsState()
    val partial by vm.voiceEngine.partialText.collectAsState()
    val prefs by vm.preferences.collectAsState()

    val effectiveState = if (liveState != VoiceState.IDLE) liveState else stdState
    val effectiveRms = if (liveState != VoiceState.IDLE) liveRms else stdRms
    val orbSize = (195 + (effectiveRms * 26)).dp
    val ctx = LocalContext.current
    val hasMic = { ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) {
            vm.voiceEngine.startListening(
                localeTag = prefs.voiceLanguage,
                onResult = { spoken -> vm.sendUserMessage(spoken, speakReply = true) },
                onError = { },
            )
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Voice + Gemini Live", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow)
        Text("Locale: ${prefs.voiceLanguage} · Speed: ${prefs.voiceSpeechRate}x", color = TitanColors.TextSecondary)
        TitanOrb(state = effectiveState, emergencyStopped = stopped, size = orbSize)
        Text(
            liveText.ifBlank { partial.ifBlank { "State: ${effectiveState.name}. Mic opens only when you tap Listen or Gemini Live." } },
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = {
                if (!hasMic()) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                else vm.voiceEngine.startListening(
                    localeTag = prefs.voiceLanguage,
                    onResult = { spoken -> vm.sendUserMessage(spoken, speakReply = true) },
                    onError = { /* reflected in state */ },
                )
            }) { Text("Tap Listen") }
            OutlinedButton(onClick = {
                vm.voiceEngine.stopListening()
                vm.voiceEngine.stopSpeaking()
                vm.stopGeminiLive()
            }) { Text("Interrupt / Stop") }
        }
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("Real-Time Gemini Live (WebSocket)", style = MaterialTheme.typography.titleMedium, color = TitanColors.CyanGlow)
            Text(
                "Bidirectional 16 kHz PCM mic (with echo cancellation) + 24 kHz natural audio playback & instant barge-in interrupt. Needs your Gemini key in AI Keys.",
                style = MaterialTheme.typography.bodyMedium,
                color = TitanColors.TextSecondary,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    if (!hasMic()) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    else vm.startGeminiLive()
                }) { Text("Start Gemini Live") }
                OutlinedButton(onClick = { vm.stopGeminiLive() }) { Text("End Live") }
            }
        }
    }
}

@Composable
fun PilotScreen(vm: TitanViewModel) {
    val connected by vm.pilotConnected.collectAsState()
    val stopped by vm.emergencyStopped.collectAsState()
    val logs by vm.pilotLogs.collectAsState()
    val busy by vm.pilotBusy.collectAsState()
    val prefs by vm.preferences.collectAsState()
    val routines by vm.routines.collectAsState()
    val taughtRoutines = routines.filter { it.kind == "TAUGHT_PILOT" }
    val currentMode = PilotMode.fromStored(prefs.pilotMode)
    var instruction by remember { mutableStateOf("") }
    var routineName by remember { mutableStateOf("") }
    var recordedBuffer by remember { mutableStateOf<List<TaughtAct>>(emptyList()) }
    var taughtSummary by remember { mutableStateOf("") }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Titan Pilot & Teach", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow)
            Text(
                if (connected) "Accessibility Service: CONNECTED" else "Accessibility Service: OFF",
                color = if (connected) TitanColors.EmeraldOk else TitanColors.AmberWarn,
            )
            if (!vm.deviceProfile.supportsAccessibilityScreenshot) {
                Text(
                    "Android ${vm.deviceProfile.androidRelease} (API ${vm.deviceProfile.sdkInt}): Pilot uses safe Node Tree inspection + Camera Vision (no crash-prone API 30 calls).",
                    style = MaterialTheme.typography.labelMedium,
                    color = TitanColors.TextSecondary,
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!connected) {
                    Button(onClick = { vm.openAccessibilitySettings() }) { Text("Enable Pilot") }
                }
                OutlinedButton(onClick = { vm.runDemoPilot() }, enabled = !busy) { Text("Demo Dry-Run") }
                OutlinedButton(onClick = { vm.playFloatingCursorDemo() }, enabled = connected) { Text("Test Flying Cursor") }
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Floating Companion Orb", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Stay draggable over ANY app. Tap = Quick Voice/Type/Scroll · Double-tap = Open Titan · Long-press = STOP.",
                            style = MaterialTheme.typography.labelMedium,
                            color = TitanColors.TextSecondary,
                        )
                    }
                    androidx.compose.material3.Switch(
                        checked = prefs.floatingOrbEnabled,
                        onCheckedChange = { vm.setFloatingOrbEnabled(it) },
                    )
                }
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Pilot Mode (Freefall)", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    PilotMode.entries.forEach { mode ->
                        val sel = mode == currentMode
                        if (sel) {
                            Button(onClick = { vm.setPilotMode(mode) }, modifier = Modifier.weight(1f)) { Text(mode.displayName) }
                        } else {
                            OutlinedButton(onClick = { vm.setPilotMode(mode) }, modifier = Modifier.weight(1f)) { Text(mode.displayName) }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(currentMode.description, style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Safety Rules (Always On)", style = MaterialTheme.typography.titleMedium)
                Text(
                    "• LocalDecider + DoneProof check every risky tap & completion claim.\n" +
                        "• Glowing Guide highlight ring + draggable overlay with STOP & Yes/No.\n" +
                        "• Press Volume Down twice anytime to emergency stop.\n" +
                        "• Banking, UPI, wallet & password apps are permanently blocked.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TitanColors.TextSecondary,
                )
                if (vm.deviceProfile.isVivoFuntouch) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "vivo FuntouchOS tip: If Accessibility turns off automatically, enable Autostart & disable battery killing for Project Titan.",
                        style = MaterialTheme.typography.labelMedium,
                        color = TitanColors.AmberWarn,
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = instruction,
                onValueChange = { instruction = it },
                label = { Text("Tell Pilot what to do") },
                placeholder = { Text("e.g., Open Calculator and calculate 25 × 8") },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { vm.runPilotGoal(instruction); instruction = "" },
                    enabled = (connected || currentMode == PilotMode.DRY_RUN) && !stopped && !busy,
                ) { Text(if (busy) "Running…" else "Run (${currentMode.displayName})") }
                OutlinedButton(onClick = { vm.triggerEmergencyStop() }) { Text("STOP") }
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Teach a Routine (Zero-AI Replay)", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { PilotAccessibilityService.instance?.startRecordingRoutine() }, enabled = connected) {
                        Text("Start Teach")
                    }
                    OutlinedButton(onClick = {
                        val steps = PilotAccessibilityService.instance?.stopRecordingRoutine().orEmpty()
                        recordedBuffer = steps
                        taughtSummary = if (steps.isEmpty()) "No permitted steps recorded." else "Recorded ${steps.size} steps: " + steps.joinToString(" → ") { it.cmd }
                    }) { Text("Stop Teach") }
                }
                if (taughtSummary.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(taughtSummary, style = MaterialTheme.typography.bodyMedium)
                }
                if (recordedBuffer.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = routineName,
                        onValueChange = { routineName = it },
                        label = { Text("Name this taught routine") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = {
                            vm.saveTaughtRoutine(routineName, recordedBuffer)
                            routineName = ""
                            recordedBuffer = emptyList()
                            taughtSummary = "Saved to your routines!"
                        },
                        enabled = routineName.isNotBlank(),
                    ) { Text("Save Taught Routine") }
                }
                if (taughtRoutines.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("Saved Taught Routines (${taughtRoutines.size})", style = MaterialTheme.typography.labelMedium, color = TitanColors.CyanGlow)
                    taughtRoutines.forEach { r ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(r.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Button(onClick = { vm.runRoutine(r) }, enabled = connected && !busy) { Text("Replay") }
                            OutlinedButton(onClick = { vm.deleteRoutine(r.id) }) { Text("Forget") }
                        }
                    }
                }
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Quick Phone Control (Instant, Zero AI)", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { vm.sendUserMessage("scroll down") }, enabled = connected, modifier = Modifier.weight(1f)) { Text("Scroll ↓") }
                    OutlinedButton(onClick = { vm.sendUserMessage("scroll up") }, enabled = connected, modifier = Modifier.weight(1f)) { Text("Scroll ↑") }
                    OutlinedButton(onClick = { vm.sendUserMessage("go back") }, enabled = connected, modifier = Modifier.weight(1f)) { Text("Back") }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { vm.sendUserMessage("open notifications") }, enabled = connected, modifier = Modifier.weight(1f)) { Text("Shade") }
                    OutlinedButton(onClick = { vm.sendUserMessage("quick settings") }, enabled = connected, modifier = Modifier.weight(1f)) { Text("Quick") }
                    OutlinedButton(onClick = { vm.sendUserMessage("recents") }, enabled = connected, modifier = Modifier.weight(1f)) { Text("Recents") }
                }
            }
        }
        if (logs.isNotEmpty()) {
            item { Text("Live Pilot Log", style = MaterialTheme.typography.titleMedium) }
            items(logs) { line ->
                Text("• $line", style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
            }
        }
    }
}

@Composable
fun VisionScreen(vm: TitanViewModel) {
    val reply by vm.visionReply.collectAsState()
    val busy by vm.visionBusy.collectAsState()
    var selectedTask by remember { mutableStateOf(VisionTask.DESCRIBE) }
    var question by remember { mutableStateOf("") }
    var capturedB64 by remember { mutableStateOf("") }

    val maxDim = vm.deviceProfile.maxVisionDimensionPx
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp: Bitmap? ->
        if (bmp != null) {
            val scale = minOf(1f, maxDim.toFloat() / maxOf(bmp.width, bmp.height).coerceAtLeast(1))
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true)
            } else bmp
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 74, out)
            if (scaled !== bmp) scaled.recycle()
            capturedB64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }
    }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Titan Vision AI", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow)
            Text("Camera opens only when you tap Capture Photo. Sent only to your chosen Vision AI.", color = TitanColors.EmeraldOk)
        }
        item {
            Button(onClick = { cameraLauncher.launch(null) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (capturedB64.isEmpty()) "📷 Capture Photo" else "✓ Photo Ready — Tap to Retake")
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Analysis Mode", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                VisionTask.entries.forEach { task ->
                    OutlinedButton(onClick = { selectedTask = task }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text(if (selectedTask == task) "✓ ${task.label}" else task.label)
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                value = question,
                onValueChange = { question = it },
                label = { Text("Optional question about this image") },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { vm.analyzeVisionImage(capturedB64, selectedTask, question) },
                enabled = capturedB64.isNotEmpty() && !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (busy) "Analyzing…" else "Analyze Photo") }
        }
        if (reply.isNotBlank()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Vision Result", style = MaterialTheme.typography.titleMedium, color = TitanColors.CyanGlow)
                    Text(reply, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
