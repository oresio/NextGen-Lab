package app.nextv.trailer;

import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Resolves the selected NexTv VOD model to its TMDB YouTube trailer key. */
public final class TmdbTrailerResolver {
    private static final String TAG = "NexTvTrailer";
    private static final Map<String, String> CACHE = new ConcurrentHashMap<String, String>();

    private TmdbTrailerResolver() {}

    public static String resolve(Object model) {
        if (model == null) return null;
        HttpURLConnection connection = null;
        try {
            String className = model.getClass().getName();
            final String kind;
            if ("md.c".equals(className)) kind = "movie";
            else if ("md.d".equals(className)) kind = "tv";
            else {
                Log.w(TAG, "TMDB trailer: unsupported VOD model " + className);
                return null;
            }

            Object tmdbId = model.getClass().getMethod("Z").invoke(model);
            if (tmdbId == null || !"Xc.r$b".equals(tmdbId.getClass().getName())) {
                Log.i(TAG, "TMDB trailer: selected item has no known TMDB ID");
                return null;
            }
            Object value = tmdbId.getClass().getMethod("getValue").invoke(tmdbId);
            if (!(value instanceof Number)) return null;
            String id = String.valueOf(((Number) value).longValue());
            String cacheKey = kind + ":" + id;
            String cached = CACHE.get(cacheKey);
            if (cached != null) return cached;

            // Reuse NexTv's own injected TMDB API key; never embed a second key.
            Object keyValue = Class.forName("ge.L").getMethod("d").invoke(null);
            if (!(keyValue instanceof String) || ((String) keyValue).length() == 0) {
                Log.e(TAG, "TMDB trailer: NexTv API key provider returned no key");
                return null;
            }
            String apiKey = (String) keyValue;

            String[][] languages = new String[][] {
                {"pt-PT", "pt", "PT"},
                {"pt-BR", "pt", "BR"},
                {"en-US", "en", "US"}
            };
            for (String[] language : languages) {
                String query = "https://api.themoviedb.org/3/" + kind + "/" + id
                        + "/videos?api_key=" + URLEncoder.encode(apiKey, "UTF-8")
                        + "&language=" + URLEncoder.encode(language[0], "UTF-8");
                connection = (HttpURLConnection) new URL(query).openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(12000);
                connection.setInstanceFollowRedirects(true);
                connection.setRequestProperty("Accept", "application/json");
                connection.setRequestProperty("User-Agent", "NexTv/3.5.0 AndroidTV");
                int status = connection.getResponseCode();
                if (status < 200 || status >= 300) {
                    Log.w(TAG, "TMDB trailer request returned HTTP " + status + " for " + kind + "/" + id);
                    connection.disconnect();
                    connection = null;
                    continue;
                }
                String body = readAll(connection.getInputStream());
                connection.disconnect();
                connection = null;
                String trailer = selectTrailer(new JSONObject(body).optJSONArray("results"),
                        language[1], language[2]);
                if (trailer != null) {
                    CACHE.put(cacheKey, trailer);
                    Log.i(TAG, "TMDB trailer resolved for " + kind + "/" + id
                            + " language=" + language[0]);
                    return trailer;
                }
            }
            Log.i(TAG, "TMDB has no Portuguese or English YouTube trailer for " + kind + "/" + id);
        } catch (Throwable error) {
            Log.e(TAG, "TMDB trailer resolution failed", error);
        } finally {
            if (connection != null) connection.disconnect();
        }
        return null;
    }

    private static String readAll(InputStream input) throws Exception {
        StringBuilder result = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) result.append(line);
        }
        return result.toString();
    }

    private static String selectTrailer(JSONArray results, String language, String country) {
        if (results == null) return null;
        JSONObject best = null;
        int bestScore = Integer.MIN_VALUE;
        String bestDate = "";
        for (int i = 0; i < results.length(); i++) {
            JSONObject item = results.optJSONObject(i);
            if (item == null) continue;
            if (!"YouTube".equalsIgnoreCase(item.optString("site"))
                    || !"Trailer".equalsIgnoreCase(item.optString("type"))) continue;
            String key = item.optString("key", "");
            if (key.length() < 6) continue;
            String iso = item.optString("iso_639_1", "").toLowerCase(Locale.ROOT);
            String region = item.optString("iso_3166_1", "").toUpperCase(Locale.ROOT);
            if (!language.equals(iso)) continue;
            if (!"en".equals(language) && country.length() > 0 && region.length() > 0
                    && !country.equals(region)) continue;

            int score = 0;
            if (country.equals(region)) score += 1000;
            if (item.optBoolean("official", false)) score += 100;
            score += Math.min(2160, item.optInt("size", 0)) / 20;
            String date = item.optString("published_at", "");
            if (score > bestScore || (score == bestScore && date.compareTo(bestDate) > 0)) {
                best = item;
                bestScore = score;
                bestDate = date;
            }
        }
        return best == null ? null : best.optString("key", null);
    }
}
