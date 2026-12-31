package com.titan.core.pilot

/**
 * Process-wide bridge connecting the always-on Floating Companion Orb (inside
 * `PilotAccessibilityService`) to the app's voice/type overlay, mode state, and main HUD.
 * Works even when `MainActivity` is closed or in the background.
 */
object PilotCommandBridge {
    interface Listener {
        fun onQuickVoice()
        fun onQuickType()
        fun onOpenApp()
        fun onCycleMode(): PilotMode
        fun onEmergencyStop()
        fun currentMode(): PilotMode
    }

    @Volatile
    var listener: Listener? = null

    fun triggerQuickVoice() { listener?.onQuickVoice() }
    fun triggerQuickType() { listener?.onQuickType() }
    fun triggerOpenApp() { listener?.onOpenApp() }
    fun triggerCycleMode(): PilotMode = listener?.onCycleMode() ?: PilotMode.DRIVE
    fun triggerEmergencyStop() { listener?.onEmergencyStop() }
    fun getCurrentMode(): PilotMode = listener?.currentMode() ?: PilotMode.DRIVE
}
