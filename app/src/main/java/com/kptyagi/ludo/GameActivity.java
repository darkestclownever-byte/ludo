package com.kptyagi.ludo;

import android.app.AlertDialog;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.kptyagi.ludo.game.GameTypes;
import com.kptyagi.ludo.game.GameTypes.BoardMode;
import com.kptyagi.ludo.game.GameTypes.CapturedToken;
import com.kptyagi.ludo.game.GameTypes.ColorPalette;
import com.kptyagi.ludo.game.GameTypes.GamePhase;
import com.kptyagi.ludo.game.GameTypes.GameState;
import com.kptyagi.ludo.game.GameTypes.LogEntry;
import com.kptyagi.ludo.game.GameTypes.MoveResult;
import com.kptyagi.ludo.game.GameTypes.PlayerColor;
import com.kptyagi.ludo.game.GameTypes.PlayerKind;
import com.kptyagi.ludo.game.GameTypes.PlayerState;
import com.kptyagi.ludo.game.GameTypes.RollResult;
import com.kptyagi.ludo.game.GameTypes.TableTheme;
import com.kptyagi.ludo.game.GameTypes.TokenState;
import com.kptyagi.ludo.game.GameTypes.UserPreferences;
import com.kptyagi.ludo.game.LudoAI;
import com.kptyagi.ludo.game.LudoBoard;
import com.kptyagi.ludo.game.LudoEngine;
import com.kptyagi.ludo.game.SoundManager;
import com.kptyagi.ludo.game.StorageManager;
import com.kptyagi.ludo.ui.ConfettiView;
import com.kptyagi.ludo.ui.DialogHelper;
import com.kptyagi.ludo.ui.DiceView;
import com.kptyagi.ludo.ui.LudoBoardView;

import java.util.List;

/**
 * Main interactive Ludo game activity hosting the custom Canvas board,
 * tactile die, step-by-step hop animations, AI turn scheduler, SFX, and standings.
 */
public class GameActivity extends AppCompatActivity {

    public static final String EXTRA_RESUME = "extra_resume";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private StorageManager storage;
    private SoundManager sound;
    private UserPreferences prefs;
    private GameState gameState;

    private FrameLayout rootLayout;
    private LudoBoardView boardView;
    private DiceView diceView;
    private ConfettiView confettiView;
    private LinearLayout controlPanel;
    private View turnDot;
    private TextView tvTurnMeta;
    private TextView tvActiveName;
    private TextView tvActiveHint;
    private TextView tvLastLog;
    private TextView tvToast;
    private Button btnRoll;
    private Button btnStandings;
    private Button btnMute;

    private TextView seatRed;
    private TextView seatGreen;
    private TextView seatBlue;
    private TextView seatYellow;

    private boolean rolling = false;
    private boolean animating = false;
    private boolean busy = false;
    private int lastDisplayedDice = 6;
    private int toastToken = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_game);

        storage = new StorageManager(this);
        sound = new SoundManager();
        prefs = storage.loadPreferences();
        sound.setEnabled(prefs.soundEnabled);

        bindViews();

        boolean resume = getIntent().getBooleanExtra(EXTRA_RESUME, false);
        GameState loaded = resume ? storage.loadSavedGame() : null;
        if (loaded != null) {
            gameState = loaded;
            lastDisplayedDice = loaded.diceValue != null ? loaded.diceValue : 6;
        } else {
            gameState = LudoEngine.createGame(storage.loadSetupPlayers(), storage.loadSetupRules());
            storage.saveGame(gameState);
        }

        applyTheme();
        renderAll();
        scheduleAIIfNeeded();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (gameState != null && gameState.phase != GamePhase.FINISHED) {
            storage.saveGame(gameState);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        sound.release();
    }

    private void bindViews() {
        rootLayout = findViewById(R.id.game_root);
        boardView = findViewById(R.id.board_view);
        diceView = findViewById(R.id.dice_view);
        confettiView = findViewById(R.id.confetti_view);
        controlPanel = findViewById(R.id.panel_controls);
        turnDot = findViewById(R.id.view_turn_dot);
        tvTurnMeta = findViewById(R.id.tv_turn_meta);
        tvActiveName = findViewById(R.id.tv_active_name);
        tvActiveHint = findViewById(R.id.tv_active_hint);
        tvLastLog = findViewById(R.id.tv_last_log);
        tvToast = findViewById(R.id.tv_toast);
        btnRoll = findViewById(R.id.btn_roll);
        btnStandings = findViewById(R.id.btn_standings);
        btnMute = findViewById(R.id.btn_mute);

        seatRed = findViewById(R.id.tv_seat_red);
        seatGreen = findViewById(R.id.tv_seat_green);
        seatBlue = findViewById(R.id.tv_seat_blue);
        seatYellow = findViewById(R.id.tv_seat_yellow);

        boardView.setOnTokenClickListener(this::performMove);
        diceView.setOnClickListener(v -> performRoll());
        btnRoll.setOnClickListener(v -> performRoll());

        btnStandings.setOnClickListener(v -> showStandings());

        btnMute.setOnClickListener(v -> {
            prefs.soundEnabled = !prefs.soundEnabled;
            sound.setEnabled(prefs.soundEnabled);
            storage.savePreferences(prefs);
            renderAll();
        });

        findViewById(R.id.btn_theme).setOnClickListener(v -> {
            prefs.theme = (prefs.theme == TableTheme.DAYLIGHT) ? TableTheme.EMERALD : TableTheme.DAYLIGHT;
            storage.savePreferences(prefs);
            applyTheme();
            renderAll();
        });

        findViewById(R.id.btn_guide).setOnClickListener(v ->
                DialogHelper.showGuideDialog(this, prefs, storage.loadStats(), new DialogHelper.SettingsCallback() {
                    @Override
                    public void onPrefsChanged(UserPreferences updated) {
                        prefs = updated;
                        sound.setEnabled(prefs.soundEnabled);
                        storage.savePreferences(prefs);
                        applyTheme();
                        renderAll();
                    }

                    @Override
                    public void onResetStats() {
                        storage.resetStats();
                    }
                }));

        findViewById(R.id.btn_restart).setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Restart Match?")
                .setMessage("Start a fresh match with the same players and rules?")
                .setPositiveButton("Restart", (d, w) -> restartMatch())
                .setNegativeButton("Cancel", null)
                .show());

        findViewById(R.id.btn_home).setOnClickListener(v -> finish());
    }

    private void restartMatch() {
        handler.removeCallbacksAndMessages(null);
        confettiView.clear();
        boardView.clearAnimatedSteps();
        rolling = false;
        animating = false;
        busy = false;
        lastDisplayedDice = 6;
        gameState = LudoEngine.createGame(storage.loadSetupPlayers(), storage.loadSetupRules());
        storage.saveGame(gameState);
        renderAll();
        scheduleAIIfNeeded();
    }

    private void applyTheme() {
        boolean emerald = (prefs.theme == TableTheme.EMERALD);
        rootLayout.setBackgroundResource(emerald ? R.drawable.bg_table_emerald : R.drawable.bg_table_daylight);
        int cardRes = emerald ? R.drawable.bg_card_emerald : R.drawable.bg_card_daylight;
        int ink = emerald ? 0xFFF6F0E1 : 0xFF2B1D12;
        int muted = emerald ? 0xFFBFD0C6 : 0xFF6E5844;

        ((TextView) findViewById(R.id.tv_game_title)).setTextColor(ink);
        tvTurnMeta.setTextColor(muted);
        tvActiveName.setTextColor(ink);
        tvActiveHint.setTextColor(muted);
        tvLastLog.setTextColor(muted);
        tvLastLog.setBackgroundResource(cardRes);
        controlPanel.setBackgroundResource(cardRes);

        int[] iconBtns = {R.id.btn_mute, R.id.btn_theme, R.id.btn_guide, R.id.btn_restart, R.id.btn_home};
        for (int id : iconBtns) {
            Button b = findViewById(id);
            b.setBackgroundResource(cardRes);
            b.setTextColor(ink);
        }
    }

    private int dp(int val) {
        return Math.round(val * getResources().getDisplayMetrics().density);
    }

    private void renderAll() {
        if (gameState == null) return;
        PlayerState active = LudoEngine.getActivePlayer(gameState);
        ColorPalette activePal = GameTypes.getPalette(active.color);
        boolean emerald = (prefs.theme == TableTheme.EMERALD);

        String modeLabel = (gameState.rules.mode == BoardMode.QUICK ? "Quick Blitz" : "Classic")
                + (gameState.rules.enableBlockades ? " · Blockades" : "");
        tvTurnMeta.setText(modeLabel + " · Turn " + gameState.turnNumber);

        btnMute.setText(prefs.soundEnabled ? "♪" : "✕");
        btnStandings.setVisibility(gameState.rankings.isEmpty() ? View.GONE : View.VISIBLE);

        // Update 2x2 seat cards
        updateSeat(seatRed, PlayerColor.RED, active.color, emerald);
        updateSeat(seatGreen, PlayerColor.GREEN, active.color, emerald);
        updateSeat(seatBlue, PlayerColor.BLUE, active.color, emerald);
        updateSeat(seatYellow, PlayerColor.YELLOW, active.color, emerald);

        boolean canHumanRoll = active.kind == PlayerKind.HUMAN
                && gameState.phase == GamePhase.AWAITING_ROLL
                && !rolling && !animating;
        boolean canSelectToken = active.kind == PlayerKind.HUMAN
                && gameState.phase == GamePhase.AWAITING_MOVE
                && !rolling && !animating;

        boardView.setGameState(gameState, canSelectToken);

        int diceShown = gameState.diceValue != null ? gameState.diceValue : lastDisplayedDice;
        diceView.setDiceState(diceShown, rolling, canHumanRoll, active.color);

        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(activePal.primary);
        turnDot.setBackground(dotBg);

        String streak = (gameState.rules.tripleSixForfeit && gameState.consecutiveSixes > 0)
                ? "  [" + gameState.consecutiveSixes + "×6]"
                : "";
        tvActiveName.setText(active.name + streak);

        if (gameState.phase == GamePhase.FINISHED) {
            tvActiveHint.setText("Match complete!");
        } else if (rolling) {
            tvActiveHint.setText("Rolling dice...");
        } else if (active.kind == PlayerKind.AI) {
            tvActiveHint.setText("Bot is thinking...");
        } else if (gameState.phase == GamePhase.AWAITING_MOVE) {
            tvActiveHint.setText("Tap a glowing pawn to move " + gameState.diceValue);
        } else {
            tvActiveHint.setText("Tap dice or ROLL");
        }

        btnRoll.setVisibility(canHumanRoll ? View.VISIBLE : View.GONE);
        GradientDrawable ctrlBg = new GradientDrawable();
        ctrlBg.setColor(emerald ? 0xFF15352A : 0xFFFFFBF4);
        ctrlBg.setCornerRadius(dp(16));
        ctrlBg.setStroke(dp(gameState.phase != GamePhase.FINISHED ? 2 : 1),
                gameState.phase != GamePhase.FINISHED ? activePal.primary : (emerald ? 0x40D4AF37 : 0x3378522D));
        controlPanel.setBackground(ctrlBg);

        if (!gameState.log.isEmpty()) {
            LogEntry latest = gameState.log.get(gameState.log.size() - 1);
            tvLastLog.setText(latest.text);
        }
    }

    private void updateSeat(TextView tv, PlayerColor color, PlayerColor activeColor, boolean emerald) {
        PlayerState found = null;
        for (PlayerState p : gameState.players) {
            if (p.color == color) {
                found = p;
                break;
            }
        }
        ColorPalette pal = GameTypes.getPalette(color);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(11));

        if (found == null) {
            tv.setText(color.label + " — Off");
            tv.setAlpha(0.45f);
            tv.setTextColor(emerald ? 0xFFBFD0C6 : 0xFF6E5844);
            bg.setColor(emerald ? 0xFF0E251D : 0xFFEBE0CC);
            bg.setStroke(dp(1), 0x33888888);
            tv.setBackground(bg);
            return;
        }

        tv.setAlpha(1f);
        int finished = 0;
        for (TokenState t : found.tokens) {
            if (t.step == LudoBoard.FINISH_STEP) finished += 1;
        }
        String suffix = found.rank != null
                ? ("  #" + found.rank)
                : ("  " + finished + "/" + found.tokens.size());
        String botMark = found.kind == PlayerKind.AI ? " [Bot]" : "";
        tv.setText("● " + found.name + botMark + suffix);
        tv.setTextColor(emerald ? 0xFFF6F0E1 : 0xFF2B1D12);

        boolean isActive = (color == activeColor && gameState.phase != GamePhase.FINISHED);
        bg.setColor(emerald ? (isActive ? 0xFF1D4637 : 0xFF15352A) : (isActive ? pal.soft : 0xFFFFFBF4));
        bg.setStroke(dp(isActive ? 2 : 1), isActive ? pal.primary : (emerald ? 0x40D4AF37 : 0x3378522D));
        tv.setBackground(bg);
    }

    private void showToast(String text, int bgColor, long durationMs) {
        final int token = ++toastToken;
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(24));
        bg.setStroke(dp(1), 0x66FFF8DC);
        tvToast.setBackground(bg);
        tvToast.setText(text);
        tvToast.setVisibility(View.VISIBLE);

        handler.postDelayed(() -> {
            if (toastToken == token) {
                tvToast.setVisibility(View.GONE);
            }
        }, durationMs);
    }

    private void performRoll() {
        if (gameState == null || gameState.phase != GamePhase.AWAITING_ROLL || busy) return;
        busy = true;
        rolling = true;
        sound.playDiceRoll();
        renderAll();

        final int rolled = LudoEngine.rollFairDie();
        float speed = prefs.fastAnimations ? 0.52f : 1f;
        long tumbleMs = Math.round(580 * speed);

        handler.postDelayed(() -> {
            if (gameState == null || gameState.phase != GamePhase.AWAITING_ROLL) {
                rolling = false;
                busy = false;
                return;
            }
            String rollerName = LudoEngine.getActivePlayer(gameState).name;
            RollResult res = LudoEngine.applyRoll(gameState, rolled);
            lastDisplayedDice = res.dice;
            rolling = false;
            sound.playDiceSettle(res.dice);

            if (res.tripleSixForfeited) {
                sound.playTripleSix();
                showToast("Three 6s in a row — turn forfeited!", 0xEEB91C1C, 2200L);
                gameState = res.state;
                storage.saveGame(gameState);
                renderAll();
                handler.postDelayed(() -> {
                    busy = false;
                    scheduleAIIfNeeded();
                }, Math.round(450 * speed));
                return;
            }

            if (res.noMovesSkipped) {
                sound.playSkip();
                showToast(rollerName + " rolled " + res.dice + " — no moves", 0xEB2B1D12, 1600L);
                renderAll();
                handler.postDelayed(() -> {
                    gameState = res.state;
                    storage.saveGame(gameState);
                    busy = false;
                    renderAll();
                    scheduleAIIfNeeded();
                }, Math.round(500 * speed));
                return;
            }

            gameState = res.state;
            storage.saveGame(gameState);
            busy = false;
            renderAll();

            if (res.dice == 6) {
                showToast("Six! Bonus roll after moving.", 0xF0CA8A04, 1700L);
            }

            PlayerState activeAfter = LudoEngine.getActivePlayer(gameState);
            if (activeAfter.kind == PlayerKind.HUMAN
                    && prefs.autoMoveSingle
                    && LudoEngine.areLegalMovesEquivalent(gameState)) {
                final String expectedGameId = gameState.id;
                final int expectedTurn = gameState.turnNumber;
                final int expectedSixes = gameState.consecutiveSixes;
                final String chosenId = res.legalTokenIds.get(0);
                handler.postDelayed(() -> {
                    if (!busy
                            && gameState != null
                            && gameState.id.equals(expectedGameId)
                            && gameState.phase == GamePhase.AWAITING_MOVE
                            && gameState.turnNumber == expectedTurn
                            && gameState.consecutiveSixes == expectedSixes) {
                        performMove(chosenId);
                    }
                }, Math.round(360 * speed));
            } else {
                scheduleAIIfNeeded();
            }
        }, tumbleMs);
    }

    private void performMove(String tokenId) {
        if (gameState == null || gameState.phase != GamePhase.AWAITING_MOVE || busy) return;
        if (!gameState.legalTokenIds.contains(tokenId)) return;

        busy = true;
        animating = true;

        final String moverName = LudoEngine.getActivePlayer(gameState).name;
        final MoveResult res = LudoEngine.applyMove(gameState, tokenId);
        float speed = prefs.fastAnimations ? 0.55f : 1f;
        long hopMs = Math.round(160 * speed);
        List<Integer> steps = res.pathSteps;

        renderAll();

        if (steps.isEmpty()) {
            finishMoveAnimation(moverName, res, speed);
            return;
        }

        for (int i = 0; i < steps.size(); i++) {
            final int idx = i;
            final int stepVal = steps.get(i);
            handler.postDelayed(() -> {
                boardView.setHoppingState(tokenId, (idx % 2 == 0) ? 1f : 0.72f);
                boardView.setAnimatedStep(tokenId, stepVal);
                if (!res.enteredBoard) {
                    sound.playHop(idx);
                }
                if (idx == steps.size() - 1) {
                    handler.postDelayed(() -> finishMoveAnimation(moverName, res, speed), Math.round(130 * speed));
                }
            }, idx * hopMs);
        }
    }

    private void finishMoveAnimation(String moverName, MoveResult res, float speed) {
        if (!res.capturedTokens.isEmpty()) {
            sound.playCapture();
            boardView.triggerCaptureBurst(res.color, res.toStep);
            showToast("Captured! Bonus roll earned!", 0xEEB91C1C, 2200L);
            for (CapturedToken victim : res.capturedTokens) {
                boardView.setAnimatedStep(victim.id, LudoBoard.BASE_STEP);
            }
        } else if (res.finishedToken) {
            sound.playFinish();
            String msg = res.playerWonRank != null
                    ? moverName + " finished #" + res.playerWonRank + "!"
                    : "Safely home! Bonus roll!";
            showToast(msg, 0xF0CA8A04, 2200L);
        } else if (res.enteredBoard) {
            sound.playEnter();
        } else if (res.enteredSafe) {
            sound.playSafe();
            showToast("Safe star reached!", 0xEE15803C, 1500L);
        }

        handler.postDelayed(() -> {
            gameState = res.state;
            boardView.clearAnimatedSteps();
            animating = false;
            busy = false;

            if (res.gameOver) {
                storage.clearSavedGame();
                storage.recordFinishedGame(gameState);
                sound.playVictory();
                confettiView.launch();
                renderAll();
                handler.postDelayed(this::showStandings, 300L);
            } else {
                if (res.playerWonRank != null && res.playerWonRank == 1) {
                    storage.recordFinishedGame(gameState);
                    sound.playVictory();
                    confettiView.launch();
                }
                storage.saveGame(gameState);
                renderAll();
                scheduleAIIfNeeded();
            }
        }, Math.round(res.capturedTokens.isEmpty() ? 60 * speed : 220 * speed));
    }

    private void scheduleAIIfNeeded() {
        if (gameState == null || gameState.phase == GamePhase.FINISHED || busy) return;
        PlayerState active = LudoEngine.getActivePlayer(gameState);
        if (active.kind != PlayerKind.AI) return;

        float speed = prefs.fastAnimations ? 0.5f : 1f;
        if (gameState.phase == GamePhase.AWAITING_ROLL) {
            handler.postDelayed(() -> {
                if (!busy && gameState != null && gameState.phase == GamePhase.AWAITING_ROLL
                        && LudoEngine.getActivePlayer(gameState).kind == PlayerKind.AI) {
                    performRoll();
                }
            }, Math.round(520 * speed));
        } else if (gameState.phase == GamePhase.AWAITING_MOVE) {
            handler.postDelayed(() -> {
                if (!busy && gameState != null && gameState.phase == GamePhase.AWAITING_MOVE
                        && LudoEngine.getActivePlayer(gameState).kind == PlayerKind.AI) {
                    String pick = LudoAI.chooseAIMove(gameState);
                    performMove(pick);
                }
            }, Math.round(500 * speed));
        }
    }

    private void showStandings() {
        if (gameState == null) return;
        DialogHelper.showStandingsDialog(this, gameState, new DialogHelper.StandingsCallback() {
            @Override
            public void onPlayAgain() {
                restartMatch();
            }

            @Override
            public void onOpenSetup() {
                finish();
            }
        });
    }
}
