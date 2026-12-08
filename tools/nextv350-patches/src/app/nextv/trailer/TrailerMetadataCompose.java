package app.nextv.trailer;

import android.content.Context;
import android.graphics.Color;
import android.util.Log;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** Inserts the small TMDB mark immediately before the numeric rating caption. */
public final class TrailerMetadataCompose {
    private static final String TAG = "NexTvTrailer";

    private TrailerMetadataCompose() {}

    public static void maybeRenderRatingLogo(String caption, Object composer) {
        if (!isTmdbRating(caption) || composer == null) return;
        try {
            Class<?> fn1 = Class.forName("kotlin.jvm.functions.Function1");
            Class<?> modifierClass = Class.forName("androidx.compose.ui.e");
            Class<?> composerClass = Class.forName("h0.l");
            Class<?> androidView = Class.forName("u1.e");
            Object factory = function(new Call() {
                @Override public Object run(Object[] args) {
                    Context context = (Context) args[0];
                    ImageView logo = new ImageView(context);
                    logo.setFocusable(false);
                    logo.setClickable(false);
                    logo.setBackgroundColor(Color.TRANSPARENT);
                    logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    int resource = context.getResources().getIdentifier(
                            "nextv_tmdb_logo", "drawable", context.getPackageName());
                    if (resource != 0) logo.setImageResource(resource);
                    int width = dp(context, 18);
                    int height = dp(context, 14);
                    FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(width, height);
                    logo.setLayoutParams(params);
                    logo.setPadding(0, 0, dp(context, 4), 0);
                    logo.setMinimumWidth(width);
                    logo.setMinimumHeight(height);
                    return logo;
                }
            });
            Object updater = function(new Call() {
                @Override public Object run(Object[] args) { return unit(); }
            });
            Object modifier = modifierClass.getField("f29001a").get(null);
            Method render = androidView.getMethod("a", fn1, modifierClass, fn1,
                    composerClass, int.class, int.class);
            render.invoke(null, factory, modifier, updater, composer,
                    Integer.valueOf(0x1b6), Integer.valueOf(0));
            TrailerDiagnostics.log(null, "TMDB mark inserted beside VOD rating at 14dp");
        } catch (Throwable error) {
            TrailerDiagnostics.error(null, "Could not compose TMDB rating mark", error);
            Log.e(TAG, "Could not compose TMDB rating mark", error);
        }
    }

    private static boolean isTmdbRating(String value) {
        if (value == null) return false;
        String normalized = value.trim().replace(',', '.');
        if (!normalized.matches("(?:10(?:\\.0{1,2})?|[0-9](?:\\.[0-9]{1,2})?)")) return false;
        try {
            double displayed = Double.parseDouble(normalized);
            Object model = TrailerSelectionRegistry.findLastVodModel();
            if (model == null) return false;
            Object rating = model.getClass().getMethod("X").invoke(model);
            if (rating == null || !"md.h$b".equals(rating.getClass().getName())) return false;
            Object raw = rating.getClass().getMethod("getValue").invoke(rating);
            if (!(raw instanceof Number)) return false;
            double expected = ((Number) raw).doubleValue();
            return expected >= 0.0d && expected <= 10.0d
                    && Math.abs(displayed - expected) < 0.006d;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private interface Call { Object run(Object[] args) throws Throwable; }

    private static Object function(final Call call) throws Exception {
        final Class<?> fn = Class.forName("kotlin.jvm.functions.Function1");
        return Proxy.newProxyInstance(fn.getClassLoader(), new Class<?>[] { fn },
                new InvocationHandler() {
                    @Override public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
                        if (method.getDeclaringClass() == Object.class) {
                            if ("hashCode".equals(method.getName())) return Integer.valueOf(System.identityHashCode(proxy));
                            if ("equals".equals(method.getName())) return Boolean.valueOf(proxy == args[0]);
                            if ("toString".equals(method.getName())) return "NexTvTmdbLogoComposeLambda";
                        }
                        if ("invoke".equals(method.getName())) return call.run(args);
                        return null;
                    }
                });
    }

    private static Object unit() {
        try { return Class.forName("kotlin.Unit").getField("INSTANCE").get(null); }
        catch (Throwable ignored) { return null; }
    }
}
