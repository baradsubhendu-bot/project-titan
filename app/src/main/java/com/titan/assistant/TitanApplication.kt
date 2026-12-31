package com.titan.assistant

import android.app.Application
import android.content.Intent
import com.titan.core.database.PreferencesRepository
import com.titan.core.pilot.PilotAccessibilityService
import com.titan.core.pilot.PilotCommandBridge
import com.titan.core.pilot.PilotMode
import com.titan.core.security.GuardEngine
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

@HiltAndroidApp
class TitanApplication : Application() {
    @Inject lateinit var prefsRepo: PreferencesRepository
    @Inject lateinit var guard: GuardEngine

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        PilotCommandBridge.listener = object : PilotCommandBridge.Listener {
            override fun onQuickVoice() {
                startActivity(QuickCommandActivity.launchIntent(this@TitanApplication, startVoice = true))
            }

            override fun onQuickType() {
                startActivity(QuickCommandActivity.launchIntent(this@TitanApplication, startVoice = false))
            }

            override fun onOpenApp() {
                startActivity(
                    Intent(this@TitanApplication, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                )
            }

            override fun onCycleMode(): PilotMode {
                val cur = runBlocking { PilotMode.fromStored(prefsRepo.preferences.first().pilotMode) }
                val next = when (cur) {
                    PilotMode.DRIVE -> PilotMode.GUIDE
                    PilotMode.GUIDE -> PilotMode.DRY_RUN
                    PilotMode.DRY_RUN -> PilotMode.DRIVE
                }
                appScope.launch { prefsRepo.setPilotMode(next.name) }
                return next
            }

            override fun onEmergencyStop() {
                guard.emergencyStop("Stopped via Floating Companion Orb")
                PilotAccessibilityService.instance?.halt("Stopped via Floating Orb.")
            }

            override fun currentMode(): PilotMode =
                runBlocking { PilotMode.fromStored(prefsRepo.preferences.first().pilotMode) }
        }
    }
}
