
package com.balin3d;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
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
import java.util.LinkedHashMap;
import java.util.Map;

public class IptvBridge {

    private final Context context;

    public IptvBridge(Context context) {
        this.context = context;
    }

    @JavascriptInterface
    public void openStreamingService(String service) {
        String[] packageNames;
        String website;

        switch (service == null ? "" : service.toLowerCase(java.util.Locale.ROOT)) {
            case "netflix":
                packageNames = new String[] {
                        "com.netflix.ninja",
                        "com.netflix.mediaclient"
                };
                website = "https://www.netflix.com/";
                break;
            case "prime":
                packageNames = new String[] {
                        "com.amazon.amazonvideo.livingroom",
                        "com.amazon.firebat",
                        "com.amazon.avod",
                        "com.amazon.avod.thirdpartyclient"
                };
                website = "https://www.primevideo.com/";
                break;
            case "disney":
                packageNames = new String[] {
                        "com.disney.disneyplus"
                };
                website = "https://www.disneyplus.com/";
                break;
            case "paramount":
                packageNames = new String[] {
                        "com.cbs.ott",
                        "com.cbs.app",
                        "com.cbs.ca"
                };
                website = "https://www.paramountplus.com/";
                break;
            case "hulu":
                packageNames = new String[] {
                        "com.hulu.livingroomplus",
                        "com.hulu.plus"
                };
                website = "https://www.hulu.com/";
                break;
            case "peacock":
                packageNames = new String[] {
                        "com.peacocktv.peacockandroid",
                        "com.peacock.peacockfiretv"
                };
                website = "https://www.peacocktv.com/";
                break;
            default:
                return;
        }

        for (String packageName : packageNames) {
            try {
                Intent appIntent = context.getPackageManager()
                        .getLaunchIntentForPackage(packageName);
                if (appIntent != null) {
                    context.startActivity(appIntent);
                    return;
                }
            } catch (Exception ignored) {
                // Try the next official app variant, then the service website.
            }
        }

        try {
            Intent webIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(website));
            webIntent.addCategory(Intent.CATEGORY_BROWSABLE);
            context.startActivity(webIntent);
        } catch (Exception ignored) {
            // No compatible browser or streaming app is available on this device.
        }
    }

    @JavascriptInterface
    public String loadPlaylist(String address) {
        try {
            if (address == null || address.trim().isEmpty()) return "[]";
            return parseM3U(fetch(address.trim())).toString();
        } catch (Exception e) {
            return "[]";
        }
    }

    @JavascriptInterface
    public String loadXtream(String server, String username, String password) {
        try {
            String base = server.trim().replaceAll("/+$", "");
            String auth = base + "/player_api.php?username="
                    + enc(username) + "&password=" + enc(password);

            JSONObject account = new JSONObject(fetch(auth));
            JSONObject info = account.optJSONObject("user_info");

            if (info == null ||
                    !"Active".equalsIgnoreCase(info.optString("status"))) {
                return "[]";
            }

            JSONArray result = new JSONArray();

            addStreams(result, base, username, password,
                    "live", "get_live_streams");

            addStreams(result, base, username, password,
                    "movie", "get_vod_streams");

            addStreams(result, base, username, password,
                    "series", "get_series");
            addSeriesEpisodes(result, base, username, password);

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

            String id = item.optString(
                    type.equals("series") ? "series_id" : "stream_id", "");

            if (id.isEmpty()) continue;

            String name = item.optString("name", "Unknown");
            String logo = item.optString("stream_icon",
                    item.optString("cover", ""));
            String group = item.optString("category_name", type);

            String extension = item.optString("container_extension",
                    type.equals("live") ? "ts" : "mp4");

            String path;

            if (type.equals("series")) {
                path = "";
            } else {
                path = server + "/" + type + "/" + enc(user) + "/"
                        + enc(pass) + "/" + id + "." + extension;
            }

            JSONObject channel = new JSONObject();
            channel.put("name", name);
            channel.put("group", group);
            channel.put("logo", logo);
            channel.put("url", path);
            channel.put("type", type);
            channel.put("country", item.optString("country", ""));
            channel.put("language", item.optString("language", ""));

            output.put(channel);
        }
    }


    private void addSeriesEpisodes(JSONArray output, String server,
            String user, String pass) throws Exception {
        String api = server + "/player_api.php?username=" + enc(user)
                + "&password=" + enc(pass) + "&action=get_series";
        JSONArray series = new JSONArray(fetch(api));

        for (int i = 0; i < series.length(); i++) {
            JSONObject show = series.optJSONObject(i);
            if (show == null) continue;
            String seriesId = show.optString("series_id", "");
            if (seriesId.isEmpty()) continue;

            String infoUrl = server + "/player_api.php?username=" + enc(user)
                    + "&password=" + enc(pass) + "&action=get_series_info"
                    + "&series_id=" + enc(seriesId);
            JSONObject details = new JSONObject(fetch(infoUrl));
            JSONObject seasons = details.optJSONObject("episodes");
            if (seasons == null) continue;

            java.util.Iterator<String> keys = seasons.keys();
            while (keys.hasNext()) {
                String season = keys.next();
                JSONArray episodes = seasons.optJSONArray(season);
                if (episodes == null) continue;

                for (int j = 0; j < episodes.length(); j++) {
                    JSONObject episode = episodes.optJSONObject(j);
                    if (episode == null) continue;
                    String id = episode.optString("id", "");
                    if (id.isEmpty()) continue;
                    String ext = episode.optString("container_extension", "mp4");
                    String title = episode.optString("title",
                            episode.optString("name", "Episode " + (j + 1)));
                    JSONObject item = new JSONObject();
                    item.put("name", show.optString("name", "Series")
                            + " - " + title);
                    item.put("group", show.optString("category_name", "Series"));
                    item.put("logo", show.optString("cover", ""));
                    item.put("url", server + "/series/" + enc(user) + "/"
                            + enc(pass) + "/" + id + "." + ext);
                    item.put("type", "series");
                    item.put("seriesId", seriesId);
                    item.put("season", season);
                    output.put(item);
                }
            }
        }
    }

    @JavascriptInterface
    public String loadStalker(String portal, String rawMac) {
        try {
            String base = stalkerBase(portal);
            String mac = normalizeMac(rawMac);
            if (base.isEmpty() || mac.isEmpty()) return "[]";
            Map<String, String> headers = stalkerHeaders(mac, "");
            String handshake = fetchWithHeaders(
                    base + "/server/load.php?type=stb&action=handshake&token=&JsHttpRequest=1-xml",
                    headers);
            String token = new JSONObject(cleanJson(handshake))
                    .optJSONObject("js") == null ? "" :
                    new JSONObject(cleanJson(handshake)).optJSONObject("js").optString("token", "");
            if (token.isEmpty()) return "[]";
            headers.put("Authorization", "Bearer " + token);
            String body = fetchWithHeaders(
                    base + "/server/load.php?type=itv&action=get_all_channels&JsHttpRequest=1-xml",
                    headers);
            JSONObject js = new JSONObject(cleanJson(body)).optJSONObject("js");
            JSONArray data = js == null ? null : js.optJSONArray("data");
            if (data == null) return "[]";
            JSONArray result = new JSONArray();
            int limit = Math.min(data.length(), 2500);
            for (int i = 0; i < limit; i++) {
                JSONObject ch = data.optJSONObject(i);
                if (ch == null) continue;
                String cmd = ch.optString("cmd", "").trim();
                if (cmd.startsWith("ffmpeg ")) cmd = cmd.substring(7).trim();
                if (cmd.startsWith("ffrt ")) cmd = cmd.substring(5).trim();
                if (cmd.isEmpty()) {
                    String id = ch.optString("id", "");
                    if (id.isEmpty() || "null".equals(id)) continue;
                    cmd = "/ch/" + id;
                }
                String name = ch.optString("name", "Channel " + (i + 1)).trim();
                JSONObject item = new JSONObject();
                item.put("name", name.isEmpty() ? "Channel " + (i + 1) : name);
                item.put("group", ch.optString("tv_genre_name", "Stalker"));
                item.put("logo", ch.optString("logo", ""));
                item.put("url", "");
                item.put("type", "live");
                item.put("stalkerPortal", base);
                item.put("stalkerMac", mac);
                item.put("stalkerCmd", cmd);
                result.put(item);
            }
            return result.toString();
        } catch (Exception e) {
            return "[]";
        }
    }

    @JavascriptInterface
    public String resolveStalker(String portal, String rawMac, String rawCmd) {
        try {
            String base = stalkerBase(portal);
            String mac = normalizeMac(rawMac);
            String cmd = rawCmd == null ? "" : rawCmd.trim();
            if (cmd.startsWith("ffmpeg ")) cmd = cmd.substring(7).trim();
            if (cmd.startsWith("ffrt ")) cmd = cmd.substring(5).trim();
            if (base.isEmpty() || mac.isEmpty() || cmd.isEmpty()) return "";
            if (cmd.startsWith("http://") || cmd.startsWith("https://")) return cmd;
            Map<String, String> headers = stalkerHeaders(mac, "");
            String handshake = fetchWithHeaders(
                    base + "/server/load.php?type=stb&action=handshake&token=&JsHttpRequest=1-xml",
                    headers);
            JSONObject hs = new JSONObject(cleanJson(handshake)).optJSONObject("js");
            String token = hs == null ? "" : hs.optString("token", "");
            if (token.isEmpty()) return "";
            headers.put("Authorization", "Bearer " + token);
            String body = fetchWithHeaders(
                    base + "/server/load.php?type=itv&action=create_link&cmd="
                            + URLEncoder.encode(cmd, "UTF-8").replace("+", "%20")
                            + "&JsHttpRequest=1-xml",
                    headers);
            JSONObject js = new JSONObject(cleanJson(body)).optJSONObject("js");
            String link = js == null ? "" : js.optString("cmd", "").trim();
            if (link.startsWith("ffmpeg ")) link = link.substring(7).trim();
            if (link.startsWith("ffrt ")) link = link.substring(5).trim();
            if (!link.startsWith("http://") && !link.startsWith("https://")) return "";
            return link;
        } catch (Exception e) {
            return "";
        }
    }

    private Map<String, String> stalkerHeaders(String mac, String token) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("User-Agent", "Mozilla/5.0 (QtEmbedded; U; Linux; C)");
        headers.put("Accept", "*/*");
        headers.put("Cookie", "mac=" + mac + "; stb_lang=en; timezone=UTC");
        if (token != null && !token.isEmpty()) headers.put("Authorization", "Bearer " + token);
        return headers;
    }

    private String fetchWithHeaders(String address, Map<String, String> headers)
            throws Exception {
        HttpURLConnection connection =
                (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(20000);
        connection.setReadTimeout(60000);
        connection.setInstanceFollowRedirects(true);
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            connection.setRequestProperty(entry.getKey(), entry.getValue());
        }
        try {
            return readResponse(connection);
        } finally {
            connection.disconnect();
        }
    }

    private String cleanJson(String value) {
        String clean = value == null ? "" : value.trim();
        while (clean.startsWith("\uFEFF")) clean = clean.substring(1).trim();
        return clean;
    }

    private String normalizeMac(String raw) {
        String hex = raw == null ? "" : raw.toUpperCase(java.util.Locale.ROOT).replaceAll("[^0-9A-F]", "");
        if (hex.length() != 12) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 12; i += 2) {
            if (sb.length() > 0) sb.append(':');
            sb.append(hex, i, i + 2);
        }
        return sb.toString();
    }

    private String stalkerBase(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) return "";
        if (!value.startsWith("http://") && !value.startsWith("https://")) {
            value = "http://" + value;
        }
        int query = value.indexOf('?');
        if (query >= 0) value = value.substring(0, query);
        int hash = value.indexOf('#');
        if (hash >= 0) value = value.substring(0, hash);
        while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        String lower = value.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith("/server/load.php")) {
            value = value.substring(0, value.length() - "/server/load.php".length());
        } else if (lower.endsWith("/portal.php")) {
            value = value.substring(0, value.length() - "/portal.php".length());
        } else if (lower.endsWith("/stalker_portal/c")) {
            value = value.substring(0, value.length() - 2);
        } else if (lower.endsWith("/c")) {
            value = value.substring(0, value.length() - 2);
        }
        while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        return value;
    }

    private JSONArray parseM3U(String content) throws Exception {
        JSONArray result = new JSONArray();

        String name = "Channel";
        String group = "Live";
        String logo = "";
        String country = "";
        String language = "";
        String tvgId = "";

        for (String line : content.split("\\r?\\n")) {
            line = line.trim();

            if (line.startsWith("#EXTINF")) {
                int comma = line.lastIndexOf(',');
                name = comma >= 0
                        ? line.substring(comma + 1).trim()
                        : "Channel";

                group = getAttribute(line, "group-title");
                logo = getAttribute(line, "tvg-logo");
                country = getAttribute(line, "tvg-country");
                language = getAttribute(line, "tvg-language");
                tvgId = getAttribute(line, "tvg-id");

            } else if (!line.isEmpty() && !line.startsWith("#")) {
                JSONObject item = new JSONObject();

                item.put("name", name);
                item.put("group", group.isEmpty() ? "Live" : group);
                item.put("logo", logo);
                item.put("url", line);
                item.put("country", country);
                item.put("language", language);
                item.put("tvgId", tvgId);
                item.put("type", detectType(name, group, line));

                result.put(item);

                name = "Channel";
                group = "Live";
                logo = "";
                country = "";
                language = "";
                tvgId = "";
            }
        }

        return result;
    }

    private String detectType(String name, String group, String url) {
        String value = (name + " " + group + " " + url).toLowerCase();

        if (value.contains("series") || value.contains("tv show")
                || value.contains("مسلسل")) return "series";

        if (value.contains("movie") || value.contains("film")
                || value.contains("vod") || value.contains("فيلم")) {
            return "movie";
        }

        if (value.contains("kids") || value.contains("cartoon")
                || value.contains("children") || value.contains("أطفال")) {
            return "kids";
        }

        if (value.contains("sport") || value.contains("sports")
                || value.contains("رياضة")) return "sport";

        if (value.contains("news") || value.contains("أخبار")) {
            return "news";
        }

        return "live";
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

        connection.setConnectTimeout(20000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("User-Agent", "B-ALIN-3D");

        try {
            return readResponse(connection);
        } finally {
            connection.disconnect();
        }
    }

    private String readResponse(HttpURLConnection connection)
            throws Exception {

        InputStream stream = connection.getResponseCode() >= 400
                ? connection.getErrorStream()
                : connection.getInputStream();

        if (stream == null) return "";

        BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8));

        StringBuilder result = new StringBuilder();
        String line;

        while ((line = reader.readLine()) != null) {
            result.append(line).append('\n');
        }

        reader.close();
        return result.toString();
    }

    private String enc(String value) throws Exception {
        return URLEncoder.encode(value, "UTF-8");
    }

    @JavascriptInterface
    public void playChannel(String streamUrl, String title) {
        if (streamUrl == null || streamUrl.trim().isEmpty()) return;

        Intent intent = new Intent(context, PlayerActivity.class);
        intent.putExtra("url", streamUrl);
        intent.putExtra("title", title);
        context.startActivity(intent);
    }
}
