package app.nextv.trailer;

import android.util.Log;
import java.util.LinkedHashMap;
import java.util.Map;

/** Associates a focused VOD model with the ScaffoldBackground identifier and its trailer ID. */
public final class TrailerSelectionRegistry {
    private static final String TAG = "NexTvTrailer";
    private static volatile Object LAST_VOD_MODEL;
    private static volatile String LAST_VOD_BACKDROP;
    private static volatile String LAST_VOD_IDENTIFIER;
    private static volatile Object LAST_LOADED_VOD_STATE;
    private static volatile String LAST_LOADED_VOD_IDENTIFIER;
    private static volatile boolean STATE_RESTORE_PENDING;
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
            LAST_VOD_MODEL = modelOrTrailer;
            LAST_VOD_BACKDROP = readBackdrop(modelOrTrailer);
            LAST_VOD_IDENTIFIER = modelKey != null ? modelKey : suppliedKey;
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

    /**
     * Adds the movie/series release year to the same caption row that already
     * displays the TMDB rating and genres below the synopsis.
     */
    public static void appendReleaseYear(Object background, Object model) {
        if (background == null || model == null) return;
        try {
            Object date = model.getClass().getMethod("i0").invoke(model);
            if (date == null) return;
            Object yearValue = date.getClass().getMethod("j").invoke(date);
            if (!(yearValue instanceof Number)) return;
            String year = String.valueOf(((Number) yearValue).intValue());
            Object captionsValue = background.getClass().getMethod("S").invoke(background);
            if (!(captionsValue instanceof java.util.List)) return;
            java.util.List<?> captions = (java.util.List<?>) captionsValue;
            if (captions.contains(year)) return;
            try {
                @SuppressWarnings("unchecked")
                java.util.List<Object> mutable = (java.util.List<Object>) captions;
                mutable.add(year);
                Log.i(TAG, "Release year appended to mutable hero metadata row: " + year);
                return;
            } catch (Throwable immutableCaptions) {
                // Some NexTv builds wrap captions in an immutable collection.
            }
            java.util.ArrayList<Object> updated = new java.util.ArrayList<Object>(captions);
            updated.add(year);
            for (java.lang.reflect.Field field : background.getClass().getDeclaredFields()) {
                if (java.util.List.class.isAssignableFrom(field.getType())) {
                    field.setAccessible(true);
                    field.set(background, updated);
                    Log.i(TAG, "Release year appended to hero metadata row: " + year);
                    return;
                }
            }
            Log.w(TAG, "Could not locate hero captions field to append release year");
        } catch (Throwable error) {
            Log.w(TAG, "Could not append release year to hero metadata", error);
        }
    }

    /**
     * A new VOD background build means the selected card is changing.
     * Invalidate the previous complete Loaded snapshot immediately, before
     * the asynchronous builder can briefly emit None. This prevents the old
     * title from being restored over the newly selected card.
     */
    public static void beginVODSelection() {
        LAST_LOADED_VOD_STATE = null;
        LAST_LOADED_VOD_IDENTIFIER = null;
        STATE_RESTORE_PENDING = false;
        Log.i(TAG, "New VOD selection build started; stale Loaded snapshot invalidated");
    }

    /** Remember the complete Loaded scaffold state, not just its player model. */
    public static void rememberLoadedState(Object background) {
        if (background == null || !"tc.j$c$b".equals(background.getClass().getName())) return;
        try {
            Object identifier = background.getClass().getMethod("a").invoke(background);
            String loadedKey = key(identifier);
            if (loadedKey == null || !loadedKey.equals(LAST_VOD_IDENTIFIER)) return;
            LAST_LOADED_VOD_STATE = background;
            LAST_LOADED_VOD_IDENTIFIER = loadedKey;
            STATE_RESTORE_PENDING = false;
            Log.i(TAG, "Complete VOD Loaded state retained for navigation return: " + loadedKey);
        } catch (Throwable error) {
            Log.w(TAG, "Could not retain complete VOD Loaded state", error);
        }
    }

    public static Object findLastLoadedVodState() {
        Object state = LAST_LOADED_VOD_STATE;
        String identifier = LAST_LOADED_VOD_IDENTIFIER;
        return state != null && identifier != null && identifier.equals(LAST_VOD_IDENTIFIER)
                ? state : null;
    }

    public static synchronized boolean beginStateRestore() {
        if (STATE_RESTORE_PENDING || findLastLoadedVodState() == null) return false;
        STATE_RESTORE_PENDING = true;
        return true;
    }

    public static synchronized void finishStateRestore() {
        STATE_RESTORE_PENDING = false;
    }

    /** Last successfully built VOD selection, used only while the VOD state emits None. */
    public static Object findLastVodModel() {
        return LAST_VOD_MODEL;
    }

    public static String findLastVodBackdrop() {
        return LAST_VOD_BACKDROP;
    }

    private static String readBackdrop(Object model) {
        try {
            Object visual = model.getClass().getMethod("x").invoke(model);
            if (visual == null) return null;
            String[] names = new String[] {
                    "getNonLocalizedBackdrop", "getBackdrop",
                    "getNonLocalizedPoster", "getCover"
            };
            String[] values = new String[names.length];
            for (int i = 0; i < names.length; i++) {
                Object value = visual.getClass().getMethod(names[i]).invoke(visual);
                values[i] = value instanceof String ? (String) value : null;
            }
            return (String) Class.forName("Qd.j").getMethod("f",
                    String[].class).invoke(null, (Object) values);
        } catch (Throwable error) {
            Log.w(TAG, "Could not preserve selected VOD backdrop", error);
            return null;
        }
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
