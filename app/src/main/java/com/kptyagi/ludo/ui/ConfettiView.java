package com.kptyagi.ludo.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Lightweight celebratory confetti overlay canvas.
 */
public class ConfettiView extends View {

    private static final int[] COLORS = {
            0xFFD62828, 0xFF16803C, 0xFFE5A50A, 0xFF1E5CC7, 0xFFFDE68A, 0xFFF472B6, 0xFFFFFFFF
    };

    private static final class Particle {
        float x, y, vx, vy, size, rotation, vr;
        int color, life, maxLife;
        boolean rect;
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Particle> particles = new ArrayList<>();
    private final Random rng = new Random();

    public ConfettiView(Context context) {
        super(context);
    }

    public ConfettiView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public ConfettiView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void launch() {
        int w = Math.max(getWidth(), 800);
        int h = Math.max(getHeight(), 1200);
        particles.clear();
        spawnBurst(w * 0.25f, h * 0.28f, 45);
        spawnBurst(w * 0.75f, h * 0.28f, 45);
        spawnBurst(w * 0.50f, h * 0.16f, 50);
        invalidate();
    }

    public void clear() {
        particles.clear();
        invalidate();
    }

    private void spawnBurst(float ox, float oy, int count) {
        for (int i = 0; i < count; i++) {
            double angle = rng.nextDouble() * Math.PI * 2.0;
            float speed = 4f + rng.nextFloat() * 11f;
            Particle p = new Particle();
            p.x = ox;
            p.y = oy;
            p.vx = (float) Math.cos(angle) * speed;
            p.vy = (float) Math.sin(angle) * speed - 7f;
            p.size = 10f + rng.nextFloat() * 12f;
            p.color = COLORS[rng.nextInt(COLORS.length)];
            p.rotation = rng.nextFloat() * 360f;
            p.vr = (rng.nextFloat() - 0.5f) * 14f;
            p.life = 0;
            p.maxLife = 120 + rng.nextInt(80);
            p.rect = rng.nextFloat() > 0.3f;
            particles.add(p);
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (particles.isEmpty()) return;

        for (int i = particles.size() - 1; i >= 0; i--) {
            Particle p = particles.get(i);
            p.life += 1;
            if (p.life >= p.maxLife) {
                particles.remove(i);
                continue;
            }
            p.x += p.vx;
            p.y += p.vy;
            p.vy += 0.28f;
            p.vx *= 0.992f;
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
                canvas.drawRect(-p.size * 0.6f, -p.size * 0.32f, p.size * 0.6f, p.size * 0.32f, paint);
            } else {
                canvas.drawCircle(0f, 0f, p.size * 0.4f, paint);
            }
            canvas.restore();
        }

        if (!particles.isEmpty()) {
            postInvalidateOnAnimation();
        }
    }
}
