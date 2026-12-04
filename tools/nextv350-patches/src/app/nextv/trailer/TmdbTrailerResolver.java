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
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Resolves a NexTv VOD model to the best available YouTube trailer key from TMDB /videos. */
public final class TmdbTrailerResolver {
    private static final String TAG = "NexTvTrailer";
    private static final Map<String, String> CACHE = new ConcurrentHashMap<String, String>();
    private static final String DETAILS_LOCALE = "pt-PT";
    private static final String VIDEO_LANGUAGES = "pt,en,null";

    private TmdbTrailerResolver() {}

    public static String resolve(Object model) {
        if (model == null) return null;
        try {
            String className = model.getClass().getName();
            final String kind;
            if ("md.c".equals(className)) kind = "movie";
            else if ("md.d".equals(className)) kind = "tv";
            else {
                Log.w(TAG, "TMDB /videos: unsupported model " + className);
                return null;
            }

            String id = readTmdbId(model);
            if (id == null) {
                Log.w(TAG, "TMDB /videos: no TMDB id could be read from " + className);
                return null;
            }
            String cacheKey = kind + ":" + id;
            String cached = CACHE.get(cacheKey);
            if (cached != null) return cached;

            Object keyValue = Class.forName("ge.L").getMethod("d").invoke(null);
            if (!(keyValue instanceof String) || ((String) keyValue).trim().length() == 0) {
                Log.e(TAG, "TMDB /videos: NexTv API key provider returned no key");
                return null;
            }
            String apiKey = ((String) keyValue).trim();

            List<JSONObject> videos = new ArrayList<JSONObject>();
            // Keep metadata in Portuguese, but retry video discovery with ISO-639-1
            // language codes and then without a metadata-language restriction.
            appendVideos(videos, requestVideos(kind, id, apiKey, DETAILS_LOCALE));
            if (videos.isEmpty()) {
                Log.i(TAG, "TMDB /videos empty for pt-PT; retrying metadata language en-US");
                appendVideos(videos, requestVideos(kind, id, apiKey, "en-US"));
            }
            if (videos.isEmpty()) {
                Log.i(TAG, "TMDB /videos empty for en-US; retrying without language");
                appendVideos(videos, requestVideos(kind, id, apiKey, null));
            }
            Log.i(TAG, "TMDB /videos accepted candidates=" + videos.size()
                    + " for " + kind + "/" + id);
            String selected = selectTrailer(videos);
            if (selected != null) {
                CACHE.put(cacheKey, selected);
                Log.i(TAG, "TMDB /videos resolved YouTube video for "
                        + kind + "/" + id + "; key=" + selected);
                return selected;
            }
            TrailerDiagnostics.log(null, "TMDB /videos returned no YouTube trailer for " + kind + "/" + id);
            Log.i(TAG, "TMDB /videos contains no playable YouTube Trailer/Teaser after all language fallbacks for " + kind + "/" + id);
        } catch (Throwable error) {
            Log.e(TAG, "TMDB /videos resolution failed", error);
        }
        return null;
    }

    private static String readTmdbId(Object model) {
        try {
            Object wrapped = invokeNoArg(model, "Z");
            TrailerDiagnostics.log(null, "TMDB model ID accessor returned "
                    + (wrapped == null ? "null" : wrapped.getClass().getName()));
            Object value = unwrapValue(wrapped, 0);
            if (value instanceof Number) {
                long id = ((Number) value).longValue();
                if (id > 0) return String.valueOf(id);
            }
            if (value instanceof String) {
                String text = ((String) value).trim();
                if (text.matches("[0-9]{1,12}")) return text;
            }
            TrailerDiagnostics.log(null, "TMDB model ID could not be unwrapped; value="
                    + String.valueOf(value));
        } catch (Throwable error) {
            TrailerDiagnostics.error(null, "Could not read TMDB ID from VOD model", error);
        }
        return null;
    }

    private static Object invokeNoArg(Object target, String name) throws Exception {
        if (target == null) return null;
        try { return target.getClass().getMethod(name).invoke(target); }
        catch (NoSuchMethodException missing) {
            java.lang.reflect.Method method = target.getClass().getDeclaredMethod(name);
            method.setAccessible(true);
            return method.invoke(target);
        }
    }

    private static Object unwrapValue(Object value, int depth) {
        if (value == null || depth > 3) return value;
        if (value instanceof Number || value instanceof String) return value;
        String[] accessors = new String[] {"getValue", "unbox-impl", "component1"};
        for (String accessor : accessors) {
            try {
                Object nested = invokeNoArg(value, accessor);
                if (nested != null && nested != value) return unwrapValue(nested, depth + 1);
            } catch (Throwable ignored) {}
        }
        for (java.lang.reflect.Field field : value.getClass().getDeclaredFields()) {
            try {
                if (field.getType().isPrimitive() || Number.class.isAssignableFrom(field.getType())
                        || String.class.equals(field.getType())) {
                    field.setAccessible(true);
                    Object nested = field.get(value);
                    if (nested != null && nested != value) return unwrapValue(nested, depth + 1);
                }
            } catch (Throwable ignored) {}
        }
        return value;
    }

    private static JSONArray requestVideos(String kind, String id, String apiKey, String language) {
        HttpURLConnection connection = null;
        try {
            String query = "https://api.themoviedb.org/3/" + kind + "/" + id + "/videos"
                    + "?api_key=" + URLEncoder.encode(apiKey, "UTF-8")
                    + "&include_video_language=" + URLEncoder.encode(VIDEO_LANGUAGES, "UTF-8");
            if (language != null) query += "&language=" + URLEncoder.encode(language, "UTF-8");
            connection = (HttpURLConnection) new URL(query).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(12000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "NexTv/3.5.0 AndroidTV");
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                Log.w(TAG, "TMDB /videos HTTP " + status + " for " + kind + "/" + id
                        + (language == null ? " (no language)" : " (" + language + ")"));
                return null;
            }
            JSONObject body = new JSONObject(readAll(connection.getInputStream()));
            return body.optJSONArray("results");
        } catch (Throwable error) {
            Log.w(TAG, "TMDB /videos request failed for " + kind + "/" + id, error);
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static void appendVideos(List<JSONObject> target, JSONArray results) {
        if (results == null) return;
        for (int i = 0; i < results.length(); i++) {
            JSONObject item = results.optJSONObject(i);
            if (item == null) continue;
            String site = item.optString("site", "");
            String type = item.optString("type", "");
            String key = item.optString("key", "");
            if (!"YouTube".equalsIgnoreCase(site)
                    || !key.trim().matches("[A-Za-z0-9_-]{11}")) continue;
            if (!"Trailer".equalsIgnoreCase(type) && !"Teaser".equalsIgnoreCase(type)) continue;
            String language = item.optString("iso_639_1", "");
            if (!("pt".equalsIgnoreCase(language) || "en".equalsIgnoreCase(language)
                    || language.length() == 0 || "null".equalsIgnoreCase(language))) continue;
            boolean duplicate = false;
            for (JSONObject existing : target) {
                if (key.equals(existing.optString("key", ""))) { duplicate = true; break; }
            }
            if (!duplicate) target.add(item);
        }
    }

    private static String selectTrailer(List<JSONObject> videos) {
        if (videos.isEmpty()) return null;
        List<JSONObject> ranked = new ArrayList<JSONObject>(videos);
        Collections.sort(ranked, new Comparator<JSONObject>() {
            @Override public int compare(JSONObject a, JSONObject b) {
                int ranked = Integer.compare(score(b), score(a));
                if (ranked != 0) return ranked;
                return b.optString("published_at", "").compareTo(a.optString("published_at", ""));
            }
        });
        for (JSONObject item : ranked) {
            if ("Trailer".equalsIgnoreCase(item.optString("type", ""))) {
                String key = item.optString("key", "");
                if (key.length() >= 6) return key;
            }
        }
        for (JSONObject item : ranked) {
            String key = item.optString("key", "");
            if (key.length() >= 6) return key;
        }
        return null;
    }

    private static int score(JSONObject item) {
        int score = 0;
        String language = item.optString("iso_639_1", "").toLowerCase(Locale.ROOT);
        if ("pt".equals(language)) score += 3500;
        else if ("en".equals(language)) score += 2500;
        else if (language.length() == 0 || "null".equals(language)) score += 1500;
        if ("Trailer".equalsIgnoreCase(item.optString("type", ""))) score += 1000;
        else if ("Teaser".equalsIgnoreCase(item.optString("type", ""))) score += 500;
        if (item.optBoolean("official", false)) score += 500;
        score += Math.min(2160, item.optInt("size", 0)) / 20;
        score += item.optString("published_at", "").hashCode() & 0x7f;
        return score;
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
}
