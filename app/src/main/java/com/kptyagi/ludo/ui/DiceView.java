package com.kptyagi.ludo.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.kptyagi.ludo.game.GameTypes;
import com.kptyagi.ludo.game.GameTypes.PlayerColor;

/**
 * Tactile ivory resin die view with tumbling spin animation and ready pulse ring.
 */
public class DiceView extends View {

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF dieRect = new RectF();

    private int value = 6;
    private boolean rolling = false;
    private boolean ready = false;
    private int accentColor = GameTypes.getPalette(PlayerColor.YELLOW).primary;
    private long rollStartMs = 0L;
    private int shownRollingFace = 6;
    private long lastFaceSwitchMs = 0L;

    public DiceView(Context context) {
        super(context);
        init();
    }

    public DiceView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public DiceView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        strokePaint.setStyle(Paint.Style.STROKE);
    }

    public void setDiceState(int value, boolean rolling, boolean ready, PlayerColor activeColor) {
        this.value = Math.max(1, Math.min(6, value));
        if (rolling && !this.rolling) {
            rollStartMs = SystemClock.uptimeMillis();
            lastFaceSwitchMs = rollStartMs;
            shownRollingFace = this.value;
        }
        this.rolling = rolling;
        this.ready = ready;
        this.accentColor = GameTypes.getPalette(activeColor).primary;
        setEnabled(ready && !rolling);
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        int minSide = Math.min(w, h);
        if (minSide <= 0) return;

        long now = SystemClock.uptimeMillis();
        float cx = w * 0.5f;
        float cy = h * 0.5f;

        float angle = 0f;
        float scale = 1f;
        int face = value;

        if (rolling) {
            float elapsed = (now - rollStartMs);
            angle = (float) Math.sin(elapsed * 0.025) * 18f + (elapsed * 0.45f) % 360f;
            scale = 1.0f + 0.11f * (float) Math.abs(Math.sin(elapsed * 0.015));
            if (now - lastFaceSwitchMs > 75L) {
                shownRollingFace = ((shownRollingFace + 2) % 6) + 1;
                lastFaceSwitchMs = now;
            }
            face = shownRollingFace;
        } else if (ready) {
            float pulse = (float) (0.5 + 0.5 * Math.sin(now * 0.0055));
            int glowAlpha = Math.round(90 + pulse * 120);
            strokePaint.setColor((accentColor & 0x00FFFFFF) | (glowAlpha << 24));
            strokePaint.setStrokeWidth(minSide * 0.06f);
            float rad = minSide * (0.43f + pulse * 0.035f);
            canvas.drawRoundRect(cx - rad, cy - rad, cx + rad, cy + rad, minSide * 0.24f, minSide * 0.24f, strokePaint);
        }

        float size = minSide * 0.72f;
        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(scale, scale);
        canvas.rotate(angle);

        // Soft shadow
        fillPaint.setShader(null);
        fillPaint.setColor(0x45000000);
        dieRect.set(-size * 0.5f, -size * 0.45f, size * 0.5f, size * 0.55f);
        canvas.drawRoundRect(dieRect, size * 0.22f, size * 0.22f, fillPaint);

        // Ivory resin body
        dieRect.set(-size * 0.5f, -size * 0.5f, size * 0.5f, size * 0.5f);
        fillPaint.setShader(new LinearGradient(
                -size * 0.5f, -size * 0.5f, size * 0.5f, size * 0.5f,
                new int[]{0xFFFFFDF8, 0xFFF5EBD4, 0xFFE4D3B0},
                new float[]{0f, 0.6f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawRoundRect(dieRect, size * 0.22f, size * 0.22f, fillPaint);
        fillPaint.setShader(null);

        strokePaint.setColor(ready ? accentColor : 0xFFC9B28A);
        strokePaint.setStrokeWidth(Math.max(2f, size * (ready ? 0.06f : 0.04f)));
        canvas.drawRoundRect(dieRect, size * 0.22f, size * 0.22f, strokePaint);

        drawPips(canvas, face, size);
        canvas.restore();

        if (rolling || ready) {
            postInvalidateOnAnimation();
        }
    }

    private void drawPips(Canvas canvas, int face, float size) {
        float off = size * 0.25f;
        float r = (face == 1) ? size * 0.125f : size * 0.095f;
        int[][] coords;
        switch (face) {
            case 1: coords = new int[][]{{0, 0}}; break;
            case 2: coords = new int[][]{{-1, -1}, {1, 1}}; break;
            case 3: coords = new int[][]{{-1, -1}, {0, 0}, {1, 1}}; break;
            case 4: coords = new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}; break;
            case 5: coords = new int[][]{{-1, -1}, {1, -1}, {0, 0}, {-1, 1}, {1, 1}}; break;
            default: coords = new int[][]{{-1, -1}, {1, -1}, {-1, 0}, {1, 0}, {-1, 1}, {1, 1}}; break;
        }
        for (int[] c : coords) {
            float px = c[0] * off;
            float py = c[1] * off;
            int hi = (face == 1) ? 0xFFF05454 : (face == 6 ? 0xFFEAB308 : 0xFF4A3525);
            int lo = (face == 1) ? 0xFF9B1C1C : (face == 6 ? 0xFF8A5600 : 0xFF1C120A);
            fillPaint.setShader(new RadialGradient(
                    px - r * 0.3f, py - r * 0.3f, r * 1.4f,
                    hi, lo, Shader.TileMode.CLAMP));
            canvas.drawCircle(px, py, r, fillPaint);
        }
        fillPaint.setShader(null);
    }
}
