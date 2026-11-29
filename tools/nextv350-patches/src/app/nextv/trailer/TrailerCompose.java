package app.nextv.trailer;

import android.content.Context;
import android.util.Log;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** Runtime bridge for Compose AndroidView and the VOD details LazyColumn. */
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
            return value instanceof String ? (String)value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Function3 used by LazyColumn; invoked only when the trailer row is composed. */
    public static Object lazyItem(final Object state) {
        try {
            final Class<?> fn3 = Class.forName("kotlin.jvm.functions.Function3");
            return Proxy.newProxyInstance(fn3.getClassLoader(), new Class<?>[]{fn3},
                    new InvocationHandler() {
                        @Override public Object invoke(Object proxy, Method method, Object[] args) {
                            if (method.getDeclaringClass() == Object.class) {
                                if ("hashCode".equals(method.getName())) return Integer.valueOf(System.identityHashCode(proxy));
                                if ("equals".equals(method.getName())) return Boolean.valueOf(proxy == args[0]);
                                if ("toString".equals(method.getName())) return "NexTvTrailerLazyItem";
                            }
                            if (!"invoke".equals(method.getName())) return unit();
                            try {
                                String id = videoId(state);
                                Class<?> modifierClass = Class.forName("androidx.compose.ui.e");
                                Object modifier = modifierClass.getField("a").get(null);
                                Class<?> fn1 = Class.forName("kotlin.jvm.functions.Function1");
                                Class<?> composer = Class.forName("h0.l");
                                Class<?> androidView = Class.forName("u1.e");
                                Method render = androidView.getMethod("a", fn1, modifierClass, fn1,
                                        composer, int.class, int.class);
                                render.invoke(null, factory(id), modifier, updater(id), args[1],
                                        Integer.valueOf(0x1b6), Integer.valueOf(0));
                            } catch (Throwable error) {
                                Log.e("NexTvTrailer", "Could not compose trailer row", error);
                            }
                            return unit();
                        }
                    });
        } catch (Exception e) {
            throw new IllegalStateException("Kotlin Function3 unavailable", e);
        }
    }

    public static Object factory(final String id) {
        return function(new Call() {
            @Override public Object run(Object[] args) {
                TrailerBannerView view = new TrailerBannerView((Context)args[0]);
                view.setVideoId(id);
                return view;
            }
        });
    }

    public static Object updater(final String id) {
        return function(new Call() {
            @Override public Object run(Object[] args) {
                if (args[0] instanceof TrailerBannerView) ((TrailerBannerView)args[0]).setVideoId(id);
                return unit();
            }
        });
    }

    private static Object unit() {
        try { return Class.forName("kotlin.Unit").getField("INSTANCE").get(null); }
        catch (Exception e) { return null; }
    }

    private interface Call { Object run(Object[] args) throws Throwable; }

    private static Object function(final Call call) {
        try {
            final Class<?> fn = Class.forName("kotlin.jvm.functions.Function1");
            return Proxy.newProxyInstance(fn.getClassLoader(), new Class<?>[]{fn}, new InvocationHandler() {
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
        } catch (Exception e) {
            throw new IllegalStateException("Kotlin Function1 unavailable", e);
        }
    }
}
