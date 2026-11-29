package app.nextv.trailer;

import android.app.UiModeManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Native backdrop layer: the original artwork stays below the inline trailer. */
public final class TrailerBannerView extends FrameLayout implements SurfaceHolder.Callback {
    private final ImageView backdropView;
    private final SurfaceView surfaceView;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService extractorWorker = Executors.newSingleThreadExecutor();
    private final ExecutorService imageWorker = Executors.newSingleThreadExecutor();
    private Future<?> extraction;
    private Future<?> imageLoad;
    private Object player;
    private String videoId;
    private String backdropUrl;
    private String resolvedUrl;
    private int generation;
    private int imageGeneration;
    private boolean surfaceReady;
    private boolean released;
    private long autoplayAt;
    private float imageAspectRatio = 16f / 9f;

    public TrailerBannerView(Context context, String imageUrl, String id) {
        super(context);
        setClipChildren(true);
        setClipToPadding(true);
        setBackgroundColor(Color.BLACK);
        setFocusable(false);
        setClickable(false);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);

        backdropView = new ImageView(context);
        backdropView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        backdropView.setBackgroundColor(Color.BLACK);
        addView(backdropView, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        surfaceView = new SurfaceView(context);
        surfaceView.setBackgroundColor(Color.TRANSPARENT);
        surfaceView.setZOrderMediaOverlay(true);
        surfaceView.setAlpha(0f);
        surfaceView.setScaleX(1f);
        surfaceView.setScaleY(1f);
        surfaceView.getHolder().setFormat(PixelFormat.TRANSLUCENT);
        surfaceView.getHolder().addCallback(this);
        addView(surfaceView, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        setBackdrop(imageUrl);
        setVideoId(id);
    }

    /** Preserve the image's intrinsic landscape ratio when Compose supplies width only. */
    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int widthMode = MeasureSpec.getMode(widthMeasureSpec);
        int widthSize = MeasureSpec.getSize(widthMeasureSpec);
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int measuredWidth = widthMode == MeasureSpec.EXACTLY ? widthSize
                : widthMode == MeasureSpec.AT_MOST ? Math.min(widthSize, screenWidth) : screenWidth;

        int heightMode = MeasureSpec.getMode(heightMeasureSpec);
        int heightSize = MeasureSpec.getSize(heightMeasureSpec);
        int desiredHeight = Math.max(1, Math.round(measuredWidth / Math.max(0.5f, imageAspectRatio)));
        int measuredHeight = heightMode == MeasureSpec.EXACTLY ? heightSize
                : heightMode == MeasureSpec.AT_MOST ? Math.min(heightSize, desiredHeight) : desiredHeight;

        setMeasuredDimension(measuredWidth, measuredHeight);
        int childWidth = MeasureSpec.makeMeasureSpec(measuredWidth, MeasureSpec.EXACTLY);
        int childHeight = MeasureSpec.makeMeasureSpec(measuredHeight, MeasureSpec.EXACTLY);
        backdropView.measure(childWidth, childHeight);
        surfaceView.measure(childWidth, childHeight);
    }

    public void setBackdrop(final String url) {
        if (released || (url == null ? backdropUrl == null : url.equals(backdropUrl))) return;
        backdropUrl = url;
        final int token = ++imageGeneration;
        if (imageLoad != null) imageLoad.cancel(true);
        backdropView.setImageDrawable(null);
        if (url == null || url.length() == 0) {
            imageAspectRatio = 16f / 9f;
            requestLayout();
            return;
        }
        imageLoad = imageWorker.submit(new Runnable() {
            @Override public void run() {
                Bitmap bitmap = null;
                HttpURLConnection connection = null;
                try {
                    connection = (HttpURLConnection) new URL(url).openConnection();
                    connection.setConnectTimeout(12000);
                    connection.setReadTimeout(18000);
                    connection.setInstanceFollowRedirects(true);
                    connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12; Android TV)");
                    try (InputStream input = connection.getInputStream()) {
                        bitmap = BitmapFactory.decodeStream(input);
                    }
                } catch (Exception error) {
                    android.util.Log.w("NexTvTrailer", "Backdrop image load failed", error);
                } finally {
                    if (connection != null) connection.disconnect();
                }
                final Bitmap result = bitmap;
                if (result != null && !Thread.currentThread().isInterrupted()) {
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (released || token != imageGeneration || !url.equals(backdropUrl)) {
                                result.recycle();
                                return;
                            }
                            imageAspectRatio = result.getHeight() == 0 ? 16f / 9f
                                    : (float) result.getWidth() / (float) result.getHeight();
                            backdropView.setImageBitmap(result);
                            requestLayout();
                        }
                    });
                }
            }
        });
    }

    public void setVideoId(final String id) {
        if (released) return;
        if (id == null || id.length() == 0) {
            if (videoId != null) {
                videoId = null;
                generation++;
                if (extraction != null) extraction.cancel(true);
                extraction = null;
                resolvedUrl = null;
                releasePlayer();
                surfaceView.setAlpha(0f);
            }
            return;
        }
        if (id.equals(videoId)) return;
        videoId = id;
        final int token = ++generation;
        if (extraction != null) extraction.cancel(true);
        releasePlayer();
        resolvedUrl = null;
        autoplayAt = System.currentTimeMillis() + 5000L;
        surfaceView.setAlpha(0f);
        if (!isTelevision()) return;
        extraction = extractorWorker.submit(new Runnable() {
            @Override public void run() {
                try {
                    final String url = YouTubeTrailerExtractor.extract(id);
                    if (url == null || Thread.currentThread().isInterrupted()) return;
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (released || token != generation || !id.equals(videoId)) return;
                            resolvedUrl = url;
                            if (surfaceReady) startPlayback(token);
                        }
                    });
                } catch (Exception error) {
                    android.util.Log.w("NexTvTrailer", "Trailer extraction failed", error);
                }
            }
        });
    }

    private boolean isTelevision() {
        UiModeManager manager = (UiModeManager) getContext().getSystemService(Context.UI_MODE_SERVICE);
        if (manager != null && manager.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION) return true;
        String model = Build.MODEL == null ? "" : Build.MODEL.toLowerCase(java.util.Locale.ROOT);
        String brand = Build.BRAND == null ? "" : Build.BRAND.toLowerCase(java.util.Locale.ROOT);
        return model.contains("fire") || brand.contains("amazon");
    }

    private void startPlayback(final int token) {
        if (released || token != generation || !surfaceReady || resolvedUrl == null || player != null) return;
        try {
            Class<?> builderClass = Class.forName("androidx.media3.exoplayer.ExoPlayer$b");
            Constructor<?> constructor = builderClass.getConstructor(Context.class);
            Object builder = constructor.newInstance(getContext());
            player = builderClass.getMethod("h").invoke(builder);

            Class<?> playerClass = Class.forName("androidx.media3.exoplayer.ExoPlayer");
            Class<?> playerApi = Class.forName("C2.B");
            playerApi.getMethod("p", SurfaceView.class).invoke(player, surfaceView);
            Class<?> mediaItemClass = Class.forName("C2.t");
            Object item = mediaItemClass.getMethod("b", String.class).invoke(null, resolvedUrl);
            java.util.List<Object> items = java.util.Collections.singletonList(item);
            playerApi.getMethod("u", java.util.List.class, int.class, long.class)
                    .invoke(player, items, 0, 0L);
            addFirstFrameListener(playerClass, token);
            playerApi.getMethod("a").invoke(player);

            long delay = Math.max(0L, autoplayAt - System.currentTimeMillis());
            main.postDelayed(new Runnable() {
                @Override public void run() {
                    if (!released && token == generation && player != null) {
                        try {
                            Class<?> api = Class.forName("C2.B");
                            api.getMethod("w", boolean.class).invoke(player, true);
                        } catch (Exception error) {
                            android.util.Log.w("NexTvTrailer", "Could not start trailer", error);
                        }
                    }
                }
            }, delay);
        } catch (Exception error) {
            android.util.Log.w("NexTvTrailer", "Could not create inline player", error);
            releasePlayer();
        }
    }

    private void addFirstFrameListener(Class<?> playerClass, final int token) {
        try {
            final Class<?> analytics = Class.forName("L2.b");
            Object listener = Proxy.newProxyInstance(analytics.getClassLoader(),
                    new Class<?>[] { analytics }, new InvocationHandler() {
                        @Override public Object invoke(Object proxy, Method method, Object[] args) {
                            if (method.getDeclaringClass() == Object.class) {
                                if ("hashCode".equals(method.getName())) return Integer.valueOf(System.identityHashCode(proxy));
                                if ("equals".equals(method.getName())) return Boolean.valueOf(proxy == args[0]);
                                if ("toString".equals(method.getName())) return "NexTvTrailerAnalyticsListener";
                            }
                            if ("N".equals(method.getName())) fadeFirstFrame(token);
                            return null;
                        }
                    });
            playerClass.getMethod("L", analytics).invoke(player, listener);
        } catch (Exception error) {
            android.util.Log.w("NexTvTrailer", "Could not attach first-frame listener", error);
        }
    }

    private void fadeFirstFrame(final int token) {
        main.post(new Runnable() {
            @Override public void run() {
                if (!released && token == generation) {
                    surfaceView.animate().alpha(1f).setDuration(300L).start();
                }
            }
        });
    }

    private void releasePlayer() {
        Object old = player;
        player = null;
        if (old == null) return;
        try {
            Class<?> playerClass = Class.forName("androidx.media3.exoplayer.ExoPlayer");
            Class<?> playerApi = Class.forName("C2.B");
            try { playerApi.getMethod("stop").invoke(old); } catch (Exception ignored) {}
            try { playerClass.getMethod("release").invoke(old); } catch (Exception ignored) {}
        } catch (Exception error) {
            android.util.Log.w("NexTvTrailer", "Player release failed", error);
        }
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        surfaceReady = true;
        if (resolvedUrl != null) startPlayback(generation);
    }

    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}

    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        surfaceReady = false;
        releasePlayer();
        surfaceView.setAlpha(0f);
    }

    @Override protected void onDetachedFromWindow() {
        released = true;
        generation++;
        imageGeneration++;
        if (extraction != null) extraction.cancel(true);
        if (imageLoad != null) imageLoad.cancel(true);
        releasePlayer();
        extractorWorker.shutdownNow();
        imageWorker.shutdownNow();
        super.onDetachedFromWindow();
    }
}
