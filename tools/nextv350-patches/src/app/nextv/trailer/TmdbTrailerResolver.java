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
    private static final String ENGLISH_LOCALE = "en-US";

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
            // Fetch details and videos together first. Keep the dedicated /videos
            // requests as a compatibility fallback because TMDB may omit appended
            // results for some locales or media records.
            appendVideos(videos, requestAppendedVideos(kind, id, apiKey, ENGLISH_LOCALE));
            appendVideos(videos, requestAppendedVideos(kind, id, apiKey, null));
            appendVideos(videos, requestVideos(kind, id, apiKey, ENGLISH_LOCALE));
            appendVideos(videos, requestVideos(kind, id, apiKey, null));
            logCandidates(kind, id, videos);
            String selected = selectTrailer(videos);
            if (selected != null) {
                CACHE.put(cacheKey, selected);
                Log.i(TAG, "TMDB /videos resolved English YouTube trailer for "
                        + kind + "/" + id + "; key=" + selected);
                return selected;
            }
            TrailerDiagnostics.log(null, "TMDB /videos returned no YouTube trailer for " + kind + "/" + id);
            Log.i(TAG, "TMDB /videos contains no playable YouTube Trailer for " + kind + "/" + id);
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

    private static JSONArray requestAppendedVideos(String kind, String id, String apiKey, String language) {
        HttpURLConnection connection = null;
        try {
            String query = "https://api.themoviedb.org/3/" + kind + "/" + id
                    + "?append_to_response=videos&api_key=" + URLEncoder.encode(apiKey, "UTF-8");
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
                Log.w(TAG, "TMDB append_to_response=videos HTTP " + status + " for "
                        + kind + "/" + id + (language == null ? " (no language)" : " (" + language + ")"));
                return null;
            }
            JSONObject body = new JSONObject(readAll(connection.getInputStream()));
            JSONObject videos = body.optJSONObject("videos");
            JSONArray results = videos == null ? null : videos.optJSONArray("results");
            Log.i(TAG, "TMDB append_to_response=videos returned "
                    + (results == null ? 0 : results.length()) + " entries for " + kind + "/" + id);
            return results;
        } catch (Throwable error) {
            Log.w(TAG, "TMDB append_to_response=videos request failed for " + kind + "/" + id, error);
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static JSONArray requestVideos(String kind, String id, String apiKey, String language) {
        HttpURLConnection connection = null;
        try {
            String query = "https://api.themoviedb.org/3/" + kind + "/" + id
                    + "/videos?api_key=" + URLEncoder.encode(apiKey, "UTF-8");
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

    // Keep every YouTube candidate with a usable key until diagnostics and
    // ranking have seen its original TMDB metadata. Filtering language/type
    // here hid valid records (including videos with a missing language field).
    private static void appendVideos(List<JSONObject> target, JSONArray results) {
        if (results == null) return;
        for (int i = 0; i < results.length(); i++) {
            JSONObject item = results.optJSONObject(i);
            if (item == null) continue;
            String site = item.optString("site", "");
            String key = item.optString("key", "");
            if (!"YouTube".equalsIgnoreCase(site) || key.trim().length() < 6) continue;
            boolean duplicate = false;
            for (JSONObject existing : target) {
                if (key.equals(existing.optString("key", ""))) {
                    // Prefer the record with richer metadata when duplicate
                    // keys are returned by appended and dedicated endpoints.
                    if (existing.optString("iso_639_1", "").length() == 0
                            && item.optString("iso_639_1", "").length() > 0) {
                        target.set(target.indexOf(existing), item);
                    }
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) target.add(item);
        }
    }

    private static void logCandidates(String kind, String id, List<JSONObject> videos) {
        for (JSONObject item : videos) {
            Log.d(TAG, "TMDB raw YouTube candidate " + kind + "/" + id
                    + " key=" + item.optString("key", "")
                    + " name=" + item.optString("name", "")
                    + " type=" + item.optString("type", "")
                    + " site=" + item.optString("site", "")
                    + " language=" + item.optString("iso_639_1", "<null>")
                    + " country=" + item.optString("iso_3166_1", "<null>")
                    + " official=" + item.optBoolean("official", false));
        }
    }

    private static String selectTrailer(List<JSONObject> videos) {
        List<JSONObject> ranked = new ArrayList<JSONObject>();
        for (JSONObject item : videos) {
            String language = item.optString("iso_639_1", "");
            String type = item.optString("type", "");
            if (!"en".equalsIgnoreCase(language)) continue;
            if (!"Trailer".equalsIgnoreCase(type) && !"Teaser".equalsIgnoreCase(type)) continue;
            ranked.add(item);
        }
        if (ranked.isEmpty()) return null;
        Collections.sort(ranked, new Comparator<JSONObject>() {
            @Override public int compare(JSONObject a, JSONObject b) {
                return Integer.compare(score(b), score(a));
            }
        });
        String selected = ranked.get(0).optString("key", "");
        return selected.length() >= 6 ? selected : null;
    }

    private static int score(JSONObject item) {
        int score = 0;
        String type = item.optString("type", "").toLowerCase(Locale.ROOT);
        if ("trailer".equals(type)) score += 2000;
        else if ("teaser".equals(type)) score += 1000;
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
