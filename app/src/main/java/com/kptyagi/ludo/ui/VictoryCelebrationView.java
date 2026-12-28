package com.kptyagi.ludo.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Celebration overlay for the victory card: twinkling gold sparkles plus party-popper bursts
 * that shoot up from the bottom edge and fall back down. Animates only while attached.
 */
public class VictoryCelebrationView extends View {

    private static final int[] POP_COLORS = {
            0xFFF5D27A, 0xFFD4AF37, 0xFFFFFFFF, 0xFF34D399, 0xFF16803C, 0xFFFDE68A, 0xFFE5A50A
    };
    private static final int SPARKLE_COUNT = 14;
    private static final int PIECES_PER_POP = 40;

    private static final class Sparkle {
        float x, y, size, phase, speed;
    }

    private static final class Piece {
        float x, y, vx, vy, size, rotation, vr;
        int color, life, maxLife;
        boolean rect;
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path starPath = new Path();
    private final List<Sparkle> sparkles = new ArrayList<>();
    private final List<Piece> pieces = new ArrayList<>();
    private final Random rng = new Random();
    private final float density;
    private long nextPopMs = 0L;

    public VictoryCelebrationView(Context context) {
        this(context, null);
    }

    public VictoryCelebrationView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        setClickable(false);
        setFocusable(false);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        sparkles.clear();
        for (int i = 0; i < SPARKLE_COUNT; i++) {
            Sparkle s = new Sparkle();
            s.x = rng.nextFloat() * w;
            s.y = rng.nextFloat() * h;
            s.size = (4f + rng.nextFloat() * 6f) * density;
            s.phase = rng.nextFloat() * (float) (Math.PI * 2);
            s.speed = 0.05f + rng.nextFloat() * 0.07f;
            sparkles.add(s);
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;

        long now = SystemClock.uptimeMillis();
        if (now >= nextPopMs) {
            // Poppers fire from the bottom edge; sometimes from a corner for a fuller look.
            float ox = rng.nextFloat() * w;
            pop(ox, h * 0.98f);
            if (rng.nextBoolean()) pop(rng.nextBoolean() ? w * 0.05f : w * 0.95f, h * 0.9f);
            nextPopMs = now + 900L + rng.nextInt(700);
        }

        // Twinkling sparkles: each star pulses in and out of view.
        for (Sparkle s : sparkles) {
            s.phase += s.speed;
            float k = (float) (Math.sin(s.phase) + 1.0) / 2f;
            float r = s.size * (0.25f + 0.75f * k);
            paint.setColor(0xFFFFF7D6);
            paint.setAlpha((int) (80 + 175 * k));
            drawStar(canvas, s.x, s.y, r);
        }

        // Popper confetti.
        for (int i = pieces.size() - 1; i >= 0; i--) {
            Piece p = pieces.get(i);
            p.life += 1;
            if (p.life >= p.maxLife) {
                pieces.remove(i);
                continue;
            }
            p.x += p.vx;
            p.y += p.vy;
            p.vy += 0.3f * density;
            p.vx *= 0.99f;
            p.rotation += p.vr;

            float fade = p.life > p.maxLife * 0.7f
                    ? 1f - (p.life - p.maxLife * 0.7f) / (p.maxLife * 0.3f)
                    : 1f;
            paint.setColor(p.color);
            paint.setAlpha(Math.max(0, Math.min(255, (int) (fade * 255))));
            canvas.save();
            canvas.translate(p.x, p.y);
            canvas.rotate(p.rotation);
            if (p.rect) {
                canvas.drawRect(-p.size * 0.6f, -p.size * 0.3f, p.size * 0.6f, p.size * 0.3f, paint);
            } else {
                canvas.drawCircle(0f, 0f, p.size * 0.35f, paint);
            }
            canvas.restore();
        }

        if (isAttachedToWindow()) postInvalidateOnAnimation();
    }

    private void pop(float ox, float oy) {
        for (int i = 0; i < PIECES_PER_POP; i++) {
            double angle = -Math.PI / 2 + (rng.nextDouble() - 0.5) * 1.6; // mostly upward cone
            float speed = (6f + rng.nextFloat() * 8f) * density;
            Piece p = new Piece();
            p.x = ox;
            p.y = oy;
            p.vx = (float) Math.cos(angle) * speed;
            p.vy = (float) Math.sin(angle) * speed;
            p.size = (6f + rng.nextFloat() * 6f) * density;
            p.color = POP_COLORS[rng.nextInt(POP_COLORS.length)];
            p.rotation = rng.nextFloat() * 360f;
            p.vr = (rng.nextFloat() - 0.5f) * 16f;
            p.life = 0;
            p.maxLife = 110 + rng.nextInt(70);
            p.rect = rng.nextFloat() > 0.35f;
            pieces.add(p);
        }
    }

    /** Four-point sparkle: a star with eight alternating points. */
    private void drawStar(Canvas c, float cx, float cy, float r) {
        float inner = r * 0.22f;
        starPath.reset();
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * i / 4.0 - Math.PI / 2.0;
            float rad = (i % 2 == 0) ? r : inner;
            float x = cx + (float) Math.cos(a) * rad;
            float y = cy + (float) Math.sin(a) * rad;
            if (i == 0) starPath.moveTo(x, y);
            else starPath.lineTo(x, y);
        }
        starPath.close();
        c.drawPath(starPath, paint);
    }
}
