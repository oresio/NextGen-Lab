package app.nextv.trailer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.View;
import android.widget.FrameLayout;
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
                    root.addView(new BannerArt(context), new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT, dp(context, 132)));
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

    private static final class BannerArt extends View {
        private final Paint p = new Paint(3);
        private final Path triangle = new Path();
        BannerArt(Context context) { super(context); setLayerType(View.LAYER_TYPE_SOFTWARE, null); }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float w = getWidth(), h = getHeight();
            c.drawColor(Color.BLACK);
            float logoY = h * 0.43f;
            float triX = w * 0.235f, triW = h * 0.72f, triH = h * 0.66f;
            triangle.reset();
            triangle.moveTo(triX, logoY - triH / 2f);
            triangle.lineTo(triX + triW, logoY);
            triangle.lineTo(triX, logoY + triH / 2f);
            triangle.close();
            p.setColor(Color.rgb(104, 35, 245)); p.setStyle(Paint.Style.FILL);
            c.drawPath(triangle, p);
            p.setColor(Color.rgb(65, 34, 128)); p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(2f, h * 0.035f)); c.drawPath(triangle, p);
            p.setStyle(Paint.Style.FILL);
            float textSize = h * 0.47f;
            p.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
            p.setTextSize(textSize);
            String nex = "Nex", tv = "Tv";
            float nexWidth = p.measureText(nex);
            float tvWidth = p.measureText(tv);
            float gap = h * 0.025f;
            float total = nexWidth + gap + tvWidth;
            float x = (w - total) / 2f + h * 0.16f;
            p.setColor(Color.WHITE);
            c.drawText(nex, x, logoY + textSize * 0.34f, p);
            x += nexWidth + gap;
            p.setColor(Color.rgb(111, 34, 245));
            c.drawText(tv, x, logoY + textSize * 0.34f, p);
            p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            p.setTextSize(h * 0.19f);
            String amazon = "amazon", fire = "fire tv";
            float aw = p.measureText(amazon), fw = p.measureText(fire);
            float labelGap = h * 0.025f;
            float labelX = (w - aw - labelGap - fw) / 2f;
            p.setColor(Color.rgb(28, 31, 39));
            c.drawText(amazon, labelX, h * 0.88f, p);
            p.setColor(Color.rgb(255, 104, 24));
            c.drawText(fire, labelX + aw + labelGap, h * 0.88f, p);
            p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            p.setTextSize(h * 0.105f);
            p.setColor(Color.WHITE);
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText(RELEASE, w / 2f, h * 0.66f, p);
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
