package app.nextv.trailer;

import android.content.Context;
import android.util.Log;

/** Logcat diagnostics for isolating deterministic trailer playback stalls. */
public final class TrailerDiagnostics {
    private static final String TAG = "NexTvTrailerDiag";
    private TrailerDiagnostics() {}

    public static void install(Context context) {
        Log.i(TAG, "DIAGNOSTICS_ACTIVE");
    }
    public static void installFromRuntime() {
        Log.i(TAG, "DIAGNOSTICS_ACTIVE_FROM_RUNTIME");
    }
    public static void log(Context context, String message) {
        Log.i(TAG, message == null ? "null" : message);
    }
    public static void error(Context context, String message, Throwable error) {
        if (error == null) Log.e(TAG, message == null ? "null" : message);
        else Log.e(TAG, message == null ? "null" : message, error);
    }
}
