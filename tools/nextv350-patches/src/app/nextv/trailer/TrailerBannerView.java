package app.nextv.trailer;

import android.app.UiModeManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Matrix;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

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
    private final FrameLayout viewport;
    private final TextureView surface;
    private boolean surfaceAvailable;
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
        // Keep the TextureView attached to a live window while transparent. An INVISIBLE
        // parent can prevent SurfaceTexture creation on Fire OS, leaving ExoPlayer READY
        // but with no video output surface to render into.
        viewport.setVisibility(View.VISIBLE);
        viewport.setAlpha(0f);
        addView(viewport, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        surface = new TextureView(context);
        // TextureView participates in the normal View/Compose composition order.
        // Unlike SurfaceView.setZOrderOnTop(true), it cannot cover navigation,
        // hero text, or the carousels outside this banner viewport.
        surface.setOpaque(false);
        surface.setFocusable(false);
        surface.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        surface.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(android.graphics.SurfaceTexture texture, int width, int height) {
                surfaceAvailable = true;
                attachVideoSurface();
            }
            @Override public void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture texture, int width, int height) {
                surfaceAvailable = true;
                attachVideoSurface();
            }
            @Override public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture texture) {
                surfaceAvailable = false;
                if (player != null) {
                    try { clearTextureOutput(); }
                    catch (Throwable error) {
                        TrailerDiagnostics.error(getContext(), "ExoPlayer texture clear failed", error);
                    }
                }
                return true;
            }
            @Override public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture texture) {
                // TextureView updates are direct evidence that a decoded frame reached
                // the banner surface; do not wait solely for AnalyticsListener callbacks.
                revealFirstFrame(generation, "TextureView frame update");
            }
        });
        viewport.addView(surface, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        surface.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View view, int left, int top, int right, int bottom,
                                                 int oldLeft, int oldTop, int oldRight, int oldBottom) {
                applyVideoZoom();
            }
        });
        TrailerCompose.registerView(this);
        TrailerDiagnostics.log(context, "Inline ExoPlayer TextureView created in original hero slot");
        setContentModel(model, fallbackId);
        clearFocus();
    }

    public void setBackdrop(String url) {
        TrailerDiagnostics.log(getContext(), "Backdrop remains owned by original Coil composition");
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
        viewport.setVisibility(View.VISIBLE);
        viewport.setAlpha(0f);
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
            // The base APK contains an older Media3 Player interface. Bind through the
            // compatible TextureView API so video respects the banner's normal UI layer order.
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
        if (released || token != generation || player == null || viewport.getAlpha() >= 0.999f) return;
        // The viewport must stay VISIBLE to keep Fire OS creating its TextureView
        // SurfaceTexture. Visibility is therefore not the reveal state: alpha is.
        viewport.setVisibility(View.VISIBLE);
        viewport.animate().cancel();
        viewport.animate().alpha(1f).setDuration(480L).start();
        TrailerDiagnostics.log(getContext(), "Video revealed after " + reason + "; crossfade=480ms");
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
                        viewport.animate().cancel();
                        viewport.setAlpha(0f);
                        viewport.setVisibility(View.INVISIBLE);
                        TrailerDiagnostics.log(getContext(), "Trailer ended; original hero artwork restored");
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

    /** Slight center zoom fills the banner and crops letterbox bars without changing its bounds. */
    private void applyVideoZoom() {
        int width = surface.getWidth();
        int height = surface.getHeight();
        if (width <= 0 || height <= 0) return;
        Matrix transform = new Matrix();
        transform.setScale(1.14f, 1.14f, width / 2f, height / 2f);
        surface.setTransform(transform);
    }

    private void attachVideoSurface() {
        if (player == null || !surfaceAvailable || surface.getSurfaceTexture() == null) return;
        try {
            if (invokeTextureOutput(surface)) {
                TrailerDiagnostics.log(getContext(), "ExoPlayer attached TextureView through compatible runtime API");
            } else {
                TrailerDiagnostics.log(getContext(), "No compatible public TextureView output method found on base Media3 runtime");
            }
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "ExoPlayer texture attach failed", error);
        }
    }

    /** Bind through Media3's TextureView API, keeping the video in normal UI z-order. */
    private boolean invokeTextureOutput(TextureView output) {
        if (player == null) return false;
        try {
            java.lang.reflect.Method method = player.getClass().getMethod("setVideoTextureView", TextureView.class);
            method.invoke(player, output);
            return true;
        } catch (NoSuchMethodException absent) {
            TrailerDiagnostics.error(getContext(), "Base Media3 runtime has no setVideoTextureView API", absent);
            return false;
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "Reflective setVideoTextureView failed", error);
            return false;
        }
    }

    private void clearTextureOutput() {
        if (player == null) return;
        try {
            java.lang.reflect.Method method = player.getClass().getMethod("clearVideoTextureView", TextureView.class);
            method.invoke(player, surface);
        } catch (NoSuchMethodException absent) {
            try {
                java.lang.reflect.Method method = player.getClass().getMethod("setVideoTextureView", TextureView.class);
                method.invoke(player, new Object[] { null });
            } catch (Throwable error) {
                TrailerDiagnostics.error(getContext(), "TextureView output clear failed", error);
            }
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "TextureView output clear failed", error);
        }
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

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            surface.setPivotX(w / 2f); surface.setPivotY(h / 2f);
            surface.setScaleX(1f); surface.setScaleY(1f);
            TrailerDiagnostics.log(getContext(), "ExoPlayer TextureView retains original banner slot " + w + "x" + h);
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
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
        try { viewport.animate().cancel(); } catch (Throwable ignored) {}
        viewport.setAlpha(0f);
        viewport.setVisibility(View.INVISIBLE);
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
            try { clearTextureOutput(); } catch (Throwable ignored) {}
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
        releasePlayer();
    }
}
