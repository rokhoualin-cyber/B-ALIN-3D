package com.balin3d;

import android.content.Context;
import android.content.Intent;
import android.webkit.JavascriptInterface;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public class IptvBridge {

    private final Context context;

    public IptvBridge(Context context) {
        this.context = context;
    }

    @JavascriptInterface
    public String loadPlaylist(String address) {
        try {
            return parseM3U(fetch(address)).toString();
        } catch (Exception e) {
            return "[]";
        }
    }

    @JavascriptInterface
    public String loadXtream(String server, String username, String password) {
        try {
            String base = server.trim().replaceAll("/+$", "");

            String check = base + "/player_api.php?username="
                    + enc(username) + "&password=" + enc(password);

            JSONObject account = new JSONObject(fetch(check));

            if (!account.has("user_info")) return "[]";

            JSONArray result = new JSONArray();

            addStreams(result, base, username, password,
                    "live", "get_live_streams");

            addStreams(result, base, username, password,
                    "movie", "get_vod_streams");

            return result.toString();

        } catch (Exception e) {
            return "[]";
        }
    }

    private void addStreams(JSONArray output, String server,
            String user, String pass, String type, String action)
            throws Exception {

        String api = server + "/player_api.php?username="
                + enc(user) + "&password=" + enc(pass)
                + "&action=" + action;

        JSONArray items = new JSONArray(fetch(api));

        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.getJSONObject(i);

            String id = item.optString("stream_id", "");
            String name = item.optString("name", "Unknown");
            String logo = item.optString("stream_icon", "");
            String group = item.optString("category_name", type);
            String extension = item.optString("container_extension",
                    type.equals("live") ? "ts" : "mp4");

            String path = server + "/" + type + "/"
                    + enc(user) + "/" + enc(pass) + "/"
                    + id + "." + extension;

            JSONObject channel = new JSONObject();
            channel.put("name", name);
            channel.put("group", group);
            channel.put("logo", logo);
            channel.put("url", path);
            channel.put("type", type);

            output.put(channel);
        }
    }

    private JSONArray parseM3U(String content) throws Exception {
        JSONArray result = new JSONArray();

        String name = "Channel";
        String group = "Live";
        String logo = "";

        for (String line : content.split("\\r?\\n")) {
            line = line.trim();

            if (line.startsWith("#EXTINF")) {
                int comma = line.lastIndexOf(',');
                name = comma >= 0
                        ? line.substring(comma + 1).trim()
                        : "Channel";

                group = getAttribute(line, "group-title");
                logo = getAttribute(line, "tvg-logo");

            } else if (!line.isEmpty() && !line.startsWith("#")) {
                JSONObject item = new JSONObject();
                item.put("name", name);
                item.put("group", group.isEmpty() ? "Live" : group);
                item.put("logo", logo);
                item.put("url", line);
                item.put("type", "live");

                result.put(item);
            }
        }

        return result;
    }

    private String getAttribute(String line, String key) {
        String marker = key + "=\"";
        int start = line.indexOf(marker);

        if (start < 0) return "";

        start += marker.length();
        int end = line.indexOf('"', start);

        return end < 0 ? "" : line.substring(start, end);
    }

    private String fetch(String address) throws Exception {
        HttpURLConnection connection =
                (HttpURLConnection) new URL(address).openConnection();

        connection.setConnectTimeout(15000);
        connection.setReadTimeout(20000);
        connection.setRequestProperty("User-Agent", "B-ALIN-3D");

        try {
            InputStream stream = connection.getInputStream();

            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8));

            StringBuilder result = new StringBuilder();
            String line;

            while ((line = reader.readLine()) != null) {
                result.append(line).append('\n');
            }

            reader.close();
            return result.toString();

        } finally {
            connection.disconnect();
        }
    }

    private String enc(String value) throws Exception {
        return URLEncoder.encode(value, "UTF-8");
    }

    @JavascriptInterface
    public void playChannel(String streamUrl, String title) {
        Intent intent = new Intent(context, PlayerActivity.class);
        intent.putExtra("url", streamUrl);
        intent.putExtra("title", title);
        context.startActivity(intent);
    }
}
