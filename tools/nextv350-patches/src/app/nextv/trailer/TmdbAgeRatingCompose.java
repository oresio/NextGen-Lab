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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Adds the Portuguese TMDB age classification immediately before the existing
 * rating caption. The selected VOD model already carries its TMDB ID.
 */
public final class TmdbAgeRatingCompose {
    private static final String TAG = "NexTvAgeRating";
    private static final String NO_RATING = "__NO_PT_RATING__";
    private static final Map<String, Object> STATES = new ConcurrentHashMap<String, Object>();
    private static final Map<String, Boolean> IN_FLIGHT = new ConcurrentHashMap<String, Boolean>();
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private TmdbAgeRatingCompose() {}

    /** Called from the existing CaptionView composable before its original text is drawn. */
    public static void maybeRenderAgeRating(Object modifier, String caption, Object composer,
                                             int changed, int defaultMask) {
        if (composer == null || !isSelectedModelRating(caption)) return;
        try {
            Object model = selectedModel();
            if (model == null) return;
            String kind = modelKind(model);
            if (kind == null) return;

            String id = readTmdbId(model);
            String title = id == null ? readTitle(model) : null;
            int year = id == null ? readYear(model) : 0;
            String key = id != null ? kind + ":" + id
                    : kind + ":fallback:" + normalizeTitle(title) + ":" + year;
            if (id == null && (title == null || title.trim().length() == 0)) return;

            Object state = stateFor(key);
            String rating = readState(state); // Snapshot read: completion invalidates this composition.
            if (rating == null || rating.length() == 0) {
                startLookup(model, kind, id, title, year, key, state);
                return;
            }
            if (NO_RATING.equals(rating)) return;

            // Reuse NexTv's own CaptionView so font, baseline, color and spacing stay identical.
            Class<?> captionView = Class.forName("hc.c");
            java.lang.reflect.Method render = captionView.getMethod("c",
                    Class.forName("androidx.compose.ui.e"), String.class,
                    Class.forName("h0.l"), int.class, int.class);
            render.invoke(null, modifier, rating, composer, Integer.valueOf(0), Integer.valueOf(0));
        } catch (Throwable error) {
            Log.w(TAG, "Could not compose Portuguese age classification", error);
        }
    }

    private static Object selectedModel() throws Exception {
        Class<?> registry = Class.forName("app.nextv.trailer.TrailerSelectionRegistry");
        return registry.getMethod("findLastVodModel").invoke(null);
    }

    private static boolean isSelectedModelRating(String caption) {
        if (caption == null) return false;
        String normalized = caption.trim().replace(',', '.');
        if (!normalized.matches("(?:10(?:\\.0{1,2})?|[0-9](?:\\.[0-9]{1,2})?)")) return false;
        try {
            Object model = selectedModel();
            if (model == null) return false;
            Object wrapped = invoke(model, "X");
            Object raw = unwrap(wrapped, 0);
            if (!(raw instanceof Number)) return false;
            double expected = ((Number) raw).doubleValue();
            double displayed = Double.parseDouble(normalized);
            return expected >= 0.0d && expected <= 10.0d
                    && Math.abs(displayed - expected) < 0.006d;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String modelKind(Object model) {
        String name = model.getClass().getName();
        if ("md.c".equals(name)) return "movie";
        if ("md.d".equals(name)) return "tv";
        return null;
    }

    private static String readTmdbId(Object model) {
        try {
            Object value = unwrap(invoke(model, "Z"), 0);
            if (value instanceof Number) {
                long id = ((Number) value).longValue();
                return id > 0 ? String.valueOf(id) : null;
            }
            if (value instanceof String) {
                String id = ((String) value).trim();
                return id.matches("[0-9]{1,12}") ? id : null;
            }
        } catch (Throwable error) {
            Log.w(TAG, "TMDB ID unavailable on selected VOD model; title fallback will be used", error);
        }
        return null;
    }

    private static String readTitle(Object model) {
        try {
            Object value = unwrap(invoke(model, "getName"), 0);
            if (value instanceof String) return ((String) value).trim();
        } catch (Throwable error) {
            Log.w(TAG, "Could not read VOD title for TMDB fallback", error);
        }
        return null;
    }

    private static int readYear(Object model) {
        try {
            Object date = invoke(model, "i0");
            Object value = invoke(date, "j");
            return value instanceof Number ? ((Number) value).intValue() : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static Object stateFor(String key) throws Exception {
        Object current = STATES.get(key);
        if (current != null) return current;
        Class<?> stateKt = Class.forName("androidx.compose.runtime.SnapshotStateKt");
        Object policy = stateKt.getMethod("structuralEqualityPolicy").invoke(null);
        Class<?> policyClass = Class.forName("androidx.compose.runtime.SnapshotMutationPolicy");
        Object created = stateKt.getMethod("mutableStateOf", Object.class, policyClass)
                .invoke(null, "", policy);
        Object previous = STATES.putIfAbsent(key, created);
        return previous == null ? created : previous;
    }

    private static String readState(Object state) throws Exception {
        Object value = state.getClass().getMethod("getValue").invoke(state);
        return value instanceof String ? (String) value : null;
    }

    private static void writeState(Object state, String value) {
        try {
            state.getClass().getMethod("setValue", Object.class).invoke(state, value);
        } catch (Throwable error) {
            Log.w(TAG, "Could not publish age classification to Compose state", error);
        }
    }

    private static void startLookup(final Object model, final String kind, final String id,
                                    final String title, final int year, final String key,
                                    final Object state) {
        if (IN_FLIGHT.putIfAbsent(key, Boolean.TRUE) != null) return;
        EXECUTOR.execute(new Runnable() {
            @Override public void run() {
                try {
                    String result = resolvePortugueseRating(kind, id, title, year);
                    writeState(state, result == null ? NO_RATING : result);
                    Log.i(TAG, "Portuguese age classification lookup finished for " + key
                            + "; result=" + (result == null ? "not supplied by TMDB" : result));
                } catch (Throwable error) {
                    Log.w(TAG, "Portuguese age classification lookup failed for " + key, error);
                    // Keep the empty state on transient failures; a later recomposition can retry.
                } finally {
                    IN_FLIGHT.remove(key);
                }
            }
        });
    }

    private static String resolvePortugueseRating(String kind, String id, String title, int year)
            throws Exception {
        String apiKey = readApiKey();
        if (apiKey == null) return null;
        String resolvedId = id;
        if (resolvedId == null) resolvedId = searchTmdbId(kind, title, year, apiKey);
        if (resolvedId == null) return null;
        JSONObject body = request("https://api.themoviedb.org/3/" + kind + "/" + resolvedId
                + ( "movie".equals(kind) ? "/release_dates" : "/content_ratings")
                + "?api_key=" + enc(apiKey));
        if (body == null) return null;
        JSONArray results = body.optJSONArray("results");
        if (results == null) return null;
        for (int i = 0; i < results.length(); i++) {
            JSONObject region = results.optJSONObject(i);
            if (region == null || !"PT".equalsIgnoreCase(region.optString("iso_3166_1", ""))) continue;
            if ("movie".equals(kind)) {
                JSONArray dates = region.optJSONArray("release_dates");
                if (dates == null) continue;
                for (int j = 0; j < dates.length(); j++) {
                    JSONObject release = dates.optJSONObject(j);
                    if (release == null) continue;
                    String certification = release.optString("certification", "").trim();
                    if (certification.length() > 0) return certification;
                }
            } else {
                String rating = region.optString("rating", "").trim();
                if (rating.length() > 0) return rating;
            }
        }
        return null;
    }

    private static String searchTmdbId(String kind, String title, int year, String apiKey)
            throws Exception {
        if (title == null || title.trim().length() == 0) return null;
        String normalized = normalizeTitle(title);
        if (normalized.length() == 0) return null;
        String endpoint = "movie".equals(kind) ? "search/movie" : "search/tv";
        String query = "https://api.themoviedb.org/3/" + endpoint + "?api_key=" + enc(apiKey)
                + "&query=" + enc(normalized) + "&include_adult=false&language=pt-PT";
        if (year > 0) query += ("movie".equals(kind) ? "&primary_release_year=" : "&first_air_date_year=") + year;
        JSONObject body = request(query);
        JSONArray results = body == null ? null : body.optJSONArray("results");
        if (results == null) return null;
        String wanted = normalizeTitle(title);
        JSONObject best = null;
        int bestScore = -1;
        for (int i = 0; i < results.length(); i++) {
            JSONObject item = results.optJSONObject(i);
            if (item == null) continue;
            String candidate = item.optString("title",
                    item.optString("name", item.optString("original_title", item.optString("original_name", ""))));
            String original = item.optString("original_title", item.optString("original_name", candidate));
            boolean titleMatch = wanted.equals(normalizeTitle(candidate))
                    || wanted.equals(normalizeTitle(original));
            if (!titleMatch) continue;
            String date = item.optString("release_date", item.optString("first_air_date", ""));
            boolean hasCandidateYear = date.length() >= 4;
            boolean yearMatch = year <= 0 || !hasCandidateYear
                    || date.substring(0, 4).equals(String.valueOf(year));
            if (!yearMatch) continue;
            int score = 100 + (year > 0 && hasCandidateYear ? 50 : 0);
            if (score > bestScore) { best = item; bestScore = score; }
        }
        if (best == null) return null;
        int resultId = best.optInt("id", 0);
        return resultId > 0 ? String.valueOf(resultId) : null;
    }

    /** Removes leading articles only; the display title is never modified. */
    static String normalizeTitle(String title) {
        if (title == null) return "";
        String value = title.trim();
        // The IPTV title can include the release year, e.g. "Matrix (1999)".
        // Keep the year in the dedicated year field; never send it as part of the title query.
        value = value.replaceFirst("(?iu)\\\\s*[\\\\[(]\\\\s*(?:18|19|20|21)\\\\d{2}\\\\s*[\\\\])]\\\\s*$", "").trim();
        String articles = "(?iu)^(?:the|a|an|o|os|as|um|uma|uns|umas|el|la|los|las|un|una|le|les|der|die|das|ein|eine|il|lo|gli|i)\\\\s+";
        while (value.matches("(?iu)^(?:the|a|an|o|os|as|um|uma|uns|umas|el|la|los|las|un|una|le|les|der|die|das|ein|eine|il|lo|gli|i)\\\\s+.*")) {
            value = value.replaceFirst(articles, "").trim();
        }
        return value;
    }

    private static String readApiKey() {
        try {
            Object value = Class.forName("ge.L").getMethod("d").invoke(null);
            if (value instanceof String && ((String) value).trim().length() > 0)
                return ((String) value).trim();
        } catch (Throwable error) {
            Log.w(TAG, "NexTv TMDB API key provider unavailable", error);
        }
        return null;
    }

    private static JSONObject request(String url) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(9000);
            connection.setReadTimeout(11000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "NexTv/3.5.0 AndroidTV");
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                Log.w(TAG, "TMDB age-rating request HTTP " + status);
                return null;
            }
            return new JSONObject(readAll(connection.getInputStream()));
        } catch (Throwable error) {
            Log.w(TAG, "TMDB age-rating request failed", error);
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String enc(String value) throws Exception {
        return URLEncoder.encode(value, "UTF-8");
    }

    private static String readAll(InputStream input) throws Exception {
        StringBuilder out = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) out.append(line);
        }
        return out.toString();
    }

    private static Object invoke(Object target, String method) throws Exception {
        if (target == null) return null;
        try { return target.getClass().getMethod(method).invoke(target); }
        catch (NoSuchMethodException missing) {
            java.lang.reflect.Method declared = target.getClass().getDeclaredMethod(method);
            declared.setAccessible(true);
            return declared.invoke(target);
        }
    }

    private static Object unwrap(Object value, int depth) {
        if (value == null || depth > 3) return value;
        if (value instanceof Number || value instanceof String) return value;
        String[] methods = {"getValue", "unbox-impl", "component1"};
        for (String method : methods) {
            try {
                Object nested = invoke(value, method);
                if (nested != null && nested != value) return unwrap(nested, depth + 1);
            } catch (Throwable ignored) {}
        }
        for (java.lang.reflect.Field field : value.getClass().getDeclaredFields()) {
            try {
                if (field.getType().isPrimitive() || Number.class.isAssignableFrom(field.getType())
                        || String.class.equals(field.getType())) {
                    field.setAccessible(true);
                    Object nested = field.get(value);
                    if (nested != null && nested != value) return unwrap(nested, depth + 1);
                }
            } catch (Throwable ignored) {}
        }
        return value;
    }
}
