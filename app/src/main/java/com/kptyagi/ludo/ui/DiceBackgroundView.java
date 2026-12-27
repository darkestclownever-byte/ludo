package com.kptyagi.ludo.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Custom background view rendering a royal blue gradient with 30% transparent 3D dice
 * scattered vertically along the left and right margins, matching the reference design.
 */
public class DiceBackgroundView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private static final class FloatingDice {
        final float relX; // 0..1
        final float relY; // 0..1
        final float sizeDp;
        final float rotation; // degrees
        final int face; // 1..6

        FloatingDice(float relX, float relY, float sizeDp, float rotation, int face) {
            this.relX = relX;
            this.relY = relY;
            this.sizeDp = sizeDp;
            this.rotation = rotation;
            this.face = face;
        }
    }

    private final FloatingDice[] diceList = new FloatingDice[]{
            // Left side scattered dice
            new FloatingDice(0.04f, 0.08f, 40f, -14f, 3),
            new FloatingDice(0.03f, 0.22f, 44f, 16f, 5),
            new FloatingDice(0.05f, 0.37f, 38f, -10f, 1),
            new FloatingDice(0.03f, 0.52f, 46f, 18f, 6),
            new FloatingDice(0.04f, 0.67f, 40f, -15f, 4),
            new FloatingDice(0.03f, 0.82f, 42f, 12f, 2),

            // Right side scattered dice
            new FloatingDice(0.96f, 0.12f, 42f, 12f, 4),
            new FloatingDice(0.95f, 0.27f, 46f, -16f, 2),
            new FloatingDice(0.97f, 0.42f, 38f, 14f, 5),
            new FloatingDice(0.95f, 0.57f, 44f, -10f, 3),
            new FloatingDice(0.96f, 0.72f, 40f, 15f, 6),
            new FloatingDice(0.95f, 0.87f, 38f, -12f, 1),
    };

    public DiceBackgroundView(Context context) {
        super(context);
    }

    public DiceBackgroundView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public DiceBackgroundView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float density = getResources().getDisplayMetrics().density;

        // 1. Royal blue base gradient
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(
                0, 0, 0, h,
                new int[]{0xFF031B50, 0xFF08358E, 0xFF010D2D},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        // 2. Top center lighting glow behind crown
        paint.setShader(new RadialGradient(
                w * 0.5f, h * 0.06f, w * 0.45f,
                new int[]{0x401E78FF, 0x1A0A3AA0, 0x00000000},
                new float[]{0f, 0.6f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h * 0.3f, paint);
        paint.setShader(null);

        // 3. Draw scattered 3D dice with 30% transparency (alpha = 77 / 255)
        int alpha30 = 77; // 30% of 255

        for (FloatingDice dice : diceList) {
            canvas.save();

            float cx = w * dice.relX;
            float cy = h * dice.relY;
            float size = dice.sizeDp * density;
            float half = size * 0.5f;

            canvas.translate(cx, cy);
            canvas.rotate(dice.rotation);

            // Dice outer container shape
            rect.set(-half, -half, half, half);
            float corner = size * 0.22f;

            // 3D Shadow fill
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(
                    -half, -half, half, half,
                    new int[]{(alpha30 << 24) | 0x002A75E6, (alpha30 << 24) | 0x000A2D7A},
                    null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, corner, corner, paint);
            paint.setShader(null);

            // 3D Glassy stroke
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1.5f, size * 0.06f));
            paint.setColor((alpha30 << 24) | 0x0066B2FF);
            canvas.drawRoundRect(rect, corner, corner, paint);

            // Dice dots with 30% opacity
            paint.setStyle(Paint.Style.FILL);
            paint.setColor((alpha30 << 24) | 0x00E0F2FF);

            float dotR = size * 0.085f;
            float off = size * 0.24f;

            switch (dice.face) {
                case 1:
                    canvas.drawCircle(0, 0, dotR, paint);
                    break;
                case 2:
                    canvas.drawCircle(-off, -off, dotR, paint);
                    canvas.drawCircle(off, off, dotR, paint);
                    break;
                case 3:
                    canvas.drawCircle(-off, -off, dotR, paint);
                    canvas.drawCircle(0, 0, dotR, paint);
                    canvas.drawCircle(off, off, dotR, paint);
                    break;
                case 4:
                    canvas.drawCircle(-off, -off, dotR, paint);
                    canvas.drawCircle(off, -off, dotR, paint);
                    canvas.drawCircle(-off, off, dotR, paint);
                    canvas.drawCircle(off, off, dotR, paint);
                    break;
                case 5:
                    canvas.drawCircle(-off, -off, dotR, paint);
                    canvas.drawCircle(off, -off, dotR, paint);
                    canvas.drawCircle(0, 0, dotR, paint);
                    canvas.drawCircle(-off, off, dotR, paint);
                    canvas.drawCircle(off, off, dotR, paint);
                    break;
                case 6:
                    canvas.drawCircle(-off, -off, dotR, paint);
                    canvas.drawCircle(off, -off, dotR, paint);
                    canvas.drawCircle(-off, 0, dotR, paint);
                    canvas.drawCircle(off, 0, dotR, paint);
                    canvas.drawCircle(-off, off, dotR, paint);
                    canvas.drawCircle(off, off, dotR, paint);
                    break;
            }

            canvas.restore();
        }
    }
}
