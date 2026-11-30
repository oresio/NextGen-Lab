package app.nextv.trailer;

import android.content.Context;
import android.util.Log;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** Compose bridge replacing only the original backdrop image layout node. */
public final class TrailerCompose {
    private TrailerCompose() {}

    public static String videoId(Object state) {
        try {
            if (state == null) return null;
            Object detail = state.getClass().getMethod("P").invoke(state);
            if (detail == null) return null;
            Object trailer = detail.getClass().getMethod("Q").invoke(detail);
            if (trailer == null || !"md.k$c".equals(trailer.getClass().getName())) return null;
            Object value = trailer.getClass().getMethod("getValue").invoke(trailer);
            return value instanceof String ? (String) value : null;
        } catch (Throwable error) {
            return null;
        }
    }

    public static void backdrop(final Object state, Object imageModel, Object modifier, Object composer) {
        TrailerDiagnostics.installFromRuntime();
        TrailerDiagnostics.log(null, "Compose bridge entered");
        final String imageUrl = imageModel instanceof String ? (String) imageModel : null;
        final String id = videoId(state);
        try {
            Class<?> fn1 = Class.forName("kotlin.jvm.functions.Function1");
            Class<?> modifierClass = Class.forName("androidx.compose.ui.e");
            Class<?> composerClass = Class.forName("h0.l");
            Class<?> androidView = Class.forName("u1.e");
            Method render = androidView.getMethod("a", fn1, modifierClass, fn1,
                    composerClass, int.class, int.class);
            TrailerDiagnostics.log(null, "Invoking Compose AndroidView; trailerId=" + (id == null ? "null" : id));
            render.invoke(null, factory(imageUrl, id), modifier, updater(imageUrl, id),
                    composer, Integer.valueOf(0x1b6), Integer.valueOf(0));
            TrailerDiagnostics.log(null, "Compose AndroidView invocation returned");
        } catch (Throwable error) {
            TrailerDiagnostics.error(null, "Could not compose layered backdrop", error);
            Log.e("NexTvTrailer", "Could not compose layered backdrop", error);
        }
    }

    private static Object factory(final String imageUrl, final String id) {
        return function(new Call() {
            @Override public Object run(Object[] args) {
                try {
                    TrailerBannerView view = new TrailerBannerView((Context) args[0], imageUrl, id);
                    return view;
                } catch (Throwable error) {
                    Log.e("NexTvTrailer", "Backdrop factory failed", error);
                    throw error;
                }
            }
        });
    }

    private static Object updater(final String imageUrl, final String id) {
        return function(new Call() {
            @Override public Object run(Object[] args) {
                if (args[0] instanceof TrailerBannerView) {
                    TrailerBannerView view = (TrailerBannerView) args[0];
                    view.setBackdrop(imageUrl);
                    view.setVideoId(id);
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
