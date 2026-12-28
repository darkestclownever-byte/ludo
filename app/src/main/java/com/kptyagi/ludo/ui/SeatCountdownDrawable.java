package com.kptyagi.ludo.ui;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * Countdown ring for a seat card. The rounded border is drawn as a path whose visible length
 * equals {@code fraction} of the full perimeter, so it visibly drains around the card as the
 * turn clock runs down. fraction 0 draws nothing.
 */
public final class SeatCountdownDrawable extends Drawable {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path segment = new Path();
    private final float strokePx;
    private final float radiusPx;
    private final int color;
    private final int warnColor;
    private float fraction = 0f;

    public SeatCountdownDrawable(float strokePx, float radiusPx, int color, int warnColor) {
        this.strokePx = strokePx;
        this.radiusPx = radiusPx;
        this.color = color;
        this.warnColor = warnColor;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(strokePx);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    /** 1 = full border, 0 = gone. Turns red in the last quarter of the clock. */
    public void setFraction(float value) {
        float f = Math.max(0f, Math.min(1f, value));
        if (f == fraction) return;
        fraction = f;
        invalidateSelf();
    }

    public float getFraction() {
        return fraction;
    }

    @Override
    protected void onBoundsChange(android.graphics.Rect bounds) {
        super.onBoundsChange(bounds);
        path.reset();
        float inset = strokePx / 2f;
        RectF r = new RectF(bounds.left + inset, bounds.top + inset,
                bounds.right - inset, bounds.bottom - inset);
        path.addRoundRect(r, radiusPx, radiusPx, Path.Direction.CW);
    }

    @Override
    public void draw(Canvas canvas) {
        if (fraction <= 0f || path.isEmpty()) return;
        PathMeasure pm = new PathMeasure(path, true);
        float length = pm.getLength();
        segment.reset();
        pm.getSegment(0f, length * fraction, segment, true);
        paint.setColor(fraction < 0.25f ? warnColor : color);
        canvas.drawPath(segment, paint);
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
