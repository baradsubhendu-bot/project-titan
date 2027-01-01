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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.titan.assistant.ui.components.GlassCard
import com.titan.assistant.ui.theme.LocalTitanAccent
import com.titan.assistant.ui.theme.TitanColors
import com.titan.assistant.viewmodel.TitanViewModel
import com.titan.core.pilot.PilotMode
import com.titan.core.pilot.PilotRunStatus

@Composable
fun LiveAutomationScreen(vm: TitanViewModel) {
    val state by vm.pilotRunState.collectAsState()
    val connected by vm.pilotConnected.collectAsState()
    val prefs by vm.preferences.collectAsState()
    val accent = LocalTitanAccent.current
    var newGoal by remember { mutableStateOf("") }

    val progress = if (state.totalSteps > 0) {
        (state.completedSteps.size.toFloat() / state.totalSteps.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val statusColor = when (state.status) {
        PilotRunStatus.RUNNING -> accent
        PilotRunStatus.PAUSED -> TitanColors.AmberWarn
        PilotRunStatus.DONE -> TitanColors.EmeraldOk
        PilotRunStatus.FAILED, PilotRunStatus.CANCELLED -> TitanColors.DangerRose
        PilotRunStatus.IDLE -> TitanColors.TextSecondary
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text("Live Automation", style = MaterialTheme.typography.headlineMedium, color = accent)
            Text(
                if (connected) "Accessibility connected · Mode: ${PilotMode.fromStored(prefs.pilotMode).displayName}"
                else "Accessibility OFF — enable in Permission Setup for live control.",
                style = MaterialTheme.typography.labelMedium,
                color = if (connected) TitanColors.EmeraldOk else TitanColors.AmberWarn,
            )
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(state.status.name, style = MaterialTheme.typography.titleMedium, color = statusColor)
                    if (state.durationMs > 0L) {
                        Text("${state.durationMs / 1000.0}s", style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    state.goal.ifBlank { "No active automation task." },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "App: ${state.currentApp.ifBlank { "—" }} · Action: ${state.currentAction.ifBlank { "Idle" }}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TitanColors.TextSecondary,
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = statusColor,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Completed: ${state.completedSteps.size} · Pending: ${state.pendingSteps.size} · Failed: ${state.failedSteps.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TitanColors.TextSecondary,
                )
                Spacer(Modifier.height(6.dp))
                Text(state.explanation, style = MaterialTheme.typography.bodyMedium, color = TitanColors.TextPrimary)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    when (state.status) {
                        PilotRunStatus.RUNNING -> {
                            OutlinedButton(onClick = { vm.pausePilot() }, modifier = Modifier.weight(1f)) { Text("Pause") }
                        }
                        PilotRunStatus.PAUSED -> {
                            Button(onClick = { vm.resumePilot() }, modifier = Modifier.weight(1f)) { Text("Resume") }
                        }
                        else -> {
                            OutlinedButton(
                                onClick = { vm.restartLastPilot() },
                                enabled = state.goal.isNotBlank() && connected,
                                modifier = Modifier.weight(1f),
                            ) { Text("Restart") }
                        }
                    }
                    Button(
                        onClick = { vm.triggerEmergencyStop() },
                        colors = ButtonDefaults.buttonColors(containerColor = TitanColors.DangerRose),
                        modifier = Modifier.weight(1f),
                    ) { Text("Stop") }
                }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Start New Multi-Step Task", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = newGoal,
                    onValueChange = { newGoal = it },
                    label = { Text("e.g., Open Chrome and search weather") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            vm.runPilotGoal(newGoal)
                            newGoal = ""
                        },
                        enabled = newGoal.isNotBlank() && (connected || PilotMode.fromStored(prefs.pilotMode) == PilotMode.DRY_RUN),
                    ) { Text("Start Task") }
                    OutlinedButton(onClick = { vm.runDemoPilot() }) { Text("Demo Dry-Run") }
                }
            }
        }

        if (state.pendingSteps.isNotEmpty()) {
            item { Text("Pending Steps (${state.pendingSteps.size})", style = MaterialTheme.typography.titleMedium, color = TitanColors.AmberWarn) }
            items(state.pendingSteps) { step ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("○ $step", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        if (state.completedSteps.isNotEmpty()) {
            item { Text("Completed Steps (${state.completedSteps.size})", style = MaterialTheme.typography.titleMedium, color = TitanColors.EmeraldOk) }
            items(state.completedSteps) { step ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("✓ $step", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        if (state.failedSteps.isNotEmpty()) {
            item { Text("Failed / Rejected Steps (${state.failedSteps.size})", style = MaterialTheme.typography.titleMedium, color = TitanColors.DangerRose) }
            items(state.failedSteps) { step ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("✗ $step", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
