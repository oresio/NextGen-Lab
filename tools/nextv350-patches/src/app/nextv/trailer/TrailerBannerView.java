package app.nextv.trailer;

import android.app.UiModeManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ComposeShader;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.os.Build;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.FrameLayout;

import androidx.lifecycle.LifecycleOwner;

import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants;
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer;
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener;
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions;
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** YouTube banner player backed by android-youtube-player. The library owns its internal WebView; test37 fits the measured poster slot. */
public final class TrailerBannerView extends FrameLayout {
    private static final int POSTER_WIDTH_RATIO = 1440;
    private static final int POSTER_HEIGHT_RATIO = 705;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService resolverWorker = Executors.newSingleThreadExecutor();
    private final MaskedViewport viewport;
    private final YouTubePlayerView playerView;
    private Future<?> resolution;
    private Object contentModel;
    private String fallbackVideoId;
    private String contentKey;
    private String videoId;
    private YouTubePlayer player;
    private int generation;
    private boolean playerReady;
    private boolean playerInitializationStarted;
    private boolean released;
    private long autoplayAt;
    private boolean playbackStarted;

    private final Runnable autoplay = new Runnable() {
        @Override public void run() {
            if (released || !isTelevision() || player == null || videoId == null || playbackStarted) return;
            playbackStarted = true;
            try {
                viewport.setVisibility(View.VISIBLE);
                player.play();
                TrailerDiagnostics.log(getContext(), "android-youtube-player play requested after 5-second delay");
            } catch (Throwable error) {
                TrailerDiagnostics.error(getContext(), "android-youtube-player play failed", error);
            }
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

        viewport = new MaskedViewport(context);
        viewport.setBackgroundColor(Color.TRANSPARENT);
        viewport.setClipChildren(true);
        viewport.setClipToPadding(true);
        addView(viewport, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        playerView = (YouTubePlayerView) LayoutInflater.from(context).inflate(
                com.pierfrancescosoffritti.androidyoutubeplayer.R$layout.nextv_youtube_player,
                viewport, false);
        playerView.setEnableAutomaticInitialization(false);
        playerView.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        configureEmbeddedWebViews(playerView, context);
        playerView.setBackgroundColor(Color.TRANSPARENT);
        playerView.setFocusable(false);
        playerView.setFocusableInTouchMode(false);
        playerView.setClickable(false);
        playerView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LifecycleOwner lifecycleOwner = findLifecycleOwner(context);
        if (lifecycleOwner != null) {
            lifecycleOwner.getLifecycle().addObserver(playerView);
            TrailerDiagnostics.log(context, "YouTubePlayerView registered with host lifecycle");
        } else {
            TrailerDiagnostics.log(context, "Host context is not a LifecycleOwner; player will be released with view");
        }
        viewport.addView(playerView, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        TrailerCompose.registerView(this);
        TrailerDiagnostics.log(context, "android-youtube-player view created; library manages internal WebView");
        viewport.setVisibility(View.INVISIBLE);
        setContentModel(model, fallbackId);
        clearFocus();
        playerView.clearFocus();
    }

    private static LifecycleOwner findLifecycleOwner(Context context) {
        Context current = context;
        for (int depth = 0; depth < 8 && current != null; depth++) {
            if (current instanceof LifecycleOwner) return (LifecycleOwner) current;
            if (current instanceof ContextWrapper) {
                Context next = ((ContextWrapper) current).getBaseContext();
                if (next == current) break;
                current = next;
            } else {
                break;
            }
        }
        return null;
    }

    private static void configureEmbeddedWebViews(View root, Context context) {
        if (root instanceof WebView) {
            WebView webView = (WebView) root;
            try {
                WebSettings settings = webView.getSettings();
                String originalUserAgent = settings.getUserAgentString();
                settings.setJavaScriptEnabled(true);
                settings.setDomStorageEnabled(true);
                settings.setMediaPlaybackRequiresUserGesture(false);
                if (isAmazonFireOS()) {
                    // Fire OS 8 uses Amazon System WebView. Present a standard Android TV
                    // Chromium UA to the embedded YouTube IFrame for compatibility testing.
                    settings.setUserAgentString("Mozilla/5.0 (Linux; Android 11; SHIELD Android TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36");
                    if (Build.VERSION.SDK_INT >= 21) {
                        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
                    }
                }
                webView.setFocusable(false);
                webView.setFocusableInTouchMode(false);
                webView.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);

                CookieManager cookies = CookieManager.getInstance();
                cookies.setAcceptCookie(true);
                boolean thirdPartyCookies = false;
                if (Build.VERSION.SDK_INT >= 21) {
                    cookies.setAcceptThirdPartyCookies(webView, true);
                    thirdPartyCookies = cookies.acceptThirdPartyCookies(webView);
                }
                String provider = "not-reported";
                if (Build.VERSION.SDK_INT >= 26) {
                    android.content.pm.PackageInfo info = WebView.getCurrentWebViewPackage();
                    if (info != null) provider = info.packageName + " " + info.versionName;
                }
                TrailerDiagnostics.log(context, "YouTube embedded WebView configured; provider=" + provider
                        + "; fireOS=" + isAmazonFireOS()
                        + "; DOMStorage=" + settings.getDomStorageEnabled()
                        + "; thirdPartyCookies=" + thirdPartyCookies
                        + "; mixedContentMode=" + (Build.VERSION.SDK_INT >= 21 ? settings.getMixedContentMode() : -1)
                        + "; originalUserAgent=" + originalUserAgent
                        + "; effectiveUserAgent=" + settings.getUserAgentString());
            } catch (Throwable error) {
                TrailerDiagnostics.error(context, "Could not configure embedded YouTube WebView", error);
            }
            return;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                configureEmbeddedWebViews(group.getChildAt(i), context);
            }
        }
    }

    private static boolean isAmazonFireOS() {
        String brand = Build.BRAND == null ? "" : Build.BRAND.toLowerCase(java.util.Locale.ROOT);
        String manufacturer = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.toLowerCase(java.util.Locale.ROOT);
        String model = Build.MODEL == null ? "" : Build.MODEL.toLowerCase(java.util.Locale.ROOT);
        return brand.contains("amazon") || manufacturer.contains("amazon")
                || model.contains("aft") || model.contains("fire tv") || model.contains("firestick");
    }

    private void initializePlayer() {
        if (released || playerReady || playerInitializationStarted || !isTelevision()) return;
        playerInitializationStarted = true;
        try {
            IFramePlayerOptions options = new IFramePlayerOptions.Builder()
                    .controls(0).autoplay(1).rel(0).ivLoadPolicy(3).fullscreen(0)
                    .origin("https://www.youtube.com").build();
            playerView.initialize(new AbstractYouTubePlayerListener() {
                @Override public void onReady(YouTubePlayer readyPlayer) {
                    if (released) return;
                    // Fire OS may create the library-owned WebView only during initialize().
                    // Reapply Amazon WebView compatibility settings once the IFrame is ready.
                    configureEmbeddedWebViews(playerView, getContext());
                    player = readyPlayer;
                    playerReady = true;
                    TrailerDiagnostics.log(getContext(), "android-youtube-player IFrame ready");
                    cueSelectedVideo(videoId, generation);
                }
                @Override public void onStateChange(YouTubePlayer readyPlayer,
                                                    PlayerConstants.PlayerState state) {
                    TrailerDiagnostics.log(getContext(), "android-youtube-player state=" + String.valueOf(state));
                }
                @Override public void onError(YouTubePlayer readyPlayer,
                                              PlayerConstants.PlayerError error) {
                    TrailerDiagnostics.log(getContext(), "android-youtube-player error=" + String.valueOf(error));
                }
            }, false, options);
        } catch (Throwable error) {
            playerInitializationStarted = false;
            TrailerDiagnostics.error(getContext(), "Could not initialize android-youtube-player", error);
            Log.e("NexTvTrailer", "Could not initialize android-youtube-player", error);
        }
    }


    public void setBackdrop(String url) {
        TrailerDiagnostics.log(getContext(), "Backdrop remains owned by original Coil composition");
    }

    public void setContentModel(final Object model, final String fallbackId) {
        if (released) return;
        final String nextKey = model == null ? "legacy:" + String.valueOf(fallbackId)
                : model.getClass().getName() + ":" + String.valueOf(model.hashCode());
        if (nextKey.equals(contentKey)
                && ((fallbackId == null && fallbackVideoId == null)
                || (fallbackId != null && fallbackId.equals(fallbackVideoId)))) return;

        contentKey = nextKey;
        contentModel = model;
        fallbackVideoId = fallbackId;
        videoId = null;
        playbackStarted = false;
        final int token = ++generation;
        main.removeCallbacks(autoplay);
        if (player != null) try { player.pause(); } catch (Throwable ignored) {}
        if (resolution != null) resolution.cancel(true);
        resolution = null;
        autoplayAt = System.currentTimeMillis() + 5000L;
        viewport.setVisibility(View.INVISIBLE);
        TrailerDiagnostics.log(getContext(), "Hero artwork remains visible; resolving TMDB trailer with language fallbacks before creating player; key=" + nextKey);

        if (!isTelevision()) {
            TrailerDiagnostics.log(getContext(), "Mobile device: YouTube trailer autoplay disabled");
            return;
        }
        resolution = resolverWorker.submit(new Runnable() {
            @Override public void run() {
                try {
                    String selected = model == null ? null : normalizeYouTubeId(TmdbTrailerResolver.resolve(model));
                    // Use the model's existing YouTube key only when TMDB has no valid trailer.
                    if (selected == null) selected = normalizeYouTubeId(fallbackId);
                    if (Thread.currentThread().isInterrupted()) return;
                    final String resolved = selected;
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (released || token != generation) return;
                            if (resolved == null || resolved.length() == 0) {
                                videoId = null;
                                viewport.setVisibility(View.INVISIBLE);
                                TrailerDiagnostics.log(getContext(), "No YouTube Trailer/Teaser found after TMDB fallbacks; original banner remains visible");
                                return;
                            }
                            videoId = resolved;
                            TrailerDiagnostics.log(getContext(), "TMDB YouTube trailer selected; player initialization delayed until 5-second hero hold expires; ID=" + resolved);
                            long remaining = Math.max(0L, autoplayAt - System.currentTimeMillis());
                            if (playerReady && player != null) {
                                cueSelectedVideo(resolved, token);
                            } else {
                                main.postDelayed(new Runnable() {
                                    @Override public void run() {
                                        if (released || token != generation || videoId == null) return;
                                        initializePlayer();
                                    }
                                }, remaining);
                            }
                        }
                    });
                } catch (Throwable error) {
                    TrailerDiagnostics.error(getContext(), "TMDB library-player lookup failed", error);
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (released || token != generation) return;
                            videoId = null;
                            viewport.setVisibility(View.INVISIBLE);
                            TrailerDiagnostics.log(getContext(), "TMDB trailer lookup failed; no player created and hero artwork retained");
                        }
                    });
                }
            }
        });
    }

    private void cueSelectedVideo(final String id, final int token) {
        if (released || token != generation || id == null || player == null || !playerReady) return;
        try {
            player.loadVideo(id, 0f);
            TrailerDiagnostics.log(getContext(), "YouTubePlayerView loadVideo started ID=" + id);
        } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "YouTubePlayerView cueVideo failed", error);
            return;
        }
        if (!isTelevision()) return;
        long delay = Math.max(0L, autoplayAt - System.currentTimeMillis());
        main.removeCallbacks(autoplay);
        main.postDelayed(autoplay, delay);
    }

    /** Accept a raw YouTube key or standard YouTube URL; reject other values. */
    private static String normalizeYouTubeId(String value) {
        if (value == null) return null;
        String candidate = value.trim();
        if (candidate.matches("[A-Za-z0-9_-]{11}")) return candidate;
        try {
            Uri uri = Uri.parse(candidate);
            String host = uri.getHost();
            if (host == null) return null;
            host = host.toLowerCase(java.util.Locale.ROOT);
            if ("youtu.be".equals(host) || "www.youtu.be".equals(host)) {
                String path = uri.getLastPathSegment();
                return path != null && path.matches("[A-Za-z0-9_-]{11}") ? path : null;
            }
            boolean youtubeHost = "youtube.com".equals(host) || host.endsWith(".youtube.com")
                    || "youtube-nocookie.com".equals(host) || host.endsWith(".youtube-nocookie.com");
            if (youtubeHost) {
                String id = uri.getQueryParameter("v");
                if (id == null) {
                    java.util.List<String> segments = uri.getPathSegments();
                    if (segments.size() >= 2 && ("embed".equals(segments.get(0))
                            || "shorts".equals(segments.get(0)) || "live".equals(segments.get(0)))) id = segments.get(1);
                }
                return id != null && id.matches("[A-Za-z0-9_-]{11}") ? id : null;
            }
        } catch (Throwable ignored) {}
        return null;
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

    private int fittedPlayerWidth;
    private int fittedPlayerHeight;

    /**
     * AndroidView receives the full Compose poster-slot constraints. Measure
     * the actual video viewport independently so its bounds are guaranteed
     * to use the 1440:705 ratio rather than relying on a deferred LayoutParams
     * update from onSizeChanged.
     */
    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        int availableWidth = getMeasuredWidth();
        int availableHeight = getMeasuredHeight();
        fittedPlayerWidth = 0;
        fittedPlayerHeight = 0;
        if (availableWidth <= 0 || availableHeight <= 0) return;

        if ((long) availableWidth * POSTER_HEIGHT_RATIO
                > (long) availableHeight * POSTER_WIDTH_RATIO) {
            fittedPlayerHeight = availableHeight;
            fittedPlayerWidth = (int) (((long) availableHeight * POSTER_WIDTH_RATIO
                    + POSTER_HEIGHT_RATIO / 2) / POSTER_HEIGHT_RATIO);
        } else {
            fittedPlayerWidth = availableWidth;
            fittedPlayerHeight = (int) (((long) availableWidth * POSTER_HEIGHT_RATIO
                    + POSTER_WIDTH_RATIO / 2) / POSTER_WIDTH_RATIO);
        }

        int exactWidth = MeasureSpec.makeMeasureSpec(fittedPlayerWidth, MeasureSpec.EXACTLY);
        int exactHeight = MeasureSpec.makeMeasureSpec(fittedPlayerHeight, MeasureSpec.EXACTLY);
        viewport.measure(exactWidth, exactHeight);
        playerView.setPivotX(fittedPlayerWidth / 2f);
        playerView.setPivotY(fittedPlayerHeight / 2f);
        playerView.setScaleX(1.0f);
        playerView.setScaleY(1.0f);
        viewport.updateMask(fittedPlayerWidth, fittedPlayerHeight);
    }

    /** Place the measured player at the top-right edge of the original slot. */
    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (fittedPlayerWidth <= 0 || fittedPlayerHeight <= 0) return;
        int childLeft = getMeasuredWidth() - fittedPlayerWidth;
        viewport.layout(childLeft, 0, childLeft + fittedPlayerWidth, fittedPlayerHeight);
        TrailerDiagnostics.log(getContext(), "Player container enforced in onMeasure/onLayout; slot="
                + getMeasuredWidth() + "x" + getMeasuredHeight() + "; viewport="
                + fittedPlayerWidth + "x" + fittedPlayerHeight + "; ratio=1440:705; gravity=TOP|RIGHT");
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (player != null && videoId != null && isTelevision()) {
            playbackStarted = false;
            autoplayAt = System.currentTimeMillis() + 5000L;
            cueSelectedVideo(videoId, generation);
        } else if (contentKey != null && isTelevision() && videoId == null) {
            Object currentModel = contentModel;
            String currentFallback = fallbackVideoId;
            contentKey = null;
            setContentModel(currentModel, currentFallback);
        }
    }

    @Override protected void onDetachedFromWindow() {
        main.removeCallbacks(autoplay);
        playbackStarted = false;
        viewport.setVisibility(View.INVISIBLE);
        if (resolution != null) resolution.cancel(true);
        resolution = null;
        try { if (player != null) player.pause(); } catch (Throwable ignored) {}
        TrailerDiagnostics.log(getContext(), "Library player detached; playback paused");
        super.onDetachedFromWindow();
    }

    public void release() {
        if (released) return;
        released = true;
        generation++;
        main.removeCallbacksAndMessages(null);
        if (resolution != null) resolution.cancel(true);
        resolverWorker.shutdownNow();
        try { playerView.release(); } catch (Throwable error) {
            TrailerDiagnostics.error(getContext(), "YouTubePlayerView release failed", error);
        }
        player = null;
    }

    /** Alpha-mask fades return the zoomed player to the original Coil artwork. */
    private static final class MaskedViewport extends FrameLayout {
        private final Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Shader maskShader;

        MaskedViewport(Context context) {
            super(context);
            setWillNotDraw(false);
            setLayerType(View.LAYER_TYPE_HARDWARE, null);
            maskPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        }

        void updateMask(int width, int height) {
            Shader left = new LinearGradient(0f, 0f, Math.max(1f, width * 0.28f), 0f,
                    0x00000000, 0xffffffff, Shader.TileMode.CLAMP);
            Shader bottom = new LinearGradient(0f, height * 0.65f, 0f, height,
                    0xffffffff, 0x00000000, Shader.TileMode.CLAMP);
            maskShader = new ComposeShader(left, bottom, PorterDuff.Mode.MULTIPLY);
            invalidate();
        }

        @Override protected void dispatchDraw(Canvas canvas) {
            int width = getWidth();
            int height = getHeight();
            if (width <= 0 || height <= 0 || maskShader == null) {
                super.dispatchDraw(canvas);
                return;
            }
            int save = canvas.saveLayer(0f, 0f, width, height, null);
            super.dispatchDraw(canvas);
            maskPaint.setShader(maskShader);
            canvas.drawRect(0f, 0f, width, height, maskPaint);
            maskPaint.setShader(null);
            canvas.restoreToCount(save);
        }
    }
}

