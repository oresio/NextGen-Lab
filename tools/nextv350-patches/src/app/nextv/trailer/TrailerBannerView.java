package app.nextv.trailer;

import android.app.UiModeManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.LinearGradient;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.TextureView;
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
import androidx.media3.exoplayer.DefaultLoadControl;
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
    private Future<?> posterTask;
    private final FrameLayout viewport;
    private final ImageView poster;
    private final View leftGradient;
    private String backdropUrl;
    private int posterGeneration;
    private final TextureView textureView;
    private Future<?> task;
    private Object model;
    private String fallbackId, contentKey, videoId;
    private ExoPlayer player;
    private int generation;
    private boolean released, started;
    private boolean firstFrameListenerInstalled;
    private int lastPlaybackState = -1;
    private long lastBufferMetricsAtMs;
    private Object analyticsListener;
    private Object playerListener;
    private long autoplayAt;
    private Runnable invalidSelectionTimeout;
    // Remember a naturally completed title so detaching/reattaching the banner
    // does not replay the same trailer after it has already finished.
    private String finishedContentKey;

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
        // TextureView is composed inside the original hero viewport. The poster
        // remains a normal view above it until Media3 confirms the first frame.
        textureView = new TextureView(context);
        textureView.setOpaque(true);
        textureView.setFocusable(false);
        textureView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        viewport.addView(textureView, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        poster = new ImageView(context);
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        poster.setBackgroundColor(Color.TRANSPARENT);
        poster.setFocusable(false);
        poster.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        viewport.addView(poster, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        // Keep the existing darkening reach through the centre of the banner.
        // Extend the same soft fade only towards the upper and lower corners,
        // matching the curved C-shaped contour requested for the hero.
        leftGradient = new View(context) {
            private final Paint gradientPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                final float width = getWidth();
                final float height = getHeight();
                if (width <= 0f || height <= 0f) return;
                final int bands = 64;
                final int[] colors = new int[] {
                        Color.argb(0x48, 0, 0, 0),
                        Color.argb(0x24, 0, 0, 0),
                        Color.TRANSPARENT
                };
                final float[] stops = new float[] { 0f, 0.42f, 1f };
                for (int i = 0; i < bands; i++) {
                    final float top = height * i / bands;
                    final float bottom = height * (i + 1) / bands;
                    final float middle = (top + bottom) * 0.5f / height;
                    final float edge = Math.abs(middle * 2f - 1f);
                    // Centre remains at the original fade width; only the
                    // top/bottom edges gain additional horizontal reach.
                    final float reach = width * (0.46f + 0.38f * edge * edge);
                    gradientPaint.setShader(new LinearGradient(
                            0f, 0f, reach, 0f, colors, stops, Shader.TileMode.CLAMP));
                    canvas.drawRect(0f, top, reach, bottom, gradientPaint);
                }
                gradientPaint.setShader(null);
            }
        };
        leftGradient.setFocusable(false);
        leftGradient.setClickable(false);
        leftGradient.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        viewport.addView(leftGradient, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        setBackdrop(imageUrl);
        TrailerCompose.registerView(this);
        TrailerDiagnostics.log(context, "Inline ExoPlayer TextureView created inside original hero viewport; poster overlays video until first frame");
        setContentModel(model, fallbackId);
        clearFocus();
    }

    public void setBackdrop(final String url) {
        if (released || url == null || url.length() == 0) return;
        // A failed previous request must not permanently suppress retries for the same URL.
        if (url.equals(backdropUrl) && poster.getDrawable() != null) return;
        backdropUrl = url;
        final int token = ++posterGeneration;
        // A single-thread queue can otherwise spend several seconds downloading
        // posters for titles the user has already left. Cancel the previous
        // request so the newest selected title gets the worker immediately.
        if (posterTask != null) {
            posterTask.cancel(true);
            posterTask = null;
        }
        poster.setVisibility(View.VISIBLE);
        posterTask = posterWorker.submit(new Runnable() {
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
                    TrailerDiagnostics.error(getContext(), "Native hero poster load failed; preserving last available artwork", error);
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
        if (invalidSelectionTimeout != null) {
            main.removeCallbacks(invalidSelectionTimeout);
            invalidSelectionTimeout = null;
        }
        if (key.equals(contentKey) && java.util.Objects.equals(nextFallback, fallbackId)) return;
        if (key.equals(finishedContentKey)) {
            // Reattachment after a natural end restores the same poster/model,
            // but must not replay a trailer that has already completed.
            contentKey = key; model = nextModel; fallbackId = nextFallback; videoId = null;
            started = false;
            main.removeCallbacks(autoplay);
            if (task != null) {
                task.cancel(true);
                task = null;
            }
            poster.setVisibility(View.VISIBLE);
            viewport.setVisibility(View.VISIBLE);
            releasePlayer();
            TrailerDiagnostics.log(getContext(), "Completed trailer selection restored without replay");
            return;
        }
        finishedContentKey = null;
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
                            // Only use a TMDB video explicitly classified as a Teaser.
                            // The legacy model key has no type metadata and may be a Trailer,
                            // so it is deliberately not used as a fallback.
                            String resolved = nextModel == null ? null : TmdbTrailerResolver.resolve(nextModel);
                            final String id = resolved != null && resolved.matches("[A-Za-z0-9_-]{11}")
                                    ? resolved : null;
                            TrailerDiagnostics.log(getContext(), "Teaser key resolution: tmdb="
                                    + (resolved == null ? "none" : "valid")
                                    + "; untypedLegacyKey=ignored"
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
            // Keep a moderate startup threshold but retain a larger rolling
            // reserve so short CDN throughput drops do not immediately freeze
            // the hero trailer. This is paired with a lower-bitrate adaptive
            // video selection in NexTv_trailer_extractor.
            DefaultLoadControl loadControl = new DefaultLoadControl.Builder()
                    .setBufferDurationsMs(15000, 45000, 2500, 5000)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build();
            player = new ExoPlayer.Builder(getContext(), renderersFactory)
                    .setLoadControl(loadControl)
                    .build();
            TrailerDiagnostics.log(getContext(),
                    "ExoPlayer LoadControl configured: minBuffer=15000 maxBuffer=45000 playback=2500 rebuffer=5000");
            // Keep trailer audio at half volume (50%) without changing device volume.
            applyTrailerVolume(0.5f);
            // Restore the established trailer zoom factor (1.4x) to crop out
            // letterbox/pillarbox bars. Keep the decoder crop-to-fill mode as well.
            applyTrailerZoom(1.4f);
            applyTrailerCropToFill();
            // Render directly into a TextureView inside the hero viewport, keeping
            // the video in the same composition layer as the poster and Compose UI.
            attachVideoTextureView();
            installFirstFrameListener(token);
            installPlayerDiagnosticsListener(token);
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
            textureView.setPivotX(textureView.getWidth() / 2f);
            textureView.setPivotY(textureView.getHeight() / 2f);
            textureView.setScaleX(zoom);
            textureView.setScaleY(zoom);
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
                            String eventName = method.getName();
                            if ("onRenderedFirstFrame".equals(eventName)) {
                                main.post(new Runnable() {
                                    @Override public void run() { revealFirstFrame(token, "first rendered frame"); }
                                });
                            } else if (("onLoadStarted".equals(eventName)
                                    || "onLoadCompleted".equals(eventName)
                                    || "onLoadCanceled".equals(eventName)
                                    || "onLoadError".equals(eventName))
                                    && args != null && args.length >= 2) {
                                Object loadInfo = args[1];
                                Object mediaData = args.length > 2 ? args[2] : null;
                                TrailerDiagnostics.log(getContext(), "LOAD_EVENT=" + eventName
                                        + " " + describeLoadEvent(loadInfo, mediaData));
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

    private String redactSignedUrl(String value) {
        if (value == null) return "null";
        int query = value.indexOf('?');
        return query >= 0 ? value.substring(0, query) + "?[redacted]" : value;
    }

    private String describeLoadEvent(Object loadInfo, Object mediaData) {
        StringBuilder out = new StringBuilder();
        try {
            Class<?> type = loadInfo.getClass();
            String[] fields = new String[] {"uri", "elapsedRealtimeMs", "loadDurationMs", "bytesLoaded", "responseHeaders"};
            for (String name : fields) {
                try {
                    java.lang.reflect.Field field = type.getField(name);
                    Object value = field.get(loadInfo);
                    if ("responseHeaders".equals(name)) {
                        out.append(" headers=").append(value);
                    } else if ("uri".equals(name)) {
                        out.append(" ").append(name).append("=").append(redactSignedUrl(String.valueOf(value)));
                    } else {
                        out.append(" ").append(name).append("=").append(value);
                    }
                } catch (Throwable ignored) {}
            }
            try {
                java.lang.reflect.Field specField = type.getField("dataSpec");
                Object spec = specField.get(loadInfo);
                if (spec != null) {
                    try {
                        Object uri = spec.getClass().getField("uri").get(spec);
                        out.append(" dataUri=").append(redactSignedUrl(String.valueOf(uri)));
                    } catch (Throwable ignored) {}
                    try {
                        Object length = spec.getClass().getField("length").get(spec);
                        out.append(" requestedLength=").append(length);
                    } catch (Throwable ignored) {}
                }
            } catch (Throwable ignored) {}
        } catch (Throwable error) {
            out.append(" loadInfoReadError=").append(error.getClass().getSimpleName());
        }
        if (mediaData != null) {
            out.append(" mediaData=").append(String.valueOf(mediaData));
        }
        return out.toString();
    }

    private void installPlayerDiagnosticsListener(final int token) {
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
                                final int playbackState = ((Number) args[0]).intValue();
                                TrailerDiagnostics.log(getContext(), "PLAYBACK_STATE=" + playbackState);
                                if (playbackState == 4) { // Player.STATE_ENDED
                                    // Restore the poster as soon as Media3 reports completion.
                                    // Keep the 250ms poll as a compatibility fallback.
                                    main.post(new Runnable() {
                                        @Override public void run() {
                                            if (!released && token == generation && player != null) {
                                                finishTrailer();
                                            }
                                        }
                                    });
                                }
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
        TrailerDiagnostics.log(getContext(), "TextureView video revealed after " + reason + "; native poster hidden");
    }

    private void logPlaybackMetrics(String event) {
        if (player == null) return;
        try {
            long position = ((Number) player.getClass().getMethod("getCurrentPosition").invoke(player)).longValue();
            long buffered = ((Number) player.getClass().getMethod("getBufferedPosition").invoke(player)).longValue();
            long duration = ((Number) player.getClass().getMethod("getDuration").invoke(player)).longValue();
            Object playing = player.getClass().getMethod("isPlaying").invoke(player);
            long ahead = buffered == -9223372036854775807L || position == -9223372036854775807L
                    ? -1L : buffered - position;
            TrailerDiagnostics.log(getContext(), "PLAYBACK_METRICS event=" + event
                    + " videoId=" + videoId + " currentPositionMs=" + position
                    + " bufferedPositionMs=" + buffered + " bufferedAheadMs=" + ahead
                    + " durationMs=" + duration + " isPlaying=" + playing);
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "Playback buffer metrics unavailable", error);
        }
    }

    private void schedulePlaybackPoll(final int token) {
        main.postDelayed(new Runnable() {
            @Override public void run() {
                if (released || token != generation || player == null) return;
                try {
                    java.lang.reflect.Method stateMethod = player.getClass().getMethod("getPlaybackState");
                    int state = ((Number) stateMethod.invoke(player)).intValue();
                    if (state != lastPlaybackState) {
                        TrailerDiagnostics.log(getContext(), "PLAYER_STATE_CHANGE from=" + lastPlaybackState
                                + " to=" + state + " videoId=" + videoId);
                        if (state == 2) logPlaybackMetrics("BUFFERING_ENTER");
                        lastPlaybackState = state;
                    }
                    if (state == 3) { // Player.STATE_READY
                        try {
                            Object playing = player.getClass().getMethod("isPlaying").invoke(player);
                            Object position = player.getClass().getMethod("getCurrentPosition").invoke(player);
                            TrailerDiagnostics.log(getContext(), "PLAYER_POLL READY isPlaying="
                                    + playing + " positionMs=" + position);
                        } catch (Throwable ignored) {}
                        if (!firstFrameListenerInstalled) revealFirstFrame(token, "READY fallback");
                    } else if (state == 4) { // Player.STATE_ENDED
                        finishTrailer();
                        return;
                    } else if (state == 2) { // Player.STATE_BUFFERING
                        long now = System.currentTimeMillis();
                        if (now - lastBufferMetricsAtMs >= 1000L) {
                            lastBufferMetricsAtMs = now;
                            logPlaybackMetrics("BUFFERING_SAMPLE");
                        }
                    }
                } catch (Throwable error) {
                    TrailerDiagnostics.error(getContext(), "Reflective ExoPlayer playback-state poll failed", error);
                    return;
                }
                schedulePlaybackPoll(token);
            }
        }, 250L);
    }

    private void attachVideoTextureView() {
        if (player == null) return;
        try {
            setVideoTextureViewCompat(textureView);
            TrailerDiagnostics.log(getContext(), "ExoPlayer attached TextureView output through concrete runtime API");
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "ExoPlayer TextureView attach failed", error);
        }
    }

    /** Resolve setVideoTextureView on the concrete retained ExoPlayer implementation. */
    // TextureView stays within viewport; poster is its sibling overlay until first frame.
    private void setVideoTextureViewCompat(TextureView output) throws Exception {
        if (player == null) return;
        java.lang.reflect.Method method = player.getClass().getMethod(
                "setVideoTextureView", TextureView.class);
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
            setVideoTextureViewCompat(null);
            TrailerDiagnostics.log(getContext(), "ExoPlayer TextureView output cleared through concrete runtime API");
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "TextureView output clear failed", error);
        }
    }

    private void extractAndPrepare(final String id, final int token) {
        task = worker.submit(new Runnable() {
            @Override public void run() {
                try {
                    final TrailerPlaybackSourceV2 source = NexTv_trailer_extractor.extract(id, 720, true);
                    if (Thread.currentThread().isInterrupted()) return;
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (released || token != generation || player == null) return;
                            try {
                                MediaSource media = makeSource(source);
                                prepareSourceCompat(media);
                                invokePlaybackCommand(false);
                                lastPlaybackState = -1;
                                lastBufferMetricsAtMs = 0L;
                                TrailerDiagnostics.log(getContext(), "SOURCE_SELECTED id=" + id
                                        + " itag=" + source.itag + " height=" + source.height
                                        + " fps=" + source.fps + " formatOrigin=" + source.formatOrigin
                                        + " client=" + source.client + " urlHasN=" + source.urlHasN
                                        + " maxHeight=720 hls=" + source.hls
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

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        // TextureView is a regular child of viewport; no hero-viewport reparenting.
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

    /**
     * A transient invalid hero identifier is emitted while the carousel changes focus.
     * Keep the last valid model/poster briefly; a real VOD selection update cancels this.
     */
    void deferStopForInvalidSelection(final String reason) {
        if (released) return;
        if (invalidSelectionTimeout != null) main.removeCallbacks(invalidSelectionTimeout);
        invalidSelectionTimeout = new Runnable() {
            @Override public void run() {
                invalidSelectionTimeout = null;
                if (released) return;
                stopPlayback(reason + " (selection remained invalid)");
            }
        };
        main.postDelayed(invalidSelectionTimeout, 1800L);
        TrailerDiagnostics.log(getContext(), "Transient invalid hero selection; retaining current poster/model for 1800ms");
    }

    /**
     * Natural trailer completion: restore the artwork and release only the
     * finished player. Preserve the selected VOD model and content key.
     */
    private void finishTrailer() {
        if (released) return;
        if (contentKey != null) finishedContentKey = contentKey;
        generation++;
        main.removeCallbacks(autoplay);
        if (task != null) {
            task.cancel(true);
            task = null;
        }
        started = false;
        videoId = null;
        poster.setVisibility(View.VISIBLE);
        viewport.setVisibility(View.VISIBLE);
        releasePlayer();
        TrailerDiagnostics.log(getContext(), "Trailer naturally finished; poster restored and ExoPlayer released; selected model preserved");
    }

    /** Hard-stop playback while retaining the selected VOD model for re-entry. */
    void stopPlayback(String reason) {
        generation++;
        if (invalidSelectionTimeout != null) {
            main.removeCallbacks(invalidSelectionTimeout);
            invalidSelectionTimeout = null;
        }
        main.removeCallbacks(autoplay);
        started = false;
        videoId = null;
        // Keep the last content identity while suspended. Clearing it here
        // makes onAttachedToWindow treat the same title as a fresh selection
        // and resolve/autoplay its trailer again after navigation.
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
        invalidSelectionTimeout = null;
        main.removeCallbacksAndMessages(null);
        if (task != null) task.cancel(true);
        worker.shutdownNow();
        posterGeneration++;
        posterWorker.shutdownNow();
        releasePlayer();
    }
}
