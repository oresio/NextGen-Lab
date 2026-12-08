package app.nextv.trailer;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.Map;

/** Compose bridge adding a transparent trailer overlay above the original backdrop. */
public final class TrailerCompose {
    private static final int FUNCTION_CACHE_LIMIT = 8;
    private static volatile java.lang.ref.WeakReference<TrailerBannerView> ACTIVE_VIEW =
            new java.lang.ref.WeakReference<TrailerBannerView>(null);

    static synchronized void registerView(TrailerBannerView view) {
        TrailerBannerView previous = activeView();
        if (previous != null && previous != view) {
            previous.release();
        }
        ACTIVE_VIEW = new java.lang.ref.WeakReference<TrailerBannerView>(view);
    }

    static synchronized void stopActiveView(String reason) {
        TrailerBannerView current = activeView();
        if (current != null) current.stopPlayback(reason);
        ACTIVE_VIEW = new java.lang.ref.WeakReference<TrailerBannerView>(null);
    }

    private static TrailerBannerView activeView() {
        java.lang.ref.WeakReference<TrailerBannerView> reference = ACTIVE_VIEW;
        return reference == null ? null : reference.get();
    }
    // Keep the AndroidView factory outside the bounded updater cache so title
    // navigation can never evict it and force SurfaceView recreation.
    private static volatile Object STABLE_HERO_FACTORY;
    private static final Map<String, FunctionPair> FUNCTION_CACHE =
            new LinkedHashMap<String, FunctionPair>(8, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, FunctionPair> entry) {
                    return size() > FUNCTION_CACHE_LIMIT;
                }
            };

    private static final class FunctionPair {
        final Object factory;
        final Object updater;
        FunctionPair(Object factory, Object updater) {
            this.factory = factory;
            this.updater = updater;
        }
    }

    private TrailerCompose() {}

    public static String videoId(Object state, Object identifier) {
        try {
            if (state == null || identifier == null) {
                TrailerDiagnostics.log(null, "Trailer lookup skipped: state or identifier is null");
                return null;
            }
            TrailerDiagnostics.log(null, "Trailer lookup: stateClass=" + state.getClass().getName()
                    + "; identifier=" + String.valueOf(identifier));

            Object contentState = state.getClass().getMethod("f").invoke(state);
            if (contentState == null) {
                TrailerDiagnostics.log(null, "Trailer lookup: content state is null");
                return null;
            }

            java.util.List<?> items = null;
            try {
                Object value = contentState.getClass().getMethod("b").invoke(contentState);
                if (value instanceof java.util.List) items = (java.util.List<?>) value;
            } catch (Throwable ignored) {}

            if (items == null) {
                for (java.lang.reflect.Field field : contentState.getClass().getDeclaredFields()) {
                    try {
                        field.setAccessible(true);
                        Object value = field.get(contentState);
                        if (value instanceof java.util.List) {
                            items = (java.util.List<?>) value;
                            break;
                        }
                    } catch (Throwable ignored) {}
                }
            }

            if (items == null) {
                TrailerDiagnostics.log(null, "Trailer lookup: no item list in "
                        + contentState.getClass().getName());
                return null;
            }

            Class<?> modelInterface = Class.forName("md.f");
            for (Object item : items) {
                if (item == null || !modelInterface.isInstance(item)) continue;
                Object itemIdentifier = item.getClass().getMethod("a").invoke(item);
                if (!identifier.equals(itemIdentifier)) continue;

                Object trailer = item.getClass().getMethod("Q").invoke(item);
                if (trailer == null || !"md.k$c".equals(trailer.getClass().getName())) {
                    TrailerDiagnostics.log(null, "Trailer lookup: selected item has no YouTube trailer");
                    return null;
                }
                Object value = trailer.getClass().getMethod("getValue").invoke(trailer);
                String id = value instanceof String ? (String) value : null;
                TrailerDiagnostics.log(null, "Trailer lookup result=" + (id == null ? "null" : id));
                return id;
            }
            TrailerDiagnostics.log(null, "Trailer lookup: no VOD model matched selected identifier");
            return null;
        } catch (Throwable error) {
            TrailerDiagnostics.error(null, "Trailer lookup failed", error);
            return null;
        }
    }

    public static void backdrop(final Object state, Object imageModel, Object modifier, Object composer) {
        TrailerDiagnostics.installFromRuntime();
        TrailerDiagnostics.log(null, "Compose bridge entered; imageModelClass="
                + (imageModel == null ? "null" : imageModel.getClass().getName())
                + "; modifierClass=" + (modifier == null ? "null" : modifier.getClass().getName())
                + "; composerClass=" + (composer == null ? "null" : composer.getClass().getName()));
        final String imageUrl = imageModel instanceof String ? (String) imageModel : null;
        final String id = videoId(state, null);
        try {
            Class<?> fn1 = Class.forName("kotlin.jvm.functions.Function1");
            Class<?> modifierClass = Class.forName("androidx.compose.ui.e");
            Class<?> composerClass = Class.forName("h0.l");
            Class<?> androidView = Class.forName("u1.e");
            Method render = androidView.getMethod("a", fn1, modifierClass, fn1,
                    composerClass, int.class, int.class);
            TrailerDiagnostics.log(null, "Invoking Compose AndroidView; trailerId="
                    + (id == null ? "null" : id));
            render.invoke(null, factory(imageUrl, null, id), modifier, updater(imageUrl, null, id),
                    composer, Integer.valueOf(0x1b6), Integer.valueOf(0));
            TrailerDiagnostics.log(null, "Compose AndroidView invocation returned");
        } catch (Throwable error) {
            TrailerDiagnostics.error(null, "Could not compose layered backdrop", error);
            Log.e("NexTvTrailer", "Could not compose layered backdrop", error);
        }
    }

    /** Restore the full Compose banner state after a VOD return emits None. */
    private static void scheduleLoadedStateRestore(final Object state) {
        if (state == null) return;
        final Object loaded = TrailerSelectionRegistry.findLastLoadedVodState();
        if (loaded == null || !TrailerSelectionRegistry.beginStateRestore()) return;
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override public void run() {
                try {
                    Class<?> contentState = Class.forName("tc.j$c");
                    Method setter = state.getClass().getMethod("q", contentState);
                    setter.invoke(state, loaded);
                    TrailerDiagnostics.log(null, "Restored complete VOD Loaded state after navigation");
                } catch (Throwable error) {
                    TrailerDiagnostics.error(null, "Could not restore complete VOD Loaded state", error);
                } finally {
                    TrailerSelectionRegistry.finishStateRestore();
                }
            }
        });
    }

    /** Adds the trailer as the first child of the main-screen scaffold background. */
    public static void hero(final Object state, final Object background,
                            final Object modifier, final Object composer) {
        TrailerDiagnostics.installFromRuntime();
        TrailerDiagnostics.log(null, "Main-screen hero bridge entered");
        try {
            if (background == null) return;
            Object backdrop = background.getClass().getMethod("d0").invoke(background);
            String imageUrl = backdrop instanceof String ? (String) backdrop : null;
            String fallbackId = null;
            Object model = null;
            String screenClass = "unknown";
            boolean allowed = false;
            if (state != null) {
                Object screen = state.getClass().getMethod("j").invoke(state);
                if (screen != null) {
                    screenClass = screen.getClass().getName();
                    allowed = "tc.j$e$b".equals(screenClass);
                    if ("tc.j$e$c".equals(screenClass)) {
                        Object group = screen.getClass().getMethod("b").invoke(screen);
                        allowed = Class.forName("fd.g").isInstance(group);
                    }
                }
            }
            // This bridge is injected into a shared scaffold-background function.
            // First restrict it to the supported hero screen family.
            if (!allowed) {
                TrailerBannerView posterView = activeView();
                if (posterView != null) {
                    // Leaving VOD is a temporary suspension, not a content reset.
                    // Keep the selected model and its artwork so returning from
                    // details or Live TV can resume the same hero selection.
                    posterView.stopPlayback("temporarily left VOD hero screen: " + screenClass);
                } else {
                    renderAndroidView(imageUrl, null, null, modifier, composer);
                    posterView = activeView();
                    if (posterView != null) posterView.setBackdrop(imageUrl);
                }
                TrailerDiagnostics.log(null, "Non-VOD screen uses native poster-only hero=" + screenClass);
                return;
            }
            TrailerSelectionRegistry.rememberLoadedState(background);
            Object identifier = background.getClass().getMethod("a").invoke(background);
            TrailerDiagnostics.log(null, "Hero identifier class="
                    + (identifier == null ? "null" : identifier.getClass().getName())
                    + "; key=" + String.valueOf(identifier));
            model = TrailerSelectionRegistry.findModel(identifier);
            fallbackId = TrailerSelectionRegistry.find(identifier);
            if (model == null && fallbackId == null) {
                String identifierText = String.valueOf(identifier);
                boolean emptyVODSelection = identifier == null
                        || identifierText.contains("value=-1")
                        || "-1".equals(identifierText);
                if (emptyVODSelection) {
                    scheduleLoadedStateRestore(state);
                    // Recover only from a complete Loaded state whose identifier
                    // still matches the registry's current VOD selection. Never
                    // substitute an unqualified LAST_VOD_MODEL here: during a title
                    // change the app can briefly emit None, and that fallback pins
                    // the previous title/banner and can replay its trailer.
                    Object lastLoaded = TrailerSelectionRegistry.findLastLoadedVodState();
                    if (lastLoaded != null) {
                        Object lastIdentifier = lastLoaded.getClass().getMethod("a").invoke(lastLoaded);
                        model = TrailerSelectionRegistry.findModel(lastIdentifier);
                        fallbackId = TrailerSelectionRegistry.find(lastIdentifier);
                        if (model != null) {
                            String lastBackdrop = TrailerSelectionRegistry.findLastVodBackdrop();
                            if (imageUrl == null || imageUrl.length() == 0) imageUrl = lastBackdrop;
                            TrailerDiagnostics.log(null, "VOD None state recovered only matching Loaded selection; backdrop="
                                    + (imageUrl == null ? "missing" : "restored"));
                        }
                    }
                }
            }
            if (model == null && fallbackId == null) {
                TrailerDiagnostics.log(null, "Hero registry miss; trying legacy selected-content state lookup");
                fallbackId = videoId(state, identifier);
            }

            // The shared scaffold is also used while Live TV/EPG has focus.
            // A non-null background or playlist identifier is not proof of a VOD
            // selection. Only a resolved movie/series model may create the player.
            boolean validVodModel = false;
            if (model != null) {
                String modelName = model.getClass().getName();
                validVodModel = "md.c".equals(modelName) || "md.d".equals(modelName);
            }
            if (!validVodModel) {
                TrailerBannerView posterView = activeView();
                if (posterView != null) {
                    posterView.setBackdrop(imageUrl);
                    posterView.deferStopForInvalidSelection("no valid movie/series selection");
                } else {
                    renderAndroidView(imageUrl, null, null, modifier, composer);
                    posterView = activeView();
                    if (posterView != null) posterView.setBackdrop(imageUrl);
                }
                TrailerDiagnostics.log(null, "Hero player disabled: no valid movie/series model; native poster retained");
                return;
            }

            TrailerSelectionRegistry.appendReleaseYear(background, model);
            TrailerDiagnostics.log(null, "Hero backdrop; screen=" + screenClass
                    + "; tmdbModel=" + (model == null ? "none" : model.getClass().getName())
                    + "; fallbackTrailer=" + (fallbackId == null ? "none" : "present")
                    + "; backdrop=" + (imageUrl == null ? "null" : "present"));
            // Coil has been replaced at this exact composition node. This single
            // AndroidView owns the native poster ImageView and video SurfaceView.
            renderAndroidView(imageUrl, model, fallbackId, modifier, composer);

            // AndroidView's update lambda is not reliably re-run by NexTv's
            // obfuscated Compose wrapper when only the focused VOD model changes.
            // Push the selected model directly to the currently attached hero view.
            TrailerBannerView current = activeView();
            if (current != null) {
                TrailerDiagnostics.log(null, "Direct hero update; model="
                        + (model == null ? "none" : model.getClass().getName())
                        + "; fallback=" + (fallbackId == null ? "none" : "present"));
                current.setBackdrop(imageUrl);
                current.setContentModel(model, fallbackId);
            } else {
                TrailerDiagnostics.log(null, "Direct hero update skipped: no active AndroidView yet");
            }
        } catch (Throwable error) {
            TrailerDiagnostics.error(null, "Could not resolve main-screen hero trailer", error);
            Log.e("NexTvTrailer", "Could not resolve main-screen hero trailer", error);
        }
    }


    /**
     * Replaces the original Coil node with a real Compose Box. The Box receives
     * the original image Modifier, and both Coil and AndroidView are BoxScope
     * matchParentSize children. Poster first, transparent ExoPlayer video surface second.
     */
    public static void heroBox(final Object state, final Object background,
                               final Object imageModel, final Object imageModifier,
                               final Object contentScale, final String contentDescription,
                               final Object imageContent, final Object composer,
                               final int changed, final int defaultMask) {
        TrailerDiagnostics.installFromRuntime();
        boolean posterDrawn = false;
        try {
            String screenClass = "unknown";
            boolean allowed = false;
            if (state != null) {
                Object screen = state.getClass().getMethod("j").invoke(state);
                if (screen != null) {
                    screenClass = screen.getClass().getName();
                    allowed = "tc.j$e$b".equals(screenClass);
                    if ("tc.j$e$c".equals(screenClass)) {
                        Object group = screen.getClass().getMethod("b").invoke(screen);
                        allowed = Class.forName("fd.g").isInstance(group);
                    }
                }
            }

            // Preserve the original image path on all non-VOD screens.
            if (!allowed || background == null) {
                stopActiveView("left VOD hero screen: " + screenClass);
                invokeOriginalPoster(imageModel, imageModifier, contentScale,
                        contentDescription, imageContent, composer);
                return;
            }

            Object identifier = background.getClass().getMethod("a").invoke(background);
            Object model = TrailerSelectionRegistry.findModel(identifier);
            String fallbackId = TrailerSelectionRegistry.find(identifier);
            if (model == null && fallbackId == null) {
                fallbackId = videoId(state, identifier);
            }

            // Do not create a player from a generic scaffold/playlist identifier.
            // Only a resolved movie or series model is allowed to own the VOD hero.
            String modelName = model == null ? "none" : model.getClass().getName();
            if (!"md.c".equals(modelName) && !"md.d".equals(modelName)) {
                stopActiveView("no valid movie/series model");
                invokeOriginalPoster(imageModel, imageModifier, contentScale,
                        contentDescription, imageContent, composer);
                TrailerDiagnostics.log(null, "Compose Box skipped: invalid VOD model=" + modelName);
                return;
            }

            final Object selectedModel = model;
            final String selectedFallback = fallbackId;
            final Object originalImageModel = imageModel;
            final Object originalContentScale = contentScale;
            final String originalDescription = contentDescription;
            final Object originalImageContent = imageContent;

            Class<?> modifierClass = Class.forName("androidx.compose.ui.e");
            Class<?> alignmentClass = Class.forName("u0.InterfaceC6571e");
            Class<?> composerClass = Class.forName("h0.l");
            Class<?> fn3 = Class.forName("kotlin.jvm.functions.Function3");

            Object alignmentHolder = alignmentClass.getField("f55171a").get(null);
            Object centerAlignment = alignmentHolder.getClass().getMethod("o").invoke(alignmentHolder);

            final Object boxContent = function3(new Content3Call() {
                @Override public Object run(Object[] args) throws Throwable {
                    Object childComposer = args != null && args.length > 1 && args[1] != null
                            ? args[1] : composer;
                    Object childModifier = matchParentSizeModifier(args[0], modifierClass);

                    // Keep the original Coil request, painter, contentScale and slot.
                    try {
                        invokeOriginalPoster(originalImageModel, childModifier,
                                originalContentScale, originalDescription,
                                originalImageContent, childComposer);
                    } catch (Throwable posterError) {
                        TrailerDiagnostics.error(null, "Original Coil poster could not be composed inside Box", posterError);
                    }

                    // AndroidView is the second Box child, so the transparent video
                    // is layered above the poster without changing the banner bounds.
                    try {
                        renderAndroidView(null, selectedModel, selectedFallback,
                                childModifier, childComposer);
                    } catch (Throwable videoError) {
                        TrailerDiagnostics.error(null, "YouTube AndroidView could not be composed inside Box", videoError);
                    }
                    return unit();
                }
            });

            Class<?> boxClass = Class.forName("F.AbstractC2222i");
            Method box = boxClass.getMethod("a", modifierClass, alignmentClass,
                    boolean.class, fn3, composerClass, int.class, int.class);
            box.invoke(null, imageModifier, centerAlignment, Boolean.FALSE,
                    boxContent, composer, Integer.valueOf(0), Integer.valueOf(0));

            TrailerDiagnostics.log(null, "Real Compose Box composed; screen=" + screenClass
                    + "; model=" + (selectedModel == null ? "none" : selectedModel.getClass().getName())
                    + "; legacyFallback=" + (selectedFallback == null ? "none" : "present")
                    + "; poster and AndroidView are matchParentSize siblings");
        } catch (Throwable error) {
            stopActiveView("Compose Box failed");
            TrailerDiagnostics.error(null, "Compose Box hero failed; restoring original Coil poster", error);
            Log.e("NexTvTrailer", "Compose Box hero failed", error);
            try {
                invokeOriginalPoster(imageModel, imageModifier, contentScale,
                        contentDescription, imageContent, composer);
            } catch (Throwable posterError) {
                TrailerDiagnostics.error(null, "Original poster fallback failed", posterError);
            }
        }
    }

    private static Object matchParentSizeModifier(Object scope, Class<?> modifierClass) throws Exception {
        Object receiver = scope;
        Method match;
        try {
            match = receiver.getClass().getMethod("d", modifierClass);
        } catch (Throwable missing) {
            Class<?> scopeImpl = Class.forName("androidx.compose.foundation.layout.b");
            receiver = scopeImpl.getField("a").get(null);
            match = scopeImpl.getMethod("d", modifierClass);
        }
        Object empty = modifierClass.getField("f29002a").get(null);
        return match.invoke(receiver, empty);
    }

    private static void invokeOriginalPoster(Object model, Object modifier, Object scale,
                                             String description, Object imageContent,
                                             Object composer) throws Exception {
        Class<?> modifierClass = Class.forName("androidx.compose.ui.e");
        Class<?> scaleClass = Class.forName("y.F");
        Class<?> fn3 = Class.forName("kotlin.jvm.functions.Function3");
        Class<?> composerClass = Class.forName("h0.l");
        Method image = Class.forName("x.k").getMethod("a", Object.class,
                modifierClass, scaleClass, String.class, fn3, composerClass,
                int.class, int.class);
        image.invoke(null, model, modifier, scale, description, imageContent,
                composer, Integer.valueOf(0), Integer.valueOf(0));
    }

    private interface Content3Call { Object run(Object[] args) throws Throwable; }

    private static Object function3(final Content3Call call) {
        try {
            final Class<?> fn = Class.forName("kotlin.jvm.functions.Function3");
            return Proxy.newProxyInstance(fn.getClassLoader(), new Class<?>[] { fn },
                    new InvocationHandler() {
                        @Override public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
                            if (method.getDeclaringClass() == Object.class) {
                                if ("hashCode".equals(method.getName())) return Integer.valueOf(System.identityHashCode(proxy));
                                if ("equals".equals(method.getName())) return Boolean.valueOf(proxy == args[0]);
                                if ("toString".equals(method.getName())) return "NexTvHeroBoxContent";
                            }
                            if ("invoke".equals(method.getName())) return call.run(args);
                            return null;
                        }
                    });
        } catch (Exception error) {
            throw new IllegalStateException("Kotlin Function3 unavailable", error);
        }
    }

    private static void renderAndroidView(String imageUrl, Object model, String fallbackId,
                                          Object modifier, Object composer) throws Exception {
        Class<?> fn1 = Class.forName("kotlin.jvm.functions.Function1");
        Class<?> modifierClass = Class.forName("androidx.compose.ui.e");
        Class<?> composerClass = Class.forName("h0.l");
        Class<?> androidView = Class.forName("u1.e");
        Method render = androidView.getMethod("a", fn1, modifierClass, fn1,
                composerClass, int.class, int.class);
        FunctionPair pair = functions(imageUrl, model, fallbackId);
        render.invoke(null, pair.factory, modifier, pair.updater,
                composer, Integer.valueOf(0x1b6), Integer.valueOf(0));
    }

    private static FunctionPair functions(String imageUrl, Object model, String fallbackId) {
        String modelKey = model == null ? "none"
                : model.getClass().getName() + ":" + String.valueOf(model.hashCode());
        String key = modelKey + "|" + String.valueOf(fallbackId);
        synchronized (FUNCTION_CACHE) {
            FunctionPair pair = FUNCTION_CACHE.get(key);
            if (pair == null) {
                Object stableFactory = STABLE_HERO_FACTORY;
                if (stableFactory == null) {
                    synchronized (TrailerCompose.class) {
                        stableFactory = STABLE_HERO_FACTORY;
                        if (stableFactory == null) {
                            stableFactory = factory(null, null, null);
                            STABLE_HERO_FACTORY = stableFactory;
                        }
                    }
                }
                pair = new FunctionPair(stableFactory, updater(imageUrl, model, fallbackId));
                FUNCTION_CACHE.put(key, pair);
            }
            return pair;
        }
    }

    private static Object factory(final String imageUrl, final Object model, final String fallbackId) {
        return function(new Call() {
            @Override public Object run(Object[] args) {
                try {
                    TrailerDiagnostics.log(null, "AndroidView factory invoked");
                    TrailerBannerView view = new TrailerBannerView((Context) args[0], imageUrl, model, fallbackId);
                    return view;
                } catch (Throwable error) {
                    TrailerDiagnostics.error(null, "Backdrop factory failed; keeping scaffold alive", error);
                    Log.e("NexTvTrailer", "Backdrop factory failed; keeping scaffold alive", error);
                    return new android.widget.FrameLayout((Context) args[0]);
                }
            }
        });
    }

    private static Object updater(final String imageUrl, final Object model, final String fallbackId) {
        return function(new Call() {
            @Override public Object run(Object[] args) {
                if (args[0] instanceof TrailerBannerView) {
                    TrailerBannerView view = (TrailerBannerView) args[0];
                    try {
                        view.setContentModel(model, fallbackId);
                    } catch (Throwable error) {
                        TrailerDiagnostics.error(view.getContext(), "Backdrop update failed", error);
                        Log.e("NexTvTrailer", "Backdrop update failed", error);
                    }
                }
                return unit();
            }
        });
    }

    private static Object unit() {
        try { return Class.forName("kotlin.Unit").getField("INSTANCE").get(null); }
        catch (Exception error) { return null; }
    }

    private interface Call { Object run(Object[] args) throws Throwable; }

    private static Object function(final Call call) {
        try {
            final Class<?> fn = Class.forName("kotlin.jvm.functions.Function1");
            return Proxy.newProxyInstance(fn.getClassLoader(), new Class<?>[] { fn },
                    new InvocationHandler() {
                        @Override public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
                            if (method.getDeclaringClass() == Object.class) {
                                if ("hashCode".equals(method.getName())) return Integer.valueOf(System.identityHashCode(proxy));
                                if ("equals".equals(method.getName())) return Boolean.valueOf(proxy == args[0]);
                                if ("toString".equals(method.getName())) return "NexTvTrailerComposeLambda";
                            }
                            if ("invoke".equals(method.getName())) return call.run(args);
                            return null;
                        }
                    });
        } catch (Exception error) {
            throw new IllegalStateException("Kotlin Function1 unavailable", error);
        }
    }
}
