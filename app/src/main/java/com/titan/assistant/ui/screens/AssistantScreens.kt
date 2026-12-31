package com.titan.assistant.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import com.titan.core.vision.VisionTask

@Composable
fun ChatScreen(vm: TitanViewModel) {
    val messages by vm.chatMessages.collectAsState()
    var input by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("AI Chat", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow)
        Spacer(Modifier.height(8.dp))
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(messages, key = { it.id }) { msg ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (msg.role == "user") "You" else "Titan${msg.providerId?.let { " · $it" }.orEmpty()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (msg.role == "user") TitanColors.IndigoAccent else TitanColors.CyanGlow,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(msg.content, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Ask anything or say 'battery', 'plan my day'...") },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            Button(onClick = {
                vm.sendUserMessage(input)
                input = ""
            }) { Text("Send") }
        }
    }
}

@Composable
fun VoiceScreen(vm: TitanViewModel) {
    val state by vm.voiceState.collectAsState()
    val stopped by vm.emergencyStopped.collectAsState()
    val partial by vm.voiceEngine.partialText.collectAsState()
    val prefs by vm.preferences.collectAsState()

    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Voice Assistant", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow)
        Text("Language: ${prefs.voiceLanguage} · Speed: ${prefs.voiceSpeechRate}x", color = TitanColors.TextSecondary)
        TitanOrb(state = state, emergencyStopped = stopped, size = 200.dp)
        Text(
            partial.ifBlank { "State: ${state.name}. Microphone only listens when you tap Listen." },
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = {
                vm.voiceEngine.startListening(
                    localeTag = prefs.voiceLanguage,
                    onResult = { spoken -> vm.sendUserMessage(spoken, speakReply = true) },
                    onError = { /* status shown via state */ },
                )
            }) { Text("Listen") }
            OutlinedButton(onClick = {
                vm.voiceEngine.stopListening()
                vm.voiceEngine.stopSpeaking()
            }) { Text("Stop / Interrupt") }
        }
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("Voice Privacy & Wake Word Note", style = MaterialTheme.typography.titleMedium)
            Text(
                "Titan never records secretly. Supports English, Hindi, Hinglish, and Odia where your Android speech engine and AI provider support them. Always-on wake word depends on device & Android foreground-service rules.",
                style = MaterialTheme.typography.bodyMedium,
                color = TitanColors.TextSecondary,
            )
        }
    }
}

@Composable
fun PilotScreen(vm: TitanViewModel) {
    val connected by vm.pilotConnected.collectAsState()
    val stopped by vm.emergencyStopped.collectAsState()
    var instruction by remember { mutableStateOf("") }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Titan Pilot & Teach", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow)
            Text(
                if (connected) "Accessibility Service: CONNECTED" else "Accessibility Service: OFF (enable in Android Settings)",
                color = if (connected) TitanColors.EmeraldOk else TitanColors.AmberWarn,
            )
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Safety Rules (Always Active)", style = MaterialTheme.typography.titleMedium)
                Text(
                    "• Blocks banking, UPI, wallet, and password manager apps.\n" +
                        "• Never types into password or OTP fields.\n" +
                        "• Refuses ambiguous taps instead of guessing.\n" +
                        "• Requires confirmation before send, post, delete, buy, or submit.\n" +
                        "• Red STOP button halts automation immediately.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TitanColors.TextSecondary,
                )
            }
        }
        item {
            OutlinedTextField(
                value = instruction,
                onValueChange = { instruction = it },
                label = { Text("Describe a permitted task") },
                placeholder = { Text("e.g., Open Calculator and calculate 25 × 8") },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.sendUserMessage(instruction); instruction = "" }, enabled = !stopped) {
                    Text("Run Instruction")
                }
                OutlinedButton(onClick = { vm.triggerEmergencyStop() }) { Text("STOP") }
            }
        }
    }
}

@Composable
fun VisionScreen() {
    var selectedTask by remember { mutableStateOf(VisionTask.DESCRIBE) }
    var useFront by remember { mutableStateOf(false) }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Titan Vision", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow)
            Text("Camera privacy: inactive until you explicitly tap Capture.", color = TitanColors.EmeraldOk)
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Camera Selection", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { useFront = false }) { Text(if (!useFront) "Back (Selected)" else "Back") }
                    OutlinedButton(onClick = { useFront = true }) { Text(if (useFront) "Front (Selected)" else "Front") }
                }
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Analysis Mode", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                VisionTask.entries.forEach { task ->
                    OutlinedButton(
                        onClick = { selectedTask = task },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    ) {
                        Text(if (selectedTask == task) "✓ ${task.label}" else task.label)
                    }
                }
            }
        }
    }
}
