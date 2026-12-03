package app.nextv.trailer;

import android.app.UiModeManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Inline YouTube IFrame API player for the NexTv hero banner.
 * A clipped native FrameLayout box contains the backdrop image and the YouTube iframe.
 */
public final class TrailerBannerView extends FrameLayout {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService resolverWorker = Executors.newSingleThreadExecutor();
    private final FrameLayout videoViewport;
    private final WebView webView;
    private Future<?> resolution;
    private Object contentModel;
    private String fallbackVideoId;
    private String contentKey;
    private String videoId;
    private int generation;
    private boolean playerReady;
    private boolean pageLoaded;
    private boolean released;
    private long autoplayAt;
    private boolean playbackStarted;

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

        videoViewport = new FrameLayout(context);
        videoViewport.setBackgroundColor(Color.TRANSPARENT);
        videoViewport.setClipChildren(true);
        videoViewport.setClipToPadding(true);
        addView(videoViewport, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT,
                android.view.Gravity.RIGHT | android.view.Gravity.TOP));

        webView = new WebView(context);
        webView.setBackgroundColor(Color.TRANSPARENT);
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        webView.setFocusable(false);
        webView.setFocusableInTouchMode(false);
        webView.setClickable(false);
        webView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        if (Build.VERSION.SDK_INT >= 21) {
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        }
        webView.addJavascriptInterface(new PlayerBridge(), "NexTvPlayer");
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                pageLoaded = true;
                TrailerDiagnostics.log(getContext(), "YouTube IFrame page loaded");
                if (videoId != null) cueSelectedVideo(videoId, generation);
            }
            @Override public void onReceivedError(WebView view, WebResourceRequest request,
                                                  WebResourceError error) {
                if (request != null && request.isForMainFrame()) {
                    TrailerDiagnostics.log(getContext(), "IFrame main-frame error: "
                            + (error == null ? "unknown" : error.getDescription()));
                }
            }
        });
        videoViewport.addView(webView, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        webView.setAlpha(1f);

        TrailerDiagnostics.log(context, "Clipped hero box created; poster and IFrame share one viewport; fallback="
                + (fallbackId == null ? "none" : "available"));
        webView.loadDataWithBaseURL("https://www.youtube.com",
                buildHtml(imageUrl), "text/html", "UTF-8", null);
        setContentModel(model, fallbackId);
        TrailerCompose.registerView(this);
        clearFocus();
        webView.clearFocus();
    }

    private String buildHtml(String imageUrl) {
        String posterUrl = imageUrl == null ? "" : imageUrl
                .replace("&", "&amp;").replace("'", "%27")
                .replace("<", "%3C").replace(">", "%3E");
        String poster = posterUrl.length() == 0 ? ""
                : "<img id='poster' src='" + posterUrl + "' alt=''>";
        return "<!doctype html><html><head><meta name='viewport' content='width=device-width,"
                + "initial-scale=1,maximum-scale=1,user-scalable=no'>"
                + "<style>html,body{margin:0;padding:0;width:100%;height:100%;overflow:hidden;"
                + "background:transparent}#box{position:absolute;inset:0;width:100%;height:100%;"
                + "overflow:hidden;background:transparent}#poster{position:absolute;inset:0;"
                + "width:100%;height:100%;object-fit:cover;object-position:center}"
                + "#player{position:absolute;inset:0;width:100%;height:100%;overflow:hidden;"
                + "opacity:0;transition:opacity .45s ease;"
                + "-webkit-mask-image:linear-gradient(to right,transparent 0%,#000 28%),"
                + "linear-gradient(to bottom,#000 0%,#000 65%,transparent 100%);"
                + "-webkit-mask-composite:source-in;mask-image:linear-gradient(to right,transparent 0%,#000 28%),"
                + "linear-gradient(to bottom,#000 0%,#000 65%,transparent 100%);mask-composite:intersect}"
                + "#player iframe{position:absolute!important;top:50%!important;left:50%!important;"
                + "width:177.78vh!important;height:100vh!important;"
                + "transform:translate(-50%,-50%) scale(1.25)!important;border:0}"
                + "</style></head><body><div id='box'>" + poster
                + "<div id='player'></div></div><script>"
                + "var ytPlayer=null;function hideVideo(){var p=document.getElementById('player');"
                + "if(p)p.style.opacity='0';}function showVideo(){var p=document.getElementById('player');"
                + "if(p)p.style.opacity='1';}"
                + "function onYouTubeIframeAPIReady(){ytPlayer=new YT.Player('player',{"
                + "width:'100%',height:'100%',videoId:'',playerVars:{autoplay:0,controls:0,disablekb:1,"
                + "fs:0,iv_load_policy:3,playsinline:1,rel:0,modestbranding:1,enablejsapi:1,"
                + "origin:'https://www.youtube.com',loop:1},events:{onReady:function(){"
                + "NexTvPlayer.onPlayerReady();},onStateChange:function(e){"
                + "NexTvPlayer.onPlayerState(e.data);},onError:function(e){NexTvPlayer.onPlayerError(e.data);}}"
                + "});}function cueVideo(id){if(ytPlayer){ytPlayer.cueVideoById({videoId:id});}}"
                + "function playVideo(){if(ytPlayer){ytPlayer.playVideo();}}"
                + "function pauseVideo(){if(ytPlayer){ytPlayer.pauseVideo();}}"
                + "function stopVideo(){if(ytPlayer){ytPlayer.stopVideo();}}"
                + "</script><script src='https://www.youtube.com/iframe_api'></script></body></html>";
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (width <= 0 || height <= 0) return;
        // The AndroidView is inserted in place of NexTv's original Coil landscape-art
        // node and receives that node's original Compose Modifier. Keep the video
        // viewport MATCH_PARENT: do not introduce a second 58% size that shrinks the
        // artwork slot or changes any neighbouring logo/text layout.
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) videoViewport.getLayoutParams();
        if (p.width != LayoutParams.MATCH_PARENT || p.height != LayoutParams.MATCH_PARENT
                || p.gravity != (android.view.Gravity.RIGHT | android.view.Gravity.TOP)) {
            p.width = LayoutParams.MATCH_PARENT;
            p.height = LayoutParams.MATCH_PARENT;
            p.gravity = android.view.Gravity.RIGHT | android.view.Gravity.TOP;
            videoViewport.setLayoutParams(p);
        }
        TrailerDiagnostics.log(getContext(), "IFrame viewport matches original landscape-art slot; "
                + width + "x" + height);
    }

    /** Retained for compatibility with the existing Compose bridge. */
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
        playerReady = playerReady && pageLoaded;
        final int token = ++generation;
        if (resolution != null) resolution.cancel(true);
        resolution = null;
        autoplayAt = System.currentTimeMillis() + 5000L;
        runJs("hideVideo();stopVideo();");
        TrailerDiagnostics.log(getContext(), "IFrame content changed; resolving TMDB trailer; key=" + nextKey);

        if (!isTelevision()) {
            TrailerDiagnostics.log(getContext(), "Mobile device: IFrame autoplay disabled");
            return;
        }
        resolution = resolverWorker.submit(new Runnable() {
            @Override public void run() {
                try {
                    String selected = model == null ? null : TmdbTrailerResolver.resolve(model);
                    if (Thread.currentThread().isInterrupted()) return;
                    if (selected == null || selected.length() == 0) {
                        selected = fallbackId;
                        TrailerDiagnostics.log(getContext(), selected == null
                                ? "TMDB returned no trailer and no legacy fallback exists"
                                : "TMDB empty; using legacy YouTube trailer ID");
                    }
                    final String resolved = selected;
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (released || token != generation) return;
                            if (resolved == null || resolved.length() == 0) {
                                TrailerDiagnostics.log(getContext(), "No YouTube trailer ID selected");
                                return;
                            }
                            videoId = resolved;
                            TrailerDiagnostics.log(getContext(), "TMDB selected YouTube ID=" + resolved);
                            if (playerReady && pageLoaded) cueSelectedVideo(resolved, token);
                        }
                    });
                } catch (Throwable error) {
                    TrailerDiagnostics.error(getContext(), "TMDB IFrame trailer lookup failed", error);
                    final String fallback = fallbackId;
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (released || token != generation || fallback == null) return;
                            videoId = fallback;
                            TrailerDiagnostics.log(getContext(), "Using legacy YouTube fallback after TMDB error");
                            if (playerReady && pageLoaded) cueSelectedVideo(fallback, token);
                        }
                    });
                }
            }
        });
    }

    private void cueSelectedVideo(final String id, final int token) {
        if (released || token != generation || id == null) return;
        runJs("cueVideo('" + id.replace("'", "") + "');");
        long delay = Math.max(0L, autoplayAt - System.currentTimeMillis());
        main.postDelayed(new Runnable() {
            @Override public void run() {
                if (released || token != generation || !id.equals(videoId) || playbackStarted) return;
                playbackStarted = true;
                runJs("playVideo();");
                TrailerDiagnostics.log(getContext(), "YouTube IFrame playVideo requested after 5-second hero delay");
            }
        }, delay);
    }

    private void runJs(String script) {
        if (Build.VERSION.SDK_INT >= 19) {
            webView.evaluateJavascript(script, null);
        } else {
            webView.loadUrl("javascript:" + script);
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

    private final class PlayerBridge {
        @JavascriptInterface public void onPlayerReady() {
            main.post(new Runnable() {
                @Override public void run() {
                    if (released) return;
                    playerReady = true;
                    TrailerDiagnostics.log(getContext(), "YouTube IFrame API player ready");
                    if (videoId != null) cueSelectedVideo(videoId, generation);
                }
            });
        }
        @JavascriptInterface public void onPlayerState(final int state) {
            main.post(new Runnable() {
                @Override public void run() {
                    if (released) return;
                    if (state == 1) {
                        runJs("showVideo();");
                        TrailerDiagnostics.log(getContext(), "YouTube IFrame state=PLAYING; video visible");
                    } else {
                        TrailerDiagnostics.log(getContext(), "YouTube IFrame state=" + state);
                    }
                }
            });
        }
        @JavascriptInterface public void onPlayerError(final int code) {
            TrailerDiagnostics.log(getContext(), "YouTube IFrame player error code=" + code);
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        released = false;
        webView.onResume();
        webView.resumeTimers();
        clearFocus();
        webView.clearFocus();
        TrailerDiagnostics.log(getContext(), "IFrame hero attached to window");
        if (contentKey != null && isTelevision()) {
            if (videoId != null) {
                final int token = generation;
                playbackStarted = false;
                autoplayAt = System.currentTimeMillis() + 5000L;
                cueSelectedVideo(videoId, token);
            } else {
                // A detach can cancel a TMDB lookup before it returns. Restart it
                // when the same hero view is attached again.
                final Object currentModel = contentModel;
                final String currentFallback = fallbackVideoId;
                contentKey = null;
                setContentModel(currentModel, currentFallback);
            }
        }
    }

    @Override protected void onDetachedFromWindow() {
        generation++;
        playbackStarted = false;
        if (resolution != null) resolution.cancel(true);
        resolution = null;
        try { runJs("pauseVideo();"); } catch (Throwable ignored) {}
        webView.onPause();
        TrailerDiagnostics.log(getContext(), "IFrame hero detached; playback paused");
        super.onDetachedFromWindow();
    }

    public void release() {
        if (released) return;
        released = true;
        generation++;
        if (resolution != null) resolution.cancel(true);
        resolverWorker.shutdownNow();
        try { webView.stopLoading(); webView.loadUrl("about:blank"); webView.removeJavascriptInterface("NexTvPlayer"); }
        catch (Throwable ignored) {}
        webView.destroy();
    }
}
