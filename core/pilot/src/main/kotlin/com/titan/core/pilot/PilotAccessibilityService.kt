package com.titan.core.pilot

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UiNodeSummary(
    val index: Int,
    val label: String,
    val resourceId: String,
    val className: String,
    val clickable: Boolean,
    val editable: Boolean,
    val isPassword: Boolean,
)

/**
 * Optional user-enabled Android Accessibility Service for TITAN PILOT.
 * Never runs hiddenly, blocks banking/wallet/password apps, skips password fields,
 * and stops immediately when emergency STOP is engaged.
 */
class PilotAccessibilityService : AccessibilityService() {
    private val _isRecordingRoutine = MutableStateFlow(false)
    val isRecordingRoutine: StateFlow<Boolean> = _isRecordingRoutine.asStateFlow()

    private val recordedSteps = mutableListOf<TaughtAct>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _connected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val ev = event ?: return
        val pkg = ev.packageName?.toString().orEmpty()
        if (pkg == packageName || PilotRules.isBlockedApp(pkg)) return
        if (!_isRecordingRoutine.value) return

        val label = ev.text.joinToString(" ").ifBlank { ev.contentDescription?.toString().orEmpty() }
        val src = ev.source
        val code = src?.viewIdResourceName.orEmpty()
        val isPassword = src?.isPassword == true || ev.isPassword
        if (isPassword) return

        when (ev.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                LessonsMatcher.recordStep(recordedSteps, TaughtAct("click", pkg, label, code))
            }
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> {
                val txt = ev.text.joinToString(" ")
                LessonsMatcher.recordStep(recordedSteps, TaughtAct("type", pkg, label, code, txt))
            }
            else -> Unit
        }
    }

    override fun onInterrupt() {
        _isRecordingRoutine.value = false
    }

    override fun onDestroy() {
        _connected.value = false
        instance = null
        super.onDestroy()
    }

    fun startRecordingRoutine() {
        recordedSteps.clear()
        _isRecordingRoutine.value = true
    }

    fun stopRecordingRoutine(): List<TaughtAct> {
        _isRecordingRoutine.value = false
        return recordedSteps.toList()
    }

    fun snapshotVisibleControls(maxItems: Int = 80): List<UiNodeSummary> {
        val root = rootInActiveWindow ?: return emptyList()
        val pkg = root.packageName?.toString().orEmpty()
        if (PilotRules.isBlockedApp(pkg)) return emptyList()

        val results = mutableListOf<UiNodeSummary>()
        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null || results.size >= maxItems) return
            if (node.isVisibleToUser && !node.isPassword) {
                val text = node.text?.toString()?.take(80)
                    ?: node.contentDescription?.toString()?.take(80)
                    ?: ""
                val interactive = node.isClickable || node.isEditable
                if (interactive || text.isNotBlank()) {
                    results.add(
                        UiNodeSummary(
                            index = results.size + 1,
                            label = PilotRules.redactScreenText(text),
                            resourceId = node.viewIdResourceName.orEmpty(),
                            className = node.className?.toString()?.substringAfterLast('.').orEmpty(),
                            clickable = node.isClickable,
                            editable = node.isEditable,
                            isPassword = node.isPassword,
                        ),
                    )
                }
            }
            for (i in 0 until node.childCount) walk(node.getChild(i))
        }
        walk(root)
        return results
    }

    fun performGlobal(action: Int): Boolean = performGlobalAction(action)

    companion object {
        @Volatile
        var instance: PilotAccessibilityService? = null
            private set

        private val _connected = MutableStateFlow(false)
        val connected: StateFlow<Boolean> = _connected.asStateFlow()
    }
}
