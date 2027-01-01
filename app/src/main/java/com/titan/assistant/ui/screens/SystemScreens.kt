package com.titan.assistant.ui.screens

import android.app.ActivityManager
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.titan.assistant.ui.components.GlassCard
import com.titan.assistant.ui.theme.TitanColors
import com.titan.assistant.viewmodel.TitanViewModel
import com.titan.core.ai.CostTier
import com.titan.core.ai.OfflineModelManager

@Composable
fun ModelManagerScreen() {
    val context = LocalContext.current
    val memInfo = remember {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
    }
    val totalRamGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
    val freeStorageGb = context.filesDir.usableSpace / (1024.0 * 1024.0 * 1024.0)

    LazyColumn(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Offline Model Manager", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow)
            Text("Device: ${"%.1f".format(totalRamGb)} GB RAM · ${"%.1f".format(freeStorageGb)} GB free storage", color = TitanColors.TextSecondary)
        }
        items(OfflineModelManager.catalog) { model ->
            val check = OfflineModelManager.checkCompatibility(model, totalRamGb, freeStorageGb, onWifi = false)
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("${model.displayName} (${model.sizeGb} GB)", style = MaterialTheme.typography.titleMedium)
                Text(model.description, style = MaterialTheme.typography.bodyMedium, color = TitanColors.TextSecondary)
                Spacer(Modifier.height(6.dp))
                check.warnings.forEach { Text("• $it", style = MaterialTheme.typography.labelMedium, color = TitanColors.AmberWarn) }
            }
        }
    }
}

@Composable
fun IntegrationsScreen(vm: TitanViewModel) {
    val context = LocalContext.current
    val providers = remember { vm.availableProviders() }
    val prefs by vm.preferences.collectAsState()
    val discovered by vm.discoveredModels.collectAsState()
    val testStatus by vm.keyTestStatus.collectAsState()
    val savedKeys by vm.savedKeyPreviews.collectAsState()
    val usageList by vm.providerUsage.collectAsState()
    val usageMap = remember(usageList) { usageList.associateBy { it.providerId } }
    val endpointsMap = remember(prefs.customEndpoints) { com.titan.core.common.EndpointCodec.decode(prefs.customEndpoints) }
    var keyDraft by remember { mutableStateOf("") }
    var endpointDraft by remember { mutableStateOf("") }
    var selectedId by remember { mutableStateOf(prefs.activeProviderId) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        vm.refreshSavedKeys()
    }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("AI Providers & Keys", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow)
            Text("Keys are encrypted in hardware-backed Android Keystore (AES-256-GCM).", color = TitanColors.TextSecondary)
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                val activeName = providers.firstOrNull { it.id == prefs.activeProviderId }?.displayName ?: prefs.activeProviderId
                Text(
                    "Active AI: $activeName · ${prefs.activeModelId}",
                    style = MaterialTheme.typography.titleMedium,
                    color = TitanColors.CyanGlow,
                )
                Text(
                    if (savedKeys.isEmpty()) "No API keys saved yet. Paste a free Gemini, OpenRouter, Groq, or NVIDIA key below."
                    else "✓ ${savedKeys.size} key(s) saved: ${savedKeys.keys.joinToString(", ")}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (savedKeys.isEmpty()) TitanColors.AmberWarn else TitanColors.EmeraldOk,
                )
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Allow Paid API Providers", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = prefs.paidProvidersAllowed, onCheckedChange = { vm.setPaidAllowed(it) })
            }
        }
        if (testStatus.isNotBlank()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        testStatus,
                        color = if (testStatus.startsWith("✓")) TitanColors.EmeraldOk else if (testStatus.startsWith("✗")) TitanColors.DangerRose else TitanColors.CyanGlow,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        if (discovered.isNotEmpty()) {
            item {
                Text("Tap a model to activate:", style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    discovered.forEach { modelId ->
                        AssistChip(onClick = { vm.selectModel(selectedId, modelId) }, label = { Text(modelId) })
                    }
                }
            }
        }
        items(providers, key = { it.id }) { spec ->
            val preview = savedKeys[spec.id]
            val isSaved = !preview.isNullOrBlank()
            val isActive = prefs.activeProviderId == spec.id
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${spec.displayName} · ${if (spec.costTier == CostTier.PAID) "PAID" else spec.costTier.name}",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (spec.costTier == CostTier.PAID) TitanColors.AmberWarn else TitanColors.CyanGlow,
                        modifier = Modifier.weight(1f),
                    )
                    if (isActive) {
                        Text("★ ACTIVE", style = MaterialTheme.typography.labelMedium, color = TitanColors.CyanGlow)
                    }
                }
                if (isSaved) {
                    Text("✓ KEY SAVED: $preview", style = MaterialTheme.typography.labelMedium, color = TitanColors.EmeraldOk)
                } else if (spec.requiresApiKey) {
                    Text("Not saved yet", style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
                }
                Text(spec.costNote, style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
                usageMap[spec.id]?.let { u ->
                    Text(
                        "Usage: ${u.requestCount} req · ${u.errorCount} err · last ${u.lastLatencyMs}ms (HTTP ${u.lastStatusCode})",
                        style = MaterialTheme.typography.labelMedium,
                        color = TitanColors.IndigoAccent,
                    )
                }
                val savedEp = endpointsMap[spec.id].orEmpty()
                if (savedEp.isNotBlank()) {
                    Text("Custom endpoint: $savedEp", style = MaterialTheme.typography.labelMedium, color = TitanColors.CyanGlow)
                }
                if (spec.requiresApiKey || spec.costTier == CostTier.BYO_ENDPOINT) {
                    Spacer(Modifier.height(6.dp))
                    if (selectedId == spec.id) {
                        OutlinedTextField(
                            value = endpointDraft,
                            onValueChange = { endpointDraft = it },
                            label = { Text("Custom API endpoint (optional)") },
                            placeholder = { Text(spec.defaultBaseUrl.ifBlank { "https://your-server/v1" }) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { vm.setCustomEndpoint(spec.id, endpointDraft) }) { Text("Save Endpoint") }
                            if (savedEp.isNotBlank()) {
                                OutlinedButton(onClick = { vm.setCustomEndpoint(spec.id, ""); endpointDraft = "" }) { Text("Reset URL") }
                            }
                            if (!spec.requiresApiKey && !isActive) {
                                Button(onClick = { vm.activateProvider(spec) }) { Text("Use Active") }
                            }
                        }
                        if (!spec.requiresApiKey) {
                            Spacer(Modifier.height(4.dp))
                            OutlinedButton(onClick = { vm.testAndFetchModels(spec, "") }) { Text("Test Connection") }
                        }
                    }
                }
                if (spec.requiresApiKey) {
                    Spacer(Modifier.height(6.dp))
                    if (selectedId == spec.id) {
                        OutlinedTextField(
                            value = keyDraft,
                            onValueChange = { keyDraft = it },
                            label = { Text(if (isSaved) "Paste new key to replace $preview" else "Paste API Key") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            OutlinedButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                keyDraft = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                            }) { Text("Paste") }
                            if (spec.keyHelpUrl.isNotBlank()) {
                                OutlinedButton(onClick = { vm.openBrowser(spec.keyHelpUrl) }) { Text("Get Key") }
                            }
                            Button(onClick = { vm.testAndFetchModels(spec, keyDraft) }) {
                                Text(if (keyDraft.isBlank() && isSaved) "Test Saved Key" else "Test")
                            }
                            if (isSaved) {
                                OutlinedButton(onClick = { vm.removeProviderKey(spec) }) { Text("Delete") }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    vm.saveProviderKey(spec, keyDraft)
                                    keyDraft = ""
                                },
                                enabled = keyDraft.isNotBlank(),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(if (isSaved) "Replace & Verify Key" else "Encrypt & Save Key")
                            }
                            if (isSaved && !isActive) {
                                OutlinedButton(onClick = { vm.activateProvider(spec) }) { Text("Use Active") }
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                selectedId = spec.id
                                keyDraft = ""
                                endpointDraft = endpointsMap[spec.id].orEmpty()
                            }) { Text(if (isSaved) "Manage Key" else "Configure") }
                            if (isSaved && !isActive) {
                                Button(onClick = { vm.activateProvider(spec) }) { Text("Use Active") }
                            }
                        }
                    }
                } else if (selectedId != spec.id && spec.costTier == CostTier.BYO_ENDPOINT) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            selectedId = spec.id
                            endpointDraft = endpointsMap[spec.id].orEmpty()
                        }) { Text("Configure Endpoint") }
                        if (!isActive) {
                            Button(onClick = { vm.activateProvider(spec) }) { Text("Use Active") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PcConnectionScreen(vm: TitanViewModel) {
    val devices by vm.pairedDevices.collectAsState()
    LazyColumn(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("PC + Android Companion", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow)
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("How to Pair Over Tailscale", style = MaterialTheme.typography.titleMedium)
                Text(
                    "1. Install Tailscale on your PC and phone (same private account).\n" +
                        "2. Only HTTPS or private 100.x.x.x Tailscale addresses are allowed.\n" +
                        "3. If your PC goes offline, Titan automatically stays in standalone Android mode.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TitanColors.TextSecondary,
                )
            }
        }
        items(devices, key = { it.id }) { dev ->
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(dev.name, style = MaterialTheme.typography.titleMedium)
                Text(dev.tailscaleAddress, style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
            }
        }
    }
}

@Composable
fun ActivityHistoryScreen(vm: TitanViewModel) {
    val savedAudit by vm.persistentAudit.collectAsState()
    var integrityMsg by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Activity Audit Ledger (Room)", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow)
        Button(onClick = { integrityMsg = vm.verifyLedgerIntegrity() }) { Text("Verify SHA-256 Chain") }
        integrityMsg?.let { Text(it, color = TitanColors.EmeraldOk) }
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(savedAudit, key = { it.seq }) { e ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("#${e.seq} · ${e.phase} · ${e.capabilityId}", style = MaterialTheme.typography.titleMedium)
                    Text(e.summary, style = MaterialTheme.typography.bodyMedium)
                    Text("hash: ${e.hash.take(16)}…", style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
                }
            }
        }
    }
}

@Composable
fun SecurityCenterScreen(vm: TitanViewModel, onNavigate: (String) -> Unit = {}) {
    val stopped by vm.emergencyStopped.collectAsState()
    val approvals by vm.pendingApprovals.collectAsState()
    val pilotConnected by vm.pilotConnected.collectAsState()
    val captureState by vm.screenCaptureState.collectAsState()
    var confirmWipe by remember { mutableStateOf(false) }

    if (confirmWipe) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text("Clear All Local Data?") },
            text = { Text("Deletes all chats, memories, tasks, routines, notes, and history from Room SQLite. Encrypted API keys in Android Keystore are kept unless deleted in AI Keys.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { vm.clearAllLocalData(); confirmWipe = false }) {
                    Text("Clear Data", color = TitanColors.DangerRose)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmWipe = false }) { Text("Cancel") }
            },
        )
    }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Privacy & Security Center", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow)
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (stopped) "Status: EMERGENCY STOP ACTIVE" else "Status: Protected & Active",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (stopped) TitanColors.DangerRose else TitanColors.EmeraldOk,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { vm.triggerEmergencyStop() }) { Text("Emergency STOP") }
                    if (stopped) OutlinedButton(onClick = { vm.resumeFromStop() }) { Text("Resume") }
                }
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Active Services & Permissions", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text("• Accessibility Service: ${if (pilotConnected) "CONNECTED" else "OFF"}", color = if (pilotConnected) TitanColors.EmeraldOk else TitanColors.TextSecondary)
                Text("• Screen Capture: ${if (captureState.isActive) "AUTHORIZED (visible notification)" else "OFF"}", color = if (captureState.isActive) TitanColors.EmeraldOk else TitanColors.TextSecondary)
                Text("• Protected Apps: Banking, UPI, wallet & password screens permanently blocked", style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { onNavigate("permissions") }) { Text("Manage Permissions") }
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Local Data Storage", style = MaterialTheme.typography.titleMedium)
                Text(
                    "All chats, memories, tasks, and logs stay locally in Room SQLite with Android cloud backup disabled. API keys are encrypted in Android Keystore (AES-256-GCM).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TitanColors.TextSecondary,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onNavigate("history") }) { Text("Audit Log") }
                    OutlinedButton(onClick = { confirmWipe = true }) { Text("Clear Local Data") }
                }
            }
        }
        item { Text("Pending Approvals (${approvals.size})", style = MaterialTheme.typography.titleMedium) }
        items(approvals, key = { it.id }) { a ->
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(a.summary, style = MaterialTheme.typography.titleMedium)
                Text(a.reason, style = MaterialTheme.typography.bodyMedium, color = TitanColors.TextSecondary)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.decideApproval(a.id, true) }) { Text("Approve") }
                    OutlinedButton(onClick = { vm.decideApproval(a.id, false) }) { Text("Decline") }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: TitanViewModel, onNavigate: (String) -> Unit = {}) {
    val prefs by vm.preferences.collectAsState()
    val profile = vm.deviceProfile
    val currentOpMode = com.titan.core.common.OperatingMode.fromStored(prefs.operatingMode)
    val recommended = remember { vm.recommendedOperatingMode() }
    var callMeDraft by remember(prefs.callMeName) { mutableStateOf(prefs.callMeName) }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Settings", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow) }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("This Phone Profile (Auto-Tuned)", style = MaterialTheme.typography.titleMedium, color = TitanColors.CyanGlow)
                Spacer(Modifier.height(4.dp))
                Text(profile.summaryLabel, style = MaterialTheme.typography.bodyMedium)
                Text("Free storage: ${profile.freeStorageMb / 1000.0} GB · Avail RAM: ${profile.availRamMb} MB · Cores: ${profile.cpuCores}", style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
                Spacer(Modifier.height(4.dp))
                Text(profile.optimizationNote, style = MaterialTheme.typography.labelMedium, color = TitanColors.EmeraldOk)
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("HUD Appearance", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Dark Living HUD Theme")
                    Switch(checked = prefs.darkTheme, onCheckedChange = { vm.setTheme(it) })
                }
                Spacer(Modifier.height(8.dp))
                Text("Core Accent Color", style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TitanColors.AccentPresets.forEach { (hex, label) ->
                        OutlinedButton(onClick = { vm.setAccentHex(hex) }) {
                            Text(if (prefs.accentHex.equals(hex, ignoreCase = true)) "✓ $label" else label)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = callMeDraft,
                    onValueChange = { callMeDraft = it },
                    label = { Text("What should Titan call you?") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(Modifier.height(6.dp))
                Button(onClick = { vm.setCallMeName(callMeDraft) }) { Text("Save Name") }
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Operating Mode (Auto-Recommended: ${recommended.displayName})", style = MaterialTheme.typography.titleMedium, color = TitanColors.CyanGlow)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    com.titan.core.common.OperatingMode.entries.forEach { mode ->
                        if (mode == currentOpMode) {
                            Button(onClick = { vm.setOperatingMode(mode) }, modifier = Modifier.weight(1f)) { Text(mode.displayName) }
                        } else {
                            OutlinedButton(onClick = { vm.setOperatingMode(mode) }, modifier = Modifier.weight(1f)) { Text(mode.displayName) }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(currentOpMode.description, style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Data Saver (smaller captures, throttled)")
                    Switch(checked = prefs.dataSaverEnabled, onCheckedChange = { vm.setDataSaverEnabled(it) })
                }
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Performance & Safety", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Offline-Only Mode")
                    Switch(checked = prefs.offlineModeOnly, onCheckedChange = { vm.setOfflineOnly(it) })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Low-RAM Saver (2–3 GB phones)")
                    Switch(checked = prefs.lowRamSaver, onCheckedChange = { vm.setLowRamSaver(it) })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Floating Companion Orb (over apps)")
                    Switch(checked = prefs.floatingOrbEnabled, onCheckedChange = { vm.setFloatingOrbEnabled(it) })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Fast Local Decider (Freefall)")
                    Switch(checked = prefs.localDeciderEnabled, onCheckedChange = { vm.setLocalDecider(it) })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Deep Focus Mode (ITACHI)")
                    Switch(checked = prefs.deepFocusMode, onCheckedChange = { vm.setDeepFocus(it) })
                }
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Voice Language", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("en-IN" to "English", "hi-IN" to "Hindi", "or-IN" to "Odia").forEach { (code, label) ->
                        OutlinedButton(onClick = { vm.setVoiceSettings(code, prefs.voiceSpeechRate, prefs.voicePreferMale) }) {
                            Text(if (prefs.voiceLanguage == code) "✓ $label" else label)
                        }
                    }
                }
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("System & Management", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onNavigate("permissions") }) { Text("Permissions") }
                    OutlinedButton(onClick = { onNavigate("security") }) { Text("Privacy") }
                    OutlinedButton(onClick = { onNavigate("integrations") }) { Text("AI Providers") }
                    OutlinedButton(onClick = { onNavigate("task_history") }) { Text("Task History") }
                    OutlinedButton(onClick = { onNavigate("memory") }) { Text("Memory") }
                    OutlinedButton(onClick = { onNavigate("about") }) { Text("About") }
                }
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("About & Open Source Credits", style = MaterialTheme.typography.titleMedium)
                Text(
                    "PROJECT TITAN v6.0.0 — 100% native Kotlin + Jetpack Compose.\n" +
                        "Inspired by OpenUltron (Apache-2.0 / OpenJarvis / OpenPhoneUse MIT), ITACHI (MIT), and Freefall (MIT).",
                    style = MaterialTheme.typography.labelMedium,
                    color = TitanColors.TextSecondary,
                )
            }
        }
    }
}
