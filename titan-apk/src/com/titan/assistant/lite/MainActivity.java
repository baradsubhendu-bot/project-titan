package com.titan.assistant.lite;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.provider.MediaStore;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final int REQ_AUDIO = 101;
    private static final int REQ_CAMERA = 102;
    private static final int REQ_CAPTURE = 103;

    private WebView webView;
    private TitanDb db;
    private TitanGuard guard;
    private KeystoreVault vault;
    private AiClient ai;
    private CommandEngine commands;
    private ResearchEngine research;
    private SharedPreferences prefs;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private SpeechRecognizer recognizer;
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private String lastCapturedImageB64 = "";

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        db = new TitanDb(this);
        guard = new TitanGuard(db);
        vault = new KeystoreVault(this);
        ai = new AiClient(vault);
        commands = new CommandEngine(this, guard);
        research = new ResearchEngine();
        prefs = getSharedPreferences("titan_prefs", MODE_PRIVATE);

        initTts();

        webView = new WebView(this);
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setAllowContentAccess(false);
        ws.setAllowUniversalAccessFromFileURLs(false);
        ws.setMediaPlaybackRequiresUserGesture(false);
        webView.setWebViewClient(new WebViewClient());
        webView.addJavascriptInterface(new TitanBridge(), "TitanNative");
        setContentView(webView);
        webView.loadUrl("file:///android_asset/www/index.html");
    }

    private void initTts() {
        tts = new TextToSpeech(getApplicationContext(), status -> {
            ttsReady = (status == TextToSpeech.SUCCESS);
            if (ttsReady) {
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) { emitVoiceState("SPEAKING"); }
                    @Override public void onDone(String id) { emitVoiceState("IDLE"); }
                    @Override public void onError(String id) { emitVoiceState("IDLE"); }
                });
            }
        });
    }

    private void emitVoiceState(String state) {
        runOnUiThread(() -> webView.evaluateJavascript("window.onTitanVoiceState && window.onTitanVoiceState('" + state + "')", null));
    }

    private void emitCallback(String fn, String argJson) {
        runOnUiThread(() -> webView.evaluateJavascript("window." + fn + " && window." + fn + "(" + argJson + ")", null));
    }

    private void speak(String text) {
        if (!ttsReady || text == null || text.trim().isEmpty()) return;
        String lang = prefs.getString("voice_lang", "en-IN");
        float rate = prefs.getFloat("voice_rate", 1.0f);
        tts.setLanguage(Locale.forLanguageTag(lang));
        tts.setSpeechRate(Math.max(0.6f, Math.min(2.0f, rate)));
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "titan_" + System.currentTimeMillis());
    }

    private void startVoiceListen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO);
            return;
        }
        runOnUiThread(() -> {
            if (tts != null) tts.stop();
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                emitCallback("onTitanVoiceResult", JSONObject.quote("Speech recognition unavailable on this device."));
                return;
            }
            if (recognizer != null) recognizer.destroy();
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle p) { emitVoiceState("LISTENING"); }
                @Override public void onBeginningOfSpeech() {}
                @Override public void onRmsChanged(float v) {}
                @Override public void onBufferReceived(byte[] b) {}
                @Override public void onEndOfSpeech() { emitVoiceState("PROCESSING"); }
                @Override public void onError(int err) {
                    emitVoiceState("IDLE");
                    emitCallback("onTitanVoiceError", JSONObject.quote("Voice stopped (code " + err + ")."));
                }
                @Override public void onResults(Bundle r) {
                    emitVoiceState("IDLE");
                    ArrayList<String> list = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (list != null && !list.isEmpty()) {
                        emitCallback("onTitanVoiceResult", JSONObject.quote(list.get(0)));
                    }
                }
                @Override public void onPartialResults(Bundle p) {}
                @Override public void onEvent(int t, Bundle p) {}
            });
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, prefs.getString("voice_lang", "en-IN"));
            recognizer.startListening(intent);
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_CAPTURE && resultCode == RESULT_OK && data != null && data.getExtras() != null) {
            Bitmap bmp = (Bitmap) data.getExtras().get("data");
            if (bmp != null) {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                bmp.compress(Bitmap.CompressFormat.JPEG, 75, baos);
                lastCapturedImageB64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
                emitCallback("onTitanImageCaptured", JSONObject.quote("data:image/jpeg;base64," + lastCapturedImageB64));
            }
        }
    }

    @Override
    protected void onDestroy() {
        if (recognizer != null) recognizer.destroy();
        if (tts != null) tts.shutdown();
        executor.shutdownNow();
        super.onDestroy();
    }

    public class TitanBridge {
        @JavascriptInterface
        public String getConfig() {
            try {
                JSONObject o = new JSONObject();
                o.put("provider", prefs.getString("provider", "gemini"));
                o.put("model", prefs.getString("model", "gemini-2.0-flash"));
                o.put("customUrl", prefs.getString("custom_url", "http://127.0.0.1:11434/v1"));
                o.put("offlineOnly", prefs.getBoolean("offline_only", false));
                o.put("paidAllowed", prefs.getBoolean("paid_allowed", false));
                o.put("darkTheme", prefs.getBoolean("dark_theme", true));
                o.put("onboardingDone", prefs.getBoolean("onboarding_done", false));
                o.put("voiceLang", prefs.getString("voice_lang", "en-IN"));
                o.put("voiceRate", prefs.getFloat("voice_rate", 1.0f));
                o.put("stopped", guard.isStopped());
                o.put("pilotConnected", PilotService.instance != null);
                o.put("noticeConnected", TitanNoticeService.instance != null);
                JSONObject hasKeys = new JSONObject();
                for (String p : new String[]{"gemini", "openrouter", "groq", "nvidia", "openai", "anthropic", "ollama", "custom"}) {
                    hasKeys.put(p, vault.hasSecret("api_" + p));
                }
                o.put("hasKeys", hasKeys);
                return o.toString();
            } catch (Exception e) {
                return "{}";
            }
        }

        @JavascriptInterface
        public void saveConfig(String json) {
            try {
                JSONObject o = new JSONObject(json);
                SharedPreferences.Editor ed = prefs.edit();
                if (o.has("provider")) ed.putString("provider", o.getString("provider"));
                if (o.has("model")) ed.putString("model", o.getString("model"));
                if (o.has("customUrl")) ed.putString("custom_url", o.getString("customUrl"));
                if (o.has("offlineOnly")) ed.putBoolean("offline_only", o.getBoolean("offlineOnly"));
                if (o.has("paidAllowed")) ed.putBoolean("paid_allowed", o.getBoolean("paidAllowed"));
                if (o.has("darkTheme")) ed.putBoolean("dark_theme", o.getBoolean("darkTheme"));
                if (o.has("onboardingDone")) ed.putBoolean("onboarding_done", o.getBoolean("onboardingDone"));
                if (o.has("voiceLang")) ed.putString("voice_lang", o.getString("voiceLang"));
                if (o.has("voiceRate")) ed.putFloat("voice_rate", (float) o.getDouble("voiceRate"));
                ed.apply();
            } catch (Exception ignored) {}
        }

        @JavascriptInterface
        public String saveApiKey(String providerId, String apiKey) {
            vault.putSecret("api_" + providerId, apiKey);
            db.appendAudit("KEY_SAVED", "security.key", "OWNER", "Encrypted key stored in Android Keystore for " + providerId);
            return "Encrypted & saved " + providerId + " key inside Android Keystore.";
        }

        @JavascriptInterface
        public void sendMessage(String text, boolean speakReply) {
            executor.execute(() -> {
                String trimmed = text == null ? "" : text.trim();
                if (trimmed.isEmpty()) return;

                // 1. Instant offline command engine
                String instant = commands.tryHandle(trimmed);
                if (instant != null) {
                    emitAiReply(instant, "instant", speakReply);
                    return;
                }

                // 2. Local memory ("remember that ...")
                if (trimmed.toLowerCase(Locale.ROOT).startsWith("remember ")) {
                    String fact = trimmed.substring(9).replaceFirst("(?i)^that\\s+", "").trim();
                    String res = db.addMemory(fact, "OWNER");
                    emitAiReply("OK".equals(res) ? "Saved locally to your memory." : res, "memory", speakReply);
                    return;
                }

                // 3. Weather lookup
                if (trimmed.toLowerCase(Locale.ROOT).startsWith("weather in ")) {
                    String city = trimmed.substring(11).trim();
                    emitAiReply(research.getWeather(city), "weather", speakReply);
                    return;
                }

                // 4. Planner quick commands
                if (trimmed.toLowerCase(Locale.ROOT).contains("pending") || trimmed.toLowerCase(Locale.ROOT).contains("plan my day")) {
                    JSONArray tasks = db.listTasks();
                    int open = 0;
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < tasks.length(); i++) {
                        JSONObject t = tasks.optJSONObject(i);
                        if (t != null && !t.optBoolean("done")) {
                            open++;
                            if (open <= 5) sb.append("\n• ").append(t.optString("title"));
                        }
                    }
                    String msg = open == 0 ? "You have no pending tasks. Add tasks in the Planner tab." : "Pending tasks (" + open + "):" + sb;
                    emitAiReply(msg, "planner", speakReply);
                    return;
                }

                // 5. Offline check
                if (prefs.getBoolean("offline_only", false)) {
                    emitAiReply("Offline Mode is enabled. Try instant commands ('battery', 'current time', 'torch on', 'open Wi-Fi'), local memory ('remember that ...'), or tasks.", "offline", speakReply);
                    return;
                }

                // 6. TITAN CORE AI provider
                emitVoiceState("PROCESSING");
                String mem = db.memoryContextSnippet();
                String sys = "You are PROJECT TITAN, a concise, helpful, privacy-conscious Android personal AI assistant."
                        + (mem.isEmpty() ? "" : "\nSaved user memory:\n" + mem);
                String reply = ai.ask(
                        prefs.getString("provider", "gemini"),
                        prefs.getString("model", "gemini-2.0-flash"),
                        prefs.getString("custom_url", "http://127.0.0.1:11434/v1"),
                        sys,
                        trimmed,
                        prefs.getBoolean("paid_allowed", false),
                        ""
                );
                emitVoiceState("IDLE");
                emitAiReply(reply, prefs.getString("provider", "gemini"), speakReply);
            });
        }

        private void emitAiReply(String text, String source, boolean speakReply) {
            try {
                String json = new JSONObject().put("text", text).put("source", source).toString();
                emitCallback("onTitanReply", json);
            } catch (Exception ignored) {}
            if (speakReply) speak(text);
        }

        @JavascriptInterface public void startListening() { startVoiceListen(); }
        @JavascriptInterface public void stopVoice() {
            runOnUiThread(() -> {
                if (tts != null) tts.stop();
                if (recognizer != null) recognizer.stopListening();
                emitVoiceState("IDLE");
            });
        }
        @JavascriptInterface public void speakText(String text) { speak(text); }

        @JavascriptInterface public void emergencyStop() {
            guard.emergencyStop("User tapped STOP");
            stopVoice();
            emitCallback("onTitanStopped", "true");
        }
        @JavascriptInterface public void resume() {
            guard.resume();
            emitCallback("onTitanStopped", "false");
        }

        @JavascriptInterface public String listMemories(String filter) { return db.listMemories(filter).toString(); }
        @JavascriptInterface public String addMemory(String text) { return db.addMemory(text, "OWNER"); }
        @JavascriptInterface public void deleteMemory(long id) { db.deleteMemory(id); }
        @JavascriptInterface public void clearMemories() { db.clearMemories(); }

        @JavascriptInterface public String listTasks() { return db.listTasks().toString(); }
        @JavascriptInterface public void addTask(String title, int prio, int est, String cat) { db.addTask(title, prio, est, cat, ""); }
        @JavascriptInterface public void toggleTask(long id, boolean done) { db.toggleTask(id, done); }
        @JavascriptInterface public void deleteTask(long id) { db.deleteTask(id); }

        @JavascriptInterface public String listRoutines() { return db.listRoutines().toString(); }
        @JavascriptInterface public void addRoutine(String name, String trig, String steps) { db.addRoutine(name, trig, steps); }
        @JavascriptInterface public void deleteRoutine(long id) { db.deleteRoutine(id); }

        @JavascriptInterface public void runResearch(String query) {
            executor.execute(() -> {
                JSONObject res = research.searchWikipedia(query);
                db.saveResearch(query, res.optString("summary"), res.optJSONArray("sources") != null ? res.optJSONArray("sources").toString() : "[]");
                emitCallback("onTitanResearch", res.toString());
            });
        }
        @JavascriptInterface public void fetchWeather(String city) {
            executor.execute(() -> emitCallback("onTitanWeather", JSONObject.quote(research.getWeather(city))));
        }

        @JavascriptInterface public String listAudit() { return db.listAudit().toString(); }
        @JavascriptInterface public String verifyAudit() { return db.verifyAuditChain(); }

        @JavascriptInterface public void openAccessibilitySettings() {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
        @JavascriptInterface public void openNotificationSettings() {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
        @JavascriptInterface public String inspectPilotScreen() {
            return PilotService.instance != null ? PilotService.instance.inspectVisibleScreen() : "Titan Pilot Accessibility Service is OFF. Enable it in Android Settings first.";
        }
        @JavascriptInterface public void startTeach() { PilotService.startRecording(); }
        @JavascriptInterface public String stopTeach() { return PilotService.stopRecording(); }

        @JavascriptInterface public String readNotifications() {
            return TitanNoticeService.instance != null ? TitanNoticeService.instance.readSafeNotifications().toString() : "[]";
        }

        @JavascriptInterface public void captureVisionPhoto() {
            if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
                return;
            }
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            startActivityForResult(i, REQ_CAPTURE);
        }
        @JavascriptInterface public void analyzeVision(String prompt) {
            if (lastCapturedImageB64.isEmpty()) {
                emitCallback("onTitanVisionReply", JSONObject.quote("Capture a photo first."));
                return;
            }
            executor.execute(() -> {
                String reply = ai.ask(
                        prefs.getString("provider", "gemini"),
                        prefs.getString("model", "gemini-2.0-flash"),
                        prefs.getString("custom_url", ""),
                        "You are Titan Vision. Describe only what is visible and never fabricate text.",
                        prompt,
                        prefs.getBoolean("paid_allowed", false),
                        lastCapturedImageB64
                );
                emitCallback("onTitanVisionReply", JSONObject.quote(reply));
            });
        }

        @JavascriptInterface public String runQuickAction(String cmd) {
            String r = commands.tryHandle(cmd);
            return r != null ? r : "Action unavailable.";
        }
        @JavascriptInterface public void shareText(String text) { commands.shareText(text); }
        @JavascriptInterface public void openUrl(String url) { commands.openUrl(url); }
    }
}
