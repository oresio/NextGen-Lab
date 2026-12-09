package app.nextv.trailer;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.util.Log;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** Persistent NexTv / Fire TV Settings banner, hosted in the shared settings header slot. */
public final class SettingsBannerCompose {
    private static final String TAG = "NexTvSettingsBanner";
    private static final String RELEASE = "3.5.0-rev9-tv-boxes";
    private SettingsBannerCompose() {}

    public static void render(Object composer) {
        if (composer == null) return;
        try {
            Class<?> fn1 = Class.forName("kotlin.jvm.functions.Function1");
            Class<?> modifierClass = Class.forName("androidx.compose.ui.e");
            Class<?> composerClass = Class.forName("h0.l");
            Class<?> androidView = Class.forName("u1.e");
            Object factory = function(new Call() {
                @Override public Object run(Object[] args) {
                    Context context = (Context) args[0];
                    FrameLayout root = new FrameLayout(context);
                    root.setBackgroundColor(Color.BLACK);
                    root.setFocusable(false);
                    root.setClickable(false);
                    ImageView artwork = new ImageView(context);
                    artwork.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    int imageId = context.getResources().getIdentifier(
                            "settings_banner", "drawable", context.getPackageName());
                    if (imageId != 0) artwork.setImageResource(imageId);
                    root.addView(artwork, new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT, dp(context, 132)));
                    TextView release = new TextView(context);
                    release.setText(RELEASE);
                    release.setTextColor(Color.WHITE);
                    release.setTextSize(13f);
                    release.setTypeface(android.graphics.Typeface.create(
                            "sans-serif-medium", android.graphics.Typeface.BOLD));
                    release.setGravity(Gravity.CENTER);
                    release.setShadowLayer(4f, 1f, 1f, Color.BLACK);
                    FrameLayout.LayoutParams releaseParams = new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT, dp(context, 132),
                            Gravity.CENTER);
                    root.addView(release, releaseParams);
                    return root;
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
        } catch (Throwable error) {
            Log.e(TAG, "Could not render persistent Settings banner", error);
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
                            if ("toString".equals(method.getName())) return "NexTvSettingsBanner";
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
