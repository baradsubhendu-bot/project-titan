package com.titan.assistant.lite;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;

public class PilotService extends AccessibilityService {
    public static volatile PilotService instance = null;
    private static volatile boolean recording = false;
    private static final List<String> recordedSteps = new ArrayList<>();

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!recording || event == null) return;
        String pkg = event.getPackageName() != null ? event.getPackageName().toString() : "";
        if (pkg.equals(getPackageName()) || TitanGuard.isBlockedApp(pkg)) return;
        AccessibilityNodeInfo src = event.getSource();
        if (event.isPassword() || (src != null && src.isPassword())) return;

        String label = event.getText() != null ? event.getText().toString() : "";
        if (TitanGuard.isSecretField(label) || TitanGuard.isSensitiveSecret(label)) return;

        if (event.getEventType() == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            synchronized (recordedSteps) {
                if (recordedSteps.size() < 60) {
                    recordedSteps.add("Tap " + TitanGuard.redact(label) + " in " + pkg);
                }
            }
        }
    }

    @Override
    public void onInterrupt() {
        recording = false;
    }

    @Override
    public void onDestroy() {
        instance = null;
        recording = false;
        super.onDestroy();
    }

    public static void startRecording() {
        synchronized (recordedSteps) {
            recordedSteps.clear();
        }
        recording = true;
    }

    public static String stopRecording() {
        recording = false;
        synchronized (recordedSteps) {
            if (recordedSteps.isEmpty()) return "No permitted taps were recorded.";
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < recordedSteps.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(recordedSteps.get(i));
            }
            return sb.toString();
        }
    }

    public String inspectVisibleScreen() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return "No active window visible.";
        String pkg = root.getPackageName() != null ? root.getPackageName().toString() : "";
        if (TitanGuard.isBlockedApp(pkg)) return "BLOCKED: Refusing to inspect banking, UPI, wallet, or password app (" + pkg + ").";
        StringBuilder sb = new StringBuilder();
        walk(root, sb, new int[]{0});
        return sb.length() == 0 ? "No readable controls found." : sb.toString();
    }

    private void walk(AccessibilityNodeInfo node, StringBuilder out, int[] count) {
        if (node == null || count[0] >= 40) return;
        if (node.isVisibleToUser() && !node.isPassword()) {
            CharSequence t = node.getText();
            CharSequence d = node.getContentDescription();
            String label = t != null ? t.toString() : (d != null ? d.toString() : "");
            if (!label.trim().isEmpty()) {
                count[0]++;
                out.append("#").append(count[0]).append(" ").append(TitanGuard.redact(label.trim())).append("\n");
            }
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            walk(node.getChild(i), out, count);
        }
    }
}
