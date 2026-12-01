package app.nextv.trailer;

import android.util.Log;

/** Safe probe: reads the selected VOD trailer without changing the Compose tree. */
public final class TrailerBridgeProbe {
    private static final String TAG = "NexTvTrailerProbe";
    private TrailerBridgeProbe() {}

    public static void probe(Object state, Object imageModel, Object modifier, Object composer) {
        Log.i(TAG, "probe entered; state=" + type(state)
                + "; image=" + type(imageModel)
                + "; modifier=" + type(modifier)
                + "; composer=" + type(composer));
        try {
            if (state == null) {
                Log.i(TAG, "detail state is null");
                return;
            }
            Object detail = state.getClass().getMethod("P").invoke(state);
            Log.i(TAG, "selected detail=" + type(detail));
            if (detail == null) return;
            Object trailer = detail.getClass().getMethod("Q").invoke(detail);
            Log.i(TAG, "youtubeTrailer=" + type(trailer));
            if (trailer == null) return;
            Object value = trailer.getClass().getMethod("getValue").invoke(trailer);
            Log.i(TAG, "youtubeTrailer ID=" + (value instanceof String ? value : "not a string"));
        } catch (Throwable error) {
            Log.e(TAG, "probe reflection failed", error);
        }
    }

    private static String type(Object value) {
        return value == null ? "null" : value.getClass().getName();
    }
}
