package com.titan.assistant.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.titan.assistant.BuildConfig
import com.titan.assistant.ui.components.GlassCard
import com.titan.assistant.ui.components.TitanOrb
import com.titan.assistant.ui.theme.LocalTitanAccent
import com.titan.assistant.ui.theme.TitanColors
import com.titan.assistant.viewmodel.TitanViewModel

@Composable
fun AboutScreen(vm: TitanViewModel) {
    val accent = LocalTitanAccent.current
    val repoUrl = "https://github.com/baradsubhendu-bot/project-titan"

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TitanOrb(size = 110.dp, particleCount = 14)
                Spacer(Modifier.height(10.dp))
                Text("PROJECT TITAN", style = MaterialTheme.typography.headlineLarge, color = accent)
                Text(
                    "Version ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelMedium,
                    color = TitanColors.TextSecondary,
                )
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Open Source & Free", style = MaterialTheme.typography.titleMedium, color = accent)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Project Titan is free and open source under the MIT License (permissive and Apache-2.0 compatible). No subscriptions, no ads, no locked features.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TitanColors.TextSecondary,
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = { vm.openBrowser(repoUrl) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Open GitHub Repository")
                }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Privacy Policy Summary", style = MaterialTheme.typography.titleMedium, color = accent)
                Spacer(Modifier.height(4.dp))
                Text(
                    "• Local-first storage: chats, memory, tasks, and logs stay in Room SQLite on your phone.\n" +
                        "• API keys are encrypted in Android Keystore (AES-256-GCM) and never committed or exported.\n" +
                        "• Screen capture and microphone only activate after explicit user action with visible indicators.\n" +
                        "• Banking, UPI, wallet, and password screens are blocked from automation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TitanColors.TextSecondary,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { vm.openBrowser("$repoUrl/blob/main/output/docs/PRIVACY.md") },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Read Full Privacy Policy") }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Third-Party Credits & Libraries", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "• Design inspiration: OpenUltron (Apache-2.0), ITACHI (MIT), Freefall (MIT)\n" +
                        "• Android Jetpack Compose, Material 3, Navigation, Room, DataStore, WorkManager, Hilt, CameraX (Apache-2.0)\n" +
                        "• OkHttp & Kotlin Coroutines (Apache-2.0)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TitanColors.TextSecondary,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { vm.openBrowser("$repoUrl/blob/main/NOTICE.md") },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("View Third-Party Notices") }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Known Device Limitations", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "• Android prevents accessibility automation on protected/DRM screens, banking apps, and password inputs.\n" +
                        "• On Android 10 (API 29), screen capture uses user-authorized MediaProjection instead of Android 11 Accessibility takeScreenshot.\n" +
                        "• External AI API providers may apply their own rate limits or billing terms.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TitanColors.TextSecondary,
                )
            }
        }
    }
}
