package app.nextv.trailer;

import android.content.Context;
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
    private static volatile java.lang.ref.WeakReference<TrailerBannerView> ACTIVE_DETAILS_VIEW =
            new java.lang.ref.WeakReference<TrailerBannerView>(null);

    static void registerView(TrailerBannerView view) {
        ACTIVE_VIEW = new java.lang.ref.WeakReference<TrailerBannerView>(view);
    }

    static void registerDetailsView(TrailerBannerView view) {
        ACTIVE_DETAILS_VIEW = new java.lang.ref.WeakReference<TrailerBannerView>(view);
    }

    static void unregisterDetailsView(TrailerBannerView view) {
        java.lang.ref.WeakReference<TrailerBannerView> reference = ACTIVE_DETAILS_VIEW;
        if (reference != null && reference.get() == view) {
            ACTIVE_DETAILS_VIEW = new java.lang.ref.WeakReference<TrailerBannerView>(null);
        }
    }

    /** Called by the existing details Trailer button; never starts the Home hero. */
    public static void startDetailsTrailer() {
        java.lang.ref.WeakReference<TrailerBannerView> reference = ACTIVE_DETAILS_VIEW;
        TrailerBannerView view = reference == null ? null : reference.get();
        if (view != null && view.isAttachedToWindow()) view.startTrailer();
        else TrailerDiagnostics.log(null, "Trailer button pressed but no attached details trailer view exists");
    }

    private static TrailerBannerView activeView() {
        java.lang.ref.WeakReference<TrailerBannerView> reference = ACTIVE_VIEW;
        return reference == null ? null : reference.get();
    }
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

    /**
     * Details-screen overlay. Keep the original Coil poster as the previous
     * Compose sibling; this AndroidView is drawn above it and below all later
     * detail controls/text, using the exact same backdrop Modifier.
     */
    /**
     * Details backdrop: this AndroidView owns both the original artwork and the
     * transparent video surface, so it remains one Compose layout node.
     */
    public static void backdrop(final Object state, Object imageModel, Object modifier, Object composer) {
        TrailerDiagnostics.installFromRuntime();
        final String imageUrl = imageModel instanceof String ? (String) imageModel : null;
        Object model = null;
        String id = null;
        try {
            if (state != null) {
                // TrailerBridgeProbe confirmed P() returns the selected details model.
                model = state.getClass().getMethod("P").invoke(state);
                if (model != null) {
                    Object trailer = model.getClass().getMethod("Q").invoke(model);
                    if (trailer != null && "md.k$c".equals(trailer.getClass().getName())) {
                        Object value = trailer.getClass().getMethod("getValue").invoke(trailer);
                        if (value instanceof String) id = (String) value;
                    }
                }
            }
            TrailerDiagnostics.log(null, "Details trailer resolved; model="
                    + (model == null ? "null" : model.getClass().getName())
                    + "; image=" + (imageUrl == null ? "null" : "present")
                    + "; trailerId=" + (id == null ? "none" : "present"));
        } catch (Throwable error) {
            TrailerDiagnostics.error(null, "Could not resolve selected details trailer", error);
            model = null;
            id = null;
        }

        try {
            Class<?> fn1 = Class.forName("kotlin.jvm.functions.Function1");
            Class<?> modifierClass = Class.forName("androidx.compose.ui.e");
            Class<?> composerClass = Class.forName("h0.l");
            Class<?> androidView = Class.forName("u1.e");
            Method render = androidView.getMethod("a", fn1, modifierClass, fn1,
                    composerClass, int.class, int.class);
            render.invoke(null, detailsFactory(imageUrl, model, id), modifier,
                    detailsUpdater(imageUrl, model, id), composer,
                    Integer.valueOf(0x1b6), Integer.valueOf(0));
            TrailerDiagnostics.log(null, "Details backdrop AndroidView composed");
        } catch (Throwable error) {
            TrailerDiagnostics.error(null, "Could not compose details trailer backdrop", error);
            Log.e("NexTvTrailer", "Could not compose details trailer backdrop", error);
        }
    }

    private static Object detailsFactory(final String imageUrl, final Object model, final String id) {
        return function(new Call() {
            @Override public Object run(Object[] args) {
                try {
                    return new TrailerBannerView((Context) args[0], imageUrl, model, id, true);
                } catch (Throwable error) {
                    TrailerDiagnostics.error(null, "Details trailer view factory failed", error);
                    return new android.widget.FrameLayout((Context) args[0]);
                }
            }
        });
    }

    private static Object detailsUpdater(final String imageUrl, final Object model, final String id) {
        return function(new Call() {
            @Override public Object run(Object[] args) {
                if (args[0] instanceof TrailerBannerView) {
                    TrailerBannerView view = (TrailerBannerView) args[0];
                    view.setBackdrop(imageUrl);
                    view.setContentModel(model, id);
                }
                return unit();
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
                TrailerDiagnostics.log(null, "Hero overlay skipped for non-VOD screen=" + screenClass);
                return;
            }
            Object identifier = background.getClass().getMethod("a").invoke(background);
            TrailerDiagnostics.log(null, "Hero identifier class="
                    + (identifier == null ? "null" : identifier.getClass().getName())
                    + "; key=" + String.valueOf(identifier));
            model = TrailerSelectionRegistry.findModel(identifier);
            fallbackId = TrailerSelectionRegistry.find(identifier);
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
                TrailerDiagnostics.log(null, "Hero overlay skipped: no valid movie/series model; screen="
                        + screenClass + "; identifier=" + String.valueOf(identifier)
                        + "; model=" + (model == null ? "none" : model.getClass().getName()));
                return;
            }

            TrailerDiagnostics.log(null, "Hero backdrop; screen=" + screenClass
                    + "; tmdbModel=" + (model == null ? "none" : model.getClass().getName())
                    + "; fallbackTrailer=" + (fallbackId == null ? "none" : "present")
                    + "; backdrop=" + (imageUrl == null ? "null" : "present"));
            // The original Coil image stays in the composition. This AndroidView
            // contains only a transparent video surface and is added as an overlay;
            // it never downloads or paints a second landscape image.
            renderAndroidView(imageUrl, model, fallbackId, modifier, composer);

            // AndroidView's update lambda is not reliably re-run by NexTv's
            // obfuscated Compose wrapper when only the focused VOD model changes.
            // Push the selected model directly to the currently attached hero view.
            TrailerBannerView current = activeView();
            if (current != null) {
                TrailerDiagnostics.log(null, "Direct hero update; model="
                        + (model == null ? "none" : model.getClass().getName())
                        + "; fallback=" + (fallbackId == null ? "none" : "present"));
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
     * matchParentSize children. Poster first, transparent IFrame second.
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
        String key = String.valueOf(imageUrl) + "|" + modelKey + "|" + String.valueOf(fallbackId);
        synchronized (FUNCTION_CACHE) {
            FunctionPair pair = FUNCTION_CACHE.get(key);
            if (pair == null) {
                pair = new FunctionPair(factory(imageUrl, model, fallbackId),
                        updater(imageUrl, model, fallbackId));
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
