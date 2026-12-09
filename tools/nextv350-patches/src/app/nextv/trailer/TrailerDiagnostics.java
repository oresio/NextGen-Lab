package app.nextv.trailer;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Persistent file + Logcat diagnostics for trailer playback stalls. */
public final class TrailerDiagnostics {
    private static final String TAG = "NexTvTrailerDiag";
    private static final long MAX_LOG_BYTES = 4L * 1024L * 1024L;
    private static final ExecutorService FILE_WRITER = Executors.newSingleThreadExecutor();
    private static volatile File logFile;
    private static volatile boolean initialized;
    private static final Object INIT_LOCK = new Object();

    private TrailerDiagnostics() {}

    public static void install(Context context) {
        initialize(context);
        log(context, "DIAGNOSTICS_ACTIVE file=" + (logFile == null ? "UNAVAILABLE" : logFile.getAbsolutePath()));
    }

    public static void installFromRuntime() {
        Log.i(TAG, "DIAGNOSTICS_ACTIVE_FROM_RUNTIME (context initialization pending)");
    }

    private static void initialize(Context context) {
        if (initialized || context == null) return;
        synchronized (INIT_LOCK) {
            if (initialized) return;
            try {
                Context app = context.getApplicationContext();
                File directory = app.getExternalFilesDir(null);
                if (directory == null) directory = app.getFilesDir();
                if (directory != null && (directory.exists() || directory.mkdirs())) {
                    logFile = new File(directory, "NexTvTrailerDiag.log");
                    // Start each app session with a clean log so the latest test is easy to collect.
                    try (FileOutputStream out = new FileOutputStream(logFile, false)) {
                        out.write(("NexTv trailer diagnostics started "
                                + new Date().toString() + "\n").getBytes(StandardCharsets.UTF_8));
                        out.flush();
                    }
                }
            } catch (Throwable error) {
                Log.e(TAG, "Could not initialize diagnostic file", error);
                logFile = null;
            } finally {
                initialized = true;
            }
        }
    }

    public static void log(Context context, String message) {
        write(context, "I", message, null);
    }

    public static void error(Context context, String message, Throwable error) {
        write(context, "E", message, error);
    }

    private static void write(Context context, String level, String message, Throwable error) {
        if (!initialized && context != null) initialize(context);
        String safeMessage = message == null ? "null" : message;
        String line = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
                .format(new Date()) + " " + level + " " + safeMessage;
        if (error != null) line += "\n" + Log.getStackTraceString(error);
        Log.println("E".equals(level) ? Log.ERROR : Log.INFO, TAG, safeMessage);
        final File target = logFile;
        if (target == null) {
            Log.e(TAG, "Diagnostic file unavailable; event remains in Logcat");
            return;
        }
        final String record = line + "\n";
        try {
            FILE_WRITER.execute(new Runnable() {
                @Override public void run() {
                    try {
                        if (target.exists() && target.length() + record.length() > MAX_LOG_BYTES) {
                            File backup = new File(target.getParentFile(), "NexTvTrailerDiag.previous.log");
                            if (backup.exists()) backup.delete();
                            target.renameTo(backup);
                        }
                        try (FileOutputStream out = new FileOutputStream(target, true)) {
                            out.write(record.getBytes(StandardCharsets.UTF_8));
                            out.flush();
                        }
                    } catch (Throwable writeError) {
                        Log.e(TAG, "Diagnostic file write failed: " + target.getAbsolutePath(), writeError);
                    }
                }
            });
        } catch (Throwable queueError) {
            Log.e(TAG, "Diagnostic writer unavailable", queueError);
        }
    }

    public static String getLogFilePath() {
        File file = logFile;
        return file == null ? null : file.getAbsolutePath();
    }
}
