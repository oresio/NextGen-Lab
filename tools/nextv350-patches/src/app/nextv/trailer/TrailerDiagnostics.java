package app.nextv.trailer;

import android.content.Context;

/**
 * Compatibility shim retained for existing runtime call sites.
 * Persistent debug-file and Logcat diagnostics are intentionally disabled.
 */
public final class TrailerDiagnostics {
    private TrailerDiagnostics() {}

    public static void install(Context context) {}
    public static void installFromRuntime() {}
    public static void log(Context context, String message) {}
    public static void error(Context context, String message, Throwable error) {}
}
