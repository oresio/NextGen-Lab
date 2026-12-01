package app.nextv.trailer;

import java.util.LinkedHashMap;
import java.util.Map;

/** Associates the focused NexTv VOD card with its TMDB model and legacy trailer ID. */
public final class TrailerSelectionRegistry {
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
        if (identifier == null) return;
        String key = identifier.toString();
        String videoId = null;
        if (modelOrTrailer != null
                && ("md.c".equals(modelOrTrailer.getClass().getName())
                    || "md.d".equals(modelOrTrailer.getClass().getName()))) {
            synchronized (MODELS) { MODELS.put(key, modelOrTrailer); }
            try {
                Object trailer = modelOrTrailer.getClass().getMethod("Q").invoke(modelOrTrailer);
                if (trailer != null && "md.k$c".equals(trailer.getClass().getName())) {
                    Object value = trailer.getClass().getMethod("getValue").invoke(trailer);
                    if (value instanceof String) videoId = (String) value;
                }
            } catch (Throwable ignored) {}
        } else if (modelOrTrailer != null && "md.k$c".equals(modelOrTrailer.getClass().getName())) {
            try {
                Object value = modelOrTrailer.getClass().getMethod("getValue").invoke(modelOrTrailer);
                if (value instanceof String) videoId = (String) value;
            } catch (Throwable ignored) {}
        }
        synchronized (IDS) {
            if (videoId == null || videoId.length() == 0) IDS.remove(key);
            else IDS.put(key, videoId);
        }
    }

    public static Object findModel(Object identifier) {
        if (identifier == null) return null;
        synchronized (MODELS) { return MODELS.get(identifier.toString()); }
    }

    public static String find(Object identifier) {
        if (identifier == null) return null;
        synchronized (IDS) { return IDS.get(identifier.toString()); }
    }
}
