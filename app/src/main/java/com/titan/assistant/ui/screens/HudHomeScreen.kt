package com.titan.assistant.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.titan.assistant.ui.components.GlassCard
import com.titan.assistant.ui.components.ListeningWaveformBars
import com.titan.assistant.ui.components.TitanAmbientAura
import com.titan.assistant.ui.components.TitanOrb
import com.titan.assistant.ui.theme.LocalTitanAccent
import com.titan.assistant.ui.theme.TitanColors
import com.titan.assistant.viewmodel.TitanViewModel
import com.titan.core.pilot.PilotMode
import com.titan.core.pilot.QueueTaskStatus
import com.titan.core.voice.VoiceState
import java.util.Calendar

private enum class HubTab(val label: String) { CHAT("Chat"), ACTIVITY("Activity"), TOOLS("Tools") }

private data class ToolShortcut(val route: String, val label: String, val icon: ImageVector)

/**
 * Full-screen living HUD home inspired by:
 * - OpenUltron PhoneHud (living core + large dynamic headline + suggestion pills + glass pill dock + bottom sheet)
 * - Freefall (Drive/Guide/Dry-run mode badge, Demo dry-run, Task Queue, Per-app notes)
 * - ITACHI (Deep Focus mode, Morning Brief, Planner/Memory/Research/Guardian in Tools tab)
 * Tuned for low-RAM Android 10 devices (e.g. vivo 1929).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HudHomeScreen(
    vm: TitanViewModel,
    onNavigate: (String) -> Unit,
) {
    val prefs by vm.preferences.collectAsState()
    val stdState by vm.voiceState.collectAsState()
    val liveState by vm.liveState.collectAsState()
    val isThinking by vm.isThinking.collectAsState()
    val stdRms by vm.voiceRms.collectAsState()
    val liveRms by vm.liveRms.collectAsState()
    val partial by vm.voiceEngine.partialText.collectAsState()
    val liveTranscript by vm.liveTranscript.collectAsState()
    val messages by vm.chatMessages.collectAsState()
    val stopped by vm.emergencyStopped.collectAsState()
    val approvals by vm.pendingApprovals.collectAsState()
    val pilotConnected by vm.pilotConnected.collectAsState()
    val pilotBusy by vm.pilotBusy.collectAsState()
    val weather by vm.morningWeather.collectAsState()
    val savedKeys by vm.savedKeyPreviews.collectAsState()

    val accent = LocalTitanAccent.current
    val pilotMode = PilotMode.fromStored(prefs.pilotMode)

    val effectiveState = when {
        stopped -> VoiceState.IDLE
        liveState != VoiceState.IDLE -> liveState
        stdState != VoiceState.IDLE -> stdState
        isThinking || pilotBusy -> VoiceState.PROCESSING
        else -> VoiceState.IDLE
    }
    val effectiveRms = if (liveState != VoiceState.IDLE) liveRms else stdRms
    val isBusy = effectiveState == VoiceState.PROCESSING || effectiveState == VoiceState.SPEAKING

    var draft by remember { mutableStateOf("") }
    var pilotArmed by remember { mutableStateOf(false) }
    var sheetOpen by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(HubTab.CHAT) }
    var talked by remember { mutableStateOf(false) }

    val context = LocalContext.current
    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
        )
    }

    val startVoiceListen = {
        vm.voiceEngine.startListening(
            localeTag = prefs.voiceLanguage,
            onResult = { spoken ->
                talked = true
                if (pilotArmed) {
                    vm.runPilotGoal(spoken)
                    pilotArmed = false
                } else {
                    vm.sendUserMessage(spoken, speakReply = true)
                }
            },
            onError = { /* reflected in orb state */ },
        )
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micGranted = granted
        if (granted) startVoiceListen()
    }

    LaunchedEffect(effectiveState) {
        if (effectiveState == VoiceState.PROCESSING || effectiveState == VoiceState.SPEAKING) talked = true
    }

    val greeting = remember(prefs.callMeName) {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val part = when {
            h < 12 -> "Good morning"
            h < 18 -> "Good afternoon"
            else -> "Good evening"
        }
        if (prefs.callMeName.isNotBlank()) "$part, ${prefs.callMeName}" else part
    }

    val lastAssistant = messages.lastOrNull { it.role == "assistant" && it.id != "welcome" }?.content.orEmpty()
    val lastUser = messages.lastOrNull { it.role == "user" }?.content.orEmpty()
    val heard = liveTranscript.ifBlank { partial }
    val headline = when {
        stopped -> "Emergency STOP is active. Tap Resume to continue."
        heard.isNotBlank() -> heard
        isThinking || pilotBusy -> lastUser.ifBlank { "Thinking…" }
        talked && lastAssistant.isNotBlank() -> lastAssistant
        else -> greeting
    }
    val statusText = when {
        stopped -> "STOPPED"
        effectiveState == VoiceState.LISTENING -> "Listening…"
        pilotBusy -> "Pilot (${pilotMode.displayName}) running…"
        effectiveState == VoiceState.PROCESSING -> "Thinking…"
        effectiveState == VoiceState.SPEAKING -> "Speaking"
        pilotArmed -> "Pilot ${pilotMode.displayName} ready · tell me what to do"
        else -> "Tap the orb to talk"
    }

    val onCoreTap = {
        when {
            stopped -> vm.resumeFromStop()
            effectiveState == VoiceState.LISTENING -> vm.voiceEngine.stopListening()
            isBusy -> {
                vm.voiceEngine.stopSpeaking()
                vm.stopGeminiLive()
                if (pilotBusy) vm.triggerEmergencyStop()
            }
            else -> {
                if (!micGranted) {
                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                } else {
                    startVoiceListen()
                }
            }
        }
    }

    val submitDraft = {
        val clean = draft.trim()
        if (clean.isNotEmpty()) {
            talked = true
            if (pilotArmed && !clean.startsWith("pilot:", ignoreCase = true)) {
                vm.runPilotGoal(clean)
            } else {
                vm.sendUserMessage(clean)
            }
            draft = ""
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (prefs.darkTheme) TitanColors.VoidBlack else TitanColors.LightBg),
    ) {
        // Living drifting aura background
        TitanAmbientAura(
            active = effectiveState == VoiceState.LISTENING || effectiveState == VoiceState.SPEAKING,
            thinking = effectiveState == VoiceState.PROCESSING,
            deepFocus = prefs.deepFocusMode,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // ── TOP SLIM HEADER (like OpenUltron PhoneHud) ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (prefs.deepFocusMode) "TITAN · FOCUS" else "TITAN",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 4.sp,
                            fontSize = 15.sp,
                        ),
                        color = if (prefs.deepFocusMode) TitanColors.AmberWarn else MaterialTheme.colorScheme.onBackground,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        stopped -> TitanColors.DangerRose
                                        pilotConnected -> TitanColors.EmeraldOk
                                        prefs.offlineModeOnly -> TitanColors.AmberWarn
                                        else -> accent
                                    },
                                ),
                        )
                        Text(
                            text = when {
                                stopped -> "Emergency Stop"
                                prefs.offlineModeOnly -> "Offline · ${pilotMode.displayName}"
                                savedKeys.isEmpty() -> "No AI Key · ${pilotMode.displayName}"
                                pilotConnected -> "✓ ${prefs.activeProviderId} · Pilot ${pilotMode.displayName}"
                                else -> "✓ ${prefs.activeProviderId} · ${pilotMode.displayName}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = TitanColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = { vm.setOrbStyle(if (prefs.orbStyle == "NEURAL") "MINIMAL" else "NEURAL") }) {
                    Icon(
                        imageVector = if (prefs.orbStyle == "NEURAL") Icons.Default.AutoAwesome else Icons.Default.CenterFocusStrong,
                        contentDescription = "Toggle Orb Style",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                IconButton(onClick = { vm.setDeepFocus(!prefs.deepFocusMode) }) {
                    Icon(
                        imageVector = Icons.Default.CenterFocusStrong,
                        contentDescription = "Toggle Deep Focus",
                        tint = if (prefs.deepFocusMode) TitanColors.AmberWarn else TitanColors.TextSecondary,
                    )
                }
                IconButton(onClick = { activeTab = HubTab.CHAT; sheetOpen = true }) {
                    Icon(Icons.Default.Forum, contentDescription = "Chat & Hub", tint = MaterialTheme.colorScheme.onBackground)
                }
                IconButton(onClick = { onNavigate("settings") }) {
                    Icon(Icons.Default.Tune, contentDescription = "Settings", tint = MaterialTheme.colorScheme.onBackground)
                }
            }

            // ── GIANT LIVING CORE ORB ──
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clickable(onClick = onCoreTap),
                contentAlignment = Alignment.Center,
            ) {
                val opMode = com.titan.core.common.OperatingMode.fromStored(prefs.operatingMode)
                TitanOrb(
                    state = effectiveState,
                    emergencyStopped = stopped,
                    size = 240.dp,
                    rms = effectiveRms,
                    style = if (opMode == com.titan.core.common.OperatingMode.LITE) "MINIMAL" else prefs.orbStyle,
                    particleCount = minOf(opMode.orbParticleCount, if (prefs.lowRamSaver) 16 else 36),
                    deepFocus = prefs.deepFocusMode,
                )
            }

            // ── ONE LARGE DYNAMIC HEADLINE ──
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 26.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (effectiveState == VoiceState.LISTENING || effectiveState == VoiceState.SPEAKING) accent else TitanColors.TextSecondary,
                )
                Spacer(Modifier.height(6.dp))
                val fontSize = when {
                    headline.length < 65 -> 28.sp
                    headline.length < 180 -> 20.sp
                    else -> 15.sp
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (headline.length > 180) 130.dp else 92.dp)
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = headline,
                        fontSize = fontSize,
                        lineHeight = (fontSize.value * 1.24f).sp,
                        fontWeight = if (headline.length < 65) FontWeight.Light else FontWeight.Normal,
                        color = if (stopped) TitanColors.DangerRose else MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                }
                if (!talked && weather != null && !stopped) {
                    Text(
                        text = weather?.summary.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = accent.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // ── INLINE YES / NO CONFIRMATION (Safety Gate / Emergency Stop) ──
            if (stopped) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { vm.resumeFromStop() },
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(25.dp),
                    ) { Text("Resume Titan") }
                }
            } else if (approvals.isNotEmpty()) {
                val next = approvals.first()
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Text(next.summary, style = MaterialTheme.typography.titleMedium)
                    Text(next.reason, style = MaterialTheme.typography.bodyMedium, color = TitanColors.TextSecondary)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { vm.decideApproval(next.id, true) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(22.dp),
                        ) { Text("Yes, Allow") }
                        OutlinedButton(
                            onClick = { vm.decideApproval(next.id, false) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(22.dp),
                        ) { Text("Don't") }
                    }
                }
            }

            // ── HORIZONTAL SUGGESTION PILLS (OpenUltron + Freefall + ITACHI) ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!micGranted) HudPill("Allow Mic", Icons.Default.Mic) { micPermLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                if (savedKeys.isEmpty()) HudPill("Add AI Key", Icons.Default.Hub) { onNavigate("integrations") }
                HudPill("Vision AI", Icons.Default.CameraAlt) { onNavigate("vision") }
                HudPill("Pilot: ${pilotMode.displayName}", Icons.Default.GpsFixed) { vm.cyclePilotMode() }
                HudPill("Demo dry-run", Icons.Default.PlayArrow) { talked = true; vm.runDemoPilot() }
                HudPill("Teach task", Icons.Default.School) { onNavigate("pilot") }
                HudPill("Plan my day", Icons.AutoMirrored.Filled.EventNote) { talked = true; vm.sendUserMessage("plan my day") }
                HudPill("Tools & Apps", Icons.Default.Hub) { activeTab = HubTab.TOOLS; sheetOpen = true }
            }

            // ── FLOATING GLASS PILL DOCK (Thumb reach!) ──
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp, top = 2.dp),
                shape = RoundedCornerShape(34.dp),
                color = TitanColors.GlassSurface,
                border = BorderStroke(1.dp, if (pilotArmed) accent.copy(alpha = 0.7f) else TitanColors.GlassBorder),
                shadowElevation = 10.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(onClick = { onNavigate("vision") }) {
                        Icon(Icons.Default.CameraAlt, contentDescription = "Vision Camera", tint = TitanColors.TextPrimary)
                    }
                    Box {
                        IconButton(
                            onClick = {
                                if (!pilotConnected) onNavigate("pilot")
                                else pilotArmed = !pilotArmed
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (pilotArmed) accent else Color.Transparent),
                        ) {
                            Icon(
                                Icons.Default.GpsFixed,
                                contentDescription = "Pilot (${pilotMode.displayName})",
                                tint = if (pilotArmed) TitanColors.VoidBlack else TitanColors.TextPrimary,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 6.dp, end = 6.dp)
                                .size(15.dp)
                                .clip(CircleShape)
                                .background(accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(pilotMode.shortLabel, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TitanColors.VoidBlack)
                        }
                    }

                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        singleLine = true,
                        cursorBrush = SolidColor(accent),
                        textStyle = TextStyle(color = TitanColors.TextPrimary, fontSize = 16.sp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { submitDraft() }),
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        decorationBox = { inner ->
                            if (draft.isEmpty()) {
                                Text(
                                    text = if (pilotArmed) "What should Pilot do?" else "Ask Titan…",
                                    color = TitanColors.TextSecondary,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            inner()
                        },
                    )

                    val hasText = draft.isNotBlank()
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(if (isBusy) RoundedCornerShape(16.dp) else CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = if (stopped) listOf(TitanColors.DangerRose, TitanColors.DangerRose)
                                    else listOf(accent, TitanColors.IndigoAccent),
                                ),
                            )
                            .clickable {
                                if (hasText) submitDraft() else onCoreTap()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            hasText -> Icon(Icons.Default.ArrowUpward, contentDescription = "Send", tint = Color.White)
                            isBusy -> Icon(Icons.Default.Stop, contentDescription = "Stop", tint = Color.White)
                            effectiveState == VoiceState.LISTENING -> ListeningWaveformBars()
                            else -> Icon(Icons.Default.Mic, contentDescription = "Talk", tint = Color.White)
                        }
                    }
                }
            }
        }

        // ── BOTTOM SHEET (Chat / Activity / Tools) ──
        if (sheetOpen) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { sheetOpen = false },
                sheetState = sheetState,
                containerColor = TitanColors.SheetDark,
                contentColor = TitanColors.TextPrimary,
            ) {
                TitanHubSheetContent(
                    vm = vm,
                    activeTab = activeTab,
                    onSelectTab = { activeTab = it },
                    onNavigate = { route ->
                        sheetOpen = false
                        onNavigate(route)
                    },
                )
            }
        }
    }
}

@Composable
private fun HudPill(label: String, icon: ImageVector, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = TitanColors.GlassSurface,
        border = BorderStroke(1.dp, TitanColors.GlassBorder),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = LocalTitanAccent.current)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TitanColors.TextPrimary, maxLines = 1)
        }
    }
}

@Composable
private fun TitanHubSheetContent(
    vm: TitanViewModel,
    activeTab: HubTab,
    onSelectTab: (HubTab) -> Unit,
    onNavigate: (String) -> Unit,
) {
    val accent = LocalTitanAccent.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(540.dp)
            .padding(horizontal = 14.dp),
    ) {
        // Pill tab bar (like OpenUltron PhoneHud)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            HubTab.entries.forEach { tab ->
                val selected = activeTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(if (selected) TitanColors.TextPrimary else Color.Transparent)
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        tab.label,
                        color = if (selected) TitanColors.VoidBlack else TitanColors.TextSecondary,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        when (activeTab) {
            HubTab.CHAT -> HubChatTab(vm, accent)
            HubTab.ACTIVITY -> HubActivityTab(vm, accent)
            HubTab.TOOLS -> HubToolsTab(vm, onNavigate, accent)
        }
    }
}

@Composable
private fun HubChatTab(vm: TitanViewModel, accent: Color) {
    val messages by vm.chatMessages.collectAsState()
    val convs by vm.conversations.collectAsState()
    val activeId by vm.activeConversationId.collectAsState()
    val listState = rememberLazyListState()
    var renaming by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.scrollToItem(messages.lastIndex)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Saved Chats bar (OpenUltron ChatBar)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            convs.forEach { c ->
                val sel = c.id == activeId
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (sel) accent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, if (sel) accent else TitanColors.GlassBorder),
                    modifier = Modifier.clickable { vm.switchChat(c.id) },
                ) {
                    Text(
                        c.title,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        fontSize = 12.sp,
                        color = if (sel) accent else TitanColors.TextPrimary,
                        maxLines = 1,
                    )
                }
            }
            IconButton(onClick = { vm.createNewChat() }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Add, contentDescription = "New Chat", tint = accent)
            }
            IconButton(onClick = {
                renameText = convs.firstOrNull { it.id == activeId }?.title.orEmpty()
                renaming = !renaming
            }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Edit, contentDescription = "Rename", tint = TitanColors.TextSecondary)
            }
            if (activeId != "default") {
                IconButton(onClick = { vm.deleteChat(activeId) }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = TitanColors.DangerRose)
                }
            }
        }
        if (renaming) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("Chat name") },
                )
                Button(onClick = { vm.renameChat(activeId, renameText); renaming = false }) { Text("Save") }
            }
        }
        Spacer(Modifier.height(6.dp))
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(messages, key = { it.id }) { m ->
                val isUser = m.role == "user"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
                ) {
                    Surface(
                        shape = RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomStart = if (isUser) 18.dp else 4.dp,
                            bottomEnd = if (isUser) 4.dp else 18.dp,
                        ),
                        color = if (isUser) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.07f),
                        modifier = Modifier.padding(horizontal = 2.dp),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                            if (!isUser && m.providerId != null) {
                                Text(m.providerId.orEmpty(), fontSize = 10.sp, color = accent)
                            }
                            Text(m.content, style = MaterialTheme.typography.bodyMedium, color = TitanColors.TextPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HubActivityTab(vm: TitanViewModel, accent: Color) {
    val queue by vm.taskQueue.collectAsState()
    val logs by vm.pilotLogs.collectAsState()
    val audit by vm.persistentAudit.collectAsState()
    val stopped by vm.emergencyStopped.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { if (stopped) vm.resumeFromStop() else vm.triggerEmergencyStop() },
                    colors = ButtonDefaults.buttonColors(containerColor = if (stopped) TitanColors.EmeraldOk else TitanColors.DangerRose),
                    modifier = Modifier.weight(1f),
                ) { Text(if (stopped) "Resume All" else "Emergency STOP") }
                OutlinedButton(onClick = { vm.clearFinishedQueueTasks() }) { Text("Clear Done") }
            }
        }
        item { Text("Task Queue (Freefall)", style = MaterialTheme.typography.titleMedium, color = accent) }
        if (queue.isEmpty()) {
            item { Text("No queued Pilot tasks yet. Try Demo dry-run!", color = TitanColors.TextSecondary, style = MaterialTheme.typography.bodyMedium) }
        } else {
            items(queue, key = { it.id }) { q ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${q.title} · ${q.mode.displayName}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("${q.status.name}${if (q.summary.isNotBlank()) " — ${q.summary}" else ""}", style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
                        }
                        if (q.status == QueueTaskStatus.RUNNING || q.status == QueueTaskStatus.QUEUED) {
                            IconButton(onClick = { vm.cancelQueueTask(q.id) }) {
                                Icon(Icons.Default.Close, contentDescription = "Cancel", tint = TitanColors.DangerRose)
                            }
                        }
                    }
                }
            }
        }
        if (logs.isNotEmpty()) {
            item { Text("Live Pilot Steps", style = MaterialTheme.typography.titleMedium, color = accent) }
            items(logs.takeLast(12)) { line ->
                Text("• $line", style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
            }
        }
        item { Text("SHA-256 Audit Ledger (ITACHI Guardian)", style = MaterialTheme.typography.titleMedium, color = accent) }
        items(audit.take(10), key = { it.seq }) { a ->
            Text("[${a.phase}] ${a.summary}", style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
        }
    }
}

@Composable
private fun HubToolsTab(vm: TitanViewModel, onNavigate: (String) -> Unit, accent: Color) {
    val tasks by vm.tasks.collectAsState()
    val memories by vm.memories.collectAsState()
    val notesCount by vm.appNotes.collectAsState()
    val tools = listOf(
        ToolShortcut("live_automation", "Live Automation", Icons.Default.AutoAwesome),
        ToolShortcut("screen_understanding", "Screen Vision", Icons.Default.CenterFocusStrong),
        ToolShortcut("permissions", "Permissions", Icons.Default.Tune),
        ToolShortcut("task_history", "Task History", Icons.Default.History),
        ToolShortcut("voice", "Voice + Live", Icons.Default.Mic),
        ToolShortcut("pilot", "Pilot & Teach", Icons.Default.TouchApp),
        ToolShortcut("vision", "Camera Vision", Icons.Default.CameraAlt),
        ToolShortcut("appnotes", "App Notes (${notesCount.size})", Icons.Default.NoteAlt),
        ToolShortcut("planner", "Planner", Icons.AutoMirrored.Filled.EventNote),
        ToolShortcut("tasks", "Tasks (${tasks.count { it.status != "DONE" }})", Icons.Default.TaskAlt),
        ToolShortcut("reminders", "Reminders", Icons.Default.NotificationsActive),
        ToolShortcut("routines", "Routines", Icons.Default.PlayArrow),
        ToolShortcut("memory", "Memory (${memories.size})", Icons.Default.Memory),
        ToolShortcut("research", "Research", Icons.Default.Search),
        ToolShortcut("integrations", "AI Keys", Icons.Default.Hub),
        ToolShortcut("models", "Offline Models", Icons.Default.Download),
        ToolShortcut("pc", "PC Link", Icons.Default.Computer),
        ToolShortcut("security", "Security", Icons.Default.Security),
        ToolShortcut("history", "Audit Log", Icons.Default.History),
        ToolShortcut("settings", "Settings", Icons.Default.Settings),
        ToolShortcut("about", "About", Icons.Default.School),
    )

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(tools) { tool ->
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigate(tool.route) },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(tool.icon, contentDescription = tool.label, tint = accent, modifier = Modifier.size(20.dp))
                    Text(tool.label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
