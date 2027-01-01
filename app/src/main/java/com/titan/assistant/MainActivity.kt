package com.titan.assistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.titan.assistant.ui.components.EmergencyStopFab
import com.titan.assistant.ui.screens.AboutScreen
import com.titan.assistant.ui.screens.ActivityHistoryScreen
import com.titan.assistant.ui.screens.AppNotesScreen
import com.titan.assistant.ui.screens.ChatScreen
import com.titan.assistant.ui.screens.HudHomeScreen
import com.titan.assistant.ui.screens.IntegrationsScreen
import com.titan.assistant.ui.screens.LiveAutomationScreen
import com.titan.assistant.ui.screens.MemoryScreen
import com.titan.assistant.ui.screens.ModelManagerScreen
import com.titan.assistant.ui.screens.OnboardingScreen
import com.titan.assistant.ui.screens.PcConnectionScreen
import com.titan.assistant.ui.screens.PermissionSetupScreen
import com.titan.assistant.ui.screens.PilotScreen
import com.titan.assistant.ui.screens.PlannerScreen
import com.titan.assistant.ui.screens.RemindersScreen
import com.titan.assistant.ui.screens.ResearchScreen
import com.titan.assistant.ui.screens.RoutinesScreen
import com.titan.assistant.ui.screens.ScreenUnderstandingScreen
import com.titan.assistant.ui.screens.SecurityCenterScreen
import com.titan.assistant.ui.screens.SettingsScreen
import com.titan.assistant.ui.screens.SplashScreen
import com.titan.assistant.ui.screens.TaskHistoryScreen
import com.titan.assistant.ui.screens.TasksScreen
import com.titan.assistant.ui.screens.VisionScreen
import com.titan.assistant.ui.screens.VoiceScreen
import com.titan.assistant.ui.theme.ProjectTitanTheme
import com.titan.assistant.viewmodel.TitanViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: TitanViewModel = hiltViewModel()
            val prefs by vm.preferences.collectAsState()
            ProjectTitanTheme(darkTheme = prefs.darkTheme, accentHex = prefs.accentHex) {
                TitanAppRoot(vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TitanAppRoot(vm: TitanViewModel) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: "splash"
    val prefs by vm.preferences.collectAsState()
    val stopped by vm.emergencyStopped.collectAsState()
    val banner by vm.statusBanner.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(banner) {
        banner?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearBanner()
        }
    }

    val showChrome = route !in setOf("splash", "onboarding", "dashboard")
    val topBarTitle = when (route) {
        "permissions" -> "Permission Setup"
        "live_automation" -> "Live Automation"
        "screen_understanding" -> "Screen Understanding"
        "task_history" -> "Task History"
        "about" -> "About Project Titan"
        "chat" -> "AI Chat"
        "voice" -> "Voice + Live"
        "pilot" -> "Pilot & Teach"
        "vision" -> "Vision AI"
        "appnotes" -> "Per-App Notes"
        "planner" -> "Planner"
        "tasks" -> "Tasks"
        "reminders" -> "Reminders"
        "routines" -> "Routines"
        "memory" -> "Memory Manager"
        "research" -> "Research"
        "models" -> "Offline Models"
        "integrations" -> "AI Providers & Keys"
        "pc" -> "PC Companion"
        "history" -> "Audit Ledger"
        "security" -> "Privacy & Security"
        "settings" -> "Settings"
        else -> "PROJECT TITAN"
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (showChrome) {
                TopAppBar(
                    title = { Text(topBarTitle) },
                    navigationIcon = {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            if (showChrome) {
                EmergencyStopFab(stopped = stopped, onStop = { vm.triggerEmergencyStop() })
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "splash",
            modifier = if (route == "dashboard") Modifier else Modifier.padding(innerPadding),
        ) {
            composable("splash") {
                SplashScreen(onboardingDone = prefs.onboardingCompleted) { done ->
                    navController.navigate(if (done) "dashboard" else "onboarding") {
                        popUpTo("splash") { inclusive = true }
                    }
                }
            }
            composable("onboarding") {
                OnboardingScreen(vm) {
                    navController.navigate("permissions") {
                        popUpTo("onboarding") { inclusive = true }
                    }
                }
            }
            composable("dashboard") { HudHomeScreen(vm) { navController.navigate(it) } }
            composable("permissions") { PermissionSetupScreen(vm) }
            composable("live_automation") { LiveAutomationScreen(vm) }
            composable("screen_understanding") { ScreenUnderstandingScreen(vm) }
            composable("task_history") { TaskHistoryScreen(vm) }
            composable("about") { AboutScreen(vm) }
            composable("appnotes") { AppNotesScreen(vm) }
            composable("chat") { ChatScreen(vm) { navController.navigate(it) } }
            composable("voice") { VoiceScreen(vm) }
            composable("pilot") { PilotScreen(vm) }
            composable("vision") { VisionScreen(vm) }
            composable("memory") { MemoryScreen(vm) }
            composable("planner") { PlannerScreen(vm) }
            composable("tasks") { TasksScreen(vm) }
            composable("reminders") { RemindersScreen(vm) }
            composable("routines") { RoutinesScreen(vm) }
            composable("research") { ResearchScreen(vm) }
            composable("models") { ModelManagerScreen() }
            composable("integrations") { IntegrationsScreen(vm) }
            composable("pc") { PcConnectionScreen(vm) }
            composable("history") { ActivityHistoryScreen(vm) }
            composable("security") { SecurityCenterScreen(vm) { navController.navigate(it) } }
            composable("settings") { SettingsScreen(vm) { navController.navigate(it) } }
        }
    }
}
