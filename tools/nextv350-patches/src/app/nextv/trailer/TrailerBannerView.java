package app.nextv.trailer;

import android.app.UiModeManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.graphics.SurfaceTexture;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Native backdrop layer: original artwork remains visible below the inline trailer. */
public final class TrailerBannerView extends FrameLayout implements TextureView.SurfaceTextureListener {
    private final TextureView textureView;
    private Surface videoSurface;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService extractorWorker = Executors.newSingleThreadExecutor();
    private Future<?> extraction;
    private Object player;
    private String videoId;
    private Object contentModel;
    private String fallbackVideoId;
    private String contentKey;
    private TrailerPlaybackSourceV2 resolvedSource;
    private int generation;
    private boolean surfaceReady;
    private boolean released;
    private long autoplayAt;
    private float videoAspectRatio = 16f / 9f;
    private final Paint mediaMaskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public TrailerBannerView(Context context, String imageUrl, Object model, String fallbackId) {
        super(context);
        TrailerDiagnostics.install(context);
        setClipChildren(true);
        setClipToPadding(true);
        setBackgroundColor(Color.TRANSPARENT);
        setFocusable(false);
        setFocusableInTouchMode(false);
        setClickable(false);
        setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);

        // The original Coil backdrop remains untouched in Compose.
        // This FrameLayout contains only a transparent video surface.
        textureView = new TextureView(context);
        textureView.setAlpha(0f);
        textureView.setFocusable(false);
        textureView.setFocusableInTouchMode(false);
        textureView.setClickable(false);
        textureView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        textureView.setOpaque(false);
        textureView.setSurfaceTextureListener(this);
        addView(textureView, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT,
                android.view.Gravity.RIGHT | android.view.Gravity.CENTER_VERTICAL));


        TrailerDiagnostics.log(context, "Backdrop view created; fallbackVideoId=" + safe(fallbackId)
                + "; image=" + (imageUrl == null ? "null" : "present"));
        setContentModel(model, fallbackId);
        TrailerCompose.registerView(this);
        TrailerDiagnostics.log(context, "Hero AndroidView registered for direct selection updates");
        clearFocus();
        textureView.clearFocus();
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (width <= 0 || textureView == null) return;
        // Keep the original clearlogo and synopsis composition untouched:
        // the independent video viewport is confined to the upper-right 58%.
        int videoWidth = Math.max(1, Math.round(width * 0.58f));
        int videoHeight = Math.max(1, Math.round(height * 0.58f));
        android.view.ViewGroup.LayoutParams raw = textureView.getLayoutParams();
        if (raw instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) raw;
            if (params.width != videoWidth || params.height != videoHeight
                    || params.gravity != (android.view.Gravity.RIGHT | android.view.Gravity.TOP)) {
                params.width = videoWidth;
                params.height = videoHeight;
                params.gravity = android.view.Gravity.RIGHT | android.view.Gravity.TOP;
                textureView.setLayoutParams(params);
            }
        }
        textureView.post(new Runnable() {
            @Override public void run() { applyZoomCrop(); }
        });
        TrailerDiagnostics.log(getContext(), "Hero video viewport resized to right 58%; "
                + videoWidth + "x" + height);
    }

    /**
     * Applies the same alpha-mask principle as Compose BlendMode.DstIn:
     * the video remains fully opaque through most of its viewport, then
     * dissolves to transparent at the lower edge so the original Coil
     * backdrop and the original content below remain visible.
     */
    @Override
    protected void dispatchDraw(Canvas canvas) {
        if (getWidth() <= 0 || getHeight() <= 0 || getChildCount() == 0) {
            super.dispatchDraw(canvas);
            return;
        }
        int save = canvas.saveLayer(0f, 0f, getWidth(), getHeight(), null);
        super.dispatchDraw(canvas);
        float fadeStart = getHeight() * 0.58f * 0.65f;
        mediaMaskPaint.setShader(new LinearGradient(
                0f, fadeStart, 0f, getHeight() * 0.58f,
                Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        mediaMaskPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        canvas.drawRect(0f, 0f, getWidth(), getHeight(), mediaMaskPaint);
        mediaMaskPaint.setXfermode(null);
        mediaMaskPaint.setShader(null);
        canvas.restoreToCount(save);
    }

    private static String safe(String value) {
        return value == null ? "null" : value;
    }

    /** Kept for binary compatibility; the original Coil node owns the backdrop. */
    public void setBackdrop(final String url) {
        TrailerDiagnostics.log(getContext(), "Backdrop left to original Coil layer; no native image overlay");
    }

    /** Resolves TMDB first, then uses the model's legacy YouTube ID only as fallback. */
    public void setContentModel(final Object model, final String fallbackId) {
        if (released) return;
        String nextKey;
        if (model != null) {
            nextKey = model.getClass().getName() + ":" + String.valueOf(model.hashCode());
        } else {
            nextKey = "legacy:" + String.valueOf(fallbackId);
        }
        boolean sameContent = nextKey.equals(contentKey)
                && ((fallbackId == null && this.fallbackVideoId == null)
                    || (fallbackId != null && fallbackId.equals(this.fallbackVideoId)));
        TrailerDiagnostics.log(getContext(), "Hero content update received; key=" + nextKey
                + "; sameContent=" + sameContent + "; model="
                + (model == null ? "none" : model.getClass().getName()));
        if (sameContent) return;

        contentKey = nextKey;
        contentModel = model;
        fallbackVideoId = fallbackId;
        videoId = null;
        final int token = ++generation;
        if (extraction != null) extraction.cancel(true);
        extraction = null;
        releasePlayer();
        resolvedSource = null;
        autoplayAt = System.currentTimeMillis() + 5000L;
        textureView.setAlpha(0f);

        if (!isTelevision()) {
            TrailerDiagnostics.log(getContext(), "Mobile device: trailer autoplay disabled");
            return;
        }

        TrailerDiagnostics.log(getContext(), "Resolving TMDB trailer; model="
                + (model == null ? "none" : model.getClass().getName())
                + "; fallback=" + (fallbackId == null ? "none" : "available"));
        extraction = extractorWorker.submit(new Runnable() {
            @Override public void run() {
                try {
                    String resolvedId = model == null ? null : TmdbTrailerResolver.resolve(model);
                    if (Thread.currentThread().isInterrupted()) return;
                    if (resolvedId == null || resolvedId.length() == 0) {
                        resolvedId = fallbackId;
                        TrailerDiagnostics.log(getContext(), resolvedId == null
                                ? "TMDB returned no trailer and no legacy fallback exists"
                                : "TMDB returned no trailer; using legacy YouTube trailer fallback");
                    }
                    final String selectedId = resolvedId;
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (released || token != generation) return;
                            if (selectedId == null || selectedId.length() == 0) {
                                TrailerDiagnostics.log(getContext(), "No playable trailer ID for selected content");
                                return;
                            }
                            videoId = selectedId;
                            startYoutubeExtraction(selectedId, token);
                        }
                    });
                } catch (Throwable error) {
                    TrailerDiagnostics.error(getContext(), "TMDB trailer lookup failed", error);
                    final String selectedId = fallbackId;
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (released || token != generation || selectedId == null) return;
                            videoId = selectedId;
                            startYoutubeExtraction(selectedId, token);
                        }
                    });
                }
            }
        });
    }

    private void startYoutubeExtraction(final String id, final int token) {
        TrailerDiagnostics.log(getContext(), "Starting YouTube stream extraction for TMDB key " + id);
        extraction = extractorWorker.submit(new Runnable() {
            @Override public void run() {
                try {
                    final TrailerPlaybackSourceV2 source =
                            SidstugaCompatibleExtractor.extract(id, 1080, true);
                    if (source == null || Thread.currentThread().isInterrupted()) {
                        TrailerDiagnostics.log(getContext(), "Trailer extractor returned no playable source");
                        return;
                    }
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (released || token != generation || !id.equals(videoId)) return;
                            resolvedSource = source;
                            TrailerDiagnostics.log(getContext(), "Trailer source resolved; height="
                                    + source.height + "; separateAudio=" + source.hasSeparateAudio()
                                    + "; hls=" + source.hls);
                            if (surfaceReady) startPlayback(token);
                        }
                    });
                } catch (Throwable error) {
                    TrailerDiagnostics.error(getContext(), "Trailer extraction failed", error);
                }
            }
        });
    }

    private boolean isTelevision() {
        try {
            UiModeManager manager = (UiModeManager) getContext().getSystemService(Context.UI_MODE_SERVICE);
            if (manager != null && manager.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION) return true;
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "TV mode detection failed", error);
        }
        String model = Build.MODEL == null ? "" : Build.MODEL.toLowerCase(java.util.Locale.ROOT);
        String brand = Build.BRAND == null ? "" : Build.BRAND.toLowerCase(java.util.Locale.ROOT);
        return model.contains("fire") || brand.contains("amazon");
    }

    private void startPlayback(final int token) {
        if (released || token != generation || !surfaceReady || resolvedSource == null || player != null) return;
        try {
            // Use the stable public Media3 API names. The previous implementation
            // used obfuscated Sidstuga class/method names (C2.B, C2.t, W2.*),
            // which do not exist in the NexTv APK and silently prevented playback.
            Class<?> builderClass = Class.forName("androidx.media3.exoplayer.ExoPlayer$Builder");
            Object builder = builderClass.getConstructor(Context.class).newInstance(getContext());
            player = builderClass.getMethod("build").invoke(builder);

            Class<?> playerClass = Class.forName("androidx.media3.exoplayer.ExoPlayer");
            // Banner trailers loop continuously, matching the reference behavior.
            // Keep the NexTv preference for trailer audio (do not mute playback).
            playerClass.getMethod("setRepeatMode", int.class).invoke(player, 2);
            if (videoSurface == null) throw new IllegalStateException("Video surface is not ready");
            playerClass.getMethod("setVideoSurface", Surface.class).invoke(player, videoSurface);

            Class<?> mediaItemClass = Class.forName("androidx.media3.common.MediaItem");
            Object videoItem = mediaItemClass.getMethod("fromUri", String.class)
                    .invoke(null, resolvedSource.videoUrl);

            // Configure a real HTTP data source with a browser-like UA. YouTube
            // googlevideo URLs can reject generic/default client headers.
            Class<?> httpFactoryClass = Class.forName("androidx.media3.datasource.DefaultHttpDataSource$Factory");
            Object httpFactory = httpFactoryClass.getConstructor().newInstance();
            httpFactoryClass.getMethod("setUserAgent", String.class).invoke(httpFactory,
                    "Mozilla/5.0 (Linux; Android 12; Android TV) AppleWebKit/537.36 Chrome/133.0.0.0 Safari/537.36");

            Class<?> dataSourceFactoryClass = Class.forName("androidx.media3.datasource.DataSource$Factory");
            Class<?> defaultDataSourceFactoryClass = Class.forName("androidx.media3.datasource.DefaultDataSource$Factory");
            Object dataSourceFactory = defaultDataSourceFactoryClass
                    .getConstructor(Context.class, dataSourceFactoryClass)
                    .newInstance(getContext(), httpFactory);

            Class<?> mediaSourceFactoryClass = Class.forName("androidx.media3.exoplayer.source.DefaultMediaSourceFactory");
            Object mediaSourceFactory = mediaSourceFactoryClass
                    .getConstructor(dataSourceFactoryClass).newInstance(dataSourceFactory);

            if (resolvedSource.hasSeparateAudio()) {
                Class<?> mediaSourceClass = Class.forName("androidx.media3.exoplayer.source.MediaSource");
                Method createSource = mediaSourceFactoryClass.getMethod("createMediaSource", mediaItemClass);
                Object videoSource = createSource.invoke(mediaSourceFactory, videoItem);
                Object audioItem = mediaItemClass.getMethod("fromUri", String.class)
                        .invoke(null, resolvedSource.audioUrl);
                Object audioSource = createSource.invoke(mediaSourceFactory, audioItem);
                Object sourceArray = Array.newInstance(mediaSourceClass, 2);
                Array.set(sourceArray, 0, videoSource);
                Array.set(sourceArray, 1, audioSource);
                Class<?> mergingClass = Class.forName("androidx.media3.exoplayer.source.MergingMediaSource");
                Object mergedSource = mergingClass.getConstructor(sourceArray.getClass()).newInstance(sourceArray);
                playerClass.getMethod("setMediaSource", mediaSourceClass).invoke(player, mergedSource);
                TrailerDiagnostics.log(getContext(), "Separate video/audio sources merged with public Media3 API");
            } else {
                playerClass.getMethod("setMediaItem", mediaItemClass).invoke(player, videoItem);
            }

            addFirstFrameListener(playerClass, token);
            playerClass.getMethod("prepare").invoke(player);
            TrailerDiagnostics.log(getContext(), "Media3 player prepared; api=public; version-compatible");

            long delay = Math.max(0L, autoplayAt - System.currentTimeMillis());
            main.postDelayed(new Runnable() {
                @Override public void run() {
                    if (!released && token == generation && player != null) {
                        try {
                            Class<?> api = Class.forName("androidx.media3.common.Player");
                            api.getMethod("setPlayWhenReady", boolean.class).invoke(player, true);
                            TrailerDiagnostics.log(getContext(), "Trailer playback started after " + delay + "ms");
                        } catch (Throwable error) {
                            TrailerDiagnostics.error(getContext(), "Could not start trailer", error);
                        }
                    }
                }
            }, delay);
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "Could not create inline player using public Media3 API", error);
            releasePlayer();
        }
    }

    private void applyZoomCrop() {
        int width = textureView.getWidth();
        int height = textureView.getHeight();
        if (width <= 0 || height <= 0 || videoAspectRatio <= 0f) return;
        float viewportRatio = (float) width / (float) height;
        float scaleX = 1f;
        float scaleY = 1f;
        if (videoAspectRatio > viewportRatio) {
            scaleX = videoAspectRatio / viewportRatio;
        } else {
            scaleY = viewportRatio / videoAspectRatio;
        }
        Matrix transform = new Matrix();
        transform.setScale(scaleX, scaleY, width / 2f, height / 2f);
        textureView.setTransform(transform);
    }

    private void updateVideoAspectRatio(Object videoSize) {
        if (videoSize == null) return;
        try {
            int width = videoSize.getClass().getField("width").getInt(videoSize);
            int height = videoSize.getClass().getField("height").getInt(videoSize);
            float pixelRatio = videoSize.getClass().getField("pixelWidthHeightRatio").getFloat(videoSize);
            if (width > 0 && height > 0 && pixelRatio > 0f) {
                videoAspectRatio = ((float) width * pixelRatio) / (float) height;
                applyZoomCrop();
                TrailerDiagnostics.log(getContext(), "Video aspect ratio updated with zoom crop: "
                        + videoAspectRatio);
            }
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "Could not read video aspect ratio", error);
        }
    }

    private void addFirstFrameListener(Class<?> playerClass, final int token) {
        try {
            final Class<?> videoListener = Class.forName("androidx.media3.common.VideoListener");
            Object listener = Proxy.newProxyInstance(videoListener.getClassLoader(),
                    new Class<?>[] { videoListener }, new InvocationHandler() {
                        @Override public Object invoke(Object proxy, Method method, Object[] args) {
                            if (method.getDeclaringClass() == Object.class) {
                                if ("hashCode".equals(method.getName())) return Integer.valueOf(System.identityHashCode(proxy));
                                if ("equals".equals(method.getName())) return Boolean.valueOf(proxy == args[0]);
                                if ("toString".equals(method.getName())) return "NexTvTrailerVideoListener";
                            }
                            if ("onVideoSizeChanged".equals(method.getName())
                                    && args != null && args.length > 0) updateVideoAspectRatio(args[0]);
                            if ("onRenderedFirstFrame".equals(method.getName())) fadeFirstFrame(token);
                            return null;
                        }
                    });
            playerClass.getMethod("addVideoListener", videoListener).invoke(player, listener);
            TrailerDiagnostics.log(getContext(), "Media3 VideoListener attached");
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "Could not attach Media3 first-frame listener", error);
        }
    }

    private void fadeFirstFrame(final int token) {
        main.post(new Runnable() {
            @Override public void run() {
                if (!released && token == generation) {
                    textureView.animate().alpha(1f).setDuration(300L).start();
                    TrailerDiagnostics.log(getContext(), "First trailer frame rendered");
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
            try { playerClass.getMethod("setVideoSurface", Surface.class).invoke(old, (Object) null); }
            catch (Throwable ignored) {}
            try { playerClass.getMethod("stop").invoke(old); } catch (Throwable ignored) {}
            try { playerClass.getMethod("release").invoke(old); } catch (Throwable ignored) {}
            TrailerDiagnostics.log(getContext(), "Media3 player released");
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "Player release failed", error);
        }
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
        videoSurface = new Surface(surface);
        surfaceReady = true;
        TrailerDiagnostics.log(getContext(), "Trailer texture surface available");
        if (resolvedSource != null) startPlayback(generation);
    }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {}

    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
        surfaceReady = false;
        releasePlayer();
        if (videoSurface != null) {
            videoSurface.release();
            videoSurface = null;
        }
        textureView.setAlpha(0f);
        TrailerDiagnostics.log(getContext(), "Trailer texture surface destroyed");
        return true;
    }

    @Override public void onSurfaceTextureUpdated(SurfaceTexture surface) {}

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        released = false;
        clearFocus();
        textureView.clearFocus();
        TrailerDiagnostics.log(getContext(), "Backdrop attached to window");
        if (contentKey != null && extraction == null && resolvedSource == null && isTelevision()) {
            final Object currentModel = contentModel;
            final String currentFallback = fallbackVideoId;
            contentKey = null;
            setContentModel(currentModel, currentFallback);
        }
    }

    @Override protected void onDetachedFromWindow() {
        generation++;
        if (extraction != null) extraction.cancel(true);
        extraction = null;
        resolvedSource = null;
        surfaceReady = false;
        releasePlayer();
        if (videoSurface != null) {
            videoSurface.release();
            videoSurface = null;
        }
        TrailerDiagnostics.log(getContext(), "Trailer overlay detached; player released");
        super.onDetachedFromWindow();
    }
}
