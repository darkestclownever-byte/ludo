package com.kptyagi.ludo.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.kptyagi.ludo.game.GameTypes;
import com.kptyagi.ludo.game.GameTypes.ColorPalette;
import com.kptyagi.ludo.game.GameTypes.GamePhase;
import com.kptyagi.ludo.game.GameTypes.GameState;
import com.kptyagi.ludo.game.GameTypes.PlayerColor;
import com.kptyagi.ludo.game.GameTypes.PlayerState;
import com.kptyagi.ludo.game.GameTypes.TokenState;
import com.kptyagi.ludo.game.LudoBoard;
import com.kptyagi.ludo.game.LudoBoard.ClusterLayout;
import com.kptyagi.ludo.game.LudoBoard.GridCoord;
import com.kptyagi.ludo.game.LudoBoard.Point;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Custom Canvas view drawing the classic 15x15 Royal Wood Ludo board,
 * glossy 3D crown pawns, pulsing legal move rings, blockade walls, and capture bursts.
 */
public class LudoBoardView extends View {

    public interface OnTokenClickListener {
        void onTokenClicked(String tokenId);
    }

    private static final class BurstEffect {
        final float x;
        final float y;
        final int color;
        final long startMs;

        BurstEffect(float x, float y, int color, long startMs) {
            this.x = x;
            this.y = y;
            this.color = color;
            this.startMs = startMs;
        }
    }

    private static final class RenderedToken {
        final TokenState token;
        final float boardX;
        final float boardY;
        final float scale;
        final boolean isLegal;
        final boolean isHopping;
        final boolean isBlockade;
        final int zOrder;

        RenderedToken(TokenState token, float boardX, float boardY, float scale,
                      boolean isLegal, boolean isHopping, boolean isBlockade, int zOrder) {
            this.token = token;
            this.boardX = boardX;
            this.boardY = boardY;
            this.scale = scale;
            this.isLegal = isLegal;
            this.isHopping = isHopping;
            this.isBlockade = isBlockade;
            this.zOrder = zOrder;
        }
    }

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tempRect = new RectF();
    private final Path tempPath = new Path();

    private final Map<Integer, PlayerColor> startColorMap = new HashMap<>();
    private final Map<Integer, PlayerColor> gateColorMap = new HashMap<>();
    private final Set<Integer> starSet = new HashSet<>();

    private final Map<String, Integer> animatedSteps = new HashMap<>();
    private final List<BurstEffect> bursts = new ArrayList<>();
    private final List<RenderedToken> hitTargets = new ArrayList<>();

    private final Map<PlayerColor, LinearGradient> yardGradients = new EnumMap<>(PlayerColor.class);
    private float cachedBoardSize = -1f;
    private float cachedBoardLeft = 0f;
    private float cachedBoardTop = 0f;

    @Nullable
    private GameState gameState;
    private boolean canSelectToken = false;
    @Nullable
    private String hoppingTokenId = null;
    private float hopLiftFraction = 0f;
    @Nullable
    private OnTokenClickListener listener;

    private float boardLeft = 0f;
    private float boardTop = 0f;
    private float boardSize = 0f;
    private float cellSize = 0f;

    public LudoBoardView(Context context) {
        super(context);
        init();
    }

    public LudoBoardView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public LudoBoardView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        strokePaint.setStyle(Paint.Style.STROKE);
        dashPaint.setStyle(Paint.Style.STROKE);
        dashPaint.setPathEffect(new DashPathEffect(new float[]{12f, 8f}, 0f));

        for (PlayerColor c : PlayerColor.ORDER) {
            startColorMap.put(LudoBoard.START_TRACK_INDEX.get(c), c);
            gateColorMap.put(LudoBoard.GATE_TRACK_INDEX.get(c), c);
        }
        for (int idx : LudoBoard.STAR_TRACK_INDICES) {
            starSet.add(idx);
        }
    }

    public void setOnTokenClickListener(@Nullable OnTokenClickListener listener) {
        this.listener = listener;
    }

    public void setGameState(@Nullable GameState state, boolean canSelectToken) {
        this.gameState = state;
        this.canSelectToken = canSelectToken;
        invalidate();
    }

    public void setAnimatedStep(String tokenId, int step) {
        animatedSteps.put(tokenId, step);
        invalidate();
    }

    public void clearAnimatedSteps() {
        animatedSteps.clear();
        hoppingTokenId = null;
        hopLiftFraction = 0f;
        invalidate();
    }

    public void setHoppingState(@Nullable String tokenId, float liftFraction) {
        this.hoppingTokenId = tokenId;
        this.hopLiftFraction = liftFraction;
        invalidate();
    }

    public void triggerCaptureBurst(PlayerColor color, int step) {
        Point pt = LudoBoard.getTokenBoardPoint(color, step, 0);
        int col = GameTypes.getPalette(color).primary;
        bursts.add(new BurstEffect(pt.x, pt.y, col, SystemClock.uptimeMillis()));
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = MeasureSpec.getSize(heightMeasureSpec);
        int size = (h > 0 && MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED)
                ? Math.min(w, h)
                : w;
        setMeasuredDimension(size, size);
    }

    private void ensureYardGradients() {
        if (Math.abs(cachedBoardSize - boardSize) < 0.5f
                && Math.abs(cachedBoardLeft - boardLeft) < 0.5f
                && Math.abs(cachedBoardTop - boardTop) < 0.5f) {
            return;
        }
        cachedBoardSize = boardSize;
        cachedBoardLeft = boardLeft;
        cachedBoardTop = boardTop;
        for (PlayerColor c : PlayerColor.ORDER) {
            GridCoord o = LudoBoard.YARD_ORIGIN.get(c);
            ColorPalette p = GameTypes.getPalette(c);
            float x0 = boardLeft + o.col * cellSize;
            float y0 = boardTop + o.row * cellSize;
            yardGradients.put(c, new LinearGradient(
                    x0, y0, x0 + 6f * cellSize, y0 + 6f * cellSize,
                    new int[]{p.primaryLight, p.primary, p.primaryDark},
                    new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP));
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);

        int w = getWidth();
        int h = getHeight();
        int minSide = Math.min(w, h);
        if (minSide <= 0) return;

        float outerPad = minSide * 0.015f;
        float frameLeft = (w - minSide) * 0.5f + outerPad;
        float frameTop = (h - minSide) * 0.5f + outerPad;
        float frameSize = minSide - outerPad * 2f;
        float frameThick = Math.max(8f, frameSize * 0.028f);

        // Soft drop shadow behind wooden frame
        fillPaint.setShader(null);
        fillPaint.setColor(0x45200E04);
        tempRect.set(frameLeft, frameTop + frameSize * 0.012f, frameLeft + frameSize, frameTop + frameSize + frameSize * 0.015f);
        canvas.drawRoundRect(tempRect, frameSize * 0.055f, frameSize * 0.055f, fillPaint);

        // Carved walnut outer frame
        fillPaint.setShader(new LinearGradient(
                frameLeft, frameTop, frameLeft + frameSize, frameTop + frameSize,
                new int[]{0xFF744021, 0xFF522913, 0xFF3B1C0C},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP));
        tempRect.set(frameLeft, frameTop, frameLeft + frameSize, frameTop + frameSize);
        float frameCorner = frameSize * 0.052f;
        canvas.drawRoundRect(tempRect, frameCorner, frameCorner, fillPaint);
        fillPaint.setShader(null);

        strokePaint.setColor(0xFF8A562D);
        strokePaint.setStrokeWidth(Math.max(2f, frameSize * 0.005f));
        canvas.drawRoundRect(tempRect, frameCorner, frameCorner, strokePaint);

        // Corner brass rivets
        float rivetInset = frameThick * 0.5f;
        float rivetR = Math.max(2.5f, frameThick * 0.16f);
        fillPaint.setColor(0xFFFCD34D);
        canvas.drawCircle(frameLeft + rivetInset + 2f, frameTop + rivetInset + 2f, rivetR, fillPaint);
        canvas.drawCircle(frameLeft + frameSize - rivetInset - 2f, frameTop + rivetInset + 2f, rivetR, fillPaint);
        canvas.drawCircle(frameLeft + rivetInset + 2f, frameTop + frameSize - rivetInset - 2f, rivetR, fillPaint);
        canvas.drawCircle(frameLeft + frameSize - rivetInset - 2f, frameTop + frameSize - rivetInset - 2f, rivetR, fillPaint);

        // Gold inlay border
        boardLeft = frameLeft + frameThick;
        boardTop = frameTop + frameThick;
        boardSize = frameSize - frameThick * 2f;
        cellSize = boardSize / 15f;

        strokePaint.setColor(0xFFDAB248);
        strokePaint.setStrokeWidth(Math.max(2f, frameSize * 0.005f));
        tempRect.set(boardLeft - 2f, boardTop - 2f, boardLeft + boardSize + 2f, boardTop + boardSize + 2f);
        canvas.drawRoundRect(tempRect, cellSize * 0.25f, cellSize * 0.25f, strokePaint);

        canvas.save();
        tempPath.reset();
        tempRect.set(boardLeft, boardTop, boardLeft + boardSize, boardTop + boardSize);
        tempPath.addRoundRect(tempRect, cellSize * 0.22f, cellSize * 0.22f, Path.Direction.CW);
        canvas.clipPath(tempPath);

        // Parchment base
        fillPaint.setShader(new RadialGradient(
                boardLeft + boardSize * 0.5f, boardTop + boardSize * 0.5f, boardSize * 0.65f,
                0xFFFFFDF7, 0xFFF3EAD6, Shader.TileMode.CLAMP));
        canvas.drawRect(boardLeft, boardTop, boardLeft + boardSize, boardTop + boardSize, fillPaint);
        fillPaint.setShader(null);

        ensureYardGradients();
        drawCornerYards(canvas);
        drawOuterTrack(canvas);
        drawHomeLanes(canvas);
        drawCenterTriangles(canvas);

        long now = SystemClock.uptimeMillis();
        boolean needsNextFrame = false;

        if (gameState != null) {
            drawBlockadeHighlights(canvas);
            needsNextFrame = drawBursts(canvas, now);
            if (drawTokens(canvas, now)) {
                needsNextFrame = true;
            }
        }

        // Subtle perimeter stroke
        strokePaint.setColor(0x667A5630);
        strokePaint.setStrokeWidth(Math.max(2f, cellSize * 0.06f));
        canvas.drawRect(boardLeft, boardTop, boardLeft + boardSize, boardTop + boardSize, strokePaint);
        canvas.restore();

        if (needsNextFrame) {
            postInvalidateOnAnimation();
        }
    }

    private void drawCornerYards(Canvas canvas) {
        PlayerColor activeColor = null;
        if (gameState != null && gameState.phase != GamePhase.FINISHED) {
            activeColor = gameState.players.get(gameState.activePlayerIndex).color;
        }

        for (PlayerColor c : PlayerColor.ORDER) {
            GridCoord origin = LudoBoard.YARD_ORIGIN.get(c);
            ColorPalette p = GameTypes.getPalette(c);
            float x = boardLeft + origin.col * cellSize;
            float y = boardTop + origin.row * cellSize;
            float sz = cellSize * 6f;

            fillPaint.setShader(yardGradients.get(c));
            canvas.drawRect(x, y, x + sz, y + sz, fillPaint);
            fillPaint.setShader(null);

            if (c == activeColor) {
                strokePaint.setColor(0xD8FFF6C9);
                strokePaint.setStrokeWidth(cellSize * 0.14f);
                float pad = cellSize * 0.14f;
                tempRect.set(x + pad, y + pad, x + sz - pad, y + sz - pad);
                canvas.drawRoundRect(tempRect, cellSize * 0.34f, cellSize * 0.34f, strokePaint);
            }

            // Inner cream card
            float cardPad = cellSize * 0.76f;
            tempRect.set(x + cardPad, y + cardPad, x + sz - cardPad, y + sz - cardPad);
            fillPaint.setColor(0xFFFFFBF2);
            canvas.drawRoundRect(tempRect, cellSize * 0.62f, cellSize * 0.62f, fillPaint);

            strokePaint.setColor((p.deep & 0x00FFFFFF) | 0x38000000);
            strokePaint.setStrokeWidth(cellSize * 0.08f);
            canvas.drawRoundRect(tempRect, cellSize * 0.62f, cellSize * 0.62f, strokePaint);

            // Subtle dashed trim inside card
            float trimPad = cellSize * 0.98f;
            tempRect.set(x + trimPad, y + trimPad, x + sz - trimPad, y + sz - trimPad);
            dashPaint.setColor((p.primary & 0x00FFFFFF) | 0x33000000);
            dashPaint.setStrokeWidth(cellSize * 0.035f);
            canvas.drawRoundRect(tempRect, cellSize * 0.48f, cellSize * 0.48f, dashPaint);

            // 4 circular resting pads
            Point[] pads = LudoBoard.BASE_SLOTS.get(c);
            for (Point pt : pads) {
                float cx = boardLeft + pt.x * cellSize;
                float cy = boardTop + pt.y * cellSize;
                fillPaint.setColor(p.soft);
                canvas.drawCircle(cx, cy, cellSize * 0.56f, fillPaint);
                strokePaint.setColor(p.primary);
                strokePaint.setStrokeWidth(cellSize * 0.06f);
                canvas.drawCircle(cx, cy, cellSize * 0.56f, strokePaint);

                fillPaint.setColor(0xFFFFFDF8);
                canvas.drawCircle(cx, cy, cellSize * 0.39f, fillPaint);
                strokePaint.setColor(p.softBorder);
                strokePaint.setStrokeWidth(cellSize * 0.035f);
                canvas.drawCircle(cx, cy, cellSize * 0.39f, strokePaint);
            }
        }
    }

    private void drawOuterTrack(Canvas canvas) {
        strokePaint.setColor(0xFFC4B69D);
        strokePaint.setStrokeWidth(Math.max(1.2f, cellSize * 0.03f));

        for (int i = 0; i < LudoBoard.OUTER_TRACK.length; i++) {
            GridCoord cell = LudoBoard.OUTER_TRACK[i];
            PlayerColor startColor = startColorMap.get(i);
            PlayerColor gateColor = gateColorMap.get(i);
            boolean isStar = starSet.contains(i);

            float x = boardLeft + cell.col * cellSize;
            float y = boardTop + cell.row * cellSize;
            float cx = x + cellSize * 0.5f;
            float cy = y + cellSize * 0.5f;

            int fill = (i % 2 == 0) ? 0xFFFCF7EC : 0xFFF4ECDA;
            if (startColor != null) fill = GameTypes.getPalette(startColor).primary;
            else if (isStar) fill = 0xFFFDF3D1;

            fillPaint.setColor(fill);
            canvas.drawRect(x, y, x + cellSize, y + cellSize, fillPaint);
            canvas.drawRect(x, y, x + cellSize, y + cellSize, strokePaint);

            if (startColor != null) {
                drawChevron(canvas, cx, cy, LudoBoard.ARROW_ANGLE.get(startColor), 0xE6FFFBF0);
            } else if (gateColor != null) {
                drawChevron(canvas, cx, cy, LudoBoard.ARROW_ANGLE.get(gateColor),
                        GameTypes.getPalette(gateColor).primary);
            }
            if (isStar) {
                drawEightPointStar(canvas, cx, cy, cellSize * 0.34f, cellSize * 0.16f, 0xFFEAB308, 0xFF8A5600);
            }
        }
    }

    private void drawHomeLanes(Canvas canvas) {
        for (PlayerColor c : PlayerColor.ORDER) {
            ColorPalette p = GameTypes.getPalette(c);
            GridCoord[] lane = LudoBoard.HOME_LANES.get(c);
            for (GridCoord cell : lane) {
                float x = boardLeft + cell.col * cellSize;
                float y = boardTop + cell.row * cellSize;
                fillPaint.setColor(p.primary);
                canvas.drawRect(x, y, x + cellSize, y + cellSize, fillPaint);

                strokePaint.setColor(0xA6FFF7E2);
                strokePaint.setStrokeWidth(Math.max(1.2f, cellSize * 0.03f));
                canvas.drawRect(x, y, x + cellSize, y + cellSize, strokePaint);

                float pad = cellSize * 0.12f;
                tempRect.set(x + pad, y + pad, x + cellSize - pad, y + cellSize - pad);
                fillPaint.setColor((p.primaryLight & 0x00FFFFFF) | 0x4D000000);
                canvas.drawRoundRect(tempRect, cellSize * 0.1f, cellSize * 0.1f, fillPaint);

                fillPaint.setColor(0x6BFFFBF0);
                canvas.drawCircle(x + cellSize * 0.5f, y + cellSize * 0.5f, cellSize * 0.07f, fillPaint);
            }
        }
    }

    private void drawCenterTriangles(Canvas canvas) {
        float l = boardLeft + 6f * cellSize;
        float t = boardTop + 6f * cellSize;
        float r = boardLeft + 9f * cellSize;
        float b = boardTop + 9f * cellSize;
        float cx = boardLeft + 7.5f * cellSize;
        float cy = boardTop + 7.5f * cellSize;

        drawTri(canvas, l, t, cx, cy, l, b, GameTypes.getPalette(PlayerColor.RED).primary);
        drawTri(canvas, l, t, r, t, cx, cy, GameTypes.getPalette(PlayerColor.GREEN).primary);
        drawTri(canvas, r, t, r, b, cx, cy, GameTypes.getPalette(PlayerColor.YELLOW).primary);
        drawTri(canvas, l, b, r, b, cx, cy, GameTypes.getPalette(PlayerColor.BLUE).primary);

        strokePaint.setColor(0xFF8C6220);
        strokePaint.setStrokeWidth(Math.max(2f, cellSize * 0.05f));
        canvas.drawRect(l, t, r, b, strokePaint);

        // Center gold rosette medallion
        fillPaint.setShader(new RadialGradient(
                cx - cellSize * 0.12f, cy - cellSize * 0.14f, cellSize * 0.55f,
                new int[]{0xFFFFF5CC, 0xFFE5B63A, 0xFF9C6F11},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, cellSize * 0.44f, fillPaint);
        fillPaint.setShader(null);

        strokePaint.setColor(0xFF6E4409);
        strokePaint.setStrokeWidth(Math.max(1.5f, cellSize * 0.04f));
        canvas.drawCircle(cx, cy, cellSize * 0.44f, strokePaint);
        drawEightPointStar(canvas, cx, cy, cellSize * 0.26f, cellSize * 0.12f, 0xFFFFF8DC, 0xFF8A5600);
    }

    private void drawTri(Canvas canvas, float x1, float y1, float x2, float y2, float x3, float y3, int color) {
        tempPath.reset();
        tempPath.moveTo(x1, y1);
        tempPath.lineTo(x2, y2);
        tempPath.lineTo(x3, y3);
        tempPath.close();
        fillPaint.setColor(color);
        canvas.drawPath(tempPath, fillPaint);
        strokePaint.setColor(0xFFFFF7E2);
        strokePaint.setStrokeWidth(Math.max(1.5f, cellSize * 0.035f));
        canvas.drawPath(tempPath, strokePaint);
    }

    private void drawChevron(Canvas canvas, float cx, float cy, float angleDeg, int color) {
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(angleDeg);
        tempPath.reset();
        tempPath.moveTo(-cellSize * 0.18f, -cellSize * 0.16f);
        tempPath.lineTo(cellSize * 0.11f, 0f);
        tempPath.lineTo(-cellSize * 0.18f, cellSize * 0.16f);
        tempPath.lineTo(-cellSize * 0.08f, 0f);
        tempPath.close();
        fillPaint.setColor(color);
        canvas.drawPath(tempPath, fillPaint);
        canvas.restore();
    }

    private void drawEightPointStar(Canvas canvas, float cx, float cy, float rOuter, float rInner,
                                    int fillColor, int strokeColor) {
        tempPath.reset();
        for (int i = 0; i < 16; i++) {
            double angle = (i * Math.PI) / 8.0 - Math.PI / 2.0;
            float r = (i % 2 == 0) ? rOuter : rInner;
            float px = cx + (float) Math.cos(angle) * r;
            float py = cy + (float) Math.sin(angle) * r;
            if (i == 0) tempPath.moveTo(px, py);
            else tempPath.lineTo(px, py);
        }
        tempPath.close();
        fillPaint.setColor(fillColor);
        canvas.drawPath(tempPath, fillPaint);
        strokePaint.setColor(strokeColor);
        strokePaint.setStrokeWidth(Math.max(1.2f, cellSize * 0.03f));
        canvas.drawPath(tempPath, strokePaint);
    }

    private void drawBlockadeHighlights(Canvas canvas) {
        if (!gameState.rules.enableBlockades) return;
        Map<String, Integer> counts = new HashMap<>();
        for (PlayerState p : gameState.players) {
            for (TokenState t : p.tokens) {
                int eff = animatedSteps.containsKey(t.id) ? animatedSteps.get(t.id) : t.step;
                Integer idx = LudoBoard.getTrackIndex(t.color, eff);
                if (idx == null) continue;
                String key = t.color.id + ":" + idx;
                counts.put(key, counts.containsKey(key) ? counts.get(key) + 1 : 1);
            }
        }
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            if (e.getValue() < 2) continue;
            String[] parts = e.getKey().split(":");
            PlayerColor color = PlayerColor.fromId(parts[0]);
            int idx = Integer.parseInt(parts[1]);
            GridCoord cell = LudoBoard.OUTER_TRACK[idx];
            ColorPalette pal = GameTypes.getPalette(color);
            float pad = cellSize * 0.06f;
            tempRect.set(
                    boardLeft + cell.col * cellSize + pad,
                    boardTop + cell.row * cellSize + pad,
                    boardLeft + (cell.col + 1) * cellSize - pad,
                    boardTop + (cell.row + 1) * cellSize - pad);
            fillPaint.setColor((pal.primary & 0x00FFFFFF) | 0x2E000000);
            canvas.drawRoundRect(tempRect, cellSize * 0.14f, cellSize * 0.14f, fillPaint);
            dashPaint.setColor(pal.primaryDark);
            dashPaint.setStrokeWidth(Math.max(2f, cellSize * 0.065f));
            canvas.drawRoundRect(tempRect, cellSize * 0.14f, cellSize * 0.14f, dashPaint);
        }
    }

    private boolean drawBursts(Canvas canvas, long now) {
        boolean alive = false;
        for (int i = bursts.size() - 1; i >= 0; i--) {
            BurstEffect b = bursts.get(i);
            float t = (now - b.startMs) / 520f;
            if (t >= 1f) {
                bursts.remove(i);
                continue;
            }
            alive = true;
            float cx = boardLeft + b.x * cellSize;
            float cy = boardTop + b.y * cellSize;
            float rad = cellSize * (0.35f + t * 0.9f);
            int alpha = Math.max(0, Math.min(255, (int) ((1f - t) * 230)));
            fillPaint.setColor((b.color & 0x00FFFFFF) | (Math.min(alpha, 90) << 24));
            canvas.drawCircle(cx, cy, rad, fillPaint);
            strokePaint.setColor((b.color & 0x00FFFFFF) | (alpha << 24));
            strokePaint.setStrokeWidth(Math.max(2f, cellSize * 0.07f));
            canvas.drawCircle(cx, cy, rad, strokePaint);
        }
        return alive;
    }

    private boolean drawTokens(Canvas canvas, long now) {
        Set<String> legalSet = new HashSet<>();
        if (canSelectToken) {
            legalSet.addAll(gameState.legalTokenIds);
        }

        Map<String, List<TokenState>> groups = new HashMap<>();
        Map<String, Integer> effSteps = new HashMap<>();
        Map<String, Integer> blockadeCounts = new HashMap<>();

        for (PlayerState player : gameState.players) {
            for (TokenState token : player.tokens) {
                int eff = animatedSteps.containsKey(token.id) ? animatedSteps.get(token.id) : token.step;
                effSteps.put(token.id, eff);
                String key = LudoBoard.getCellKey(token.color, eff, token.slot);
                List<TokenState> g = groups.get(key);
                if (g == null) {
                    g = new ArrayList<>();
                    groups.put(key, g);
                }
                g.add(token);

                if (gameState.rules.enableBlockades) {
                    Integer tIdx = LudoBoard.getTrackIndex(token.color, eff);
                    if (tIdx != null) {
                        String ck = token.color.id + ":" + tIdx;
                        blockadeCounts.put(ck, blockadeCounts.containsKey(ck) ? blockadeCounts.get(ck) + 1 : 1);
                    }
                }
            }
        }

        hitTargets.clear();
        for (PlayerState player : gameState.players) {
            for (TokenState token : player.tokens) {
                int eff = effSteps.get(token.id);
                String key = LudoBoard.getCellKey(token.color, eff, token.slot);
                List<TokenState> g = groups.get(key);
                int idxInGroup = g.indexOf(token);
                Point pt = LudoBoard.getTokenBoardPoint(token.color, eff, token.slot);
                ClusterLayout layout = LudoBoard.getClusterLayout(g.size(), idxInGroup);
                boolean isLegal = legalSet.contains(token.id);
                boolean isHopping = token.id.equals(hoppingTokenId);
                Integer tIdx = LudoBoard.getTrackIndex(token.color, eff);
                boolean isBlockade = tIdx != null
                        && gameState.rules.enableBlockades
                        && blockadeCounts.getOrDefault(token.color.id + ":" + tIdx, 0) >= 2;
                int z = isHopping ? 100 : isLegal ? 60 + idxInGroup : (int) (pt.y * 2f) + idxInGroup;
                hitTargets.add(new RenderedToken(token, pt.x + layout.dx, pt.y + layout.dy,
                        layout.scale, isLegal, isHopping, isBlockade, z));
            }
        }

        Collections.sort(hitTargets, Comparator.comparingInt(a -> a.zOrder));

        boolean anyPulse = false;
        float pulse = (float) (0.5 + 0.5 * Math.sin(now * 0.0065));
        PlayerColor activeColor = gameState.players.get(gameState.activePlayerIndex).color;

        for (RenderedToken rt : hitTargets) {
            if (rt.isLegal) anyPulse = true;
            float cx = boardLeft + rt.boardX * cellSize;
            float cy = boardTop + rt.boardY * cellSize;
            float sc = rt.scale;
            if (rt.isHopping) {
                sc *= 1.18f;
                cy -= cellSize * 0.34f * hopLiftFraction;
            } else if (rt.isLegal) {
                cy -= cellSize * 0.07f * pulse;
            }
            float dimAlpha = (canSelectToken && !rt.isLegal && rt.token.color == activeColor) ? 0.62f : 1f;
            drawPawn(canvas, cx, cy, cellSize * sc, rt.token.color, rt.isLegal, rt.isBlockade, pulse, dimAlpha);
        }

        return anyPulse;
    }

    private void drawPawn(Canvas canvas, float cx, float cy, float unit, PlayerColor color,
                          boolean isLegal, boolean isBlockade, float pulse, float alpha) {
        ColorPalette p = GameTypes.getPalette(color);
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));

        // Ground shadow
        fillPaint.setColor(Color.argb(Math.round(92 * alpha), 26, 14, 6));
        tempRect.set(cx - unit * 0.34f, cy + unit * 0.02f, cx + unit * 0.34f, cy + unit * 0.24f);
        canvas.drawOval(tempRect, fillPaint);

        // Pulsing golden selection halo for legal movable tokens
        if (isLegal) {
            float ringExpand = 0.38f + pulse * 0.14f;
            int ringAlpha = Math.round(235 - pulse * 100);
            strokePaint.setColor(Color.argb(ringAlpha, 250, 204, 21));
            strokePaint.setStrokeWidth(Math.max(2.5f, unit * 0.09f));
            tempRect.set(cx - unit * ringExpand, cy - unit * 0.12f, cx + unit * ringExpand, cy + unit * 0.30f);
            canvas.drawOval(tempRect, strokePaint);
        }

        // Base plinth
        fillPaint.setColor((p.deep & 0x00FFFFFF) | (a << 24));
        tempRect.set(cx - unit * 0.30f, cy - unit * 0.08f, cx + unit * 0.30f, cy + unit * 0.16f);
        canvas.drawOval(tempRect, fillPaint);

        strokePaint.setColor(Color.argb(a, 255, 246, 223));
        strokePaint.setStrokeWidth(Math.max(1.5f, unit * 0.045f));
        canvas.drawOval(tempRect, strokePaint);

        // Teardrop sculpted body
        tempPath.reset();
        tempPath.moveTo(cx - unit * 0.25f, cy + unit * 0.01f);
        tempPath.cubicTo(
                cx - unit * 0.26f, cy - unit * 0.24f,
                cx - unit * 0.15f, cy - unit * 0.44f,
                cx, cy - unit * 0.66f);
        tempPath.cubicTo(
                cx + unit * 0.15f, cy - unit * 0.44f,
                cx + unit * 0.26f, cy - unit * 0.24f,
                cx + unit * 0.25f, cy + unit * 0.01f);
        tempPath.cubicTo(
                cx + unit * 0.24f, cy + unit * 0.11f,
                cx - unit * 0.24f, cy + unit * 0.11f,
                cx - unit * 0.25f, cy + unit * 0.01f);
        tempPath.close();

        fillPaint.setShader(new RadialGradient(
                cx - unit * 0.09f, cy - unit * 0.42f, unit * 0.62f,
                new int[]{p.primaryLight, p.primary, p.deep},
                new float[]{0f, 0.58f, 1f},
                Shader.TileMode.CLAMP));
        fillPaint.setAlpha(a);
        canvas.drawPath(tempPath, fillPaint);
        fillPaint.setShader(null);
        fillPaint.setAlpha(255);

        strokePaint.setColor(isBlockade ? Color.argb(a, 245, 197, 66) : Color.argb(a, 255, 255, 255));
        strokePaint.setStrokeWidth(Math.max(1.4f, unit * (isBlockade ? 0.065f : 0.045f)));
        canvas.drawPath(tempPath, strokePaint);

        // Specular gloss highlight arc
        strokePaint.setColor(Color.argb(Math.round(130 * alpha), 255, 255, 255));
        strokePaint.setStrokeWidth(Math.max(1.3f, unit * 0.048f));
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        tempPath.reset();
        tempPath.moveTo(cx - unit * 0.15f, cy - unit * 0.09f);
        tempPath.quadTo(cx - unit * 0.13f, cy - unit * 0.26f, cx - unit * 0.05f, cy - unit * 0.44f);
        canvas.drawPath(tempPath, strokePaint);
        strokePaint.setStrokeCap(Paint.Cap.BUTT);

        // Gold collar ring
        fillPaint.setColor(Color.argb(a, 234, 189, 76));
        tempRect.set(cx - unit * 0.13f, cy - unit * 0.50f, cx + unit * 0.13f, cy - unit * 0.42f);
        canvas.drawOval(tempRect, fillPaint);

        // Crown sphere head
        float headCy = cy - unit * 0.62f;
        float headR = unit * 0.19f;
        fillPaint.setShader(new RadialGradient(
                cx - headR * 0.35f, headCy - headR * 0.35f, headR * 1.4f,
                new int[]{0xFFFFFFFF, p.primaryLight, p.primary, p.deep},
                new float[]{0f, 0.28f, 0.72f, 1f},
                Shader.TileMode.CLAMP));
        fillPaint.setAlpha(a);
        canvas.drawCircle(cx, headCy, headR, fillPaint);
        fillPaint.setShader(null);
        fillPaint.setAlpha(255);

        strokePaint.setColor(Color.argb(a, 255, 255, 255));
        strokePaint.setStrokeWidth(Math.max(1.3f, unit * 0.04f));
        canvas.drawCircle(cx, headCy, headR, strokePaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_UP && canSelectToken && listener != null && gameState != null) {
            float tx = event.getX();
            float ty = event.getY();
            String bestId = null;
            float bestDist = cellSize * 0.85f; // generous finger tap radius

            for (RenderedToken rt : hitTargets) {
                if (!rt.isLegal) continue;
                float px = boardLeft + rt.boardX * cellSize;
                float py = boardTop + (rt.boardY - 0.25f) * cellSize;
                float dist = (float) Math.hypot(tx - px, ty - py);
                if (dist < bestDist) {
                    bestDist = dist;
                    bestId = rt.token.id;
                }
            }

            if (bestId != null) {
                performClick();
                listener.onTokenClicked(bestId);
                return true;
            }
        }
        return event.getAction() == MotionEvent.ACTION_DOWN || super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
