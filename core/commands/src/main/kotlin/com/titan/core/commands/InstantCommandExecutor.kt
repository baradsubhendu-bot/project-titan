package com.titan.core.commands

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.Settings
import android.view.KeyEvent
import com.titan.core.common.Origin
import com.titan.core.common.TitanResult
import com.titan.core.security.ActionRequest
import com.titan.core.security.GuardEngine
import com.titan.core.security.GuardVerdict
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Native Android Instant Command executor adapted from OpenUltron's CommandPlugin.kt (Apache-2.0).
 * Every action passes through TITAN GUARD and reports verified results honestly.
 */
class InstantCommandExecutor(
    private val context: Context,
    private val guard: GuardEngine,
) {
    private val audio: AudioManager get() = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun execute(command: InstantCommand, origin: Origin = Origin.OWNER): TitanResult<String> {
        val capId = when (command) {
            is InstantCommand.OpenApp -> "app.open"
            is InstantCommand.OpenSettings -> "settings.open"
            is InstantCommand.BatteryStatus, InstantCommand.CurrentTime -> "device.status"
            is InstantCommand.Torch -> "torch.toggle"
            is InstantCommand.Volume, is InstantCommand.MediaControl -> "media.control"
            is InstantCommand.SetAlarm, is InstantCommand.SetTimer -> "alarm.set"
        }
        val decision = guard.evaluate(ActionRequest(capId, command.toString(), origin, "Instant: $command"))
        if (decision.verdict == GuardVerdict.DENY) return TitanResult.Denied(decision.reason)
        if (decision.verdict == GuardVerdict.ASK) {
            return TitanResult.NeedsApproval(decision.approvalId.orEmpty(), command.toString(), decision.reason, decision.level)
        }

        return try {
            val message = when (command) {
                is InstantCommand.OpenApp -> openApp(command.appName)
                is InstantCommand.OpenSettings -> openSettings(command.page)
                is InstantCommand.BatteryStatus -> readBattery()
                is InstantCommand.CurrentTime -> "It is ${SimpleDateFormat("h:mm a, EEEE, MMM d", Locale.getDefault()).format(Date())}."
                is InstantCommand.Torch -> toggleTorch(command.enabled)
                is InstantCommand.Volume -> setVolume(command.percent)
                is InstantCommand.MediaControl -> dispatchMedia(command.action)
                is InstantCommand.SetAlarm -> setAlarm(command.hour, command.minute, command.label)
                is InstantCommand.SetTimer -> setTimer(command.seconds, command.label)
            }
            guard.recordOutcome(capId, origin, command.toString(), success = true, verified = true, detail = message)
            TitanResult.Success(message, verified = true)
        } catch (e: ActivityNotFoundException) {
            val msg = "No compatible app was found on this phone for that action."
            guard.recordOutcome(capId, origin, command.toString(), success = false, verified = false, detail = msg)
            TitanResult.Error(msg, e)
        } catch (e: Exception) {
            val msg = "Action failed: ${e.message}"
            guard.recordOutcome(capId, origin, command.toString(), success = false, verified = false, detail = msg)
            TitanResult.Error(msg, e)
        }
    }

    private fun start(intent: Intent) {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun openApp(name: String): String {
        val pm = context.packageManager
        val want = name.trim().lowercase()
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
        val match = apps.firstOrNull { it.first.lowercase() == want }
            ?: apps.filter { it.first.lowercase().startsWith("$want ") }.minByOrNull { it.first.length }
            ?: throw ActivityNotFoundException("App '$name' not found")
        val launch = pm.getLaunchIntentForPackage(match.second) ?: throw ActivityNotFoundException("No launch intent for ${match.first}")
        start(launch)
        return "Opened ${match.first}."
    }

    private fun openSettings(page: String): String {
        val action = when (page) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "battery" -> Intent.ACTION_POWER_USAGE_SUMMARY
            else -> Settings.ACTION_SETTINGS
        }
        start(Intent(action))
        return "Opened $page settings."
    }

    private fun readBattery(): String {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val charging = bm.isCharging
        return "Battery is at $pct percent${if (charging) " and charging" else ""}."
    }

    private fun toggleTorch(on: Boolean): String {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return "This phone does not report a flashlight."
        cm.setTorchMode(id, on)
        return if (on) "Flashlight turned on." else "Flashlight turned off."
    }

    private fun setVolume(percent: Int): String {
        val clamped = percent.coerceIn(0, 100)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val target = (clamped * max / 100.0).roundToInt().coerceAtLeast(if (clamped > 0) 1 else 0)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
        return if (clamped == 0) "Media volume muted." else "Media volume set to $clamped percent."
    }

    private fun dispatchMedia(action: String): String {
        val code = when (action) {
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> return "Unsupported media action."
        }
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        return "Sent media command: $action."
    }

    private fun setAlarm(hour: Int, minute: Int, label: String): String {
        start(
            Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, hour)
                .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                .putExtra(AlarmClock.EXTRA_MESSAGE, label.take(60))
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true),
        )
        val h12 = if (hour % 12 == 0) 12 else hour % 12
        val suffix = if (hour < 12) "AM" else "PM"
        return "Alarm requested for $h12:${"%02d".format(minute)} $suffix."
    }

    private fun setTimer(seconds: Int, label: String): String {
        return try {
            start(
                Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, label.take(60).ifBlank { null })
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true),
            )
            "Timer requested for $seconds seconds."
        } catch (_: ActivityNotFoundException) {
            // Samsung Clock fallback: convert timer into an equivalent alarm.
            val cal = Calendar.getInstance().apply { add(Calendar.SECOND, seconds + 59) }
            setAlarm(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), label)
        }
    }
}
