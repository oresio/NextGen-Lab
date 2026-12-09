package app.nextv.trailer;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class TrailerDiagnostics {
    private static volatile boolean installed;
    private static File logFile;
    private static Context appContext;
    private static final Object LOCK = new Object();
    // Never perform file or MediaStore I/O on the UI/Compose thread. This
    // diagnostic bridge is called during recomposition, so synchronous writes
    // here can make navigation and detail screens visibly stall.
    private static final ExecutorService LOG_EXECUTOR =
            Executors.newSingleThreadExecutor();
    private static final String PREFS = "nextv_trailer_diagnostics";
    private static final String PUBLIC_URI = "public_log_uri";
    private static final String LOG_NAME = "NexTv_trailer_debug.log";

    private TrailerDiagnostics() {}

    public static void install(Context context) {
        if (context == null || installed) return;
        synchronized (TrailerDiagnostics.class) {
            if (installed) return;
            appContext = context.getApplicationContext();
            File dir = appContext.getExternalFilesDir(null);
            if (dir == null) dir = appContext.getFilesDir();
            logFile = new File(dir, LOG_NAME);
            final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
                @Override public void uncaughtException(Thread thread, Throwable error) {
                    write("FATAL", "Uncaught exception on " + thread.getName(), error);
                    if (previous != null) previous.uncaughtException(thread, error);
                }
            });
            installed = true;
            write("INFO", "Diagnostics installed; device=" + Build.MODEL
                    + "; privateLog=" + logFile.getAbsolutePath(), null);
        }
    }

    /** Install as soon as the bridge class is entered, before Compose creates any native views. */
    public static void installFromRuntime() {
        if (installed) return;
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Object application = activityThread.getMethod("currentApplication").invoke(null);
            if (application instanceof Context) {
                install((Context) application);
                log((Context) application, "Diagnostics installed before Compose AndroidView");
            } else {
                Log.e("NexTvTrailer", "Application context unavailable before AndroidView");
            }
        } catch (Throwable error) {
            Log.e("NexTvTrailer", "Early diagnostics installation unavailable", error);
        }
    }

    public static void log(Context context, String message) {
        if (!installed && context != null) install(context);
        write("INFO", message, null);
    }

    public static void error(Context context, String message, Throwable error) {
        if (!installed && context != null) install(context);
        write("ERROR", message, error);
    }

    private static Uri createPublicLogUri(Context context) {
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, LOG_NAME);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                Environment.DIRECTORY_DOCUMENTS + "/Nextv");
        Uri created = context.getContentResolver().insert(
                MediaStore.Files.getContentUri("external"), values);
        if (created == null && Build.VERSION.SDK_INT >= 29) {
            // Some Fire OS MediaStore builds expose public documents through Downloads only.
            created = context.getContentResolver().insert(
                    MediaStore.Downloads.getContentUri("external"), values);
        }
        if (created != null) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(PUBLIC_URI, created.toString()).apply();
        }
        return created;
    }

    private static void writePublic(String line) {
        Context context = appContext;
        if (context == null || Build.VERSION.SDK_INT < 29) return;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Uri uri = null;
        String saved = prefs.getString(PUBLIC_URI, null);
        if (saved != null) uri = Uri.parse(saved);

        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                if (uri == null) uri = createPublicLogUri(context);
                if (uri == null) throw new IllegalStateException("MediaStore did not create Documents log");
                try (OutputStream out = context.getContentResolver().openOutputStream(uri, "wa")) {
                    if (out == null) throw new IllegalStateException("MediaStore returned a null log stream");
                    out.write(line.getBytes("UTF-8"));
                    out.flush();
                }
                return;
            } catch (Exception error) {
                Log.e("NexTvTrailer", "Public log write attempt " + (attempt + 1) + " failed", error);
                prefs.edit().remove(PUBLIC_URI).apply();
                uri = null;
            }
        }
    }

    private static void write(String level, String message, Throwable error) {
        Log.println("ERROR".equals(level) || "FATAL".equals(level) ? Log.ERROR : Log.INFO,
                "NexTvTrailer", message);
        String stamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date());
        StringBuilder line = new StringBuilder().append(stamp).append(' ')
                .append(level).append(" [").append(Thread.currentThread().getName())
                .append("] ").append(message).append('\n');
        if (error != null) {
            StringWriter sw = new StringWriter();
            error.printStackTrace(new PrintWriter(sw));
            line.append(sw.toString()).append('\n');
        }
        final String entry = line.toString();
        // Keep Logcat immediate for crash/debug visibility, but move all disk
        // and MediaStore operations off the caller thread.
        try {
            LOG_EXECUTOR.execute(new Runnable() {
                @Override public void run() {
                    synchronized (LOCK) {
                        File file = logFile;
                        if (file != null) {
                            try (FileOutputStream out = new FileOutputStream(file, true)) {
                                out.write(entry.getBytes("UTF-8"));
                                out.flush();
                            } catch (Exception ignored) {
                                Log.e("NexTvTrailer", "Could not write private diagnostic log", ignored);
                            }
                        }
                        writePublic(entry);
                    }
                }
            });
        } catch (Throwable rejected) {
            Log.e("NexTvTrailer", "Diagnostic queue unavailable; entry retained in Logcat", rejected);
        }
    }
}
