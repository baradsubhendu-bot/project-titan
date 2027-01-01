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
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import com.titan.assistant.ui.theme.TitanColors
import com.titan.assistant.viewmodel.TitanViewModel

@Composable
fun MemoryScreen(vm: TitanViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val facts by vm.memories.collectAsState()
    var query by remember { mutableStateOf("") }
    var newFact by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }

    if (confirmClear) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear All Memories?") },
            text = { Text("This deletes every saved local memory fact permanently.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { vm.clearAllMemories(); confirmClear = false }) {
                    Text("Clear All", color = TitanColors.DangerRose)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            },
        )
    }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Memory Manager", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow)
        Text("Stored locally. Passwords, OTPs & payment info are automatically blocked.", color = TitanColors.TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = newFact, onValueChange = { newFact = it }, label = { Text("Add a fact") }, modifier = Modifier.weight(1f), singleLine = true)
            Button(onClick = { vm.sendUserMessage("remember that $newFact"); newFact = "" }) { Text("Save") }
        }
        OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Search memories") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val filtered = facts.filter { query.isBlank() || it.value.contains(query, ignoreCase = true) || it.keyNorm.contains(query, ignoreCase = true) }
            items(filtered, key = { it.id }) { fact ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(fact.value, style = MaterialTheme.typography.bodyMedium)
                            Text("${fact.certainty} · ${fact.origin}", style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
                        }
                        OutlinedButton(onClick = { vm.forgetMemory(fact.id) }) { Text("Del") }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { vm.exportUserDataJson(context) }, modifier = Modifier.weight(1f)) { Text("Export Data (JSON)") }
            OutlinedButton(onClick = { confirmClear = true }, modifier = Modifier.weight(1f)) { Text("Clear All") }
        }
    }
}

@Composable
fun PlannerScreen(vm: TitanViewModel) {
    val tasks by vm.tasks.collectAsState()
    val plan = remember(tasks) { vm.buildSchedulePlan() }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Intelligent Planner", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow)
            Text("Deterministic schedule: ${plan.blocks.size} block(s), ${plan.totalOpenMinutes.toInt()} buffered min.", color = TitanColors.TextSecondary)
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Needs Attention Today (${plan.needsToday.size})", style = MaterialTheme.typography.titleMedium, color = TitanColors.AmberWarn)
                if (plan.needsToday.isEmpty()) Text("No urgent deadline slips detected.")
                else plan.needsToday.forEach { Text("• ${it.task.title} (slack: ${it.slackMinutes?.toInt() ?: 0}m)") }
            }
        }
        items(plan.blocks, key = { it.taskId }) { block ->
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(block.title, style = MaterialTheme.typography.titleMedium)
                Text("Buffered block: ${((block.endMs - block.startMs) / 60_000L)} min", color = TitanColors.TextSecondary)
            }
        }
    }
}

@Composable
fun TasksScreen(vm: TitanViewModel) {
    val tasks by vm.tasks.collectAsState()
    var title by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Tasks", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow)
        Text("Supports English/Hindi/Hinglish dates: 'Study math tomorrow 5 pm', 'Call Mom kal 7 baje'", style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("New task") }, modifier = Modifier.weight(1f), singleLine = true)
            Button(onClick = { vm.addTask(title); title = "" }) { Text("Add") }
        }
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tasks, key = { it.id }) { task ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Checkbox(checked = task.status == "DONE", onCheckedChange = { vm.toggleTaskDone(task) })
                        Column(modifier = Modifier.weight(1f)) {
                            Text(task.title, style = MaterialTheme.typography.bodyMedium)
                            Text("${task.category} · P${task.priority} · ${task.estimateMinutes}m", style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
                        }
                        OutlinedButton(onClick = { vm.deleteTask(task.id) }) { Text("Del") }
                    }
                }
            }
        }
    }
}

@Composable
fun RemindersScreen(vm: TitanViewModel) {
    var title by remember { mutableStateOf("") }
    var mins by remember { mutableStateOf("10") }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Reminders", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow)
        Text("Posts real Android notifications via WorkManager + NotificationChannel.", color = TitanColors.TextSecondary)
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Reminder message") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = mins, onValueChange = { mins = it }, label = { Text("Minutes from now") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            vm.scheduleTestReminder(title.ifBlank { "Titan reminder" }, mins.toLongOrNull() ?: 10L)
            title = ""
        }) { Text("Schedule & Send Test Notification") }
    }
}

@Composable
fun RoutinesScreen(vm: TitanViewModel) {
    val routines by vm.routines.collectAsState()
    var name by remember { mutableStateOf("") }
    var trigger by remember { mutableStateOf("") }
    var steps by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Routines", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow)
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Routine name (e.g. Study time)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = trigger, onValueChange = { trigger = it }, label = { Text("Voice trigger phrase") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = steps, onValueChange = { steps = it }, label = { Text("Steps (e.g. volume 30, torch off, open youtube)") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = { vm.addRoutine(name, trigger, steps); name = ""; trigger = ""; steps = "" }) { Text("Save Routine") }
        Spacer(Modifier.height(4.dp))
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(routines, key = { it.id }) { r ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(r.name, style = MaterialTheme.typography.titleMedium)
                            Text("Trigger: \"${r.triggerPhrase}\" → ${r.stepsJson}", style = MaterialTheme.typography.bodyMedium, color = TitanColors.TextSecondary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(onClick = { vm.runRoutine(r) }) { Text("Run") }
                            OutlinedButton(onClick = { vm.deleteRoutine(r.id) }) { Text("Del") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ResearchScreen(vm: TitanViewModel) {
    val report by vm.latestResearch.collectAsState()
    val saved by vm.savedResearch.collectAsState()
    var query by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Multi-Source Research", style = MaterialTheme.typography.headlineMedium, color = TitanColors.CyanGlow)
        Text("Queries Wikipedia + arXiv + Hacker News + Google News in parallel. Tap any link to open.", style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Topic to research") }, modifier = Modifier.weight(1f), singleLine = true)
            Button(onClick = { vm.runResearch(query) }) { Text("Search") }
        }
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            report?.let { r ->
                item { GlassCard(modifier = Modifier.fillMaxWidth()) { Text(r.summary, style = MaterialTheme.typography.titleMedium) } }
                items(r.sources) { s ->
                    GlassCard(modifier = Modifier.fillMaxWidth().clickable { vm.openBrowser(s.url) }) {
                        Text("${s.provider} · ${s.title}", style = MaterialTheme.typography.titleMedium, color = TitanColors.CyanGlow)
                        if (s.snippet.isNotBlank()) Text(s.snippet, style = MaterialTheme.typography.bodyMedium)
                        Text(s.url, style = MaterialTheme.typography.labelMedium, color = TitanColors.IndigoAccent)
                    }
                }
            }
            if (saved.isNotEmpty()) {
                item { Text("Saved Research (${saved.size})", style = MaterialTheme.typography.titleMedium) }
                items(saved, key = { it.id }) { item ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(item.query, style = MaterialTheme.typography.bodyMedium)
                        Text(item.summary, style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
                    }
                }
            }
        }
    }
}
