package app.nextv.trailer;

import android.content.Context;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** Runtime bridge for Compose AndroidView. */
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
                try { return Class.forName("kotlin.Unit").getField("INSTANCE").get(null); }
                catch (Exception e) { return null; }
            }
        });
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
