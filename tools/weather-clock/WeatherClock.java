package com.nextv.weatherclock;

import android.app.Activity;
import android.content.Context;
import android.widget.FrameLayout;
import android.view.Gravity;
import android.view.ViewGroup;
import java.lang.ref.WeakReference;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.widget.ImageView;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Experimental Compose ABI inspection marker; runtime behavior remains unchanged.
 * Native Android-only WeatherClock. No Compose classes or Compose runtime.
 * Creates the transparent ImageView that the host UI can insert into its View hierarchy.
 */
public final class WeatherClock {
    private static final long WEATHER_REFRESH_MS = 30L * 60L * 1000L;
    private static final long CLOCK_REFRESH_MS = 1000L;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile WeakReference<Activity> activityRef = new WeakReference<>(null);
    private static volatile ImageView homeImage;

    /** Called by TvActivity after it is created; contains no Compose references. */
    public static void setActivity(Activity activity) {
        Activity previous = activityRef.get();
        if (previous != activity && homeImage != null) {
            if (homeImage.getParent() instanceof ViewGroup) {
                ((ViewGroup) homeImage.getParent()).removeView(homeImage);
            }
            homeImage = null;
        }
        activityRef = new WeakReference<>(activity);
    }

    /** Hide the overlay whenever RootScreen renders a non-Home tab. */
    public static void hide() {
        MAIN.post(() -> {
            ImageView image = homeImage;
            if (image != null) image.setVisibility(View.GONE);
        });
    }

    /** Native entry point invoked only from the Home tab branch. */
    public static void pulse() {
        Activity activity = activityRef.get();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MAIN.post(() -> {
            if (activityRef.get() != activity || activity.isFinishing()) return;
            // Attach to the window decor, not the Compose content container.
            // This guarantees the native overlay is a top-level sibling above Compose.
            View decor = activity.getWindow().getDecorView();
            if (!(decor instanceof FrameLayout)) return;
            FrameLayout host = (FrameLayout) decor;
            if (homeImage == null) homeImage = create(activity);
            if (homeImage.getParent() != host) {
                if (homeImage.getParent() instanceof ViewGroup) {
                    ((ViewGroup) homeImage.getParent()).removeView(homeImage);
                }
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.END);
                lp.setMargins(0, dp(activity, 32), dp(activity, 88), 0);
                host.addView(homeImage, lp);
            }
            homeImage.setElevation(dp(activity, 24));
            homeImage.setTranslationZ(dp(activity, 24));
            homeImage.setVisibility(View.VISIBLE);
            homeImage.bringToFront();
        });
    }

    private static int dp(Context context, int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics());
    }

    private WeatherClock() {}

    public static ImageView create(Context context) {
        final Context app = context.getApplicationContext();
        final ImageView image = new ImageView(context);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setBackgroundColor(Color.TRANSPARENT);
        image.setAdjustViewBounds(true);
        image.setFocusable(false);
        image.setClickable(false);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        image.setTag("nextv_weather_clock_native");
        final State state = new State();
        final Runnable clock = new Runnable() {
            @Override public void run() {
                render(image, state);
                MAIN.postDelayed(this, CLOCK_REFRESH_MS);
            }
        };
        clock.run();
        refreshWeather(app, image, state);
        image.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { MAIN.removeCallbacks(clock); clock.run(); }
            @Override public void onViewDetachedFromWindow(View v) { MAIN.removeCallbacks(clock); }
        });
        return image;
    }

    private static void refreshWeather(final Context context, final ImageView image, final State state) {
        IO.execute(() -> {
            try {
                JSONObject location = request("https://ipapi.co/json/");
                double lat = location.optDouble("latitude", Double.NaN);
                double lon = location.optDouble("longitude", Double.NaN);
                if (!Double.isNaN(lat) && !Double.isNaN(lon)) {
                    String endpoint = "https://api.open-meteo.com/v1/forecast?latitude=" + lat +
                            "&longitude=" + lon + "&current=temperature_2m,weather_code";
                    JSONObject current = request(endpoint).optJSONObject("current");
                    if (current != null) {
                        double temp = current.optDouble("temperature_2m", Double.NaN);
                        int code = current.optInt("weather_code", -1);
                        if (!Double.isNaN(temp) && code >= 0) {
                            state.temperature = String.format(Locale.getDefault(), "%.0f°", temp);
                            state.code = code;
                            state.available = true;
                        }
                    }
                }
            } catch (Exception ignored) {
                // Keep the last reading; the view remains transparent if no reading exists.
            }
            MAIN.post(() -> render(image, state));
            MAIN.postDelayed(() -> refreshWeather(context, image, state), WEATHER_REFRESH_MS);
        });
    }

    private static JSONObject request(String address) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setRequestMethod("GET");
        c.setRequestProperty("Accept", "application/json");
        c.setRequestProperty("User-Agent", "NexTV-WeatherClock/1.0");
        try {
            StringBuilder body = new StringBuilder();
            BufferedReader reader = new BufferedReader(new InputStreamReader(c.getInputStream()));
            String line;
            while ((line = reader.readLine()) != null) body.append(line);
            reader.close();
            return new JSONObject(body.toString());
        } finally {
            c.disconnect();
        }
    }

    private static void render(ImageView image, State state) {
        if (!state.available || image.getWidth() == 0 && image.getParent() == null) {
            // Keep a small transparent footprint until the first weather result arrives.
            if (!state.available) image.setImageDrawable(null);
            return;
        }
        float density = image.getResources().getDisplayMetrics().density;
        String time = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setColor(Color.WHITE);
        text.setTextSize(15f * density);
        text.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        float icon = 23f * density, gap = 7f * density;
        float width = text.measureText(state.temperature) + gap + icon + gap + text.measureText(time) + 2f * density;
        float height = 26f * density;
        Bitmap bitmap = Bitmap.createBitmap(Math.max(1, (int)Math.ceil(width)),
                Math.max(1, (int)Math.ceil(height)), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        float x = density;
        canvas.drawText(state.temperature, x, 21f * density, text);
        x += text.measureText(state.temperature) + gap;
        drawWeather(canvas, x, 2f * density, icon, state.code, density);
        x += icon + gap;
        canvas.drawText(time, x, 21f * density, text);
        image.setImageBitmap(bitmap);
        ViewGroup.LayoutParams params = image.getLayoutParams();
        if (params instanceof FrameLayout.LayoutParams) {
            params.width = Math.max(1, (int)Math.ceil(width));
            params.height = Math.max(1, (int)Math.ceil(height));
            image.setLayoutParams(params);
        } else {
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    Math.max(1, (int)Math.ceil(width)), Math.max(1, (int)Math.ceil(height)),
                    Gravity.TOP | Gravity.END);
            lp.setMargins(0, dp(image.getContext(), 32), dp(image.getContext(), 88), 0);
            image.setLayoutParams(lp);
        }
    }

    private static void drawWeather(Canvas canvas, float left, float top, float size, int code, float d) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f * d);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        Path cloud = new Path();
        cloud.moveTo(left + size*.18f, top + size*.72f);
        cloud.cubicTo(left + size*.04f, top + size*.72f, left + size*.04f, top + size*.48f, left + size*.20f, top + size*.44f);
        cloud.cubicTo(left + size*.22f, top + size*.19f, left + size*.52f, top + size*.12f, left + size*.65f, top + size*.34f);
        cloud.cubicTo(left + size*.88f, top + size*.29f, left + size*.98f, top + size*.48f, left + size*.88f, top + size*.64f);
        canvas.drawPath(cloud, p);
        if (code == 0 || code == 1) {
            canvas.drawLine(left+size*.78f,top+size*.10f,left+size*.91f,top+size*.02f,p);
            canvas.drawLine(left+size*.91f,top+size*.10f,left+size*.98f,top+size*.22f,p);
        } else if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) {
            canvas.drawLine(left+size*.35f,top+size*.82f,left+size*.30f,top+size*.98f,p);
            canvas.drawLine(left+size*.66f,top+size*.82f,left+size*.61f,top+size*.98f,p);
        } else if ((code >= 71 && code <= 77) || code == 85 || code == 86) {
            canvas.drawLine(left+size*.35f,top+size*.82f,left+size*.35f,top+size*.96f,p);
            canvas.drawLine(left+size*.62f,top+size*.82f,left+size*.62f,top+size*.96f,p);
        } else if (code == 95 || code == 96 || code == 99) {
            Path bolt = new Path();
            bolt.moveTo(left+size*.57f,top+size*.72f);
            bolt.lineTo(left+size*.43f,top+size*.91f);
            bolt.lineTo(left+size*.55f,top+size*.91f);
            bolt.lineTo(left+size*.48f,top+size);
            canvas.drawPath(bolt,p);
        }
    }

    private static final class State {
        volatile boolean available;
        volatile String temperature = "";
        volatile int code = -1;
    }
}
