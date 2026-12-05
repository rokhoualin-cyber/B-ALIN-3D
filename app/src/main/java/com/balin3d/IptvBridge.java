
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

public class IptvBridge {

    private final Context context;
    private volatile String lastError = "";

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
    public String getLastError() {
        return lastError;
    }

    private String describeLoadError(Exception error) {
        if (error instanceof java.net.SocketTimeoutException) {
            return "Délai de connexion dépassé. Vérifiez le serveur et réessayez.";
        }
        if (error instanceof java.net.UnknownHostException) {
            return "Serveur introuvable. Vérifiez l’adresse du fournisseur et Internet.";
        }
        if (error instanceof java.io.IOException) {
            return "Le serveur a refusé la connexion ou n’a pas répondu.";
        }
        return "Format de playlist invalide ou réponse du serveur illisible.";
    }

    @JavascriptInterface
    public String loadPlaylist(String address) {
        lastError = "";
        try {
            if (address == null || address.trim().isEmpty()) {
                lastError = "Saisissez l’URL M3U / M3U8.";
                return "[]";
            }
            String trimmed = address.trim();
            if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
                lastError = "L’URL doit commencer par http:// ou https://.";
                return "[]";
            }
            JSONArray items = parseM3U(fetch(trimmed));
            if (items.length() == 0) lastError = "La playlist ne contient aucune chaîne lisible.";
            return items.toString();
        } catch (Exception e) {
            lastError = describeLoadError(e);
            return "[]";
        }
    }

    @JavascriptInterface
    public String loadXtream(String server, String username, String password) {
        lastError = "";
        try {
            if (server == null || server.trim().isEmpty()
                    || username == null || username.trim().isEmpty()
                    || password == null || password.isEmpty()) {
                lastError = "Veuillez saisir le serveur, le nom d’utilisateur et le mot de passe.";
                return "[]";
            }
            String base = server.trim().replaceAll("/+$", "");
            String auth = base + "/player_api.php?username="
                    + enc(username) + "&password=" + enc(password);

            JSONObject account = new JSONObject(fetch(auth));
            JSONObject info = account.optJSONObject("user_info");

            if (info == null ||
                    !"Active".equalsIgnoreCase(info.optString("status").trim())) {
                lastError = "Compte inactif ou identifiants Xtream incorrects.";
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

            if (result.length() == 0) {
                lastError = "Connexion réussie, mais le fournisseur n’a renvoyé aucun contenu.";
            }
            return result.toString();

        } catch (Exception e) {
            lastError = describeLoadError(e);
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
    public String loadStalker(String portal, String mac) {
        lastError = "La connexion Stalker n’est pas encore implémentée dans cette version.";
        return "[]";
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
        connection.setRequestProperty("User-Agent", "HAYDI IPTV PREMIUM");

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
