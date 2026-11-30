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

public final class TrailerDiagnostics {
    private static volatile boolean installed;
    private static File logFile;
    private static Context appContext;
    private static final Object LOCK = new Object();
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
            write("INFO", "Diagnostics installed; device=" + Build.MODEL, null);
        }
    }

    /** Best-effort early installation before Compose invokes the AndroidView factory. */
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

    private static Uri getPublicLogUri(Context context) {
        if (Build.VERSION.SDK_INT < 29) return null;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String saved = prefs.getString(PUBLIC_URI, null);
        if (saved != null) {
            Uri existing = Uri.parse(saved);
            try (OutputStream ignored = context.getContentResolver().openOutputStream(existing, "wa")) {
                if (ignored != null) return existing;
            } catch (Exception staleUri) {
                prefs.edit().remove(PUBLIC_URI).apply();
            }
        }

        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, LOG_NAME);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                Environment.DIRECTORY_DOCUMENTS + "/Nextv");
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri collection = MediaStore.Files.getContentUri("external");
        Uri created = context.getContentResolver().insert(collection, values);
        if (created == null) return null;
        prefs.edit().putString(PUBLIC_URI, created.toString()).apply();
        try {
            ContentValues ready = new ContentValues();
            ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
            context.getContentResolver().update(created, ready, null, null);
        } catch (Exception ignored) {}
        return created;
    }

    private static void writePublic(String line) {
        Context context = appContext;
        if (context == null || Build.VERSION.SDK_INT < 29) return;
        try {
            Uri uri = getPublicLogUri(context);
            if (uri == null) return;
            try (OutputStream out = context.getContentResolver().openOutputStream(uri, "wa")) {
                if (out != null) {
                    out.write(line.getBytes("UTF-8"));
                    out.flush();
                }
            }
        } catch (Exception error) {
            Log.e("NexTvTrailer", "Could not mirror log to Documents/Nextv", error);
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
        String entry = line.toString();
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
}
