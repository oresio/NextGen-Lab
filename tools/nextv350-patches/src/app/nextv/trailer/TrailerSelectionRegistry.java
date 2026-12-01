package app.nextv.trailer;

import java.util.LinkedHashMap;
import java.util.Map;

/** Associates the focused NexTv VOD card with its YouTube trailer ID. */
public final class TrailerSelectionRegistry {
    private static final int LIMIT = 128;
    private static final Map<String, Object> MODELS = new LinkedHashMap<String, Object>(32, 0.75f, true) {\n                @Override protected boolean removeEldestEntry(Map.Entry<String, Object> e) {\n                    return size() > LIMIT;\n                }\n            };\n    private static final Map<String, String> IDS =
            new LinkedHashMap<String, String>(32, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, String> e) {
                    return size() > LIMIT;
                }
            };

    private TrailerSelectionRegistry() {}

    public static void register(Object identifier, Object trailer) {
        if (identifier == null) return;
        String key = identifier.toString();
        String videoId = null;
        if (trailer != null && "md.k$c".equals(trailer.getClass().getName())) {
            try {
                Object value = trailer.getClass().getMethod("getValue").invoke(trailer);
                if (value instanceof String) videoId = (String) value;
            } catch (Throwable ignored) {
                videoId = null;
            }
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
