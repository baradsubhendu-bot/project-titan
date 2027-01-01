package com.titan.assistant.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.titan.assistant.ui.components.GlassCard
import com.titan.assistant.ui.theme.LocalTitanAccent
import com.titan.assistant.ui.theme.TitanColors
import com.titan.assistant.viewmodel.TitanViewModel
import com.titan.core.vision.ScreenCaptureService

@Composable
fun PermissionSetupScreen(vm: TitanViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val accent = LocalTitanAccent.current
    val pilotConnected by vm.pilotConnected.collectAsState()
    val captureState by vm.screenCaptureState.collectAsState()
    val prefs by vm.preferences.collectAsState()

    var refreshTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refreshTick++ }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refreshTick++ }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refreshTick++ }
    val projectionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK && res.data != null) {
            ScreenCaptureService.startService(context, res.resultCode, res.data!!)
        }
        refreshTick++
    }

    val micGranted = remember(refreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    val cameraGranted = remember(refreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
    val notifGranted = remember(refreshTick) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    val notifListenerGranted = remember(refreshTick) {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
        flat.contains(context.packageName)
    }
    val screenCaptureGranted = captureState.isActive
    val floatingReady = pilotConnected && prefs.floatingOrbEnabled

    val totalCount = 6
    val grantedCount = listOf(pilotConnected, screenCaptureGranted, micGranted, cameraGranted, notifGranted, floatingReady).count { it }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text("Permission Setup", style = MaterialTheme.typography.headlineMedium, color = accent)
            Text(
                "Grant only what you need. Nothing is enabled automatically or hidden.",
                style = MaterialTheme.typography.bodyMedium,
                color = TitanColors.TextSecondary,
            )
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { grantedCount.toFloat() / totalCount.toFloat() },
                modifier = Modifier.fillMaxWidth(),
                color = accent,
            )
            Spacer(Modifier.height(4.dp))
            Text("$grantedCount of $totalCount permissions ready", style = MaterialTheme.typography.labelMedium, color = TitanColors.TextSecondary)
        }

        item {
            PermissionRowCard(
                title = "Accessibility Service (Phone Control)",
                reason = "Lets Titan read exposed UI elements, tap permitted buttons, scroll, and type text on your behalf.",
                granted = pilotConnected,
                actionLabel = if (pilotConnected) "Manage" else "Open Settings",
                onAction = { vm.openAccessibilitySettings() },
            )
        }

        item {
            PermissionRowCard(
                title = "Screen Capture (MediaProjection)",
                reason = "Authorizes on-demand screenshots for Screen Understanding & Vision AI. Shows a persistent notification and never records secretly.",
                granted = screenCaptureGranted,
                actionLabel = if (screenCaptureGranted) "Stop Capture" else "Grant Capture",
                onAction = {
                    if (screenCaptureGranted) {
                        vm.stopScreenCapture()
                    } else {
                        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                        projectionLauncher.launch(mpm.createScreenCaptureIntent())
                    }
                },
            )
        }

        item {
            PermissionRowCard(
                title = "Microphone (Voice Commands)",
                reason = "Used only when you tap Listen or start Gemini Live. Shows a live listening indicator.",
                granted = micGranted,
                actionLabel = if (micGranted) "Granted" else "Allow Mic",
                onAction = {
                    if (micGranted) vm.openAppSettings() else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
            )
        }

        item {
            PermissionRowCard(
                title = "Notifications & Listener",
                reason = "Required for reminders, persistent screen-capture indicator, and optional notification summaries (OTP & banking apps stay blocked).",
                granted = notifGranted && notifListenerGranted,
                actionLabel = if (!notifGranted) "Allow Alerts" else "Notification Access",
                onAction = {
                    if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        vm.openNotificationAccessSettings()
                    }
                },
            )
        }

        item {
            PermissionRowCard(
                title = "Camera (Vision AI)",
                reason = "Optional. Opens only when you tap Capture Photo for OCR, translation, or explaining objects.",
                granted = cameraGranted,
                actionLabel = if (cameraGranted) "Granted" else "Allow Camera",
                onAction = {
                    if (cameraGranted) vm.openAppSettings() else cameraLauncher.launch(Manifest.permission.CAMERA)
                },
            )
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Floating Assistant Orb", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Uses Android Accessibility Overlay (no extra Display Over Other Apps permission needed on Android 10+ once Pilot is ON).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TitanColors.TextSecondary,
                        )
                    }
                    Switch(
                        checked = prefs.floatingOrbEnabled,
                        onCheckedChange = { vm.setFloatingOrbEnabled(it) },
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    if (floatingReady) "Status: Ready over apps"
                    else if (!pilotConnected) "Status: Enable Accessibility Service first"
                    else "Status: Hidden by toggle",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (floatingReady) TitanColors.EmeraldOk else TitanColors.AmberWarn,
                )
            }
        }
    }
}

@Composable
private fun PermissionRowCard(
    title: String,
    reason: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = if (granted) TitanColors.EmeraldOk else TitanColors.AmberWarn,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (granted) "Granted / Active" else "Needs attention",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (granted) TitanColors.EmeraldOk else TitanColors.AmberWarn,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(reason, style = MaterialTheme.typography.bodyMedium, color = TitanColors.TextSecondary)
        Spacer(Modifier.height(8.dp))
        if (granted) {
            OutlinedButton(onClick = onAction) { Text(actionLabel) }
        } else {
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}
