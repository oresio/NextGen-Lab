package app.nextv.trailer;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import android.graphics.SurfaceTexture;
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
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.Renderer;
import androidx.media3.exoplayer.hls.HlsMediaSource;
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
    private Surface videoOutput;
    private final ImageView backdropImage;
    private final ExecutorService imageWorker = Executors.newSingleThreadExecutor();
    private Future<?> imageTask;
    private int imageGeneration;
    private boolean surfaceAvailable;
    private final TextureView.SurfaceTextureListener surfaceCallback = new TextureView.SurfaceTextureListener() {
        @Override public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
            surfaceAvailable = true;
            replaceVideoSurface(texture);
        }
        @Override public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {
            surfaceAvailable = true;
            replaceVideoSurface(texture);
        }
        @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
            surfaceAvailable = false;
            if (player != null) {
                try { player.setVideoSurface(null); }
                catch (Throwable error) {
                    TrailerDiagnostics.error(getContext(), "ExoPlayer texture surface clear failed", error);
                }
            }
            if (videoOutput != null) {
                videoOutput.release();
                videoOutput = null;
            }
            return true;
        }
        @Override public void onSurfaceTextureUpdated(SurfaceTexture texture) {}
    };
    private Future<?> task;
    private Object model;
    private String fallbackId, contentKey, videoId;
    private ExoPlayer player;
    private int generation;
    private boolean released, started, manualStart, startRequested;
    private long autoplayAt;

    private final Runnable autoplay = new Runnable() {
        @Override public void run() {
            if (released || !isAttachedToWindow() || player == null || videoId == null || started) return;
            started = true;
            player.setPlayWhenReady(true);
            TrailerDiagnostics.log(getContext(), "ExoPlayer autoplay after 5-second hero hold");
        }
    };

    public TrailerBannerView(Context context, String imageUrl, Object model, String fallbackId) {
        this(context, imageUrl, model, fallbackId, false);
    }

    /** Details mode owns the backdrop image and video in one measured AndroidView. */
    public TrailerBannerView(Context context, String imageUrl, Object model, String fallbackId,
                             boolean renderBackdrop) {
        super(context);
        this.manualStart = renderBackdrop;
        TrailerDiagnostics.install(context);
        setClipChildren(true);
        setClipToPadding(true);
        setBackgroundColor(renderBackdrop ? Color.BLACK : Color.TRANSPARENT);
        if (renderBackdrop) {
            backdropImage = new ImageView(context);
            backdropImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
            backdropImage.setBackgroundColor(Color.BLACK);
            addView(backdropImage, new FrameLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        } else {
            backdropImage = null;
        }
        setFocusable(false);
        setFocusableInTouchMode(false);
        setClickable(false);
        setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        viewport = new FrameLayout(context);
        viewport.setBackgroundColor(Color.TRANSPARENT);
        viewport.setClipChildren(true);
        viewport.setClipToPadding(true);
        viewport.setVisibility(View.INVISIBLE);
        addView(viewport, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        surface = new TextureView(context);
        surface.setFocusable(false);
        surface.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        surface.setSurfaceTextureListener(surfaceCallback);
        viewport.addView(surface, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        TrailerCompose.registerView(this);
        if (manualStart) TrailerCompose.registerDetailsView(this);
        TrailerDiagnostics.log(context, "Inline ExoPlayer TextureView created in original hero slot; ownsBackdrop="
                + (backdropImage != null));
        setBackdrop(imageUrl);
        setContentModel(model, fallbackId);
        clearFocus();
    }

    public void setBackdrop(final String url) {
        if (backdropImage == null || released) return;
        final int token = ++imageGeneration;
        if (imageTask != null) imageTask.cancel(true);
        if (url == null || url.length() == 0) {
            backdropImage.setImageDrawable(null);
            return;
        }
        imageTask = imageWorker.submit(new Runnable() {
            @Override public void run() {
                Bitmap bitmap = null;
                HttpURLConnection connection = null;
                try {
                    connection = (HttpURLConnection) new URL(url).openConnection();
                    connection.setConnectTimeout(12000);
                    connection.setReadTimeout(18000);
                    connection.setInstanceFollowRedirects(true);
                    connection.setRequestProperty("User-Agent",
                            "Mozilla/5.0 (Linux; Android 12; Android TV)");
                    try (InputStream input = connection.getInputStream()) {
                        bitmap = BitmapFactory.decodeStream(input);
                    }
                } catch (Throwable error) {
                    TrailerDiagnostics.error(getContext(), "Details backdrop image load failed", error);
                } finally {
                    if (connection != null) connection.disconnect();
                }
                final Bitmap result = bitmap;
                if (result != null && !Thread.currentThread().isInterrupted()) {
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (released || token != imageGeneration || backdropImage == null) {
                                result.recycle();
                                return;
                            }
                            backdropImage.setImageBitmap(result);
                            TrailerDiagnostics.log(getContext(), "Details backdrop image loaded inside trailer view");
                        }
                    });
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
        started = false;
        final int token = ++generation;
        main.removeCallbacks(autoplay);
        if (task != null) task.cancel(true);
        releasePlayer();
        viewport.animate().cancel();
        viewport.setAlpha(0f);
        viewport.setVisibility(View.INVISIBLE);
        startRequested = false;
        autoplayAt = manualStart ? 0L : System.currentTimeMillis() + 5000L;
        TrailerDiagnostics.log(getContext(), "Hero artwork retained; using selected VOD trailer ID; key=" + key);
        final String id = nextFallback;
        if (id == null || !id.matches("[A-Za-z0-9_-]{11}")) {
            TrailerDiagnostics.log(getContext(), "Selected VOD has no valid trailer ID; artwork retained");
            return;
        }
        videoId = id;
        TrailerDiagnostics.log(getContext(), "Existing VOD trailer ID selected; extracting stream; videoId=" + id);
        createPlayer(token);
        extractAndPrepare(id, token);
    }

    /** Starts the details trailer only when the user presses the Trailer button. */
    public void startTrailer() {
        if (released || !manualStart || videoId == null) return;
        startRequested = true;
        if (player != null) {
            started = true;
            player.setPlayWhenReady(true);
            TrailerDiagnostics.log(getContext(), "Details trailer started by Trailer button");
        } else {
            TrailerDiagnostics.log(getContext(), "Details trailer start queued until extraction/player preparation completes");
        }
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
            // Bind the TextureView Surface explicitly. This keeps video in the normal View
            // composition so the details pull-down blur and Compose overlays remain above it.
            if (surface.isAvailable()) replaceVideoSurface(surface.getSurfaceTexture());
            player.setVolume(0.5f);
            player.setRepeatMode(Player.REPEAT_MODE_OFF);
            player.addListener(new Player.Listener() {
                @Override public void onRenderedFirstFrame() {
                    if (released || token != generation) return;
                    viewport.setAlpha(0f);
                    viewport.setVisibility(View.VISIBLE);
                    viewport.animate().alpha(1f).setDuration(480L).start();
                    TrailerDiagnostics.log(getContext(), "ExoPlayer first video frame rendered; 480ms hero crossfade started");
                }
                @Override public void onPlaybackStateChanged(int state) {
                    String value = state == Player.STATE_BUFFERING ? "BUFFERING" :
                            state == Player.STATE_READY ? "READY" :
                            state == Player.STATE_ENDED ? "ENDED" : "IDLE";
                    TrailerDiagnostics.log(getContext(), "ExoPlayer state=" + value + " videoId=" + videoId);
                    if (state == Player.STATE_ENDED) {
                        viewport.animate().cancel();
                        viewport.setAlpha(0f);
                        viewport.setVisibility(View.INVISIBLE);
                        if (manualStart && player != null) {
                            player.seekTo(0L);
                            started = false;
                            startRequested = false;
                        }
                        TrailerDiagnostics.log(getContext(), "Trailer ended; original hero artwork restored");
                    }
                }
                @Override public void onPlayerError(PlaybackException error) {
                    viewport.animate().cancel();
                    viewport.setAlpha(0f);
                    viewport.setVisibility(View.INVISIBLE);
                    if (manualStart) {
                        started = false;
                        startRequested = false;
                    }
                    TrailerDiagnostics.error(getContext(), "ExoPlayer error videoId=" + videoId, error);
                }
            });
            TrailerDiagnostics.log(getContext(), "Media3 ExoPlayer initialized");
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "ExoPlayer initialization failed", error);
            releasePlayer();
        }
    }

    private void replaceVideoSurface(SurfaceTexture texture) {
        if (texture == null) return;
        try {
            if (videoOutput != null) {
                if (player != null) player.setVideoSurface(null);
                videoOutput.release();
            }
            videoOutput = new Surface(texture);
            surfaceAvailable = true;
            if (player != null) {
                player.setVideoSurface(videoOutput);
                TrailerDiagnostics.log(getContext(), "ExoPlayer attached TextureView Surface output");
            }
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "ExoPlayer TextureView attach failed", error);
        }
    }

    private void extractAndPrepare(final String id, final int token) {
        task = worker.submit(new Runnable() {
            @Override public void run() {
                try {
                    final TrailerPlaybackSourceV2 source = NexTv_trailer_extractor.extract(id, 1080, true);
                    if (Thread.currentThread().isInterrupted()) return;
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (released || token != generation || player == null) return;
                            try {
                                MediaSource media = makeSource(source);
                                player.setMediaSource(media);
                                player.prepare();
                                player.setPlayWhenReady(manualStart && startRequested);
                                TrailerDiagnostics.log(getContext(), "Source prepared id=" + id
                                        + " height=" + source.height + " hls=" + source.hls
                                        + " separateAudio=" + source.hasSeparateAudio()
                                        + " videoMime=" + source.videoMimeType
                                        + " audioMime=" + source.audioMimeType);
                                if (!manualStart) main.postDelayed(autoplay, Math.max(0L, autoplayAt - System.currentTimeMillis()));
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

    private MediaSource makeSource(TrailerPlaybackSourceV2 source) {
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent("Mozilla/5.0 (Linux; Android 12; Android TV) AppleWebKit/537.36 Chrome/133.0.0.0 Safari/537.36")
                .setConnectTimeoutMs(15000).setReadTimeoutMs(20000)
                .setAllowCrossProtocolRedirects(true);
        DefaultDataSource.Factory data = new DefaultDataSource.Factory(getContext(), http);
        if (source.hls) {
            return new HlsMediaSource.Factory(data).createMediaSource(
                    new MediaItem.Builder().setUri(source.videoUrl).build());
        }
        MediaSource video = new ProgressiveMediaSource.Factory(data)
                .createMediaSource(MediaItem.fromUri(source.videoUrl));
        if (!source.hasSeparateAudio()) return video;
        MediaSource audio = new ProgressiveMediaSource.Factory(data)
                .createMediaSource(MediaItem.fromUri(source.audioUrl));
        return new MergingMediaSource(video, audio);
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            surface.setPivotX(w / 2f); surface.setPivotY(h / 2f);
            surface.setScaleX(1f); surface.setScaleY(1f);
            TrailerDiagnostics.log(getContext(), "ExoPlayer TextureView retains original slot " + w + "x" + h);
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (manualStart) TrailerCompose.registerDetailsView(this);
        if (player != null && videoId != null) {
            started = false;
            if (manualStart) startRequested = false;
            autoplayAt = manualStart ? 0L : System.currentTimeMillis() + 5000L;
            player.seekTo(0L); player.setPlayWhenReady(false);
            main.removeCallbacks(autoplay);
            if (!manualStart) main.postDelayed(autoplay, 5000L);
        } else if (contentKey != null && videoId == null) {
            Object m = model; String f = fallbackId; contentKey = null; setContentModel(m, f);
        }
    }

    @Override protected void onDetachedFromWindow() {
        if (manualStart) TrailerCompose.unregisterDetailsView(this);
        main.removeCallbacks(autoplay);
        started = false; viewport.setVisibility(View.INVISIBLE);
        if (task != null) task.cancel(true);
        task = null;
        if (player != null) player.pause();
        TrailerDiagnostics.log(getContext(), "ExoPlayer detached; playback paused");
        super.onDetachedFromWindow();
    }

    private void releasePlayer() {
        if (player != null) {
            try { player.setVideoSurface(null); } catch (Throwable ignored) {}
            try { player.release(); } catch (Throwable error) {
                TrailerDiagnostics.error(getContext(), "ExoPlayer release failed", error);
            }
            player = null;
        }
        if (videoOutput != null) {
            try { videoOutput.release(); } catch (Throwable ignored) {}
            videoOutput = null;
        }
    }

    public void release() {
        if (released) return;
        released = true; generation++;
        main.removeCallbacksAndMessages(null);
        if (task != null) task.cancel(true);
        if (imageTask != null) imageTask.cancel(true);
        worker.shutdownNow();
        imageWorker.shutdownNow();
        releasePlayer();
    }
}
