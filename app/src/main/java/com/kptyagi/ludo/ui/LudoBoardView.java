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
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.DisplayMetrics;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.kptyagi.ludo.game.GameTypes;
import com.kptyagi.ludo.game.GameTypes.ColorPalette;
import com.kptyagi.ludo.game.GameTypes.GamePhase;
import com.kptyagi.ludo.game.GameTypes.GameState;
import com.kptyagi.ludo.game.GameTypes.PlayerColor;
import com.kptyagi.ludo.game.GameTypes.PlayerKind;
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
 * Custom Canvas view drawing the classic 15x15 Royal Wood Ludo board with:
 * - Each player's name plate directly on their house board
 * - Each player's own tactile tumbling die directly below their name
 * - Per-house live status chip and home progress pips
 * - Glossy 3D crown pawns, pulsing legal rings, blockade walls, last-move highlight, and capture bursts
 */
public class LudoBoardView extends View {

    public interface OnTokenClickListener {
        void onTokenClicked(String tokenId);
    }

    public interface OnDiceClickListener {
        void onDiceClicked(PlayerColor color);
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
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tempRect = new RectF();
    private final RectF dieRect = new RectF();
    private final Path tempPath = new Path();

    private final Map<Integer, PlayerColor> startColorMap = new HashMap<>();
    private final Map<Integer, PlayerColor> gateColorMap = new HashMap<>();
    private final Set<Integer> starSet = new HashSet<>();

    private final Map<String, Integer> animatedSteps = new HashMap<>();
    private final List<BurstEffect> bursts = new ArrayList<>();
    private final List<RenderedToken> hitTargets = new ArrayList<>();
    private final Map<PlayerColor, RectF> houseDiceHitRects = new EnumMap<>(PlayerColor.class);
    /** Per house: x = right edge of the drawn player name, y span = nameplate height. */
    private final Map<PlayerColor, RectF> houseNameRects = new EnumMap<>(PlayerColor.class);
    private final Map<PlayerColor, Integer> lastDiceByColor = new EnumMap<>(PlayerColor.class);
    private final Map<PlayerColor, PlayerState> playerByColor = new EnumMap<>(PlayerColor.class);

    private final Map<PlayerColor, LinearGradient> yardGradients = new EnumMap<>(PlayerColor.class);
    private float cachedBoardSize = -1f;
    private float cachedBoardLeft = 0f;
    private float cachedBoardTop = 0f;

    @Nullable
    private GameState gameState;
    private boolean canSelectToken = false;
    private boolean canRollOnBoard = false;
    private boolean rolling = false;
    private long rollStartMs = 0L;
    private int shownRollingFace = 6;
    private long lastFaceSwitchMs = 0L;
    // Pawn tweens: the moving pawn hops cell to cell (arc), a captured pawn slides back to base (no arc).
    private static final class Tween {
        final PlayerColor color;
        final int slot;
        final int startStep;
        final int[] path;
        final long perHopMs;
        final long startMs;
        final boolean arc;

        Tween(PlayerColor color, int slot, int startStep, int[] path, long perHopMs, long startMs, boolean arc) {
            this.color = color;
            this.slot = slot;
            this.startStep = startStep;
            this.path = path;
            this.perHopMs = perHopMs;
            this.startMs = startMs;
            this.arc = arc;
        }
    }

    private static final class TweenPose {
        float x, y, lift;
        int eff;
    }

    private final Map<String, Tween> tweens = new HashMap<>();
    @Nullable
    private PlayerColor lastMoveColor = null;
    private int lastMoveStep = -1;
    @Nullable
    private OnTokenClickListener listener;
    @Nullable
    private OnDiceClickListener diceListener;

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
        dashPaint.setPathEffect(new DashPathEffect(new float[]{10f, 7f}, 0f));
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        for (PlayerColor c : PlayerColor.ORDER) {
            startColorMap.put(LudoBoard.START_TRACK_INDEX.get(c), c);
            gateColorMap.put(LudoBoard.GATE_TRACK_INDEX.get(c), c);
            houseDiceHitRects.put(c, new RectF());
            houseNameRects.put(c, new RectF());
        }
        for (int idx : LudoBoard.STAR_TRACK_INDICES) {
            starSet.add(idx);
        }
    }

    public void setOnTokenClickListener(@Nullable OnTokenClickListener listener) {
        this.listener = listener;
    }

    /**
     * Returns a copy of the on-board dice hit rectangle for a house (view pixel coords),
     * or an empty rect before the first draw. Used to anchor overlay controls such as voice chat.
     */
    /**
     * Test switch: draws res/drawable-nodpi/board_art.jpg as the board base.
     * Off by default. The code still draws tracks, pawns and houses on top.
     */
    private static final boolean BOARD_ART_ENABLED = false;
    /** House dice are drawn in the seat cards now; set true to draw them on the board again. */
    private static final boolean HOUSE_DICE_ON_BOARD = false;

    private void drawBoardArt(Canvas canvas) {
        if (boardArt == null) {
            boardArt = android.graphics.BitmapFactory.decodeResource(
                    getResources(), com.kptyagi.ludo.R.drawable.board_art);
        }
        if (boardArt == null) return;
        tempRect.set(boardLeft, boardTop, boardLeft + boardSize, boardTop + boardSize);
        // The art's 15x15 grid spans about 14px..706px of its 720px width. Scale so that
        // grid lines up with the code grid (boardLeft..boardLeft+boardSize).
        float s = boardSize / 692f;
        float off = 14f * s;
        tempRect.set(boardLeft - off, boardTop - off, boardLeft - off + 720f * s, boardTop - off + 720f * s);
        canvas.drawBitmap(boardArt, null, tempRect, null);
    }

    private android.graphics.Bitmap boardArt;

    public RectF getHouseDiceRect(PlayerColor color) {
        RectF r = houseDiceHitRects.get(color);
        return r == null ? new RectF() : new RectF(r);
    }

    /**
     * Returns the nameplate anchor for a house (view pixel coords): left/right both at the end of
     * the drawn player name, top/bottom span the nameplate. Empty before the first draw.
     */
    public RectF getHouseNameRect(PlayerColor color) {
        RectF r = houseNameRects.get(color);
        return r == null ? new RectF() : new RectF(r);
    }

    public void setOnDiceClickListener(@Nullable OnDiceClickListener diceListener) {
        this.diceListener = diceListener;
    }

    public void setGameState(@Nullable GameState state, boolean canSelectToken) {
        this.gameState = state;
        this.canSelectToken = canSelectToken;
        playerByColor.clear();
        if (state != null) {
            for (PlayerState p : state.players) {
                playerByColor.put(p.color, p);
            }
        }
        invalidate();
    }

    public void setDiceInfo(Map<PlayerColor, Integer> perColorDice, boolean rolling, boolean canRollOnBoard) {
        this.lastDiceByColor.clear();
        if (perColorDice != null) {
            this.lastDiceByColor.putAll(perColorDice);
        }
        if (rolling && !this.rolling) {
            rollStartMs = SystemClock.uptimeMillis();
            lastFaceSwitchMs = rollStartMs;
            shownRollingFace = 1 + (int) (rollStartMs % 6);
        }
        this.rolling = rolling;
        this.canRollOnBoard = canRollOnBoard;
        invalidate();
    }

    public void setLastMoveHighlight(@Nullable PlayerColor color, int step) {
        this.lastMoveColor = color;
        this.lastMoveStep = step;
        invalidate();
    }

    public void clearLastMoveHighlight() {
        this.lastMoveColor = null;
        this.lastMoveStep = -1;
        invalidate();
    }

    public void setAnimatedStep(String tokenId, int step) {
        animatedSteps.put(tokenId, step);
        invalidate();
    }

    public void clearAnimatedSteps() {
        animatedSteps.clear();
        tweens.clear();
        invalidate();
    }

    /** Slides a captured pawn from its track cell back to its base slot. Ends on clearAnimatedSteps(). */
    public void startSlideAnimation(String tokenId, PlayerColor color, int slot, int fromStep, long durationMs) {
        tweens.put(tokenId, new Tween(color, slot, fromStep, new int[]{LudoBoard.BASE_STEP},
                Math.max(1L, durationMs), SystemClock.uptimeMillis(), false));
        invalidate();
    }

    /**
     * Animates one pawn along path (steps after fromStep). Each cell takes perHopMs.
     * The pawn rests on its final cell until clearAnimatedSteps() is called.
     */
    public void startHopAnimation(String tokenId, PlayerColor color, int slot, int fromStep,
                                  List<Integer> path, long perHopMs) {
        int[] arr = new int[path.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = path.get(i);
        tweens.put(tokenId, new Tween(color, slot, fromStep, arr,
                Math.max(1L, perHopMs), SystemClock.uptimeMillis(), true));
        invalidate();
    }

    private TweenPose poseOf(Tween t, long now) {
        int n = t.path.length;
        float prog = Math.min(1f, (now - t.startMs) / (float) (t.perHopMs * n));
        float seg = prog * n;
        int idx = Math.min((int) seg, n - 1);
        float frac = (prog >= 1f) ? 1f : (seg - idx);
        int from = (idx == 0) ? t.startStep : t.path[idx - 1];
        int to = t.path[idx];
        Point a = LudoBoard.getTokenBoardPoint(t.color, from, t.slot);
        Point b = LudoBoard.getTokenBoardPoint(t.color, to, t.slot);
        TweenPose p = new TweenPose();
        p.x = a.x + (b.x - a.x) * frac;
        p.y = a.y + (b.y - a.y) * frac;
        p.lift = t.arc ? (float) Math.sin(Math.PI * frac) : 0f;
        p.eff = to;
        if (prog < 1f) postInvalidateOnAnimation();
        return p;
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
        int size;
        if (h > 0 && MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            size = Math.min(w, h);
        } else {
            // Inside vertical ScrollView: keep full width in portrait, stay sensible in landscape.
            DisplayMetrics dm = getResources().getDisplayMetrics();
            int maxLandscape = Math.round(dm.heightPixels * 0.68f);
            size = Math.min(w, Math.max(240, maxLandscape));
        }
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

        float outerPad = minSide * 0.012f;
        float frameLeft = (w - minSide) * 0.5f + outerPad;
        float frameTop = (h - minSide) * 0.5f + outerPad;
        float frameSize = minSide - outerPad * 2f;
        float frameThick = Math.max(7f, frameSize * 0.024f);

        // Soft drop shadow behind wooden frame
        fillPaint.setShader(null);
        fillPaint.setColor(0x45200E04);
        tempRect.set(frameLeft, frameTop + frameSize * 0.011f, frameLeft + frameSize, frameTop + frameSize + frameSize * 0.014f);
        canvas.drawRoundRect(tempRect, frameSize * 0.048f, frameSize * 0.048f, fillPaint);

        // Gold outer frame (matches the reference board art)
        fillPaint.setShader(new LinearGradient(
                frameLeft, frameTop, frameLeft + frameSize, frameTop + frameSize,
                new int[]{0xFFF7D774, 0xFFD69E2E, 0xFF9A6A12},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP));
        tempRect.set(frameLeft, frameTop, frameLeft + frameSize, frameTop + frameSize);
        float frameCorner = frameSize * 0.046f;
        canvas.drawRoundRect(tempRect, frameCorner, frameCorner, fillPaint);
        fillPaint.setShader(null);

        strokePaint.setColor(0xFF8A6412);
        strokePaint.setStrokeWidth(Math.max(2f, frameSize * 0.005f));
        canvas.drawRoundRect(tempRect, frameCorner, frameCorner, strokePaint);

        // Corner brass rivets
        float rivetInset = frameThick * 0.5f;
        float rivetR = Math.max(2.2f, frameThick * 0.16f);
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
        strokePaint.setStrokeWidth(Math.max(1.8f, frameSize * 0.0048f));
        tempRect.set(boardLeft - 2f, boardTop - 2f, boardLeft + boardSize + 2f, boardTop + boardSize + 2f);
        canvas.drawRoundRect(tempRect, cellSize * 0.24f, cellSize * 0.24f, strokePaint);

        canvas.save();
        tempPath.reset();
        tempRect.set(boardLeft, boardTop, boardLeft + boardSize, boardTop + boardSize);
        tempPath.addRoundRect(tempRect, cellSize * 0.20f, cellSize * 0.20f, Path.Direction.CW);
        canvas.clipPath(tempPath);

        // Base: reference board art when enabled, otherwise the clean white base.
        if (BOARD_ART_ENABLED) {
            drawBoardArt(canvas);
        } else {
            fillPaint.setShader(new RadialGradient(
                    boardLeft + boardSize * 0.5f, boardTop + boardSize * 0.5f, boardSize * 0.65f,
                    0xFFFFFFFF, 0xFFF4F1EA, Shader.TileMode.CLAMP));
            canvas.drawRect(boardLeft, boardTop, boardLeft + boardSize, boardTop + boardSize, fillPaint);
            fillPaint.setShader(null);
        }

        long now = SystemClock.uptimeMillis();
        float pulse = (float) (0.5 + 0.5 * Math.sin(now * 0.0062));
        boolean needsNextFrame = false;

        if (rolling && now - lastFaceSwitchMs > 75L) {
            shownRollingFace = ((shownRollingFace + 2) % 6) + 1;
            lastFaceSwitchMs = now;
        }

        ensureYardGradients();
        if (drawCornerYards(canvas, now, pulse)) {
            needsNextFrame = true;
        }
        if (!BOARD_ART_ENABLED) {
            drawOuterTrack(canvas);
            drawHomeLanes(canvas);
        }
        drawLastMoveHighlight(canvas);
        if (!BOARD_ART_ENABLED) {
            drawCenterTriangles(canvas);
        }

        if (gameState != null) {
            drawBlockadeHighlights(canvas);
            if (drawBursts(canvas, now)) {
                needsNextFrame = true;
            }
        }

        // Subtle perimeter stroke
        strokePaint.setColor(0x667A5630);
        strokePaint.setStrokeWidth(Math.max(2f, cellSize * 0.055f));
        canvas.drawRect(boardLeft, boardTop, boardLeft + boardSize, boardTop + boardSize, strokePaint);
        canvas.restore();

        // Pawns are drawn outside the board clip so pawns on the outer edge (top row while
        // hopping or sliding) are not cut in half by the board's rounded edge.
        if (gameState != null && drawTokens(canvas, now, pulse)) {
            needsNextFrame = true;
        }

        if (needsNextFrame) {
            postInvalidateOnAnimation();
        }
    }

    private boolean drawCornerYards(Canvas canvas, long now, float pulse) {
        boolean animate = false;
        PlayerColor activeColor = null;
        if (gameState != null && gameState.phase != GamePhase.FINISHED) {
            activeColor = gameState.players.get(gameState.activePlayerIndex).color;
        }
        int tokensPerPlayer = gameState != null ? gameState.tokensPerPlayer : 4;

        for (PlayerColor c : PlayerColor.ORDER) {
            GridCoord origin = LudoBoard.YARD_ORIGIN.get(c);
            ColorPalette p = GameTypes.getPalette(c);
            PlayerState player = playerByColor.get(c);
            boolean isActive = (player != null && c == activeColor && gameState != null && gameState.phase != GamePhase.FINISHED);

            float x = boardLeft + origin.col * cellSize;
            float y = boardTop + origin.row * cellSize;
            float sz = cellSize * 6f;

            // 1. Colored quadrant background
            if (!BOARD_ART_ENABLED) {
                fillPaint.setShader(yardGradients.get(c));
                canvas.drawRect(x, y, x + sz, y + sz, fillPaint);
                fillPaint.setShader(null);

                if (player == null) {
                    fillPaint.setColor(0x55201A15);
                    canvas.drawRect(x, y, x + sz, y + sz, fillPaint);
                }
            }

            if (isActive) {
                int glowAlpha = Math.round(165 + pulse * 85);
                strokePaint.setColor(Color.argb(glowAlpha, 255, 246, 185));
                strokePaint.setStrokeWidth(cellSize * 0.14f);
                float pad = cellSize * 0.09f;
                tempRect.set(x + pad, y + pad, x + sz - pad, y + sz - pad);
                canvas.drawRoundRect(tempRect, cellSize * 0.28f, cellSize * 0.28f, strokePaint);
                if (canRollOnBoard || rolling) animate = true;
            }

            // 2. Inner clean white card containing the 4 pawn pads
            float cardLeft = x + cellSize * 0.85f;
            float cardTop = y + cellSize * 0.85f;
            float cardRight = x + cellSize * 5.15f;
            float cardBottom = y + cellSize * 5.15f;
            tempRect.set(cardLeft, cardTop, cardRight, cardBottom);
            if (!BOARD_ART_ENABLED) {
                fillPaint.setColor(player != null ? 0xFFFFFFFF : 0xFFE8E1D4);
                canvas.drawRoundRect(tempRect, cellSize * 0.45f, cellSize * 0.45f, fillPaint);
            }

            strokePaint.setColor(player != null
                    ? ((p.deep & 0x00FFFFFF) | 0x4D000000)
                    : 0x33666666);
            strokePaint.setStrokeWidth(Math.max(1.8f, cellSize * 0.07f));
            canvas.drawRoundRect(tempRect, cellSize * 0.45f, cellSize * 0.45f, strokePaint);

            // Update hit rect for this house
            RectF hit = houseDiceHitRects.get(c);
            hit.set(cardLeft, cardTop, cardRight, cardBottom);

            // 3. Four circular resting pads
            Point[] pads = LudoBoard.BASE_SLOTS.get(c);
            for (int slot = 0; slot < pads.length; slot++) {
                Point pt = pads[slot];
                float cx = boardLeft + pt.x * cellSize;
                float cy = boardTop + pt.y * cellSize;
                boolean slotUsed = (player != null && slot < tokensPerPlayer);
                int padAlpha = slotUsed ? 255 : 75;

                fillPaint.setColor((p.primary & 0x00FFFFFF) | (padAlpha << 24));
                canvas.drawCircle(cx, cy, cellSize * 0.65f, fillPaint);
                strokePaint.setColor((p.deep & 0x00FFFFFF) | (padAlpha << 24));
                strokePaint.setStrokeWidth(Math.max(1.5f, cellSize * 0.07f));
                canvas.drawCircle(cx, cy, cellSize * 0.65f, strokePaint);

                fillPaint.setColor((p.primaryLight & 0x00FFFFFF) | (padAlpha << 24));
                canvas.drawCircle(cx, cy, cellSize * 0.45f, fillPaint);
                strokePaint.setColor((p.softBorder & 0x00FFFFFF) | (padAlpha << 24));
                strokePaint.setStrokeWidth(Math.max(1f, cellSize * 0.04f));
                canvas.drawCircle(cx, cy, cellSize * 0.45f, strokePaint);
            }
        }
        return animate;
    }

    private void drawHouseNameplate(Canvas canvas, float hx, float hy, PlayerColor color,
                                    ColorPalette pal, @Nullable PlayerState player,
                                    boolean isActive, float pulse) {
        float left = hx + cellSize * 0.34f;
        float top = hy + cellSize * 0.14f;
        float right = hx + cellSize * 5.66f;
        float bottom = hy + cellSize * 0.86f;
        float centerY = (top + bottom) * 0.5f;
        float corner = cellSize * 0.24f;

        tempRect.set(left, top, right, bottom);
        int bgColor;
        if (player == null) {
            bgColor = 0xAA3A312A;
        } else if (isActive) {
            bgColor = pal.deep;
        } else {
            bgColor = (pal.deep & 0x00FFFFFF) | 0xDE000000;
        }
        fillPaint.setColor(bgColor);
        canvas.drawRoundRect(tempRect, corner, corner, fillPaint);

        if (isActive) {
            strokePaint.setColor(Color.argb(Math.round(195 + pulse * 60), 250, 204, 21));
            strokePaint.setStrokeWidth(Math.max(2f, cellSize * 0.068f));
        } else {
            strokePaint.setColor(player != null ? 0x66FFF8DC : 0x33FFFFFF);
            strokePaint.setStrokeWidth(Math.max(1f, cellSize * 0.035f));
        }
        canvas.drawRoundRect(tempRect, corner, corner, strokePaint);

        float textLeftPad = cellSize * 0.26f;
        float textRightPad = cellSize * 0.24f;

        // Left active status dot
        if (isActive) {
            float dotCx = left + cellSize * 0.32f;
            fillPaint.setColor(0xFFFACC15);
            canvas.drawCircle(dotCx, centerY, cellSize * (0.11f + pulse * 0.025f), fillPaint);
            textLeftPad = cellSize * 0.56f;
        } else if (player != null && player.rank != null && player.rank == 1) {
            float dotCx = left + cellSize * 0.32f;
            fillPaint.setColor(0xFFFACC15);
            canvas.drawCircle(dotCx, centerY, cellSize * 0.11f, fillPaint);
            textLeftPad = cellSize * 0.54f;
        }

        // Optional right badge (#rank or BOT)
        String rightBadge = null;
        int rightBadgeBg = 0xFFFACC15;
        int rightBadgeInk = 0xFF3B2500;
        if (player != null && player.rank != null) {
            rightBadge = "#" + player.rank;
            rightBadgeBg = player.rank == 1 ? 0xFFFACC15 : 0xFFFFF8DC;
            rightBadgeInk = 0xFF3B2500;
        } else if (player != null && player.kind == PlayerKind.AI) {
            rightBadge = "BOT";
            rightBadgeBg = 0x44FFFFFF;
            rightBadgeInk = 0xFFFFFBEB;
        }

        if (rightBadge != null) {
            textPaint.setTextSize(cellSize * 0.26f);
            textPaint.setTextAlign(Paint.Align.CENTER);
            float bw = textPaint.measureText(rightBadge) + cellSize * 0.32f;
            float bh = cellSize * 0.42f;
            float bRight = right - cellSize * 0.15f;
            float bLeft = bRight - bw;
            tempRect.set(bLeft, centerY - bh * 0.5f, bRight, centerY + bh * 0.5f);
            fillPaint.setColor(rightBadgeBg);
            canvas.drawRoundRect(tempRect, cellSize * 0.14f, cellSize * 0.14f, fillPaint);

            textPaint.setColor(rightBadgeInk);
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            canvas.drawText(rightBadge, tempRect.centerX(), centerY - (fm.ascent + fm.descent) * 0.5f, textPaint);
            textRightPad = bw + cellSize * 0.30f;
        }

        // Player name centered in remaining nameplate space
        String rawName = (player != null) ? player.name : (color.label + " (Off)");
        float availWidth = Math.max(cellSize * 1.2f, (right - textRightPad) - (left + textLeftPad));
        float targetSize = cellSize * 0.39f;
        textPaint.setTextSize(targetSize);
        if (textPaint.measureText(rawName) > availWidth) {
            targetSize = cellSize * 0.32f;
            textPaint.setTextSize(targetSize);
        }
        String fitted = TextUtils.ellipsize(rawName, textPaint, availWidth, TextUtils.TruncateAt.END).toString();
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(player != null ? 0xFFFFFBEB : 0xCCDED5C8);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        canvas.drawText(fitted, left + textLeftPad, centerY - (fm.ascent + fm.descent) * 0.5f, textPaint);

        float nameEnd = left + textLeftPad + textPaint.measureText(fitted);
        RectF nameRect = houseNameRects.get(color);
        if (nameRect != null) {
            nameRect.set(nameEnd, top, nameEnd, bottom);
        }
    }

    private void drawHouseDiceRow(Canvas canvas, float hx, float hy, PlayerColor color,
                                  ColorPalette pal, @Nullable PlayerState player,
                                  boolean isActive, int tokensPerPlayer, long now, float pulse) {
        float dieCx = hx + cellSize * 3.00f;
        float dieCy = hy + cellSize * 1.65f;
        float dieSize = cellSize * 1.22f;

        if (player == null) {
            // Empty placeholder die for disabled seat in 2P/3P mode
            dieRect.set(dieCx - dieSize * 0.44f, dieCy - dieSize * 0.44f, dieCx + dieSize * 0.44f, dieCy + dieSize * 0.44f);
            strokePaint.setColor(0x44888888);
            strokePaint.setStrokeWidth(Math.max(1.2f, cellSize * 0.035f));
            canvas.drawRoundRect(dieRect, dieSize * 0.22f, dieSize * 0.22f, strokePaint);
            textPaint.setTextSize(cellSize * 0.30f);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setColor(0x777A6E62);
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            canvas.drawText("OFF", dieCx, dieCy - (fm.ascent + fm.descent) * 0.5f, textPaint);
            return;
        }

        Integer lastVal = lastDiceByColor.get(color);

        // Center tactile player die directly under the player's name
        boolean isRollingHere = isActive && rolling;
        boolean isReadyHere = isActive && canRollOnBoard && !rolling;
        int face = isRollingHere
                ? shownRollingFace
                : (lastVal != null ? lastVal : (isActive && gameState != null && gameState.diceValue != null ? gameState.diceValue : 6));
        float dieAlpha = isActive ? 1f : (lastVal != null ? 0.88f : 0.56f);

        drawMiniDie(canvas, dieCx, dieCy, dieSize, face, pal.primary,
                isRollingHere, isReadyHere, lastVal != null || isActive, now, pulse, dieAlpha);

        // Right home progress pips + count
        int finished = 0;
        for (TokenState t : player.tokens) {
            if (t.step == LudoBoard.FINISH_STEP) finished += 1;
        }
        float progCx = hx + cellSize * 4.64f;
        float pipSpacing = cellSize * 0.36f;
        float pipStart = progCx - ((tokensPerPlayer - 1) * pipSpacing) * 0.5f;
        float pipCy = dieCy - cellSize * 0.15f;
        float pipR = cellSize * 0.125f;

        for (int i = 0; i < tokensPerPlayer; i++) {
            float px = pipStart + i * pipSpacing;
            boolean done = i < finished;
            fillPaint.setColor(done ? pal.primary : 0xFFEBE2D1);
            canvas.drawCircle(px, pipCy, pipR, fillPaint);
            strokePaint.setColor(done ? 0xFFFACC15 : pal.softBorder);
            strokePaint.setStrokeWidth(Math.max(1f, cellSize * 0.032f));
            canvas.drawCircle(px, pipCy, pipR, strokePaint);
        }
    }

    private void drawMiniDie(Canvas canvas, float cx, float cy, float size, int face, int accentColor,
                             boolean isRolling, boolean isReady, boolean hasValue,
                             long now, float pulse, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        float angle = 0f;
        float scale = 1f;

        if (isRolling) {
            float elapsed = now - rollStartMs;
            angle = (float) Math.sin(elapsed * 0.028) * 16f + (elapsed * 0.52f) % 360f;
            scale = 1.0f + 0.14f * (float) Math.abs(Math.sin(elapsed * 0.017));
        } else if (isReady) {
            scale = 1.0f + 0.055f * pulse;
            float ringRad = size * (0.58f + pulse * 0.09f);
            int ringAlpha = Math.round(135 + pulse * 115);
            strokePaint.setColor(Color.argb(ringAlpha, 250, 204, 21));
            strokePaint.setStrokeWidth(Math.max(2f, size * 0.08f));
            dieRect.set(cx - ringRad, cy - ringRad, cx + ringRad, cy + ringRad);
            canvas.drawRoundRect(dieRect, size * 0.27f, size * 0.27f, strokePaint);
        }

        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(scale, scale);
        canvas.rotate(angle);

        // Soft drop shadow
        fillPaint.setShader(null);
        fillPaint.setColor(Color.argb(Math.round(62 * alpha), 20, 10, 4));
        dieRect.set(-size * 0.49f, -size * 0.42f, size * 0.49f, size * 0.54f);
        canvas.drawRoundRect(dieRect, size * 0.22f, size * 0.22f, fillPaint);

        // Ivory resin body
        dieRect.set(-size * 0.5f, -size * 0.5f, size * 0.5f, size * 0.5f);
        fillPaint.setShader(new LinearGradient(
                -size * 0.5f, -size * 0.5f, size * 0.5f, size * 0.5f,
                new int[]{0xFFFFFDF8, 0xFFF5EBD4, 0xFFE4D3B0},
                new float[]{0f, 0.6f, 1f},
                Shader.TileMode.CLAMP));
        fillPaint.setAlpha(a);
        canvas.drawRoundRect(dieRect, size * 0.22f, size * 0.22f, fillPaint);
        fillPaint.setShader(null);
        fillPaint.setAlpha(255);

        strokePaint.setColor(isReady ? accentColor : (hasValue ? ((accentColor & 0x00FFFFFF) | (a << 24)) : 0x88C9B28A));
        strokePaint.setStrokeWidth(Math.max(1.5f, size * (isReady ? 0.08f : 0.055f)));
        canvas.drawRoundRect(dieRect, size * 0.22f, size * 0.22f, strokePaint);

        drawDiePips(canvas, Math.max(1, Math.min(6, face)), size, a);
        canvas.restore();
    }

    private void drawDiePips(Canvas canvas, int face, float size, int alpha) {
        float off = size * 0.255f;
        float r = (face == 1) ? size * 0.13f : size * 0.10f;
        int[][] coords;
        switch (face) {
            case 1: coords = new int[][]{{0, 0}}; break;
            case 2: coords = new int[][]{{-1, -1}, {1, 1}}; break;
            case 3: coords = new int[][]{{-1, -1}, {0, 0}, {1, 1}}; break;
            case 4: coords = new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}; break;
            case 5: coords = new int[][]{{-1, -1}, {1, -1}, {0, 0}, {-1, 1}, {1, 1}}; break;
            default: coords = new int[][]{{-1, -1}, {1, -1}, {-1, 0}, {1, 0}, {-1, 1}, {1, 1}}; break;
        }
        int hiBase = (face == 1) ? 0x00F05454 : (face == 6 ? 0x00EAB308 : 0x004A3525);
        int loBase = (face == 1) ? 0x009B1C1C : (face == 6 ? 0x008A5600 : 0x001C120A);
        int hi = hiBase | (alpha << 24);
        int lo = loBase | (alpha << 24);
        for (int[] c : coords) {
            float px = c[0] * off;
            float py = c[1] * off;
            fillPaint.setShader(new RadialGradient(
                    px - r * 0.3f, py - r * 0.3f, r * 1.4f,
                    hi, lo, Shader.TileMode.CLAMP));
            canvas.drawCircle(px, py, r, fillPaint);
        }
        fillPaint.setShader(null);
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

    private void drawLastMoveHighlight(Canvas canvas) {
        if (lastMoveColor == null || lastMoveStep < 0 || lastMoveStep >= LudoBoard.FINISH_STEP) return;
        Point pt = LudoBoard.getTokenBoardPoint(lastMoveColor, lastMoveStep, 0);
        ColorPalette pal = GameTypes.getPalette(lastMoveColor);
        float pad = cellSize * 0.06f;
        float cx = boardLeft + pt.x * cellSize;
        float cy = boardTop + pt.y * cellSize;
        tempRect.set(cx - cellSize * 0.5f + pad, cy - cellSize * 0.5f + pad,
                cx + cellSize * 0.5f - pad, cy + cellSize * 0.5f - pad);
        fillPaint.setColor((pal.primary & 0x00FFFFFF) | 0x26000000);
        canvas.drawRoundRect(tempRect, cellSize * 0.12f, cellSize * 0.12f, fillPaint);
        strokePaint.setColor(0xEEFACC15);
        strokePaint.setStrokeWidth(Math.max(2f, cellSize * 0.07f));
        canvas.drawRoundRect(tempRect, cellSize * 0.12f, cellSize * 0.12f, strokePaint);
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
        drawTri(canvas, r, t, r, b, cx, cy, GameTypes.getPalette(PlayerColor.BLUE).primary);
        drawTri(canvas, l, b, r, b, cx, cy, GameTypes.getPalette(PlayerColor.YELLOW).primary);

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

    private boolean drawTokens(Canvas canvas, long now, float pulse) {
        Set<String> legalSet = new HashSet<>();
        if (canSelectToken) {
            legalSet.addAll(gameState.legalTokenIds);
        }

        // Poses for pawns that are currently moving or sliding.
        Map<String, TweenPose> poses = new HashMap<>();
        long nowMs = SystemClock.uptimeMillis();
        for (Map.Entry<String, Tween> e : tweens.entrySet()) {
            poses.put(e.getKey(), poseOf(e.getValue(), nowMs));
        }

        Map<String, List<TokenState>> groups = new HashMap<>();
        Map<String, Integer> effSteps = new HashMap<>();
        Map<String, Integer> blockadeCounts = new HashMap<>();

        for (PlayerState player : gameState.players) {
            for (TokenState token : player.tokens) {
                TweenPose tp = poses.get(token.id);
                int eff = (tp != null) ? tp.eff
                        : animatedSteps.containsKey(token.id) ? animatedSteps.get(token.id) : token.step;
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
                TweenPose tp = poses.get(token.id);
                boolean isHopping = tp != null;
                if (isHopping) pt = new Point(tp.x, tp.y);
                ClusterLayout layout = LudoBoard.getClusterLayout(g.size(), idxInGroup);
                boolean isLegal = legalSet.contains(token.id);
                Integer tIdx = LudoBoard.getTrackIndex(token.color, eff);
                boolean isBlockade = tIdx != null
                        && gameState.rules.enableBlockades
                        && blockadeCounts.getOrDefault(token.color.id + ":" + tIdx, 0) >= 2;
                float finalScale = (eff == LudoBoard.BASE_STEP) ? (layout.scale * 0.84f) : layout.scale;
                int z = isHopping ? 100 : isLegal ? 60 + idxInGroup : (int) (pt.y * 2f) + idxInGroup;
                hitTargets.add(new RenderedToken(token, pt.x + layout.dx, pt.y + layout.dy,
                        finalScale, isLegal, isHopping, isBlockade, z));
            }
        }

        Collections.sort(hitTargets, Comparator.comparingInt(a -> a.zOrder));

        boolean anyPulse = false;
        PlayerColor activeColor = gameState.players.get(gameState.activePlayerIndex).color;

        for (RenderedToken rt : hitTargets) {
            if (rt.isLegal) anyPulse = true;
            float cx = boardLeft + rt.boardX * cellSize;
            float cy = boardTop + rt.boardY * cellSize;
            float sc = rt.scale;
            if (rt.isHopping) {
                TweenPose tp = poses.get(rt.token.id);
                float lift = (tp != null) ? tp.lift : 0f;
                sc *= 1f + 0.18f * lift;
                cy -= cellSize * 0.34f * lift;
            } else if (rt.isLegal) {
                cy -= cellSize * 0.065f * pulse;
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

    private boolean isTouchOnActiveDice(float tx, float ty) {
        if (!canRollOnBoard || rolling || gameState == null || gameState.phase != GamePhase.AWAITING_ROLL) {
            return false;
        }
        PlayerColor activeColor = gameState.players.get(gameState.activePlayerIndex).color;
        RectF hit = houseDiceHitRects.get(activeColor);
        return hit != null && hit.contains(tx, ty);
    }

    @Nullable
    private String findLegalTokenAt(float tx, float ty) {
        if (!canSelectToken || gameState == null) return null;
        String bestId = null;
        float bestDist = cellSize * 0.85f;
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
        return bestId;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (gameState == null) return super.onTouchEvent(event);
        float tx = event.getX();
        float ty = event.getY();

        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            boolean interactive = isTouchOnActiveDice(tx, ty) || findLegalTokenAt(tx, ty) != null;
            if (interactive) {
                ViewParent parent = getParent();
                if (parent != null) {
                    parent.requestDisallowInterceptTouchEvent(true);
                }
            }
            return true;
        }

        if (event.getAction() == MotionEvent.ACTION_UP) {
            if (isTouchOnActiveDice(tx, ty) && diceListener != null) {
                PlayerColor activeColor = gameState.players.get(gameState.activePlayerIndex).color;
                performClick();
                diceListener.onDiceClicked(activeColor);
                return true;
            }
            String bestId = findLegalTokenAt(tx, ty);
            if (bestId != null && listener != null) {
                performClick();
                listener.onTokenClicked(bestId);
                return true;
            }
        }

        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
