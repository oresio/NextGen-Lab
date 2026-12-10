package app.nextv.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.view.View;

/** Independent visual-only glass surface for the Lumen hero information zone. */
public final class LumenGlassPanel extends View {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF bounds = new RectF();
    private final float radius;

    public LumenGlassPanel(Context context) {
        super(context);
        radius = dp(context, 18f);
        setFocusable(false);
        setClickable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setLayerType(View.LAYER_TYPE_HARDWARE, null);
        setWillNotDraw(false);
    }

    private static float dp(Context c, float value) {
        return value * c.getResources().getDisplayMetrics().density;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        if (w <= 0f || h <= 0f) return;
        float panelW = w * 0.56f;
        bounds.set(dp(getContext(), 5f), dp(getContext(), 5f),
                panelW - dp(getContext(), 2f), h - dp(getContext(), 5f));
        path.reset();
        path.addRoundRect(bounds,
                new float[] {radius, radius, radius * .65f, radius * .65f,
                        radius * .65f, radius * .65f, radius, radius},
                Path.Direction.CW);
        canvas.save();
        canvas.clipPath(path);
        fill.setStyle(Paint.Style.FILL);
        fill.setShader(new LinearGradient(0f, 0f, panelW, 0f,
                new int[] {
                        Color.argb(0xD9, 0x0B, 0x11, 0x1E),
                        Color.argb(0xC8, 0x0B, 0x18, 0x28),
                        Color.argb(0x88, 0x0B, 0x24, 0x34),
                        Color.argb(0x00, 0x0B, 0x24, 0x34)
                }, new float[] {0f, .62f, .86f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(bounds, radius, radius, fill);
        fill.setShader(null);
        canvas.restore();

        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(dp(getContext(), 1.15f));
        edge.setShader(new LinearGradient(0f, 0f, panelW, 0f,
                new int[] {
                        Color.argb(0x24, 0x00, 0xD4, 0xFF),
                        Color.argb(0x50, 0x00, 0xD4, 0xFF),
                        Color.argb(0x18, 0x00, 0xD4, 0xFF),
                        Color.TRANSPARENT
                }, new float[] {0f, .58f, .88f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(bounds, radius, radius, edge);
        edge.setShader(null);
    }
}
