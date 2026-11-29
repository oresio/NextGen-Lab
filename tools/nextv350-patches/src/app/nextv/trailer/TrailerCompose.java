package app.nextv.trailer;

import android.content.Context;
import android.view.View;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** Runtime bridge for Compose AndroidView; avoids compile-time dependency on app's obfuscated Compose wrappers. */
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

    public static Object factory(String id) {
        return function((context, args) -> {
            TrailerBannerView view = new TrailerBannerView((Context)args[0]);
            view.setVideoId(id);
            return view;
        });
    }

    public static Object updater(String id) {
        return function((context, args) -> {
            if (args[0] instanceof TrailerBannerView) ((TrailerBannerView)args[0]).setVideoId(id);
            try { return Class.forName("kotlin.Unit").getField("INSTANCE").get(null); }
            catch (Exception e) { return null; }
        });
    }

    private interface Call { Object run(Object proxy, Object[] args) throws Throwable; }

    private static Object function(Call call) {
        try {
            Class<?> fn = Class.forName("kotlin.jvm.functions.Function1");
            return Proxy.newProxyInstance(fn.getClassLoader(), new Class<?>[]{fn}, (proxy, method, args) -> {
                if (method.getDeclaringClass()==Object.class) {
                    if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                    if ("equals".equals(method.getName())) return proxy==args[0];
                    if ("toString".equals(method.getName())) return "NexTvTrailerComposeLambda";
                }
                if ("invoke".equals(method.getName())) return call.run(proxy, args);
                return null;
            });
        } catch (Exception e) {
            throw new IllegalStateException("Kotlin Function1 unavailable", e);
        }
    }
}
