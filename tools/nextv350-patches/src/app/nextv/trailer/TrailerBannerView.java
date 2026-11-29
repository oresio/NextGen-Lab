package app.nextv.trailer;

import android.app.UiModeManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Chrome-free video layer sized to the NexTv detail backdrop bounds. */
public final class TrailerBannerView extends FrameLayout implements SurfaceHolder.Callback {
    private final SurfaceView surfaceView;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private Future<?> extraction;
    private Object player;
    private String videoId;
    private String resolvedUrl;
    private int generation;
    private boolean surfaceReady;
    private boolean released;
    private long autoplayAt;

    public TrailerBannerView(Context context) {
        super(context);
        setClipChildren(true);
        setClipToPadding(true);
        setBackgroundColor(Color.TRANSPARENT);
        int rowHeight = (int)(240f * getResources().getDisplayMetrics().density);
        setMinimumHeight(rowHeight);
        setLayoutParams(new android.view.ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, rowHeight));
        surfaceView = new SurfaceView(context);
        surfaceView.setBackgroundColor(Color.TRANSPARENT);
        surfaceView.setZOrderMediaOverlay(true);
        surfaceView.setAlpha(0f);
        surfaceView.setScaleX(1.35f);
        surfaceView.setScaleY(1.35f);
        surfaceView.getHolder().setFormat(PixelFormat.TRANSLUCENT);
        surfaceView.getHolder().addCallback(this);
        addView(surfaceView, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        setFocusable(false);
        setClickable(false);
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
        extraction = worker.submit(new Runnable() {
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
                } catch (Exception e) {
                    android.util.Log.w("NexTvTrailer", "Trailer extraction failed", e);
                }
            }
        });
    }

    private boolean isTelevision() {
        UiModeManager manager = (UiModeManager)getContext().getSystemService(Context.UI_MODE_SERVICE);
        if (manager != null && manager.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION) return true;
        String model = Build.MODEL == null ? "" : Build.MODEL.toLowerCase(java.util.Locale.ROOT);
        String brand = Build.BRAND == null ? "" : Build.BRAND.toLowerCase(java.util.Locale.ROOT);
        return model.contains("fire") || brand.contains("amazon");
    }

    private void startPlayback(final int token) {
        if (released || token != generation || !surfaceReady || resolvedUrl == null || player != null) return;
        try {
            Class<?> builderClass = Class.forName("androidx.media3.exoplayer.ExoPlayer$b");
            Constructor<?> ctor = builderClass.getConstructor(Context.class);
            Object builder = ctor.newInstance(getContext());
            player = builderClass.getMethod("h").invoke(builder);
            final Class<?> playerClass = Class.forName("androidx.media3.exoplayer.ExoPlayer");
            final Class<?> playerApi = Class.forName("C2.B");
            playerApi.getMethod("p", SurfaceView.class).invoke(player, surfaceView);
            Class<?> mediaItem = Class.forName("C2.t");
            Object item = mediaItem.getMethod("b", String.class).invoke(null, resolvedUrl);
            java.util.List<Object> items = java.util.Collections.singletonList(item);
            playerApi.getMethod("u", java.util.List.class, int.class, long.class).invoke(player, items, 0, 0L);
            addFirstFrameListener(playerClass);
            playerApi.getMethod("a").invoke(player);
            long delay = Math.max(0L, autoplayAt - System.currentTimeMillis());
            main.postDelayed(new Runnable() {
                @Override public void run() {
                    if (!released && token == generation && player != null) {
                        try {
                            Class<?> pc = Class.forName("C2.B");
                            pc.getMethod("w", boolean.class).invoke(player, true);
                        } catch (Exception e) {
                            android.util.Log.w("NexTvTrailer", "Could not start trailer", e);
                        }
                    }
                }
            }, delay);
        } catch (Exception e) {
            android.util.Log.w("NexTvTrailer", "Could not create inline player", e);
            releasePlayer();
        }
    }

    private void fadeFirstFrame() {
        main.post(new Runnable() {
            @Override public void run() {
                if (!released) surfaceView.animate().alpha(1f).setDuration(300L).start();
            }
        });
    }

    private void addFirstFrameListener(Class<?> playerClass) {
        try {
            final Class<?> analytics = Class.forName("L2.b");
            Object listener = Proxy.newProxyInstance(analytics.getClassLoader(), new Class<?>[]{analytics},
                    new InvocationHandler() {
                        @Override public Object invoke(Object proxy, Method method, Object[] args) {
                            if (method.getDeclaringClass() == Object.class) {
                                if ("hashCode".equals(method.getName())) return Integer.valueOf(System.identityHashCode(proxy));
                                if ("equals".equals(method.getName())) return Boolean.valueOf(proxy == args[0]);
                                if ("toString".equals(method.getName())) return "NexTvTrailerAnalyticsListener";
                            }
                            if ("N".equals(method.getName())) fadeFirstFrame();
                            return null;
                        }
                    });
            playerClass.getMethod("L", analytics).invoke(player, listener);
        } catch (Exception e) {
            android.util.Log.w("NexTvTrailer", "Could not attach first-frame listener", e);
        }
    }

    private void releasePlayer() {
        Object old = player;
        player = null;
        if (old == null) return;
        try {
            Class<?> p = Class.forName("androidx.media3.exoplayer.ExoPlayer");
            Class<?> playerApi = Class.forName("C2.B");
            try { playerApi.getMethod("stop").invoke(old); } catch (Exception ignored) {}
            try { p.getMethod("release").invoke(old); } catch (Exception ignored) {}
        } catch (Exception e) {
            android.util.Log.w("NexTvTrailer", "Player release failed", e);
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
        if (extraction != null) extraction.cancel(true);
        releasePlayer();
        worker.shutdownNow();
        super.onDetachedFromWindow();
    }
}
