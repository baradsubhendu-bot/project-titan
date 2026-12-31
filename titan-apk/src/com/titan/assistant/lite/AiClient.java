package com.titan.assistant.lite;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;

public class AiClient {
    private final KeystoreVault vault;

    public AiClient(KeystoreVault vault) {
        this.vault = vault;
    }

    public String ask(String providerId, String modelId, String customBaseUrl, String systemPrompt, String userPrompt, boolean paidAllowed, String imageBase64) {
        String safeUser = TitanGuard.redact(userPrompt);
        String[] order = new String[]{providerId, "gemini", "openrouter", "groq", "nvidia"};
        String lastErr = "No AI API key configured. Open AI Keys tab to add a free Gemini, OpenRouter, Groq, or NVIDIA key — or use Offline instant commands!";

        for (String p : order) {
            if (p == null || p.isEmpty()) continue;
            if (("openai".equals(p) || "anthropic".equals(p)) && !paidAllowed) {
                if (p.equals(providerId)) {
                    return "Paid provider (" + p + ") is blocked until you turn on 'Allow Paid API Providers' in AI Keys.";
                }
                continue;
            }
            boolean needsKey = !"ollama".equals(p) && !"custom".equals(p);
            String key = needsKey ? vault.getSecret("api_" + p) : vault.getSecret("api_" + p);
            if (needsKey && key.isEmpty()) continue;

            try {
                String res = callSingle(p, modelId, customBaseUrl, key, systemPrompt, safeUser, imageBase64);
                if (res != null && !res.trim().isEmpty()) return res.trim();
            } catch (Exception e) {
                lastErr = p + " error: " + e.getMessage();
            }
            if (p.equals(providerId) && ("ollama".equals(p) || "custom".equals(p))) break;
        }
        return lastErr;
    }

    private String callSingle(String p, String modelId, String customBaseUrl, String key, String sys, String user, String imgB64) throws Exception {
        if ("gemini".equals(p)) {
            String model = (modelId == null || modelId.isEmpty() || !modelId.contains("gemini")) ? "gemini-2.0-flash" : modelId;
            String url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + key;
            JSONObject body = new JSONObject();
            if (sys != null && !sys.isEmpty()) {
                body.put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", sys))));
            }
            JSONArray parts = new JSONArray().put(new JSONObject().put("text", user));
            if (imgB64 != null && !imgB64.isEmpty()) {
                parts.put(new JSONObject().put("inlineData", new JSONObject().put("mimeType", "image/jpeg").put("data", imgB64)));
            }
            body.put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", parts)));
            String raw = postJson(url, body.toString(), null, null);
            return new JSONObject(raw).getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts").getJSONObject(0).optString("text", "");
        }

        if ("anthropic".equals(p)) {
            String model = (modelId == null || modelId.isEmpty()) ? "claude-3-5-haiku-latest" : modelId;
            JSONObject body = new JSONObject();
            body.put("model", model);
            body.put("max_tokens", 1024);
            if (sys != null && !sys.isEmpty()) body.put("system", sys);
            body.put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", user)));
            String raw = postJson("https://api.anthropic.com/v1/messages", body.toString(), "x-api-key", key);
            return new JSONObject(raw).getJSONArray("content").getJSONObject(0).optString("text", "");
        }

        // OpenAI-compatible (OpenRouter, Groq, NVIDIA, OpenAI, Ollama, Custom)
        String base;
        String defaultModel;
        if ("openrouter".equals(p)) { base = "https://openrouter.ai/api/v1"; defaultModel = "meta-llama/llama-3.3-70b-instruct:free"; }
        else if ("groq".equals(p)) { base = "https://api.groq.com/openai/v1"; defaultModel = "llama-3.3-70b-versatile"; }
        else if ("nvidia".equals(p)) { base = "https://integrate.api.nvidia.com/v1"; defaultModel = "nvidia/llama-3.1-nemotron-70b-instruct"; }
        else if ("openai".equals(p)) { base = "https://api.openai.com/v1"; defaultModel = "gpt-4o-mini"; }
        else { base = (customBaseUrl == null || customBaseUrl.isEmpty()) ? "http://127.0.0.1:11434/v1" : customBaseUrl.replaceAll("/+$", ""); defaultModel = "qwen3.5:2b"; }

        String model = (modelId == null || modelId.isEmpty()) ? defaultModel : modelId;
        JSONArray msgs = new JSONArray();
        if (sys != null && !sys.isEmpty()) msgs.put(new JSONObject().put("role", "system").put("content", sys));
        msgs.put(new JSONObject().put("role", "user").put("content", user));
        JSONObject body = new JSONObject().put("model", model).put("messages", msgs);
        String raw = postJson(base + "/chat/completions", body.toString(), key.isEmpty() ? null : "Authorization", key.isEmpty() ? null : "Bearer " + key);
        return new JSONObject(raw).getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content", "");
    }

    private String postJson(String urlStr, String jsonBody, String authHeader, String authVal) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(urlStr).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(15000);
        c.setReadTimeout(45000);
        c.setDoOutput(true);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        if (authHeader != null && authVal != null) c.setRequestProperty(authHeader, authVal);
        if (urlStr.contains("anthropic.com")) c.setRequestProperty("anthropic-version", "2023-06-01");

        try (OutputStream os = c.getOutputStream()) {
            os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
        }
        int code = c.getResponseCode();
        InputStream is = (code >= 200 && code < 300) ? c.getInputStream() : c.getErrorStream();
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
        } finally {
            c.disconnect();
        }
        if (code < 200 || code >= 300) throw new RuntimeException("HTTP " + code + ": " + sb.toString().substring(0, Math.min(140, sb.length())));
        return sb.toString();
    }
}
