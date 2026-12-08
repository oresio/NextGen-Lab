package app.nextv.trailer;

import android.app.UiModeManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.ViewParent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.Renderer;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.MergingMediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;

import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Inline ExoPlayer trailer renderer in the existing hero-video slot. */
@UnstableApi
public final class TrailerBannerView extends FrameLayout {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ExecutorService posterWorker = Executors.newSingleThreadExecutor();
    private final FrameLayout viewport;
    private final ImageView poster;
    private String backdropUrl;
    private int posterGeneration;
    private final SurfaceView surface;
    private boolean surfaceAvailable;
    private ViewGroup surfaceHost;
    private Future<?> task;
    private Object model;
    private String fallbackId, contentKey, videoId;
    private ExoPlayer player;
    private int generation;
    private boolean released, started;
    private boolean firstFrameListenerInstalled;
    private Object analyticsListener;
    private Object playerListener;
    private long autoplayAt;

    private final Runnable autoplay = new Runnable() {
        @Override public void run() {
            if (released || player == null || videoId == null || started || !isTelevision()) return;
            started = true;
            invokePlaybackCommand(true);
            TrailerDiagnostics.log(getContext(), "ExoPlayer autoplay after 5-second hero hold");
        }
    };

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
        viewport = new FrameLayout(context);
        viewport.setBackgroundColor(Color.TRANSPARENT);
        viewport.setClipChildren(true);
        viewport.setClipToPadding(true);
        viewport.setVisibility(View.VISIBLE);
        addView(viewport, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        // Use the standard SurfaceView layer behind the app window. The native poster
        // is deliberately added AFTER the SurfaceView, so it is a normal window view
        // covering the video until the first frame arrives. Compose/UI overlays remain
        // in the app window and therefore stay above the video surface.
        surface = new SurfaceView(context);
        surface.setFocusable(false);
        surface.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        surface.setZOrderMediaOverlay(false);
        surface.getHolder().setFormat(android.graphics.PixelFormat.OPAQUE);
        surface.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override public void surfaceCreated(SurfaceHolder holder) {
                surfaceAvailable = true;
                TrailerDiagnostics.log(getContext(), "SurfaceView surfaceCreated valid="
                        + holder.getSurface().isValid() + "; view=" + surface.getWidth() + "x" + surface.getHeight()
                        + "; frame=" + holder.getSurfaceFrame());
                attachVideoSurface();
            }
            @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
                surfaceAvailable = true;
                TrailerDiagnostics.log(getContext(), "SurfaceView surfaceChanged format=" + format
                        + "; buffer=" + width + "x" + height + "; view=" + surface.getWidth() + "x" + surface.getHeight());
                attachVideoSurface();
            }
            @Override public void surfaceDestroyed(SurfaceHolder holder) {
                surfaceAvailable = false;
                if (player != null) {
                    try { clearSurfaceOutput(); }
                    catch (Throwable error) { TrailerDiagnostics.error(getContext(), "ExoPlayer SurfaceView clear failed", error); }
                }
            }
        });
        // The SurfaceView is attached to the activity decor root in onAttachedToWindow,
        // as a sibling of the Compose content, rather than nested inside AndroidView.
        poster = new ImageView(context);
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        poster.setBackgroundColor(Color.BLACK);
        poster.setFocusable(false);
        poster.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        viewport.addView(poster, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        setBackdrop(imageUrl);
        TrailerCompose.registerView(this);
        TrailerDiagnostics.log(context, "Inline ExoPlayer SurfaceView created for decor-root hosting in original hero slot");
        setContentModel(model, fallbackId);
        clearFocus();
    }

    public void setBackdrop(final String url) {
        if (released || url == null || url.length() == 0 || url.equals(backdropUrl)) return;
        backdropUrl = url;
        final int token = ++posterGeneration;
        poster.setVisibility(View.VISIBLE);
        posterWorker.submit(new Runnable() {
            @Override public void run() {
                HttpURLConnection connection = null;
                InputStream input = null;
                try {
                    connection = (HttpURLConnection) new URL(url).openConnection();
                    connection.setConnectTimeout(12000);
                    connection.setReadTimeout(20000);
                    connection.setInstanceFollowRedirects(true);
                    connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 11; Fire TV) AppleWebKit/537.36 Chrome/120.0 Safari/537.36");
                    input = connection.getInputStream();
                    final Bitmap bitmap = BitmapFactory.decodeStream(input);
                    if (bitmap == null) throw new IllegalStateException("Backdrop image decode returned null");
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (released || token != posterGeneration || !url.equals(backdropUrl)) {
                                bitmap.recycle();
                                return;
                            }
                            poster.setImageBitmap(bitmap);
                            poster.setVisibility(View.VISIBLE);
                            TrailerDiagnostics.log(getContext(), "Native hero poster loaded into shared video container");
                        }
                    });
                } catch (Throwable error) {
                    TrailerDiagnostics.error(getContext(), "Native hero poster load failed; keeping black backdrop", error);
                } finally {
                    try { if (input != null) input.close(); } catch (Throwable ignored) {}
                    if (connection != null) connection.disconnect();
                }
            }
        });
    }

    public void setContentModel(final Object nextModel, final String nextFallback) {
        if (released) return;
        String key = nextModel == null ? "legacy:" + String.valueOf(nextFallback)
                : nextModel.getClass().getName() + ":" + nextModel.hashCode();
        if (key.equals(contentKey) && java.util.Objects.equals(nextFallback, fallbackId)) return;
        contentKey = key; model = nextModel; fallbackId = nextFallback; videoId = null;
        started = false; firstFrameListenerInstalled = false; analyticsListener = null; playerListener = null;
        final int token = ++generation;
        main.removeCallbacks(autoplay);
        if (task != null) task.cancel(true);
        releasePlayer();
        poster.setVisibility(View.VISIBLE);
        viewport.setVisibility(View.VISIBLE);
        autoplayAt = System.currentTimeMillis() + 5000L;
        TrailerDiagnostics.log(getContext(), "Hero artwork retained; resolving TMDB trailer for ExoPlayer; key=" + key);
        if (!isTelevision()) {
            TrailerDiagnostics.log(getContext(), "Mobile autoplay disabled");
            return;
        }
        // Debounce focus movement: do not contact TMDB/YouTube or allocate a
        // decoder while the user is still browsing the VOD carousel. The original
        // artwork remains visible and updates independently.
        main.postDelayed(new Runnable() {
            @Override public void run() {
                if (released || token != generation || !key.equals(contentKey)) return;
                TrailerDiagnostics.log(getContext(), "Hero selection stable for 5s; starting trailer resolution");
                task = worker.submit(new Runnable() {
                    @Override public void run() {
                        try {
                            // A valid trailer ID already stored in the selected model wins;
                            // TMDB lookup is only a fallback when that field is absent.
                            String resolved = nextFallback != null && nextFallback.matches("[A-Za-z0-9_-]{11}")
                                    ? nextFallback
                                    : (nextModel == null ? null : TmdbTrailerResolver.resolve(nextModel));
                            final String id = resolved != null && resolved.matches("[A-Za-z0-9_-]{11}")
                                    ? resolved
                                    : (nextFallback != null && nextFallback.matches("[A-Za-z0-9_-]{11}")
                                            ? nextFallback : null);
                            TrailerDiagnostics.log(getContext(), "Trailer key resolution: tmdb="
                                    + (resolved == null ? "none" : "valid")
                                    + "; legacyFallback=" + (nextFallback == null ? "none" : "present")
                                    + "; selected=" + (id == null ? "none" : "valid"));
                            if (Thread.currentThread().isInterrupted()) return;
                            main.post(new Runnable() {
                                @Override public void run() {
                                    if (released || token != generation || !key.equals(contentKey)) return;
                                    if (id == null || !id.matches("[A-Za-z0-9_-]{11}")) {
                                        TrailerDiagnostics.log(getContext(), "No valid English TMDB YouTube trailer; artwork retained");
                                        return;
                                    }
                                    videoId = id;
                                    TrailerDiagnostics.log(getContext(), "TMDB trailer selected; extracting stream; videoId=" + id);
                                    createPlayer(token);
                                    extractAndPrepare(id, token);
                                }
                            });
                        } catch (Throwable error) {
                            TrailerDiagnostics.error(getContext(), "TMDB trailer resolution failed", error);
                        }
                    }
                });
            }
        }, 5000L);
    }

    private void createPlayer(final int token) {
        try {
            // The original NexTv APK already contains an older Media3 ImageOutput in classes3.dex.
            // Disable the optional image renderer: this trailer player only needs video/audio,
            // and constructing ImageRenderer links against the incompatible old ImageOutput.NO_OP.
            DefaultRenderersFactory renderersFactory = new DefaultRenderersFactory(getContext()) {
                @Override
                protected void buildImageRenderers(ArrayList<Renderer> out) {
                    TrailerDiagnostics.log(TrailerBannerView.this.getContext(), "Media3 image renderer disabled; trailer playback uses video/audio only");
                }
            };
            player = new ExoPlayer.Builder(getContext(), renderersFactory).build();
            // Keep trailer audio at half volume (50%) without changing device volume.
            applyTrailerVolume(0.5f);
            // Restore the established trailer zoom factor (1.4x) to crop out
            // letterbox/pillarbox bars. Keep the decoder crop-to-fill mode as well.
            applyTrailerZoom(1.4f);
            applyTrailerCropToFill();
            // SurfaceView avoids a full-banner TextureView GPU allocation on Fire OS 8.
            attachVideoSurface();
            installFirstFrameListener(token);
            installPlayerDiagnosticsListener();
            TrailerDiagnostics.log(getContext(), "Media3 ExoPlayer initialized; runtime diagnostics listeners installed");
            schedulePlaybackPoll(token);
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "ExoPlayer initialization failed", error);
            releasePlayer();
        }
    }

    /** Apply the established 1.4x trailer zoom around the banner centre. */
    private void applyTrailerZoom(float zoom) {
        try {
            surface.setPivotX(surface.getWidth() / 2f);
            surface.setPivotY(surface.getHeight() / 2f);
            surface.setScaleX(zoom);
            surface.setScaleY(zoom);
            TrailerDiagnostics.log(getContext(), "Trailer zoom applied: " + zoom + "x");
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "Could not apply trailer zoom", error);
        }
    }

    /** Restore the trailer's zoom-to-fill behaviour using MediaCodec scaling. */
    private void applyTrailerCropToFill() {
        if (player == null) return;
        try {
            // MediaCodec.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING = 2.
            java.lang.reflect.Method method = player.getClass().getMethod("setVideoScalingMode", int.class);
            method.invoke(player, Integer.valueOf(2));
            TrailerDiagnostics.log(getContext(), "ExoPlayer trailer zoom restored: crop-to-fill (scalingMode=2)");
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "Could not apply trailer crop-to-fill zoom", error);
        }
    }

    /** Set the trailer player gain independently of the device master volume. */
    private void applyTrailerVolume(float volume) {
        if (player == null) return;
        try {
            java.lang.reflect.Method method = player.getClass().getMethod("setVolume", float.class);
            method.invoke(player, Float.valueOf(Math.max(0f, Math.min(1f, volume))));
            TrailerDiagnostics.log(getContext(), "ExoPlayer trailer volume set to 50%");
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "Could not set trailer volume to 50%", error);
        }
    }

    private void installFirstFrameListener(final int token) {
        try {
            final Class<?> listenerType = Class.forName("androidx.media3.exoplayer.analytics.AnalyticsListener");
            Object listener = java.lang.reflect.Proxy.newProxyInstance(
                    listenerType.getClassLoader(), new Class<?>[] { listenerType },
                    new java.lang.reflect.InvocationHandler() {
                        @Override public Object invoke(Object proxy, java.lang.reflect.Method method, Object[] args) {
                            if ("onRenderedFirstFrame".equals(method.getName())) {
                                main.post(new Runnable() {
                                    @Override public void run() { revealFirstFrame(token, "first rendered frame"); }
                                });
                            }
                            if (method.getDeclaringClass() == Object.class) {
                                if ("hashCode".equals(method.getName())) return Integer.valueOf(System.identityHashCode(proxy));
                                if ("equals".equals(method.getName())) return Boolean.valueOf(proxy == args[0]);
                                if ("toString".equals(method.getName())) return "NexTvFirstFrameListener";
                            }
                            return null;
                        }
                    });
            java.lang.reflect.Method add = player.getClass().getMethod("addAnalyticsListener", listenerType);
            add.invoke(player, listener);
            analyticsListener = listener;
            firstFrameListenerInstalled = true;
            TrailerDiagnostics.log(getContext(), "Media3 first-frame callback installed");
        } catch (Throwable error) {
            firstFrameListenerInstalled = false;
            analyticsListener = null;
            TrailerDiagnostics.error(getContext(), "First-frame callback unavailable; READY fallback retained", error);
        }
    }

    private void installPlayerDiagnosticsListener() {
        try {
            final Class<?> listenerType = Class.forName("androidx.media3.common.Player$Listener");
            Object listener = java.lang.reflect.Proxy.newProxyInstance(
                    listenerType.getClassLoader(), new Class<?>[] { listenerType },
                    new java.lang.reflect.InvocationHandler() {
                        @Override public Object invoke(Object proxy, java.lang.reflect.Method method, Object[] args) {
                            String name = method.getName();
                            if ("onPlayerError".equals(name) && args != null && args.length > 0) {
                                Object error = args[0];
                                TrailerDiagnostics.error(getContext(), "PLAYER_ERROR: " + String.valueOf(error), null);
                            } else if ("onVideoSizeChanged".equals(name) && args != null && args.length > 0) {
                                TrailerDiagnostics.log(getContext(), "VIDEO_SIZE_CHANGED " + String.valueOf(args[0]));
                            } else if ("onIsPlayingChanged".equals(name) && args != null && args.length > 0) {
                                TrailerDiagnostics.log(getContext(), "IS_PLAYING=" + String.valueOf(args[0]));
                            } else if ("onPlaybackStateChanged".equals(name) && args != null && args.length > 0) {
                                TrailerDiagnostics.log(getContext(), "PLAYBACK_STATE=" + String.valueOf(args[0]));
                            } else if ("onTracksChanged".equals(name)) {
                                TrailerDiagnostics.log(getContext(), "TRACKS_CHANGED");
                            } else if ("onRenderedFirstFrame".equals(name)) {
                                TrailerDiagnostics.log(getContext(), "PLAYER_LISTENER_RENDERED_FIRST_FRAME");
                            }
                            if (method.getDeclaringClass() == Object.class) {
                                if ("hashCode".equals(name)) return Integer.valueOf(System.identityHashCode(proxy));
                                if ("equals".equals(name)) return Boolean.valueOf(proxy == args[0]);
                                if ("toString".equals(name)) return "NexTvPlayerDiagnosticsListener";
                            }
                            return null;
                        }
                    });
            java.lang.reflect.Method add = player.getClass().getMethod("addListener", listenerType);
            add.invoke(player, listener);
            playerListener = listener;
            TrailerDiagnostics.log(getContext(), "Player.Listener diagnostics callback installed");
        } catch (Throwable error) {
            playerListener = null;
            TrailerDiagnostics.error(getContext(), "Player.Listener diagnostics callback unavailable", error);
        }
    }

    private void revealFirstFrame(int token, String reason) {
        if (released || token != generation || player == null) return;
        poster.setVisibility(View.GONE);
        TrailerDiagnostics.log(getContext(), "SurfaceView video revealed after " + reason + "; native poster hidden");
    }

    private void schedulePlaybackPoll(final int token) {
        main.postDelayed(new Runnable() {
            @Override public void run() {
                if (released || token != generation || player == null) return;
                try {
                    java.lang.reflect.Method stateMethod = player.getClass().getMethod("getPlaybackState");
                    int state = ((Number) stateMethod.invoke(player)).intValue();
                    if (state == 3) { // Player.STATE_READY
                        try {
                            Object playing = player.getClass().getMethod("isPlaying").invoke(player);
                            Object position = player.getClass().getMethod("getCurrentPosition").invoke(player);
                            TrailerDiagnostics.log(getContext(), "PLAYER_POLL READY isPlaying="
                                    + playing + " positionMs=" + position);
                        } catch (Throwable ignored) {}
                        if (!firstFrameListenerInstalled) revealFirstFrame(token, "READY fallback");
                    } else if (state == 4) { // Player.STATE_ENDED
                        poster.setVisibility(View.VISIBLE);
                        TrailerDiagnostics.log(getContext(), "Trailer ended; native hero poster restored");
                        return;
                    } else if (state == 2) { // Player.STATE_BUFFERING
                        TrailerDiagnostics.log(getContext(), "ExoPlayer state=BUFFERING videoId=" + videoId);
                    }
                } catch (Throwable error) {
                    TrailerDiagnostics.error(getContext(), "Reflective ExoPlayer playback-state poll failed", error);
                    return;
                }
                schedulePlaybackPoll(token);
            }
        }, 250L);
    }

    private void attachVideoSurface() {
        if (player == null || !surfaceAvailable || surface.getHolder().getSurface() == null
                || !surface.getHolder().getSurface().isValid()) return;
        try {
            // Resolve against the concrete runtime implementation. The ExoPlayer
            // interface in the NexTv base APK does not declare setVideoSurface(),
            // even though the implementation may expose it publicly.
            setVideoSurfaceCompat(surface.getHolder().getSurface());
            TrailerDiagnostics.log(getContext(), "ExoPlayer attached SurfaceView output through concrete runtime API");
        } catch (Throwable error) { TrailerDiagnostics.error(getContext(), "ExoPlayer Surface attach failed", error); }
    }

    /**
     * The retained ExoPlayer interface in the base APK lacks setVideoSurface,
     * but its concrete implementation can expose the method. Calling through
     * the interface emits an invoke-interface reference and crashes with
     * NoSuchMethodError; resolve and invoke the concrete method reflectively.
     */
    private void setVideoSurfaceCompat(android.view.Surface output) throws Exception {
        if (player == null) return;
        java.lang.reflect.Method method = player.getClass().getMethod(
                "setVideoSurface", android.view.Surface.class);
        try {
            method.invoke(player, output);
        } catch (java.lang.reflect.InvocationTargetException error) {
            Throwable cause = error.getCause() == null ? error : error.getCause();
            if (cause instanceof Exception) throw (Exception) cause;
            throw new RuntimeException(cause);
        }
    }

    private void clearSurfaceOutput() {
        if (player == null) return;
        try {
            setVideoSurfaceCompat(null);
            TrailerDiagnostics.log(getContext(), "ExoPlayer Surface output cleared through concrete runtime API");
        } catch (Throwable error) { TrailerDiagnostics.error(getContext(), "Surface output clear failed", error); }
    }

    private void extractAndPrepare(final String id, final int token) {
        task = worker.submit(new Runnable() {
            @Override public void run() {
                try {
                    final TrailerPlaybackSourceV2 source = NexTv_trailer_extractor.extract(id, 480, true);
                    if (Thread.currentThread().isInterrupted()) return;
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (released || token != generation || player == null) return;
                            try {
                                MediaSource media = makeSource(source);
                                prepareSourceCompat(media);
                                invokePlaybackCommand(false);
                                TrailerDiagnostics.log(getContext(), "Source prepared id=" + id
                                        + " height=" + source.height + " maxHeight=480 hls=" + source.hls
                                        + " separateAudio=" + source.hasSeparateAudio()
                                        + " videoMime=" + source.videoMimeType
                                        + " audioMime=" + source.audioMimeType);
                                main.postDelayed(autoplay, Math.max(0L, autoplayAt - System.currentTimeMillis()));
                            } catch (Throwable error) {
                                TrailerDiagnostics.error(getContext(), "ExoPlayer source preparation failed", error);
                            }
                        }
                    });
                } catch (Throwable error) {
                    TrailerDiagnostics.error(getContext(), "NexTv_trailer_extractor failed for " + id, error);
                }
            }
        });
    }

    /**
     * The stable test 50 APK exposes an older ExoPlayer interface than the
     * compile-time Media3 API. Avoid an invoke-interface linkage to
     * setMediaSource(MediaSource); resolve the supported entry point at runtime.
     */
    private void prepareSourceCompat(MediaSource media) throws Exception {
        // The APK's retained Media3 ExoPlayer is older than the compile-time
        // API. Resolve a compatible setMediaSource overload without emitting
        // an invoke-interface reference to a method that may not exist.
        java.lang.reflect.Method selected = null;
        Object[] selectedArgs = null;
        for (java.lang.reflect.Method method : player.getClass().getMethods()) {
            if (!"setMediaSource".equals(method.getName())) continue;
            Class<?>[] types = method.getParameterTypes();
            if (types.length == 0 || !types[0].isAssignableFrom(media.getClass())) continue;
            Object[] args = new Object[types.length];
            args[0] = media;
            boolean supported = true;
            for (int i = 1; i < types.length; i++) {
                if (types[i] == boolean.class || types[i] == Boolean.class) {
                    args[i] = Boolean.TRUE;
                } else if (types[i] == long.class || types[i] == Long.class) {
                    args[i] = -9223372036854775807L; // C.TIME_UNSET
                } else if (types[i] == int.class || types[i] == Integer.class) {
                    args[i] = 0;
                } else {
                    supported = false;
                    break;
                }
            }
            if (supported) {
                selected = method;
                selectedArgs = args;
                break;
            }
        }
        if (selected == null) {
            StringBuilder available = new StringBuilder();
            for (java.lang.reflect.Method method : player.getClass().getMethods()) {
                if ("setMediaSource".equals(method.getName())) {
                    if (available.length() > 0) available.append(", ");
                    available.append(java.util.Arrays.toString(method.getParameterTypes()));
                }
            }
            throw new NoSuchMethodException(
                    "No compatible ExoPlayer setMediaSource overload; available=" + available);
        }
        try {
            selected.invoke(player, selectedArgs);
            TrailerDiagnostics.log(getContext(), "ExoPlayer source installed through runtime overload "
                    + selected.toGenericString());
            // prepare() is also resolved reflectively to avoid linking against
            // a newer Player interface on the stable test 50 runtime.
            java.lang.reflect.Method prepare = player.getClass().getMethod("prepare");
            prepare.invoke(player);
            TrailerDiagnostics.log(getContext(), "ExoPlayer prepare() invoked through runtime API");
        } catch (java.lang.reflect.InvocationTargetException error) {
            Throwable cause = error.getCause() == null ? error : error.getCause();
            if (cause instanceof Exception) throw (Exception) cause;
            throw new RuntimeException(cause);
        }
    }

    private MediaSource makeSource(TrailerPlaybackSourceV2 source) {
        java.util.Map<String, String> headers = new java.util.HashMap<>();
        headers.put("Referer", "https://www.youtube.com/");
        headers.put("Origin", "https://www.youtube.com");
        headers.put("Accept", "*/*");
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent("Mozilla/5.0 (Linux; Android 12; Android TV) AppleWebKit/537.36 Chrome/133.0.0.0 Safari/537.36")
                .setDefaultRequestProperties(headers)
                .setConnectTimeoutMs(20000).setReadTimeoutMs(30000)
                .setAllowCrossProtocolRedirects(true);
        DefaultDataSource.Factory data = new DefaultDataSource.Factory(getContext(), http);
        MediaSource video = new ProgressiveMediaSource.Factory(data)
                .createMediaSource(MediaItem.fromUri(source.videoUrl));
        if (!source.hasSeparateAudio()) return video;
        MediaSource audio = new ProgressiveMediaSource.Factory(data)
                .createMediaSource(MediaItem.fromUri(source.audioUrl));
        return createMergingSourceCompat(video, audio);
    }

    /** Resolve the MergingMediaSource constructor actually present in the retained APK. */
    private MediaSource createMergingSourceCompat(MediaSource video, MediaSource audio) {
        try {
            Class<?> type = Class.forName("androidx.media3.exoplayer.source.MergingMediaSource");
            try {
                java.lang.reflect.Constructor<?> ctor = type.getConstructor(
                        boolean.class, boolean.class, MediaSource[].class);
                Object merged = ctor.newInstance(Boolean.TRUE, Boolean.TRUE,
                        (Object) new MediaSource[] { video, audio });
                TrailerDiagnostics.log(getContext(), "MergingMediaSource using aligned/clip constructor");
                return (MediaSource) merged;
            } catch (NoSuchMethodException absent) {
                java.lang.reflect.Constructor<?> ctor = type.getConstructor(MediaSource[].class);
                Object merged = ctor.newInstance((Object) new MediaSource[] { video, audio });
                TrailerDiagnostics.log(getContext(), "MergingMediaSource using legacy varargs constructor");
                return (MediaSource) merged;
            }
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "Compatible MergingMediaSource constructor unavailable", error);
            throw new IllegalStateException("Cannot merge separate MP4 video and AAC audio tracks", error);
        }
    }

    private boolean isTelevision() {
        try {
            UiModeManager manager = (UiModeManager) getContext().getSystemService(Context.UI_MODE_SERVICE);
            if (manager != null && manager.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION) return true;
        } catch (Throwable error) { TrailerDiagnostics.error(getContext(), "TV mode detection failed", error); }
        String model = Build.MODEL == null ? "" : Build.MODEL.toLowerCase(java.util.Locale.ROOT);
        String brand = Build.BRAND == null ? "" : Build.BRAND.toLowerCase(java.util.Locale.ROOT);
        return model.contains("fire") || brand.contains("amazon");
    }

    private void attachSurfaceToDecorRoot() {
        View root = getRootView();
        if (!(root instanceof ViewGroup)) {
            TrailerDiagnostics.log(getContext(), "SurfaceView decor host unavailable: root is not a ViewGroup");
            return;
        }
        ViewGroup host = (ViewGroup) root;
        if (surfaceHost == host && surface.getParent() == host) {
            updateSurfacePosition();
            return;
        }
        ViewParent oldParent = surface.getParent();
        if (oldParent instanceof ViewGroup) {
            ((ViewGroup) oldParent).removeView(surface);
        }
        try {
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                    Math.max(1, getWidth()), Math.max(1, getHeight()), Gravity.TOP | Gravity.LEFT);
            // Insert at index 0: the video surface must sit BELOW the app's
            // Compose content. Appending it (the TRAILER 07 behaviour) put the
            // SurfaceView above clearlogo, synopsis, poster and every UI layer.
            host.addView(surface, 0, params);
            surfaceHost = host;
            updateSurfacePosition();
            TrailerDiagnostics.log(getContext(), "SurfaceView inserted at decor-root index 0 BELOW Compose content");
        } catch (Throwable error) {
            surfaceHost = null;
            TrailerDiagnostics.error(getContext(), "Could not attach SurfaceView to activity decor root", error);
        }
    }

    private void updateSurfacePosition() {
        if (surfaceHost == null || surface.getParent() != surfaceHost || getWidth() <= 0 || getHeight() <= 0) return;
        int[] viewLocation = new int[2];
        int[] hostLocation = new int[2];
        getLocationInWindow(viewLocation);
        surfaceHost.getLocationInWindow(hostLocation);
        int left = viewLocation[0] - hostLocation[0];
        int top = viewLocation[1] - hostLocation[1];
        ViewGroup.LayoutParams raw = surface.getLayoutParams();
        FrameLayout.LayoutParams params = raw instanceof FrameLayout.LayoutParams
                ? (FrameLayout.LayoutParams) raw
                : new FrameLayout.LayoutParams(getWidth(), getHeight(), Gravity.TOP | Gravity.LEFT);
        boolean changed = params.width != getWidth() || params.height != getHeight()
                || params.leftMargin != left || params.topMargin != top
                || params.gravity != (Gravity.TOP | Gravity.LEFT);
        if (changed) {
            params.width = getWidth();
            params.height = getHeight();
            params.leftMargin = left;
            params.topMargin = top;
            params.gravity = Gravity.TOP | Gravity.LEFT;
            surface.setLayoutParams(params);
            TrailerDiagnostics.log(getContext(), "SurfaceView decor bounds updated x=" + left + " y=" + top
                    + " size=" + getWidth() + "x" + getHeight());
        }
    }

    private void detachSurfaceFromDecorRoot() {
        ViewParent parent = surface.getParent();
        if (parent instanceof ViewGroup) {
            ((ViewGroup) parent).removeView(surface);
        }
        surfaceHost = null;
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        updateSurfacePosition();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            // Do not apply post-layout transforms: SurfaceView transparent-region
            // calculation on Android 11 is based on the untransformed view bounds.
            updateSurfacePosition();
            TrailerDiagnostics.log(getContext(), "ExoPlayer SurfaceView decor-host slot " + w + "x" + h
                    + "; mediaOverlay=false; zOrder=BELOW_APP_CONTENT; format=OPAQUE");
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attachSurfaceToDecorRoot();
        if (contentKey == null && model != null && isTelevision()) {
            Object m = model; String f = fallbackId;
            setContentModel(m, f);
        }
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != View.VISIBLE) {
            stopPlayback("application window hidden");
        } else if (contentKey == null && model != null && isTelevision()) {
            Object m = model; String f = fallbackId;
            setContentModel(m, f);
        }
    }

    @Override protected void onDetachedFromWindow() {
        stopPlayback("AndroidView detached");
        detachSurfaceFromDecorRoot();
        super.onDetachedFromWindow();
    }

    /** Hard-stop all asynchronous work and release native playback on title/screen changes. */
    void stopPlayback(String reason) {
        generation++;
        main.removeCallbacks(autoplay);
        started = false;
        videoId = null;
        contentKey = null;
        if (task != null) {
            task.cancel(true);
            task = null;
        }
        poster.setVisibility(View.VISIBLE);
        viewport.setVisibility(View.VISIBLE);
        releasePlayer();
        TrailerDiagnostics.log(getContext(), "Trailer fully stopped: " + reason);
    }

    /** Avoid linking setPlayWhenReady, which is absent from the Media3 interface in the base APK. */
    private void invokePlaybackCommand(boolean play) {
        if (player == null) return;
        String primary = play ? "play" : "pause";
        try {
            java.lang.reflect.Method method = player.getClass().getMethod(primary);
            method.invoke(player);
            TrailerDiagnostics.log(getContext(), "ExoPlayer " + primary + "() invoked through runtime API");
            return;
        } catch (NoSuchMethodException ignored) {
            // Older runtime fallback below.
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "ExoPlayer " + primary + "() failed", error);
            return;
        }
        try {
            java.lang.reflect.Method method = player.getClass().getMethod("setPlayWhenReady", boolean.class);
            method.invoke(player, Boolean.valueOf(play));
            TrailerDiagnostics.log(getContext(), "ExoPlayer setPlayWhenReady invoked reflectively");
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "No compatible ExoPlayer playback command", error);
        }
    }

    private void releasePlayer() {
        if (player != null) {
            ExoPlayer old = player;
            try { clearSurfaceOutput(); } catch (Throwable ignored) {}
            player = null;
            firstFrameListenerInstalled = false;
            analyticsListener = null;
            playerListener = null;
            // Use runtime reflection for lifecycle methods so this DEX remains
            // compatible with the older Media3 Player interface in the base APK.
            try { old.getClass().getMethod("stop").invoke(old); }
            catch (Throwable error) {
                TrailerDiagnostics.error(getContext(), "ExoPlayer stop failed during content switch", error);
            }
            try { old.getClass().getMethod("clearMediaItems").invoke(old); }
            catch (Throwable error) {
                TrailerDiagnostics.error(getContext(), "ExoPlayer media clear failed during content switch", error);
            }
            try { old.release(); } catch (Throwable error) {
                TrailerDiagnostics.error(getContext(), "ExoPlayer release failed", error);
            }
        }
    }

    public void release() {
        if (released) return;
        released = true; generation++;
        main.removeCallbacksAndMessages(null);
        if (task != null) task.cancel(true);
        worker.shutdownNow();
        posterGeneration++;
        posterWorker.shutdownNow();
        releasePlayer();
        detachSurfaceFromDecorRoot();
    }
}
