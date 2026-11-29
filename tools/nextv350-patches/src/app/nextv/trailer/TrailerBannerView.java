package app.nextv.trailer;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;
import android.app.UiModeManager;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Chrome-free video layer intended to sit directly over the NexTv detail backdrop.
 * The caller must size this view to the backdrop bounds and keep the backdrop below it.
 */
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
        surfaceView = new SurfaceView(context);
        surfaceView.setBackgroundColor(Color.TRANSPARENT);
        surfaceView.setZOrderMediaOverlay(true);
        surfaceView.setAlpha(0f);
        surfaceView.setScaleX(1.35f);
        surfaceView.setScaleY(1.35f);
        surfaceView.getHolder().setFormat(PixelFormat.TRANSLUCENT);
        surfaceView.getHolder().addCallback(this);
        addView(surfaceView, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        setFocusable(false);
        setClickable(false);
    }

    public void setVideoId(String id) {
        if (id == null || id.equals(videoId) || released) return;
        videoId = id;
        final int token = ++generation;
        if (extraction != null) extraction.cancel(true);
        releasePlayer();
        resolvedUrl = null;
        autoplayAt = System.currentTimeMillis() + 5000L;
        surfaceView.setAlpha(0f);
        if (!isTelevision()) return; // Mobile intentionally does not autoplay.
        extraction = worker.submit(() -> {
            try {
                String url = YouTubeTrailerExtractor.extract(id);
                if (url == null || Thread.currentThread().isInterrupted()) return;
                main.post(() -> {
                    if (released || token != generation || !id.equals(videoId)) return;
                    resolvedUrl = url;
                    if (surfaceReady) startPlayback(token);
                });
            } catch (Exception e) {
                android.util.Log.w("NexTvTrailer", "Trailer extraction failed", e);
            }
        });
    }

    private boolean isTelevision() {
        UiModeManager manager=(UiModeManager)getContext().getSystemService(Context.UI_MODE_SERVICE);
        if (manager!=null && manager.getCurrentModeType()==Configuration.UI_MODE_TYPE_TELEVISION) return true;
        String model=Build.MODEL==null?"":Build.MODEL.toLowerCase(java.util.Locale.ROOT);
        String brand=Build.BRAND==null?"":Build.BRAND.toLowerCase(java.util.Locale.ROOT);
        return model.contains("fire") || brand.contains("amazon");
    }

    private void startPlayback(int token) {
        if (released || token!=generation || !surfaceReady || resolvedUrl==null || player!=null) return;
        try {
            Class<?> builderClass=Class.forName("androidx.media3.exoplayer.ExoPlayer$Builder");
            Constructor<?> ctor=builderClass.getConstructor(Context.class);
            Object builder=ctor.newInstance(getContext());
            player=builderClass.getMethod("build").invoke(builder);
            Class<?> playerClass=Class.forName("androidx.media3.exoplayer.ExoPlayer");
            playerClass.getMethod("setVideoSurface", Surface.class).invoke(player, surfaceView.getHolder().getSurface());
            Class<?> mediaItem=Class.forName("androidx.media3.common.MediaItem");
            Object item=mediaItem.getMethod("fromUri", String.class).invoke(null, resolvedUrl);
            playerClass.getMethod("setMediaItem", mediaItem).invoke(player, item);
            playerClass.getMethod("setVolume", float.class).invoke(player, 1.0f);
            playerClass.getMethod("setRepeatMode", int.class).invoke(player, 1);
            addFirstFrameListener(playerClass);
            playerClass.getMethod("prepare").invoke(player);
            // Fire TV banner/detail autoplay gate.
            long delay=Math.max(0L, autoplayAt-System.currentTimeMillis());
            main.postDelayed(() -> {
                if (!released && token==generation && player!=null) {
                    try { playerClass.getMethod("setPlayWhenReady", boolean.class).invoke(player, true); }
                    catch (Exception e) { android.util.Log.w("NexTvTrailer", "Could not start trailer", e); }
                }
            }, delay);
        } catch (Exception e) {
            android.util.Log.w("NexTvTrailer", "Could not create inline player", e);
            releasePlayer();
        }
    }

    private void addFirstFrameListener(Class<?> playerClass) {
        try {
            Class<?> analytics=Class.forName("androidx.media3.exoplayer.analytics.AnalyticsListener");
            Object listener=Proxy.newProxyInstance(analytics.getClassLoader(), new Class<?>[]{analytics},
                    (proxy, method, args) -> {
                        if (method.getDeclaringClass()==Object.class) {
                            if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                            if ("equals".equals(method.getName())) return proxy==args[0];
                            if ("toString".equals(method.getName())) return "NexTvTrailerAnalyticsListener";
                        }
                        if ("onRenderedFirstFrame".equals(method.getName())) {
                            main.post(() -> {
                                if (!released) surfaceView.animate().alpha(1f).setDuration(300L).start();
                            });
                        }
                        return null;
                    });
            playerClass.getMethod("addAnalyticsListener", analytics).invoke(player, listener);
        } catch (Exception e) {
            // Fallback: fade only after the player reports READY, avoiding a black initial frame.
            try {
                Class<?> listenerClass=Class.forName("androidx.media3.common.Player$Listener");
                Object listener=Proxy.newProxyInstance(listenerClass.getClassLoader(), new Class<?>[]{listenerClass},
                        (proxy, method, args) -> {
                            if (method.getDeclaringClass()==Object.class) {
                                if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                                if ("equals".equals(method.getName())) return proxy==args[0];
                                if ("toString".equals(method.getName())) return "NexTvTrailerPlayerListener";
                            }
                            if ("onPlaybackStateChanged".equals(method.getName()) && args!=null &&
                                    args.length==1 && ((Integer)args[0])==3) {
                                main.post(() -> { if (!released) surfaceView.animate().alpha(1f).setDuration(300L).start(); });
                            }
                            return null;
                        });
                playerClass.getMethod("addListener", listenerClass).invoke(player, listener);
            } catch (Exception ignored) {}
        }
    }

    private void releasePlayer() {
        Object old=player; player=null;
        if (old==null) return;
        try {
            Class<?> p=Class.forName("androidx.media3.exoplayer.ExoPlayer");
            try { p.getMethod("setVideoSurface", Surface.class).invoke(old, new Object[]{null}); } catch (Exception ignored) {}
            try { p.getMethod("stop").invoke(old); } catch (Exception ignored) {}
            try { p.getMethod("clearMediaItems").invoke(old); } catch (Exception ignored) {}
            try { p.getMethod("release").invoke(old); } catch (Exception ignored) {}
        } catch (Exception e) { android.util.Log.w("NexTvTrailer", "Player release failed", e); }
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        surfaceReady=true;
        if (resolvedUrl!=null) startPlayback(generation);
    }
    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}
    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        surfaceReady=false;
        releasePlayer();
        surfaceView.setAlpha(0f);
    }

    @Override protected void onDetachedFromWindow() {
        released=true; generation++;
        if (extraction!=null) extraction.cancel(true);
        releasePlayer();
        worker.shutdownNow();
        super.onDetachedFromWindow();
    }
}
