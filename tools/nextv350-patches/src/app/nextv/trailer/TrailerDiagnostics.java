package app.nextv.trailer;

import android.content.Context;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class TrailerDiagnostics {
    private static volatile boolean installed;
    private static File logFile;
    private static final Object LOCK = new Object();

    private TrailerDiagnostics() {}

    public static void install(Context context) {
        if (context == null || installed) return;
        synchronized (TrailerDiagnostics.class) {
            if (installed) return;
            Context app = context.getApplicationContext();
            File dir = app.getExternalFilesDir(null);
            if (dir == null) dir = app.getFilesDir();
            logFile = new File(dir, "NexTv_trailer_debug.log");
            final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
                @Override public void uncaughtException(Thread thread, Throwable error) {
                    write("FATAL", "Uncaught exception on " + thread.getName(), error);
                    if (previous != null) previous.uncaughtException(thread, error);
                }
            });
            installed = true;
            write("INFO", "Diagnostics installed; device=" + android.os.Build.MODEL, null);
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

    private static void write(String level, String message, Throwable error) {
        Log.println("ERROR".equals(level) || "FATAL".equals(level) ? Log.ERROR : Log.INFO,
                "NexTvTrailer", message);
        File file = logFile;
        if (file == null) return;
        synchronized (LOCK) {
            FileOutputStream out = null;
            try {
                out = new FileOutputStream(file, true);
                String stamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date());
                StringBuilder line = new StringBuilder().append(stamp).append(' ')
                        .append(level).append(" [").append(Thread.currentThread().getName())
                        .append("] ").append(message).append('\n');
                if (error != null) {
                    StringWriter sw = new StringWriter();
                    error.printStackTrace(new PrintWriter(sw));
                    line.append(sw.toString()).append('\n');
                }
                out.write(line.toString().getBytes("UTF-8"));
                out.flush();
            } catch (Exception ignored) {
                Log.e("NexTvTrailer", "Could not write diagnostic log", ignored);
            } finally {
                if (out != null) try { out.close(); } catch (Exception ignored) {}
            }
        }
    }
}
