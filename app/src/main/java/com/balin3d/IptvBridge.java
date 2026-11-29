package com.balin3d;

import android.app.Activity;
import android.content.Intent;
import android.webkit.JavascriptInterface;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class IptvBridge {
    private final Activity activity;
    public IptvBridge(Activity activity) { this.activity = activity; }

    @JavascriptInterface
    public String loadPlaylist(String address) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(25000);
            connection.setRequestProperty("User-Agent", "B-ALIN-3D/1.1");
            StringBuilder data = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    connection.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) data.append(line).append('\n');
            }
            JSONArray result = new JSONArray();
            String name = "Channel", group = "LIVE", logo = "";
            for (String line : data.toString().split("\\r?\\n")) {
                line = line.trim();
                if (line.startsWith("#EXTINF")) {
                    int comma = line.lastIndexOf(',');
                    name = comma >= 0 ? line.substring(comma + 1).trim() : "Channel";
                    group = attr(line, "group-title", "LIVE");
                    logo = attr(line, "tvg-logo", "");
                } else if (!line.isEmpty() && !line.startsWith("#")) {
                    JSONObject channel = new JSONObject();
                    channel.put("name", name);
                    channel.put("group", group);
                    channel.put("logo", logo);
                    channel.put("url", line);
                    result.put(channel);
                    name = "Channel"; group = "LIVE"; logo = "";
                }
            }
            return result.toString();
        } catch (Exception e) {
            return "ERROR:" + e.getMessage();
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private String attr(String source, String key, String fallback) {
        java.util.regex.Matcher m = java.util.regex.Pattern
            .compile(key + "=\"([^\"]*)\"", java.util.regex.Pattern.CASE_INSENSITIVE)
            .matcher(source);
        return m.find() ? m.group(1) : fallback;
    }

    @JavascriptInterface
    public void playChannel(String streamUrl, String title) {
        Intent intent = new Intent(activity, PlayerActivity.class);
        intent.putExtra("url", streamUrl);
        intent.putExtra("title", title);
        activity.runOnUiThread(() -> activity.startActivity(intent));
    }
}
