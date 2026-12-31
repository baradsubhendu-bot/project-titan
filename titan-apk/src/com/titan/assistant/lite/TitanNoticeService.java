package com.titan.assistant.lite;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import org.json.JSONArray;
import org.json.JSONObject;

public class TitanNoticeService extends NotificationListenerService {
    public static volatile TitanNoticeService instance = null;

    @Override
    public void onListenerConnected() {
        instance = this;
    }

    @Override
    public void onListenerDisconnected() {
        instance = null;
    }

    @Override
    public void onDestroy() {
        instance = null;
        super.onDestroy();
    }

    public JSONArray readSafeNotifications() {
        JSONArray arr = new JSONArray();
        StatusBarNotification[] active;
        try {
            active = getActiveNotifications();
        } catch (SecurityException e) {
            return arr;
        }
        if (active == null) return arr;
        for (StatusBarNotification sbn : active) {
            String pkg = sbn.getPackageName();
            if (pkg.equals(getPackageName()) || "android".equals(pkg) || TitanGuard.isBlockedApp(pkg)) continue;
            Notification n = sbn.getNotification();
            int ignore = Notification.FLAG_ONGOING_EVENT | Notification.FLAG_FOREGROUND_SERVICE | Notification.FLAG_GROUP_SUMMARY;
            if ((n.flags & ignore) != 0) continue;
            Bundle e = n.extras;
            if (e == null) continue;
            String title = String.valueOf(e.getCharSequence(Notification.EXTRA_TITLE, ""));
            String text = String.valueOf(e.getCharSequence(Notification.EXTRA_TEXT, ""));
            if (title.isEmpty() && text.isEmpty()) continue;
            if (TitanGuard.isSensitiveSecret(title + " " + text)) {
                text = "[Hidden: login code or sensitive data]";
            }
            try {
                arr.put(new JSONObject().put("app", pkg).put("title", title).put("text", text));
            } catch (Exception ignored) {}
        }
        return arr;
    }
}
