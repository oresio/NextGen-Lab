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
    private final android.webkit.WebView youtubeView;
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

        // The original Coil backdrop remains in the Compose layer below this
        // transparent AndroidView. Do not paint a second full-size image here:
        // it was the layer that obscured NexTv's clearlogo and synopsis.
        backdropView = new ImageView(context);
        backdropView.setVisibility(View.GONE);
        backdropView.setFocusable(false);
        backdropView.setClickable(false);

        textureView = new TextureView(context);
        textureView.setAlpha(0f);
        textureView.setFocusable(false);
        textureView.setFocusableInTouchMode(false);
        textureView.setClickable(false);
        textureView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        textureView.setOpaque(false);
        textureView.setSurfaceTextureListener(this);
        textureView.setVisibility(View.GONE);
        addView(textureView, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT,
                android.view.Gravity.RIGHT | android.view.Gravity.CENTER_VERTICAL));

        // Use YouTube's supported embedded player instead of private
        // googlevideo URLs that now depend on changing client integrity tokens.
        youtubeView = new android.webkit.WebView(context);
        youtubeView.setBackgroundColor(Color.TRANSPARENT);
        youtubeView.setAlpha(0f);
        youtubeView.setFocusable(false);
        youtubeView.setFocusableInTouchMode(false);
        youtubeView.setClickable(false);
        youtubeView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        youtubeView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        android.webkit.WebSettings webSettings = youtubeView.getSettings();
        webSettings.setJavaScriptEnabled(true);
        webSettings.setDomStorageEnabled(true);
        webSettings.setMediaPlaybackRequiresUserGesture(false);
        webSettings.setLoadsImagesAutomatically(true);
        android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(youtubeView, true);
        youtubeView.addJavascriptInterface(new YoutubeBridge(), "NexTvTrailer");
        youtubeView.setWebViewClient(new android.webkit.WebViewClient() {
            @Override public void onPageFinished(android.webkit.WebView view, String url) {
                TrailerDiagnostics.log(getContext(), "YouTube iframe page loaded");
            }
            @Override public void onReceivedError(android.webkit.WebView view,
                    android.webkit.WebResourceRequest request,
                    android.webkit.WebResourceError error) {
                TrailerDiagnostics.log(getContext(), "YouTube WebView error="
                        + (error == null ? "unknown" : error.getErrorCode()));
            }
        });
        youtubeView.setWebChromeClient(new android.webkit.WebChromeClient());
        addView(youtubeView, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT,
                android.view.Gravity.RIGHT | android.view.Gravity.CENTER_VERTICAL));

        TrailerDiagnostics.log(context, "Backdrop view created; fallbackVideoId=" + safe(fallbackId)
                + "; image=" + (imageUrl == null ? "null" : "present"));
        // Keep the original Compose/Coil backdrop visible underneath.
        setContentModel(model, fallbackId);
        TrailerCompose.registerView(this);
        TrailerDiagnostics.log(context, "Hero AndroidView registered for direct selection updates");
        clearFocus();
        textureView.clearFocus();
        backdropView.clearFocus();
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (width <= 0 || textureView == null) return;
        int videoWidth = Math.max(1, Math.round(width * 0.58f));
        android.view.ViewGroup.LayoutParams raw = textureView.getLayoutParams();
        if (raw instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) raw;
            if (params.width != videoWidth || params.height != LayoutParams.MATCH_PARENT) {
                params.width = videoWidth;
                params.height = LayoutParams.MATCH_PARENT;
                params.gravity = android.view.Gravity.RIGHT | android.view.Gravity.CENTER_VERTICAL;
                textureView.setLayoutParams(params);
            }
        }
        android.view.ViewGroup.LayoutParams webRaw = youtubeView.getLayoutParams();
        if (webRaw instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams webParams = (FrameLayout.LayoutParams) webRaw;
            webParams.width = videoWidth;
            webParams.height = LayoutParams.MATCH_PARENT;
            webParams.gravity = android.view.Gravity.RIGHT | android.view.Gravity.CENTER_VERTICAL;
            youtubeView.setLayoutParams(webParams);
        }
        TrailerDiagnostics.log(getContext(), "Hero video viewport resized to right 58%; "
                + videoWidth + "x" + height);
    }

    private static String safe(String value) {
        return value == null ? "null" : value;
    }

    /** The original Compose Coil node owns the still-image backdrop. */
    public void setBackdrop(final String url) {
        // Intentionally no-op: drawing a full-size native image here placed the
        // AndroidView above the clearlogo/synopsis layer on Fire OS.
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
        youtubeView.setAlpha(0f);
        youtubeView.stopLoading();
        youtubeView.loadUrl("about:blank");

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
        if (id == null || !id.matches("[A-Za-z0-9_-]{11}")) {
            TrailerDiagnostics.log(getContext(), "Invalid YouTube trailer key from TMDB");
            return;
        }
        videoId = id;
        TrailerDiagnostics.log(getContext(), "Loading official YouTube IFrame player for " + id);
        String html = "<!doctype html><html><head><meta name='viewport' content='width=device-width,"
                + "initial-scale=1,maximum-scale=1,user-scalable=no'></head><body style='margin:0;"
                + "padding:0;background:transparent;overflow:hidden'><div id='player' style='position:"
                + "absolute;inset:0;width:100%;height:100%'></div><script>"
                + "var player;function onYouTubeIframeAPIReady(){player=new YT.Player('player',{"
                + "width:'100%',height:'100%',videoId:'" + id + "',playerVars:{autoplay:0,controls:0,"
                + "playsinline:1,rel:0,iv_load_policy:3,fs:0,disablekb:1},events:{onReady:function(){"
                + "NexTvTrailer.onReady(" + token + ");},onStateChange:function(e){if(e.data===1)"
                + "NexTvTrailer.onPlaying(" + token + ");},onError:function(e){NexTvTrailer.onError("
                + token + ",e.data);}}});}var s=document.createElement('script');"
                + "s.src='https://www.youtube.com/iframe_api';document.head.appendChild(s);"
                + "</script></body></html>";
        youtubeView.loadDataWithBaseURL("https://www.youtube.com", html, "text/html", "UTF-8", null);
    }

    private final class YoutubeBridge {
        @android.webkit.JavascriptInterface
        public void onReady(final int token) {
            main.post(new Runnable() {
                @Override public void run() {
                    if (released || token != generation || videoId == null) return;
                    long delay = Math.max(0L, autoplayAt - System.currentTimeMillis());
                    TrailerDiagnostics.log(getContext(), "YouTube iframe ready; autoplay in " + delay + "ms");
                    main.postDelayed(new Runnable() {
                        @Override public void run() {
                            if (released || token != generation || videoId == null) return;
                            youtubeView.evaluateJavascript(
                                    "if(player){player.unMute();player.playVideo();}", null);
                        }
                    }, delay);
                }
            });
        }
        @android.webkit.JavascriptInterface
        public void onPlaying(final int token) {
            main.post(new Runnable() {
                @Override public void run() {
                    if (!released && token == generation) {
                        youtubeView.animate().alpha(1f).setDuration(300L).start();
                        TrailerDiagnostics.log(getContext(), "YouTube iframe entered PLAYING");
                    }
                }
            });
        }
        @android.webkit.JavascriptInterface
        public void onError(final int token, final int code) {
            main.post(new Runnable() {
                @Override public void run() {
                    if (!released && token == generation)
                        TrailerDiagnostics.log(getContext(), "YouTube iframe playback error=" + code);
                }
            });
        }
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
        youtubeView.onResume();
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
        youtubeView.stopLoading();
        youtubeView.onPause();
        TrailerDiagnostics.log(getContext(), "Backdrop detached; YouTube WebView paused");
        super.onDetachedFromWindow();
    }
}
