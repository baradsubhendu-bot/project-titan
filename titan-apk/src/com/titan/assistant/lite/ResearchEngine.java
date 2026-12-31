package com.titan.assistant.lite;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;

public class ResearchEngine {
    public JSONObject searchWikipedia(String query) {
        JSONObject out = new JSONObject();
        JSONArray sources = new JSONArray();
        try {
            String q = URLEncoder.encode(query.trim(), "UTF-8");
            String raw = get("https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=" + q + "&format=json&srlimit=5");
            JSONArray arr = new JSONObject(raw).getJSONObject("query").getJSONArray("search");
            for (int i = 0; i < arr.length(); i++) {
                JSONObject item = arr.getJSONObject(i);
                String title = item.optString("title");
                String snippet = item.optString("snippet").replaceAll("<[^>]+>", "");
                String url = "https://en.wikipedia.org/wiki/" + URLEncoder.encode(title.replace(' ', '_'), "UTF-8");
                sources.put(new JSONObject().put("title", title).put("snippet", snippet).put("url", url).put("provider", "Wikipedia"));
            }
            out.put("ok", true);
            out.put("query", query);
            out.put("summary", sources.length() == 0 ? "No verified results found." : "Found " + sources.length() + " Wikipedia source(s). Original links shown below.");
            out.put("sources", sources);
        } catch (Exception e) {
            try {
                out.put("ok", false).put("summary", "Research error: " + e.getMessage()).put("sources", sources);
            } catch (Exception ignored) {}
        }
        return out;
    }

    public String getWeather(String city) {
        try {
            String q = URLEncoder.encode(city.trim(), "UTF-8");
            String geoRaw = get("https://geocoding-api.open-meteo.com/v1/search?name=" + q + "&count=1");
            JSONArray results = new JSONObject(geoRaw).optJSONArray("results");
            if (results == null || results.length() == 0) return "City not found: " + city;
            JSONObject loc = results.getJSONObject(0);
            double lat = loc.getDouble("latitude");
            double lon = loc.getDouble("longitude");
            String name = loc.optString("name", city);
            String wRaw = get("https://api.open-meteo.com/v1/forecast?latitude=" + lat + "&longitude=" + lon + "&current_weather=true");
            JSONObject cw = new JSONObject(wRaw).getJSONObject("current_weather");
            double temp = cw.getDouble("temperature");
            double wind = cw.getDouble("windspeed");
            return "Weather in " + name + ": " + temp + "°C, wind " + wind + " km/h (source: Open-Meteo).";
        } catch (Exception e) {
            return "Weather lookup failed: " + e.getMessage();
        }
    }

    private String get(String urlStr) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(urlStr).openConnection();
        c.setRequestMethod("GET");
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(7000);
        c.setReadTimeout(10000);
        c.setRequestProperty("User-Agent", "ProjectTitan/1.0");
        int code = c.getResponseCode();
        if (code != 200) throw new RuntimeException("HTTP " + code);
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null && sb.length() < 250000) sb.append(line);
        } finally {
            c.disconnect();
        }
        return sb.toString();
    }
}
