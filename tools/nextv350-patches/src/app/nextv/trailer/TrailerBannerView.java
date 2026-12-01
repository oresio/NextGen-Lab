package app.nextv.trailer;

import android.app.UiModeManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import java.io.InputStream;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Native backdrop layer: original artwork remains visible below the inline trailer. */
public final class TrailerBannerView extends FrameLayout implements TextureView.SurfaceTextureListener {
    private final ImageView backdropView;
    private final TextureView textureView;
    private Surface videoSurface;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService extractorWorker = Executors.newSingleThreadExecutor();
    private final ExecutorService imageWorker = Executors.newSingleThreadExecutor();
    private Future<?> extraction;
    private Future<?> imageLoad;
    private Object player;
    private String videoId;
    private String backdropUrl;
    private Object contentModel;
    private String fallbackVideoId;
    private String contentKey;
    private TrailerPlaybackSourceV2 resolvedSource;
    private int generation;
    private int imageGeneration;
    private boolean surfaceReady;
    private boolean released;
    private long autoplayAt;
    private float imageAspectRatio = 16f / 9f;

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

        backdropView = new ImageView(context);
        backdropView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        backdropView.setBackgroundColor(Color.TRANSPARENT);
        backdropView.setFocusable(false);
        backdropView.setClickable(false);
        addView(backdropView, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        textureView = new TextureView(context);
        textureView.setAlpha(0f);
        textureView.setFocusable(false);
        textureView.setFocusableInTouchMode(false);
        textureView.setClickable(false);
        textureView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        textureView.setOpaque(false);
        textureView.setSurfaceTextureListener(this);
        addView(textureView, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        TrailerDiagnostics.log(context, "Backdrop view created; fallbackVideoId=" + safe(fallbackId)
                + "; image=" + (imageUrl == null ? "null" : "present"));
        setBackdrop(imageUrl);
        setContentModel(model, fallbackId);
        clearFocus();
        textureView.clearFocus();
        backdropView.clearFocus();
    }

    private static String safe(String value) {
        return value == null ? "null" : value;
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
            TrailerDiagnostics.log(getContext(), "Backdrop URL empty; using neutral fallback");
            return;
        }
        imageLoad = imageWorker.submit(new Runnable() {
            @Override public void run() {
                Bitmap bitmap = null;
                HttpURLConnection connection = null;
                try {
                    connection = (HttpURLConnection) new URL(url).openConnection();
                    connection.setConnectTimeout(10000);
                    connection.setReadTimeout(15000);
                    connection.setInstanceFollowRedirects(true);
                    connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12; Android TV)");
                    BitmapFactory.Options bounds = new BitmapFactory.Options();
                    bounds.inJustDecodeBounds = true;
                    try (InputStream input = connection.getInputStream()) {
                        BitmapFactory.decodeStream(input, null, bounds);
                    }
                    connection.disconnect();
                    connection = null;

                    int targetW = Math.max(640, getResources().getDisplayMetrics().widthPixels * 2);
                    int targetH = Math.max(360, getResources().getDisplayMetrics().heightPixels * 2);
                    int sample = 1;
                    while (bounds.outWidth / (sample * 2) >= targetW
                            && bounds.outHeight / (sample * 2) >= targetH) sample *= 2;

                    connection = (HttpURLConnection) new URL(url).openConnection();
                    connection.setConnectTimeout(10000);
                    connection.setReadTimeout(15000);
                    connection.setInstanceFollowRedirects(true);
                    connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12; Android TV)");
                    BitmapFactory.Options options = new BitmapFactory.Options();
                    options.inSampleSize = sample;
                    options.inPreferredConfig = Bitmap.Config.RGB_565;
                    try (InputStream input = connection.getInputStream()) {
                        bitmap = BitmapFactory.decodeStream(input, null, options);
                    }
                } catch (Throwable error) {
                    TrailerDiagnostics.error(getContext(), "Backdrop image load failed", error);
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
                            TrailerDiagnostics.log(getContext(), "Backdrop image loaded "
                                    + result.getWidth() + "x" + result.getHeight());
                        }
                    });
                }
            }
        });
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
        if (nextKey.equals(contentKey)
                && ((fallbackId == null && this.fallbackVideoId == null)
                    || (fallbackId != null && fallbackId.equals(this.fallbackVideoId)))) return;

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
        backdropView.clearFocus();
        TrailerDiagnostics.log(getContext(), "Backdrop attached to window");
        if (contentKey != null && extraction == null && resolvedSource == null && isTelevision()) {
            final Object currentModel = contentModel;
            final String currentFallback = fallbackVideoId;
            contentKey = null;
            setContentModel(currentModel, currentFallback);
        }
        if (backdropUrl != null && backdropView.getDrawable() == null) {
            final String currentImage = backdropUrl;
            backdropUrl = null;
            setBackdrop(currentImage);
        }
    }

    @Override protected void onDetachedFromWindow() {
        generation++;
        imageGeneration++;
        if (extraction != null) extraction.cancel(true);
        if (imageLoad != null) imageLoad.cancel(true);
        extraction = null;
        imageLoad = null;
        resolvedSource = null;
        surfaceReady = false;
        releasePlayer();
        if (videoSurface != null) {
            videoSurface.release();
            videoSurface = null;
        }
        TrailerDiagnostics.log(getContext(), "Backdrop detached; workers retained for safe reattachment");
        super.onDetachedFromWindow();
    }
}
