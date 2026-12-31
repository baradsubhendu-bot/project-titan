package com.titan.assistant.lite;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.regex.Pattern;

public class TitanGuard {
    public static final int LEVEL_1_LOW = 1;
    public static final int LEVEL_2_CONFIRM = 2;
    public static final int LEVEL_3_HIGH = 3;

    private static final Pattern CARD_PAT = Pattern.compile("\\b\\d(?:[ -]?\\d){12,18}\\b");
    private static final Pattern SECRET_CTX = Pattern.compile(
            "\\b(otp|code|pin|passcode|password|cvv|cvc|verification|2fa|mfa|recovery key|secret key|bearer)\\b|कोड|ओटीपी|पासवर्ड",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern DIGITS_PAT = Pattern.compile("\\d(?:[ -]?\\d){2,9}");
    private static final Pattern API_KEY_PAT = Pattern.compile(
            "(sk-[A-Za-z0-9_\\-]{16,}|sk-ant-[A-Za-z0-9_\\-]{16,}|sk-or-v1-[A-Za-z0-9]{16,}|AIza[0-9A-Za-z_\\-]{20,}|nvapi-[A-Za-z0-9_\\-]{20,}|gsk_[A-Za-z0-9]{20,})");
    private static final Pattern BLOCKED_APP_PAT = Pattern.compile(
            "bank|wallet|upi\\b|\\bbhim|paytm|phonepe|paisa|paypal|(^|[._ ])[gs]?pay\\b|\\bsbi|yono|hdfc|icici|axis\\.?mobile|kotak|" +
            "authenticator|password|1password|bitwarden|lastpass|keepass|dashlane|coinbase|binance|metamask|crypto|" +
            "zerodha|kite|groww|upstox|robinhood|revolut|venmo|cash ?app|permissioncontroller|packageinstaller",
            Pattern.CASE_INSENSITIVE);

    private volatile boolean emergencyStopped = false;
    private final TitanDb db;

    public TitanGuard(TitanDb db) {
        this.db = db;
    }

    public boolean isStopped() {
        return emergencyStopped;
    }

    public void emergencyStop(String reason) {
        emergencyStopped = true;
        db.appendAudit("STOPPED", "emergency.stop", "OWNER", reason);
    }

    public void resume() {
        emergencyStopped = false;
        db.appendAudit("RESUMED", "emergency.resume", "OWNER", "Owner resumed assistant");
    }

    public boolean allowAction(int level, String capability, String summary, String origin) {
        if ("EXTERNAL".equals(origin)) {
            db.appendAudit("DENIED", capability, origin, "Blocked untrusted external instruction: " + summary);
            return false;
        }
        if (emergencyStopped && level > LEVEL_1_LOW) {
            db.appendAudit("DENIED", capability, origin, "Emergency STOP active: " + summary);
            return false;
        }
        db.appendAudit("ALLOWED", capability, origin, redact(summary));
        return true;
    }

    public static boolean isBlockedApp(String pkgOrName) {
        return pkgOrName != null && BLOCKED_APP_PAT.matcher(pkgOrName).find();
    }

    public static boolean isSensitiveSecret(String text) {
        if (text == null || text.isEmpty()) return false;
        if (CARD_PAT.matcher(text).find() || API_KEY_PAT.matcher(text).find()) return true;
        return SECRET_CTX.matcher(text).find() && DIGITS_PAT.matcher(text).find();
    }

    public static boolean isSecretField(String label) {
        return label != null && SECRET_CTX.matcher(label).find();
    }

    public static String redact(String text) {
        if (text == null) return "";
        String cleaned = CARD_PAT.matcher(text).replaceAll("[REDACTED_CARD]");
        cleaned = API_KEY_PAT.matcher(cleaned).replaceAll("[REDACTED_KEY]");
        if (SECRET_CTX.matcher(cleaned).find()) {
            cleaned = DIGITS_PAT.matcher(cleaned).replaceAll("[REDACTED_CODE]");
        }
        return cleaned;
    }

    public static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }
}
