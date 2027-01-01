package com.titan.assistant.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.titan.assistant.ui.theme.LocalTitanAccent
import com.titan.assistant.ui.theme.TitanColors
import com.titan.assistant.viewmodel.TitanViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TaskHistoryScreen(vm: TitanViewModel) {
    val history by vm.taskHistory.collectAsState()
    val accent = LocalTitanAccent.current
    var expandedId by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear Task History?") },
            text = { Text("This permanently removes all saved automation task records.") },
            confirmButton = {
                TextButton(onClick = { vm.clearTaskHistory(); confirmClear = false }) {
                    Text("Clear All", color = TitanColors.DangerRose)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            },
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Task History (${history.size})", style = MaterialTheme.typography.headlineMedium, color = accent)
            if (history.isNotEmpty()) {
                OutlinedButton(onClick = { confirmClear = true }) { Text("Clear All") }
            }
        }
        if (history.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("No automation tasks recorded yet.", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Run a task from Live Automation or Pilot & Teach to see duration, status, and step logs here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TitanColors.TextSecondary,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(history, key = { it.id }) { item ->
                    val statusColor = when (item.status) {
                        "DONE" -> TitanColors.EmeraldOk
                        "CANCELLED" -> TitanColors.AmberWarn
                        else -> TitanColors.DangerRose
                    }
                    val expanded = expandedId == item.id
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedId = if (expanded) null else item.id },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(item.status, style = MaterialTheme.typography.labelMedium, color = statusColor)
                            Text(
                                "${fmt.format(Date(item.startedAtMs))} · ${"%.1f".format(item.durationMs / 1000.0)}s",
                                style = MaterialTheme.typography.labelMedium,
                                color = TitanColors.TextSecondary,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(item.goal, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${item.mode} · ${item.stepsCount} step(s)${if (item.appName.isNotBlank()) " · ${item.appName}" else ""}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TitanColors.TextSecondary,
                        )
                        if (item.summary.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(item.summary, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (item.failureReason.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text("Reason: ${item.failureReason}", style = MaterialTheme.typography.labelMedium, color = TitanColors.DangerRose)
                        }
                        if (expanded && item.stepsLog.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text("Steps:", style = MaterialTheme.typography.labelMedium, color = accent)
                            Text(item.stepsLog, style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = { vm.deleteTaskHistoryItem(item.id) }) { Text("Delete") }
                        }
                    }
                }
            }
        }
    }
}
