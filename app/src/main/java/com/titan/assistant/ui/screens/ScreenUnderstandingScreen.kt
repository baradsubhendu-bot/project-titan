package com.titan.assistant.ui.screens

import android.app.Activity
import android.content.Context
import android.graphics.BitmapFactory
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.titan.assistant.ui.components.GlassCard
import com.titan.assistant.ui.theme.LocalTitanAccent
import com.titan.assistant.ui.theme.TitanColors
import com.titan.assistant.viewmodel.TitanViewModel
import com.titan.core.vision.ScreenCaptureService

@Composable
fun ScreenUnderstandingScreen(vm: TitanViewModel) {
    val context = LocalContext.current
    val accent = LocalTitanAccent.current
    val cap by vm.screenCaptureState.collectAsState()
    val analysis by vm.screenAnalysis.collectAsState()
    val busy by vm.screenAnalysisBusy.collectAsState()
    val elements by vm.detectedElements.collectAsState()
    val appName by vm.detectedApp.collectAsState()
    val uiText by vm.detectedScreenText.collectAsState()
    val pilotConnected by vm.pilotConnected.collectAsState()
    var question by remember { mutableStateOf("") }

    val projectionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK && res.data != null) {
            ScreenCaptureService.startService(context, res.resultCode, res.data!!)
        }
    }

    LaunchedEffect(Unit) {
        vm.refreshDetectedElements()
    }

    val previewBitmap = remember(cap.lastJpegBytes) {
        cap.lastJpegBytes?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text("Screen Understanding", style = MaterialTheme.typography.headlineMedium, color = accent)
            Text(
                "Combines user-authorized MediaProjection frames + Accessibility UI structure. Captures are never hidden and clear on stop.",
                style = MaterialTheme.typography.bodyMedium,
                color = TitanColors.TextSecondary,
            )
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (cap.isActive) "Capture Status: AUTHORIZED & READY" else "Capture Status: OFF",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (cap.isActive) TitanColors.EmeraldOk else TitanColors.AmberWarn,
                )
                Text(cap.statusMessage, style = MaterialTheme.typography.bodyMedium, color = TitanColors.TextSecondary)
                if (cap.totalCaptures > 0 || cap.skippedDuplicates > 0 || cap.throttledCount > 0) {
                    Text(
                        "Captures: ${cap.totalCaptures} · Last: ${cap.lastWidth}×${cap.lastHeight} (${cap.lastSizeKb} KB) · Skipped dupes: ${cap.skippedDuplicates} · Throttled: ${cap.throttledCount}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TitanColors.TextSecondary,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!cap.isActive) {
                        Button(onClick = {
                            val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                            projectionLauncher.launch(mpm.createScreenCaptureIntent())
                        }) { Text("Authorize Capture") }
                    } else {
                        Button(onClick = { vm.captureScreenFrame() }) { Text("Capture Frame") }
                        OutlinedButton(onClick = { vm.stopScreenCapture() }) { Text("Stop") }
                    }
                    if (cap.lastJpegBytes != null) {
                        OutlinedButton(onClick = { vm.clearScreenCapture() }) { Text("Clear") }
                    }
                }
            }
        }

        if (previewBitmap != null) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Authorized Screen Preview", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "Captured screen preview",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Fit,
                    )
                }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    label = { Text("Ask about this screen (optional)") },
                    placeholder = { Text("e.g., What buttons are here? Summarize this page.") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { vm.analyzeCurrentScreen(question) },
                        enabled = !busy && (cap.isActive || cap.lastJpegBytes != null || pilotConnected),
                    ) { Text(if (busy) "Analyzing…" else "Analyze Again") }
                    OutlinedButton(onClick = { vm.refreshDetectedElements() }) { Text("Refresh UI Tree") }
                }
            }
        }

        if (analysis.isNotBlank()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Screen Explanation", style = MaterialTheme.typography.titleMedium, color = accent)
                    Spacer(Modifier.height(4.dp))
                    Text(analysis, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        item {
            Text(
                "Detected UI Elements (${elements.size})${if (appName.isNotBlank()) " · $appName" else ""}",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        if (elements.isEmpty()) {
            item {
                Text(
                    if (pilotConnected) "Tap Refresh UI Tree to read exposed controls from the active app."
                    else "Enable Accessibility Service in Permission Setup to detect buttons & text.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TitanColors.TextSecondary,
                )
            }
        } else {
            items(elements.take(30), key = { "${it.index}_${it.resourceId}" }) { node ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    val flags = buildList {
                        if (node.clickable) add("clickable")
                        if (node.editable) add("editable")
                        if (node.isPassword) add("password-redacted")
                    }.joinToString(" · ")
                    Text("#${node.index} ${node.label.ifBlank { node.resourceId.ifBlank { node.className } }}", style = MaterialTheme.typography.bodyMedium)
                    Text("${node.className}${if (flags.isNotBlank()) " · $flags" else ""}", style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
                }
            }
        }

        if (uiText.isNotBlank()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Detected Text (Redacted)", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(uiText.take(1500), style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
                }
            }
        }
    }
}
