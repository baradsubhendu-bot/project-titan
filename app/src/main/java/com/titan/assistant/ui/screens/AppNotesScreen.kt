package com.titan.assistant.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.titan.assistant.ui.theme.LocalTitanAccent
import com.titan.assistant.ui.theme.TitanColors
import com.titan.assistant.viewmodel.TitanViewModel

/**
 * Per-App Notes editor inspired by Freefall's `app_notes.py` (MIT).
 * Notes apply ONLY while that specific app is in the foreground and NEVER override safety prompts.
 */
@Composable
fun AppNotesScreen(vm: TitanViewModel) {
    val notesMap by vm.appNotes.collectAsState()
    val accent = LocalTitanAccent.current
    var appName by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text("Per-App Pilot Notes", style = MaterialTheme.typography.headlineMedium, color = accent)
            Text(
                "Give Titan custom rules for one app only (e.g., \"WhatsApp\": \"Never send voice notes\"). Up to 10 apps, 5 notes each. Safety confirmations stay always ON.",
                style = MaterialTheme.typography.bodyMedium,
                color = TitanColors.TextSecondary,
            )
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = appName,
                    onValueChange = { appName = it },
                    label = { Text("App name or package") },
                    placeholder = { Text("e.g., Gmail, WhatsApp, YouTube") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Instruction for this app") },
                    placeholder = { Text("e.g., Sign emails with 'Best, Subhendu'") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            vm.addAppNote(appName, noteText)
                            noteText = ""
                        },
                        enabled = appName.isNotBlank() && noteText.isNotBlank(),
                    ) { Text("Save Note") }
                    if (notesMap.isNotEmpty()) {
                        OutlinedButton(onClick = { vm.clearAppNotes() }) { Text("Clear All") }
                    }
                }
            }
        }
        if (notesMap.isEmpty()) {
            item {
                Text("No per-app notes yet.", color = TitanColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            items(notesMap.entries.toList(), key = { it.key }) { (app, list) ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(app, style = MaterialTheme.typography.titleMedium, color = accent)
                    Spacer(Modifier.height(4.dp))
                    list.forEachIndexed { idx, n ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("• $n", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { vm.removeAppNote(app, idx) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete note", tint = TitanColors.TextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}
