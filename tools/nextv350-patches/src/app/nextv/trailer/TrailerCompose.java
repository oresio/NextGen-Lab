package app.nextv.trailer;

import android.content.Context;
import android.util.Log;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.Map;

/** Compose bridge replacing only the original backdrop image layout node. */
public final class TrailerCompose {
    private static final int FUNCTION_CACHE_LIMIT = 8;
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

    public static String videoId(Object state) {
        try {
            if (state == null) {
                TrailerDiagnostics.log(null, "Trailer lookup: detail state is null");
                return null;
            }
            TrailerDiagnostics.log(null, "Trailer lookup: stateClass=" + state.getClass().getName());
            Object detail = state.getClass().getMethod("P").invoke(state);
            if (detail == null) {
                TrailerDiagnostics.log(null, "Trailer lookup: selected detail is null");
                return null;
            }
            TrailerDiagnostics.log(null, "Trailer lookup: detailClass=" + detail.getClass().getName());
            Object trailer = detail.getClass().getMethod("Q").invoke(detail);
            if (trailer == null) {
                TrailerDiagnostics.log(null, "Trailer lookup: youtubeTrailer is null");
                return null;
            }
            TrailerDiagnostics.log(null, "Trailer lookup: trailerClass=" + trailer.getClass().getName());
            if (!"md.k$c".equals(trailer.getClass().getName())) return null;
            Object value = trailer.getClass().getMethod("getValue").invoke(trailer);
            String id = value instanceof String ? (String) value : null;
            TrailerDiagnostics.log(null, "Trailer lookup result=" + (id == null ? "null" : id));
            return id;
        } catch (Throwable error) {
            TrailerDiagnostics.error(null, "Trailer lookup reflection failed", error);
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
        final String id = videoId(state);
        try {
            Class<?> fn1 = Class.forName("kotlin.jvm.functions.Function1");
            Class<?> modifierClass = Class.forName("androidx.compose.ui.e");
            Class<?> composerClass = Class.forName("h0.l");
            Class<?> androidView = Class.forName("u1.e");
            Method render = androidView.getMethod("a", fn1, modifierClass, fn1,
                    composerClass, int.class, int.class);
            TrailerDiagnostics.log(null, "Invoking Compose AndroidView; trailerId="
                    + (id == null ? "null" : id));
            render.invoke(null, factory(imageUrl, id), modifier, updater(imageUrl, id),
                    composer, Integer.valueOf(0x1b6), Integer.valueOf(0));
            TrailerDiagnostics.log(null, "Compose AndroidView invocation returned");
        } catch (Throwable error) {
            TrailerDiagnostics.error(null, "Could not compose layered backdrop", error);
            Log.e("NexTvTrailer", "Could not compose layered backdrop", error);
        }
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
            String id = null;
            String screenClass = "unknown";
            if (state != null) {
                Object screen = state.getClass().getMethod("j").invoke(state);
                if (screen != null) {
                    screenClass = screen.getClass().getName();
                    boolean allowed = "tc.j$e$b".equals(screenClass);
                    if ("tc.j$e$c".equals(screenClass)) {
                        Object group = screen.getClass().getMethod("b").invoke(screen);
                        allowed = Class.forName("fd.g").isInstance(group);
                    }
                    if (allowed) {
                        Object identifier = background.getClass().getMethod("a").invoke(background);
                        TrailerDiagnostics.log(null, "Hero identifier class="
                                + (identifier == null ? "null" : identifier.getClass().getName())
                                + "; key=" + String.valueOf(identifier));
                        id = TrailerSelectionRegistry.find(identifier);
                        if (id == null) {
                            TrailerDiagnostics.log(null, "Hero registry miss; trying selected-content state lookup");
                            id = videoId(state);
                        }
                    }
                }
            }
            TrailerDiagnostics.log(null, "Hero backdrop; screen=" + screenClass
                    + "; trailer=" + (id == null ? "none" : id)
                    + "; backdrop=" + (imageUrl == null ? "null" : "present"));
            // Coil remains responsible for the original backdrop. This native
            // layer is transparent until the first video frame and therefore
            // cannot cover the original clearlogo, synopsis or metadata.
            renderAndroidView(null, id, modifier, composer);
        } catch (Throwable error) {
            TrailerDiagnostics.error(null, "Could not resolve main-screen hero trailer", error);
            Log.e("NexTvTrailer", "Could not resolve main-screen hero trailer", error);
        }
    }

    private static void renderAndroidView(String imageUrl, String id,
                                          Object modifier, Object composer) throws Exception {
        Class<?> fn1 = Class.forName("kotlin.jvm.functions.Function1");
        Class<?> modifierClass = Class.forName("androidx.compose.ui.e");
        Class<?> composerClass = Class.forName("h0.l");
        Class<?> androidView = Class.forName("u1.e");
        Method render = androidView.getMethod("a", fn1, modifierClass, fn1,
                composerClass, int.class, int.class);
        FunctionPair pair = functions(imageUrl, id);
        render.invoke(null, pair.factory, modifier, pair.updater,
                composer, Integer.valueOf(0x1b6), Integer.valueOf(0));
    }

    private static FunctionPair functions(String imageUrl, String id) {
        String key = String.valueOf(imageUrl) + "|" + String.valueOf(id);
        synchronized (FUNCTION_CACHE) {
            FunctionPair pair = FUNCTION_CACHE.get(key);
            if (pair == null) {
                pair = new FunctionPair(factory(imageUrl, id), updater(imageUrl, id));
                FUNCTION_CACHE.put(key, pair);
            }
            return pair;
        }
    }

    private static Object factory(final String imageUrl, final String id) {
        return function(new Call() {
            @Override public Object run(Object[] args) {
                try {
                    TrailerDiagnostics.log(null, "AndroidView factory invoked");
                    TrailerBannerView view = new TrailerBannerView((Context) args[0], imageUrl, id);
                    return view;
                } catch (Throwable error) {
                    TrailerDiagnostics.error(null, "Backdrop factory failed; keeping scaffold alive", error);
                    Log.e("NexTvTrailer", "Backdrop factory failed; keeping scaffold alive", error);
                    return new android.widget.FrameLayout((Context) args[0]);
                }
            }
        });
    }

    private static Object updater(final String imageUrl, final String id) {
        return function(new Call() {
            @Override public Object run(Object[] args) {
                if (args[0] instanceof TrailerBannerView) {
                    TrailerBannerView view = (TrailerBannerView) args[0];
                    try {
                        view.setBackdrop(imageUrl);
                        view.setVideoId(id);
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
