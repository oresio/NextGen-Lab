package app.nextv.trailer;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.util.Log;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** Fixed left-column NexTv / Fire TV Settings artwork. */
public final class SettingsBannerCompose {
    private static final String TAG = "NexTvSettingsBanner";
    private static final String RELEASE = "3.5.0-rev9-tv-boxes";
    private SettingsBannerCompose() {}

    /** Called from the shared BasicSettingsPage left-pane content slot on every settings route. */
    public static void render(Object composer) {
        if (composer == null) return;
        try {
            Class<?> fn1 = Class.forName("kotlin.jvm.functions.Function1");
            Class<?> modifierClass = Class.forName("androidx.compose.ui.e");
            Class<?> composerClass = Class.forName("h0.l");
            Class<?> layoutClass = Class.forName("androidx.compose.foundation.layout.f");
            Class<?> androidView = Class.forName("u1.e");

            Object modifier = modifierClass.getField("f29001a").get(null);
            Method fillMaxSize = layoutClass.getMethod("f", modifierClass,
                    float.class, int.class, Object.class);
            modifier = fillMaxSize.invoke(null, modifier, Float.valueOf(0f),
                    Integer.valueOf(1), null);

            Object factory = function(new Call() {
                @Override public Object run(Object[] args) {
                    Context context = (Context) args[0];
                    FrameLayout root = new FrameLayout(context);
                    root.setBackgroundColor(Color.BLACK);
                    root.setFocusable(false);
                    root.setClickable(false);
                    root.setLayoutParams(new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT));

                    ImageView artwork = new ImageView(context);
                    artwork.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    int imageId = context.getResources().getIdentifier(
                            "settings_banner", "drawable", context.getPackageName());
                    if (imageId != 0) artwork.setImageResource(imageId);
                    root.addView(artwork, new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT));

                    TextView release = new TextView(context);
                    release.setText(RELEASE);
                    release.setTextColor(Color.WHITE);
                    release.setTextSize(13f);
                    release.setTypeface(android.graphics.Typeface.create(
                            "sans-serif-medium", android.graphics.Typeface.BOLD));
                    release.setGravity(Gravity.CENTER);
                    release.setShadowLayer(4f, 1f, 1f, Color.BLACK);
                    root.addView(release, new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
                    return root;
                }
            });
            Object updater = function(new Call() {
                @Override public Object run(Object[] args) { return unit(); }
            });
            Method render = androidView.getMethod("a", fn1, modifierClass, fn1,
                    composerClass, int.class, int.class);
            render.invoke(null, factory, modifier, updater, composer,
                    Integer.valueOf(0x1b6), Integer.valueOf(0));
        } catch (Throwable error) {
            Log.e(TAG, "Could not render fixed Settings left banner", error);
        }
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
