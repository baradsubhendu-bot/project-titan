package com.titan.assistant.lite;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.view.KeyEvent;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CommandEngine {
    private final Context context;
    private final TitanGuard guard;

    public CommandEngine(Context context, TitanGuard guard) {
        this.context = context;
        this.guard = guard;
    }

    /** Returns a user-facing reply if handled as an instant offline command, or null to route to AI. */
    public String tryHandle(String rawInput) {
        if (rawInput == null) return null;
        String text = rawInput.trim().toLowerCase(Locale.ROOT).replaceAll("[.?!]+$", "");
        if (text.isEmpty()) return null;

        try {
            if (text.matches(".*\\b(battery|charge|charging status)\\b.*")) {
                return battery();
            }
            if (text.matches(".*\\b(what time|current time|time now|kitne baje)\\b.*")) {
                return "It is " + new SimpleDateFormat("h:mm a, EEEE, MMM d", Locale.getDefault()).format(new Date()) + ".";
            }
            if (text.matches(".*\\b(turn on|switch on|enable)\\b.*\\b(flashlight|torch)\\b.*|^(torch|flashlight) on$")) {
                return torch(true);
            }
            if (text.matches(".*\\b(turn off|switch off|disable)\\b.*\\b(flashlight|torch)\\b.*|^(torch|flashlight) off$")) {
                return torch(false);
            }
            Matcher vol = Pattern.compile("\\bvolume\\s+(?:to\\s+)?(\\d{1,3})\\b").matcher(text);
            if (vol.find()) {
                return setVolume(Math.min(100, Math.max(0, Integer.parseInt(vol.group(1)))));
            }
            if (text.matches(".*\\b(pause music|pause|stop music)\\b.*")) return media(KeyEvent.KEYCODE_MEDIA_PAUSE, "Paused media.");
            if (text.matches(".*\\b(resume|play music)\\b.*")) return media(KeyEvent.KEYCODE_MEDIA_PLAY, "Resumed media.");
            if (text.matches(".*\\b(next song|next track|skip song)\\b.*")) return media(KeyEvent.KEYCODE_MEDIA_NEXT, "Skipped to next track.");
            if (text.matches(".*\\b(previous song|previous track|last song)\\b.*")) return media(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Went to previous track.");

            if (text.equals("open wifi") || text.equals("open wi-fi") || text.equals("wifi settings") || text.equals("open wifi settings")) return openSettings(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi");
            if (text.equals("open bluetooth") || text.equals("bluetooth settings") || text.equals("open bluetooth settings")) return openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth");
            if (text.equals("open sound") || text.equals("sound settings") || text.equals("open sound settings")) return openSettings(Settings.ACTION_SOUND_SETTINGS, "Sound");
            if (text.equals("open display") || text.equals("display settings") || text.equals("open display settings")) return openSettings(Settings.ACTION_DISPLAY_SETTINGS, "Display");
            if (text.equals("open settings") || text.equals("settings")) return openSettings(Settings.ACTION_SETTINGS, "Settings");

            Matcher timer = Pattern.compile("\\btimer\\s+(?:for\\s+)?(\\d+)\\s*(second|sec|minute|min|hour|hr)s?\\b").matcher(text);
            if (timer.find()) {
                int v = Integer.parseInt(timer.group(1));
                String u = timer.group(2);
                int mult = u.startsWith("h") ? 3600 : (u.startsWith("m") ? 60 : 1);
                return setTimer(Math.max(1, Math.min(86400, v * mult)), "");
            }

            Matcher alarm = Pattern.compile("\\balarm\\s+(?:for\\s+)?(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?\\b").matcher(text);
            if (alarm.find()) {
                int h = Integer.parseInt(alarm.group(1));
                int m = alarm.group(2) != null ? Integer.parseInt(alarm.group(2)) : 0;
                String mer = alarm.group(3);
                if ("pm".equals(mer) && h < 12) h += 12;
                if ("am".equals(mer) && h == 12) h = 0;
                if (h >= 0 && h <= 23 && m >= 0 && m <= 59) return setAlarm(h, m, "Titan alarm");
            }

            Matcher openEn = Pattern.compile("^(?:please\\s+)?(?:open|launch|start)\\s+(.+)$").matcher(text);
            if (openEn.find()) return openApp(openEn.group(1).trim());

            Matcher openHi = Pattern.compile("^(.+?)\\s+(?:kholo|khol do|open karo)$").matcher(text);
            if (openHi.find()) return openApp(openHi.group(1).trim());
        } catch (Exception e) {
            return "Could not run command: " + e.getMessage();
        }
        return null;
    }

    public String battery() {
        BatteryManager bm = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
        int pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        boolean charging = bm.isCharging();
        guard.allowAction(TitanGuard.LEVEL_1_LOW, "device.status", "Checked battery (" + pct + "%)", "OWNER");
        return "Battery is at " + pct + "%" + (charging ? " (charging)." : ".");
    }

    public String torch(boolean on) {
        if (!guard.allowAction(TitanGuard.LEVEL_1_LOW, "torch.toggle", "Torch " + (on ? "ON" : "OFF"), "OWNER")) {
            return "Blocked by Titan Guard.";
        }
        try {
            CameraManager cm = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
            for (String id : cm.getCameraIdList()) {
                Boolean hasFlash = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (Boolean.TRUE.equals(hasFlash)) {
                    cm.setTorchMode(id, on);
                    return on ? "Flashlight turned ON." : "Flashlight turned OFF.";
                }
            }
            return "This phone does not have a flashlight.";
        } catch (Exception e) {
            return "Flashlight unavailable: " + e.getMessage();
        }
    }

    public String setVolume(int percent) {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int target = (int) Math.round(percent * max / 100.0);
        if (percent > 0 && target == 0) target = 1;
        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI);
        guard.allowAction(TitanGuard.LEVEL_1_LOW, "media.volume", "Volume " + percent + "%", "OWNER");
        return percent == 0 ? "Media volume muted." : "Media volume set to " + percent + "%.";
    }

    public String media(int keyCode, String okMsg) {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, keyCode));
        guard.allowAction(TitanGuard.LEVEL_1_LOW, "media.control", okMsg, "OWNER");
        return okMsg;
    }

    public String openSettings(String action, String label) {
        guard.allowAction(TitanGuard.LEVEL_1_LOW, "settings.open", "Open " + label, "OWNER");
        context.startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        return "Opened " + label + " settings.";
    }

    public String setAlarm(int hour, int minute, String label) {
        guard.allowAction(TitanGuard.LEVEL_1_LOW, "alarm.set", "Alarm " + hour + ":" + minute, "OWNER");
        Intent i = new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, hour)
                .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                .putExtra(AlarmClock.EXTRA_MESSAGE, label)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(i);
        int h12 = (hour % 12 == 0) ? 12 : (hour % 12);
        return String.format(Locale.US, "Alarm requested for %d:%02d %s.", h12, minute, hour < 12 ? "AM" : "PM");
    }

    public String setTimer(int seconds, String label) {
        try {
            guard.allowAction(TitanGuard.LEVEL_1_LOW, "timer.set", "Timer " + seconds + "s", "OWNER");
            Intent i = new Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, label)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(i);
            return "Timer requested for " + seconds + " seconds.";
        } catch (ActivityNotFoundException e) {
            Calendar cal = Calendar.getInstance();
            cal.add(Calendar.SECOND, seconds + 59);
            return setAlarm(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), "Titan timer");
        }
    }

    public String openApp(String appName) {
        PackageManager pm = context.getPackageManager();
        String want = appName.trim().toLowerCase(Locale.ROOT);
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = pm.queryIntentActivities(main, 0);
        ResolveInfo match = null;
        for (ResolveInfo ri : apps) {
            String label = ri.loadLabel(pm).toString().toLowerCase(Locale.ROOT);
            if (label.equals(want)) { match = ri; break; }
            if (match == null && label.startsWith(want)) match = ri;
        }
        if (match == null) return "Could not find an installed app named '" + appName + "'.";
        Intent launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName);
        if (launch == null) return "App '" + match.loadLabel(pm) + "' cannot be launched.";
        guard.allowAction(TitanGuard.LEVEL_1_LOW, "app.open", "Open " + match.loadLabel(pm), "OWNER");
        context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        return "Opened " + match.loadLabel(pm) + ".";
    }

    public void shareText(String text) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, text);
        context.startActivity(Intent.createChooser(i, "Share via PROJECT TITAN").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    public void openUrl(String url) {
        if (url != null && (url.startsWith("https://") || url.startsWith("http://"))) {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
    }
}
