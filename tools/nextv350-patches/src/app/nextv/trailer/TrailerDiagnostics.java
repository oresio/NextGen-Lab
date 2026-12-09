package app.nextv.trailer;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;

import java.io.OutputStream;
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
    private static volatile Uri logUri;
    private static volatile Context appContext;
    private static volatile boolean initialized;
    private static final Object INIT_LOCK = new Object();

    private TrailerDiagnostics() {}

    public static void install(Context context) {
        initialize(context);
        log(context, "DIAGNOSTICS_ACTIVE file=" + (logUri == null ? "UNAVAILABLE" : "Documents/NexTv/NexTvTrailerDiag.log"));
    }

    public static void installFromRuntime() {
        Log.i(TAG, "DIAGNOSTICS_ACTIVE_FROM_RUNTIME (context initialization pending)");
    }

    private static void initialize(Context context) {
        if (initialized || context == null) return;
        synchronized (INIT_LOCK) {
            if (initialized) return;
            try {
                appContext = context.getApplicationContext();
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentResolver resolver = appContext.getContentResolver();
                    String relativePath = Environment.DIRECTORY_DOCUMENTS + "/NexTv/";
                    // Remove the previous session's file so the exported log contains
                    // only the current reproduction and can be found at a stable path.
                    Cursor cursor = resolver.query(
                            MediaStore.Files.getContentUri("external"),
                            new String[] { MediaStore.MediaColumns._ID },
                            MediaStore.MediaColumns.DISPLAY_NAME + "=? AND "
                                    + MediaStore.MediaColumns.RELATIVE_PATH + "=?",
                            new String[] { "NexTvTrailerDiag.log", relativePath }, null);
                    if (cursor != null) {
                        try {
                            while (cursor.moveToNext()) {
                                long id = cursor.getLong(0);
                                Uri old = Uri.withAppendedPath(
                                        MediaStore.Files.getContentUri("external"), String.valueOf(id));
                                resolver.delete(old, null, null);
                            }
                        } finally { cursor.close(); }
                    }
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.MediaColumns.DISPLAY_NAME, "NexTvTrailerDiag.log");
                    values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                    values.put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath);
                    values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                    logUri = resolver.insert(MediaStore.Files.getContentUri("external"), values);
                    if (logUri != null) {
                        try (OutputStream out = resolver.openOutputStream(logUri, "w")) {
                            if (out == null) throw new IllegalStateException("MediaStore returned no output stream");
                            out.write(("NexTv trailer diagnostics started "
                                    + new Date().toString() + "\n").getBytes(StandardCharsets.UTF_8));
                            out.flush();
                        }
                        ContentValues ready = new ContentValues();
                        ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
                        resolver.update(logUri, ready, null, null);
                    }
                } else {
                    throw new IllegalStateException("Public MediaStore diagnostics require Android 10+");
                }
            } catch (Throwable error) {
                Log.e(TAG, "Could not initialize public diagnostic file", error);
                logUri = null;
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
        final Uri target = logUri;
        final Context contextForWrite = appContext;
        if (target == null || contextForWrite == null) {
            Log.e(TAG, "Public diagnostic file unavailable; event remains in Logcat");
            return;
        }
        final String record = line + "\n";
        try {
            FILE_WRITER.execute(new Runnable() {
                @Override public void run() {
                    try {
                        android.content.ContentResolver resolver = contextForWrite.getContentResolver();
                        try (OutputStream out = resolver.openOutputStream(target, "wa")) {
                            if (out == null) throw new IllegalStateException("MediaStore append stream unavailable");
                            out.write(record.getBytes(StandardCharsets.UTF_8));
                            out.flush();
                        }
                    } catch (Throwable writeError) {
                        Log.e(TAG, "MediaStore diagnostic write failed: " + target, writeError);
                    }
                }
            });
        } catch (Throwable queueError) {
            Log.e(TAG, "Diagnostic writer unavailable", queueError);
        }
    }

    public static String getLogFilePath() {
        return logUri == null ? null : "Documents/NexTv/NexTvTrailerDiag.log";
    }

    public static Uri getLogUri() { return logUri; }
}
