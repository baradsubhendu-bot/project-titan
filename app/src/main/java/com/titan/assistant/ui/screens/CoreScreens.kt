package com.titan.assistant.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.titan.assistant.ui.components.GlassCard
import com.titan.assistant.ui.components.TitanOrb
import com.titan.assistant.ui.theme.TitanColors
import com.titan.assistant.viewmodel.TitanViewModel
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onboardingDone: Boolean, onDone: (Boolean) -> Unit) {
    LaunchedEffect(Unit) {
        delay(800)
        onDone(onboardingDone)
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TitanOrb(size = 190.dp)
        Spacer(Modifier.height(24.dp))
        Text("PROJECT TITAN", style = MaterialTheme.typography.headlineLarge, color = TitanColors.CyanGlow)
        Spacer(Modifier.height(6.dp))
        Text("v4.0 · Full Phone Control · HUD · OpenUltron + ITACHI + Freefall", style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
    }
}

@Composable
fun OnboardingScreen(vm: TitanViewModel, onFinish: () -> Unit) {
    val checklist = listOf(
        "1. Works offline immediately (commands, memory, planner, routines)",
        "2. Paste a free Gemini / OpenRouter / Groq / NVIDIA key anytime",
        "3. Keys stay encrypted inside hardware-backed Android Keystore",
        "4. Real Gemini Live WebSocket voice + classic STT/TTS fallback",
        "5. Pilot Accessibility automation includes overlay STOP + Vol-Down x2",
        "6. Banking, UPI, wallet & password screens are permanently blocked",
    )
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                TitanOrb(size = 130.dp)
                Spacer(Modifier.height(12.dp))
                Text("Welcome to Project Titan", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Inspired by OpenUltron + ITACHI. Built 100% native in Kotlin + Jetpack Compose.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TitanColors.TextSecondary,
                )
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("What's Ready for You", style = MaterialTheme.typography.titleMedium, color = TitanColors.CyanGlow)
                Spacer(Modifier.height(8.dp))
                checklist.forEach { line ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = TitanColors.EmeraldOk, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(line, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { vm.setOfflineOnly(true); vm.setOnboardingDone(); onFinish() },
                    modifier = Modifier.weight(1f),
                ) { Text("Start Offline") }
                Button(
                    onClick = { vm.setOfflineOnly(false); vm.setOnboardingDone(); onFinish() },
                    modifier = Modifier.weight(1f),
                ) { Text("Start with AI") }
            }
        }
    }
}

private data class NavTile(val route: String, val label: String, val icon: ImageVector)

@Composable
fun DashboardScreen(vm: TitanViewModel, onNavigate: (String) -> Unit) {
    val voiceState by vm.voiceState.collectAsState()
    val stopped by vm.emergencyStopped.collectAsState()
    val tasks by vm.tasks.collectAsState()
    val memories by vm.memories.collectAsState()
    val prefs by vm.preferences.collectAsState()
    val weather by vm.morningWeather.collectAsState()
    val headlines by vm.morningHeadlines.collectAsState()

    val tiles = listOf(
        NavTile("chat", "AI Chat", Icons.AutoMirrored.Filled.Chat),
        NavTile("voice", "Voice + Live", Icons.Default.Mic),
        NavTile("pilot", "Pilot & Teach", Icons.Default.TouchApp),
        NavTile("vision", "Vision AI", Icons.Default.CameraAlt),
        NavTile("planner", "Planner", Icons.AutoMirrored.Filled.EventNote),
        NavTile("tasks", "Tasks (${tasks.count { it.status != "DONE" }})", Icons.Default.TaskAlt),
        NavTile("reminders", "Reminders", Icons.Default.NotificationsActive),
        NavTile("routines", "Routines", Icons.Default.PlayArrow),
        NavTile("memory", "Memory (${memories.size})", Icons.Default.Memory),
        NavTile("research", "Research", Icons.Default.Search),
        NavTile("models", "Offline Models", Icons.Default.Download),
        NavTile("integrations", "AI Keys", Icons.Default.Hub),
        NavTile("pc", "PC Link", Icons.Default.Computer),
        NavTile("history", "Audit Log", Icons.Default.History),
        NavTile("security", "Security", Icons.Default.Security),
        NavTile("settings", "Settings", Icons.Default.Settings),
    )

    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("PROJECT TITAN", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow)
                Text(
                    if (stopped) "EMERGENCY STOP ACTIVE"
                    else if (prefs.offlineModeOnly) "Offline Mode · Local Ready"
                    else "${prefs.activeProviderId} · ${prefs.activeModelId}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (stopped) TitanColors.DangerRose else TitanColors.TextSecondary,
                )
            }
            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = TitanColors.IndigoAccent)
        }

        // Hero Voice Orb Card
        GlassCard(modifier = Modifier.fillMaxWidth().clickable { onNavigate("voice") }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TitanOrb(state = voiceState, emergencyStopped = stopped, size = 76.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Tap for Voice or Gemini Live", style = MaterialTheme.typography.titleMedium)
                    Text(
                        weather?.summary ?: "Morning Brief: loading weather & headlines…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TitanColors.CyanGlow,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    headlines.firstOrNull()?.let {
                        Text("📰 $it", style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // Quick instant command chips
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("battery" to "Battery", "torch on" to "Torch On", "torch off" to "Torch Off", "plan my day" to "Plan Day", "open wifi" to "Wi-Fi").forEach { (cmd, label) ->
                AssistChip(onClick = { vm.sendUserMessage(cmd); onNavigate("chat") }, label = { Text(label) })
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            verticalArrangement = Arrangement.spacedBy(9.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(tiles) { tile ->
                GlassCard(modifier = Modifier.fillMaxWidth().clickable { onNavigate(tile.route) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(tile.icon, contentDescription = tile.label, tint = TitanColors.CyanGlow)
                        Text(tile.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}
