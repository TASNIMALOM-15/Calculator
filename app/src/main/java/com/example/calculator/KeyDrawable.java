package com.example.calculator;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Pill-shaped "glass" key: soft top-to-bottom fill plus a thin border that
 * glows at the top-left and bottom-right corners.
 */
public class KeyDrawable extends Drawable {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float stroke;
    private int color;

    public KeyDrawable(int color, float strokePx) {
        this.color = color;
        this.stroke = strokePx;
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(strokePx);
    }

    public void setFill(int c) {
        color = c;
        rebuild();
        invalidateSelf();
    }

    private static int mix(int c, int with, float t) {
        int a = Color.alpha(c);
        int r = (int) (Color.red(c) + (Color.red(with) - Color.red(c)) * t);
        int g = (int) (Color.green(c) + (Color.green(with) - Color.green(c)) * t);
        int b = (int) (Color.blue(c) + (Color.blue(with) - Color.blue(c)) * t);
        return Color.argb(a, r, g, b);
    }

    private void rebuild() {
        if (getBounds().isEmpty()) return;
        float w = getBounds().width(), h = getBounds().height();
        fill.setShader(new LinearGradient(0, 0, 0, h,
                mix(color, Color.WHITE, .07f), mix(color, Color.BLACK, .06f), Shader.TileMode.CLAMP));
        border.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xB3FFFFFF, 0x1FFFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x1FFFFFFF, 0x80FFFFFF},
                new float[]{0f, .18f, .38f, .62f, .82f, 1f}, Shader.TileMode.CLAMP));
    }

    @Override protected void onBoundsChange(android.graphics.Rect b) { rebuild(); }

    @Override public void draw(Canvas c) {
        rect.set(getBounds());
        float r = Math.min(rect.width(), rect.height()) / 2f;
        c.drawRoundRect(rect, r, r, fill);
        float in = stroke / 2f;
        rect.inset(in, in);
        c.drawRoundRect(rect, r - in, r - in, border);
    }

    @Override public void setAlpha(int a) { fill.setAlpha(a); border.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter f) { fill.setColorFilter(f); border.setColorFilter(f); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
