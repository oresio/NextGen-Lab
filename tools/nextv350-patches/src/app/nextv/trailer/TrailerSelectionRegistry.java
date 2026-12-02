package app.nextv.trailer;

import android.util.Log;
import java.util.LinkedHashMap;
import java.util.Map;

/** Associates a focused VOD model with the ScaffoldBackground identifier and its trailer ID. */
public final class TrailerSelectionRegistry {
    private static final String TAG = "NexTvTrailer";
    private static final int LIMIT = 128;
    private static final Map<String, Object> MODELS =
            new LinkedHashMap<String, Object>(32, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, Object> e) {
                    return size() > LIMIT;
                }
            };
    private static final Map<String, String> IDS =
            new LinkedHashMap<String, String>(32, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, String> e) {
                    return size() > LIMIT;
                }
            };

    private TrailerSelectionRegistry() {}

    public static void register(Object identifier, Object modelOrTrailer) {
        if (identifier == null && modelOrTrailer == null) return;
        String suppliedKey = key(identifier);
        String modelKey = null;
        String videoId = null;

        if (modelOrTrailer != null
                && ("md.c".equals(modelOrTrailer.getClass().getName())
                    || "md.d".equals(modelOrTrailer.getClass().getName()))) {
            try {
                Object modelIdentifier = modelOrTrailer.getClass().getMethod("a").invoke(modelOrTrailer);
                modelKey = key(modelIdentifier);
            } catch (Throwable error) {
                Log.w(TAG, "Could not read VOD model identifier while registering trailer model", error);
            }
            synchronized (MODELS) {
                if (suppliedKey != null) MODELS.put(suppliedKey, modelOrTrailer);
                if (modelKey != null) MODELS.put(modelKey, modelOrTrailer);
            }
            try {
                Object trailer = modelOrTrailer.getClass().getMethod("Q").invoke(modelOrTrailer);
                if (trailer != null && "md.k$c".equals(trailer.getClass().getName())) {
                    Object value = trailer.getClass().getMethod("getValue").invoke(trailer);
                    if (value instanceof String) videoId = (String) value;
                }
            } catch (Throwable error) {
                Log.d(TAG, "VOD model has no legacy YouTube trailer ID");
            }
        } else if (modelOrTrailer != null && "md.k$c".equals(modelOrTrailer.getClass().getName())) {
            try {
                Object value = modelOrTrailer.getClass().getMethod("getValue").invoke(modelOrTrailer);
                if (value instanceof String) videoId = (String) value;
            } catch (Throwable ignored) {}
        }

        synchronized (IDS) {
            if (videoId != null && videoId.length() > 0) {
                if (suppliedKey != null) IDS.put(suppliedKey, videoId);
                if (modelKey != null) IDS.put(modelKey, videoId);
            }
        }
        Log.i(TAG, "Trailer model registered; suppliedKey=" + suppliedKey
                + "; modelKey=" + modelKey + "; model="
                + (modelOrTrailer == null ? "null" : modelOrTrailer.getClass().getName())
                + "; legacyTrailer=" + (videoId == null ? "none" : "present"));
    }

    public static Object findModel(Object identifier) {
        String lookupKey = key(identifier);
        if (lookupKey == null) return null;
        synchronized (MODELS) { return MODELS.get(lookupKey); }
    }

    public static String find(Object identifier) {
        String lookupKey = key(identifier);
        if (lookupKey == null) return null;
        synchronized (IDS) { return IDS.get(lookupKey); }
    }

    private static String key(Object value) {
        if (value == null) return null;
        try {
            Object unwrapped = value;
            try { unwrapped = value.getClass().getMethod("getValue").invoke(value); }
            catch (Throwable ignored) {}
            if (unwrapped != null) return String.valueOf(unwrapped);
        } catch (Throwable ignored) {}
        return String.valueOf(value);
    }
}
