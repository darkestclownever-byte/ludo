package com.kptyagi.ludo;

import android.app.AlertDialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Window;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import android.os.Handler;
import android.os.SystemClock;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.util.TypedValue;
import android.view.View;
import android.animation.ValueAnimator;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.kptyagi.ludo.game.GameTypes;
import com.kptyagi.ludo.game.GameTypes.BoardMode;
import com.kptyagi.ludo.game.BotRoster;
import com.kptyagi.ludo.game.GameTypes.LifetimeStats;
import com.kptyagi.ludo.game.GameTypes.CapturedToken;
import com.kptyagi.ludo.game.GameTypes.ColorPalette;
import com.kptyagi.ludo.game.GameTypes.GamePhase;
import com.kptyagi.ludo.game.GameTypes.GameState;
import com.kptyagi.ludo.game.GameTypes.LogEntry;
import com.kptyagi.ludo.game.GameTypes.LogKind;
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
import com.google.android.gms.ads.AdView;
import com.kptyagi.ludo.ads.AdManager;
import com.kptyagi.ludo.game.StorageManager;
import com.kptyagi.ludo.online.OnlineSession;
import com.kptyagi.ludo.ui.ConfettiView;
import com.kptyagi.ludo.ui.PlayerCardDialog;
import com.kptyagi.ludo.ui.SeatCountdownDrawable;
import com.kptyagi.ludo.ui.DialogHelper;
import com.kptyagi.ludo.ui.DiceView;
import com.kptyagi.ludo.ui.LudoBoardView;
import com.kptyagi.ludo.auth.AuthManager;
import com.kptyagi.ludo.voice.VoiceChatManager;
import com.kptyagi.ludo.voice.VoiceOverlayController;
import com.kptyagi.ludo.voice.LiveVoice;

import android.Manifest;
import android.app.AlertDialog;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Main interactive Ludo game activity hosting the custom Canvas board (with per-house
 * player names & dice), synced thumb Roll deck, recent rolls strip, scorecard, match stats,
 * live match feed, step-by-step hop animations, AI turn scheduler, SFX, and standings.
 */
public class GameActivity extends AppCompatActivity {

    public static final String EXTRA_RESUME = "extra_resume";
    /** Set by LobbyActivity when a server-matched online game starts. */
    public static final String EXTRA_ONLINE = "extra_online";
    /** Set by LobbyActivity when an online search falls back to a bot match. Counts as online for bot stats. */
    public static final String EXTRA_BOT_FALLBACK = "extra_bot_fallback";
    private static final int MAX_RECENT_ROLLS = 8;
    private static final int MAX_FEED_ROWS = 6;
    private static final Pattern ROLL_PATTERN = Pattern.compile("rolled ([1-6])");

    private static final class RecentRoll {
        final PlayerColor color;
        final int value;

        RecentRoll(PlayerColor color, int value) {
            this.color = color;
            this.value = value;
        }
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timerRunnable = new Runnable() {
        @Override
        public void run() {
            if (gameState != null && gameState.phase != GamePhase.FINISHED) {
                updateHeaderTimer();
                checkTurnTimer();
                handler.postDelayed(this, 1000L);
            }
        }
    };

    private StorageManager storage;
    private SoundManager sound;
    private UserPreferences prefs;
    private GameState gameState;

    private final Map<PlayerColor, Integer> lastDiceByColor = new EnumMap<>(PlayerColor.class);
    private final List<RecentRoll> recentRolls = new ArrayList<>();

    private FrameLayout rootLayout;
    private LudoBoardView boardView;
    private FrameLayout boardFrame;
    private final VoiceChatManager voiceChat = new VoiceChatManager();
    private VoiceOverlayController voiceOverlay;
    private LiveVoice liveVoice; // live voice between online phones through the LiveKit SFU
    private final java.util.Map<PlayerColor, com.kptyagi.ludo.ui.DiceView> seatDice = new java.util.EnumMap<>(PlayerColor.class);
    private boolean voiceStartPending = false; // waiting for the mic permission answer before voice starts
    private final ActivityResultLauncher<String> micPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                voiceChat.setMicPermissionGranted(granted);
                if (voiceStartPending) {
                    // Voice starts only after the answer, so the audio device is created with the permission known.
                    voiceStartPending = false;
                    if (!granted) {
                        android.widget.Toast.makeText(this, R.string.mic_permission_denied,
                                android.widget.Toast.LENGTH_LONG).show();
                    }
                } else if (granted) {
                    voiceChat.toggleMic();
                } else {
                    android.widget.Toast.makeText(this, R.string.mic_permission_denied,
                            android.widget.Toast.LENGTH_LONG).show();
                }
            });
    private DiceView diceView;
    private ConfettiView confettiView;

    private LinearLayout panelTurnBanner;
    private LinearLayout panelRecentRolls;
    private LinearLayout panelControls;
    private LinearLayout panelMatchStats;
    private LinearLayout panelFeed;

    private View viewBannerDot;
    private View turnDot;
    private TextView tvGameTitle;
    private TextView tvTurnMeta;
    private TextView tvBannerTitle;
    private TextView tvBannerSubtitle;
    private TextView tvStreakBadge;
    private TextView tvTurnChip;
    private TextView tvRollsLabel;
    private LinearLayout llRecentRolls;
    private TextView tvLeaderChip;

    private TextView tvActiveName;
    private TextView tvActiveHint;
    private Button btnRoll;
    private Button btnStandings;
    private Button btnMute;
    private TextView tvToast;

    private LinearLayout cardSeatRed;
    private LinearLayout seatRowTop;
    private LinearLayout seatRowBottom;
    private PlayerColor appliedSeatFor = null;
    private boolean appliedSeatSet = false;
    private LinearLayout cardSeatGreen;
    private LinearLayout cardSeatBlue;
    private LinearLayout cardSeatYellow;
    private TextView tvSeatRedTop;
    private TextView tvSeatRedSub;
    private TextView tvSeatRedStatus;
    private TextView tvSeatGreenTop;
    private TextView tvSeatGreenSub;
    private TextView tvSeatGreenStatus;
    private TextView tvSeatBlueTop;
    private TextView tvSeatBlueSub;
    private TextView tvSeatBlueStatus;
    private TextView tvSeatYellowTop;
    private TextView tvSeatYellowSub;
    private TextView tvSeatYellowStatus;

    private TextView tvStatTurns;
    private TextView tvStatTurnsLbl;
    private TextView tvStatRolls;
    private TextView tvStatRollsLbl;
    private TextView tvStatSixes;
    private TextView tvStatSixesLbl;
    private TextView tvStatCaptures;
    private TextView tvStatCapturesLbl;

    private TextView tvFeedHeader;
    private TextView tvFeedRules;
    private LinearLayout llFeedEntries;

    private boolean rolling = false;

    // ---- online match state -------------------------------------------------
    private boolean online = false;
    private boolean countBotStats = false;
    private AdView adBanner;
    private PlayerColor myColor = null;
    /** Server player id -> seat color for this match. */
    private final Map<Integer, PlayerColor> seatColor = new HashMap<>();
    /** Remote roll/move messages waiting until the local board is idle. */
    private final ArrayDeque<JSONObject> remoteQueue = new ArrayDeque<>();
    private boolean drainScheduled = false;
    /** Set when the server ends the match because a player left. */
    private boolean aborted = false;
    private AlertDialog abortDialog;
    private final OnlineSession.Sink gameSink = new OnlineSession.Sink() {
        @Override
        public void onConnected() {
        }

        @Override
        public void onMessage(JSONObject msg) {
            runOnUiThread(() -> handleOnlineMessage(msg));
        }

        @Override
        public void onDisconnected(String reason) {
            runOnUiThread(() -> {
                if (online && !isFinishing()) {
                    showToast("Connection lost. Match paused.", 0xEEB91C1C, 3000L);
                }
            });
        }
    };
    private boolean animating = false;
    // Turn clock: a human has TURN_LIMIT_MS to roll or move. Running out counts as a strike.
    private static final long TURN_LIMIT_MS = 15_000L;
    private long turnKey = -1L;
    private long turnDeadlineMs = 0L;
    private int autoTurnNumber = -1; // turn whose human was played by the computer after a timeout
    // Captured pawn slides back to base: time = BASE + PER_CELL * distance (in board cells).
    private long captureSlideMaxMs = 0L;
    private static final long CAPTURE_SLIDE_BASE_MS = 200L;
    private static final long CAPTURE_SLIDE_PER_CELL_MS = 60L;

    private long captureSlideMs(PlayerColor color, int fromStep, int slot, float speed) {
        LudoBoard.Point from = LudoBoard.getTokenBoardPoint(color, fromStep, slot);
        LudoBoard.Point base = LudoBoard.getTokenBoardPoint(color, LudoBoard.BASE_STEP, slot);
        float cells = (float) Math.hypot(from.x - base.x, from.y - base.y);
        return Math.round((CAPTURE_SLIDE_BASE_MS + CAPTURE_SLIDE_PER_CELL_MS * cells) * speed);
    }
    private boolean busy = false;
    private int lastDisplayedDice = 6;
    private int toastToken = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_game);
        enterImmersive();

        storage = new StorageManager(this);
        sound = new SoundManager(this);
        prefs = storage.loadPreferences();
        sound.setEnabled(prefs.soundEnabled);

        bindViews();

        online = getIntent().getBooleanExtra(EXTRA_ONLINE, false);
        // Bot stats only count for online-battle matches, never for Offline Battle.
        countBotStats = online || getIntent().getBooleanExtra(EXTRA_BOT_FALLBACK, false);
        boolean resume = getIntent().getBooleanExtra(EXTRA_RESUME, false);
        GameState loaded = (resume && !online) ? storage.loadSavedGame() : null;
        if (online) {
            gameState = buildOnlineGame();
            if (gameState == null) {
                finish();
                return;
            }
            OnlineSession.attachGame(gameSink);
        } else if (loaded != null) {
            gameState = loaded;
            lastDisplayedDice = loaded.diceValue != null ? loaded.diceValue : 6;
            seedHistoryFromLog(loaded);
        } else {
            gameState = LudoEngine.createGame(storage.loadSetupPlayers(), storage.loadSetupRules());
            persistGame();
        }
        lastDisplayedDice = gameState.diceValue != null ? gameState.diceValue : 6;

        applyTheme();
        initVoiceChat();

        adBanner = findViewById(R.id.ad_banner);
        AdManager.init(this);
        AdManager.loadBanner(adBanner);
        AdManager.preloadInterstitial(this);
        renderAll();
        scheduleAIIfNeeded();
    }

    /** Builds the mic / per-player speaker controls inside each seat card. */
    private void initVoiceChat() {
        if (voiceOverlay != null) voiceOverlay.detach();
        java.util.List<PlayerColor> colors = new java.util.ArrayList<>();
        PlayerColor local = online ? myColor : null;
        for (com.kptyagi.ludo.game.GameTypes.PlayerState ps : gameState.players) {
            colors.add(ps.color);
            if (local == null && ps.kind == PlayerKind.HUMAN) local = ps.color;
        }
        voiceChat.setParticipants(colors, local);
        java.util.Map<PlayerColor, android.view.ViewGroup> seatSlots = new java.util.EnumMap<>(PlayerColor.class);
        seatSlots.put(PlayerColor.RED, findViewById(R.id.voice_seat_red));
        seatSlots.put(PlayerColor.GREEN, findViewById(R.id.voice_seat_green));
        seatSlots.put(PlayerColor.YELLOW, findViewById(R.id.voice_seat_yellow));
        seatSlots.put(PlayerColor.BLUE, findViewById(R.id.voice_seat_blue));
        voiceOverlay = new VoiceOverlayController(this, seatSlots, voiceChat,
                this::requestMicPermissionThenToggle);
        voiceOverlay.attach(colors, local);
        if (online && myColor != null && liveVoice == null) {
            liveVoice = new LiveVoice(this, voiceChat, this::colorForIdentity);
            voiceChat.setTransport(liveVoice);
            // Listening works even if the player says no to the mic; the token is requested either way.
            startVoiceRtc();
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                voiceChat.setMicPermissionGranted(true);
            } else {
                voiceStartPending = true;
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
            }
        }
    }

    /** Maps a LiveKit identity (the player id from the server) to that player's seat color. */
    private PlayerColor colorForIdentity(String identity) {
        try {
            return seatColor.get(Integer.parseInt(identity));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Asks the game server for a LiveKit token for this match room. The reply is handled as "voice_token". */
    private void startVoiceRtc() {
        JSONObject m = new JSONObject();
        try {
            m.put("type", "voice_token");
        } catch (Exception ignored) {
            return;
        }
        OnlineSession.send(m);
    }

    private void requestMicPermissionThenToggle() {
        if (voiceChat.hasMicPermission()) {
            voiceChat.toggleMic();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.voice_chat)
                .setMessage(R.string.mic_permission_rationale)
                .setPositiveButton(android.R.string.ok, (d, w) ->
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /**
     * Hide status and navigation bars using the insets controller (works on Android 15+ edge-to-edge,
     * where the old systemUiVisibility flags are ignored). Bars come back only on an edge swipe.
     */
    private void enterImmersive() {
        Window w = getWindow();
        WindowCompat.setDecorFitsSystemWindows(w, false);
        WindowInsetsControllerCompat c = new WindowInsetsControllerCompat(w, w.getDecorView());
        c.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        c.hide(WindowInsetsCompat.Type.statusBars() | WindowInsetsCompat.Type.navigationBars());
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) enterImmersive();
    }

    @Override
    protected void onResume() {
        super.onResume();
        enterImmersive();
        if (adBanner != null) adBanner.resume();
        handler.removeCallbacks(timerRunnable);
        if (gameState != null && gameState.phase != GamePhase.FINISHED) {
            updateHeaderTimer();
            handler.postDelayed(timerRunnable, 1000L);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (adBanner != null) adBanner.pause();
        handler.removeCallbacks(timerRunnable);
        if (gameState != null && gameState.phase != GamePhase.FINISHED) {
            persistGame();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (adBanner != null) adBanner.destroy();
        handler.removeCallbacksAndMessages(null);
        if (online) {
            OnlineSession.detachGame(gameSink);
            if (isFinishing()) OnlineSession.endMatch();
        }
        sound.release();
        if (voiceOverlay != null) voiceOverlay.detach();
        if (liveVoice != null) {
            voiceChat.setTransport(VoiceChatManager.Transport.NONE);
            liveVoice.stop();
            liveVoice = null;
        }
    }

    private void bindViews() {
        rootLayout = findViewById(R.id.game_root);
        boardView = findViewById(R.id.board_view);
        boardFrame = findViewById(R.id.board_frame);
        // Keep the board square (width x width) and let the leftover space sit below it.
        boardFrame.post(() -> {
            LinearLayout.LayoutParams blp = (LinearLayout.LayoutParams) boardFrame.getLayoutParams();
            blp.height = boardFrame.getWidth();
            blp.weight = 0f;
            boardFrame.setLayoutParams(blp);
        });
        diceView = findViewById(R.id.dice_view);
        confettiView = findViewById(R.id.confetti_view);

        panelTurnBanner = findViewById(R.id.panel_turn_banner);
        panelRecentRolls = findViewById(R.id.panel_recent_rolls);
        panelControls = findViewById(R.id.panel_controls);
        panelMatchStats = findViewById(R.id.panel_match_stats);
        panelFeed = findViewById(R.id.panel_feed);

        viewBannerDot = findViewById(R.id.view_banner_dot);
        turnDot = findViewById(R.id.view_turn_dot);
        tvGameTitle = findViewById(R.id.tv_game_title);
        tvTurnMeta = findViewById(R.id.tv_turn_meta);
        tvBannerTitle = findViewById(R.id.tv_banner_title);
        tvBannerSubtitle = findViewById(R.id.tv_banner_subtitle);
        tvStreakBadge = findViewById(R.id.tv_streak_badge);
        tvTurnChip = findViewById(R.id.tv_turn_chip);
        tvRollsLabel = findViewById(R.id.tv_rolls_label);
        llRecentRolls = findViewById(R.id.ll_recent_rolls);
        tvLeaderChip = findViewById(R.id.tv_leader_chip);

        tvActiveName = findViewById(R.id.tv_active_name);
        tvActiveHint = findViewById(R.id.tv_active_hint);
        btnRoll = findViewById(R.id.btn_roll);
        btnStandings = findViewById(R.id.btn_standings);
        btnMute = findViewById(R.id.btn_mute);
        tvToast = findViewById(R.id.tv_toast);

        cardSeatRed = findViewById(R.id.card_seat_red);
        seatRowTop = findViewById(R.id.seat_row_top);
        seatRowBottom = findViewById(R.id.seat_row_bottom);
        cardSeatGreen = findViewById(R.id.card_seat_green);
        cardSeatBlue = findViewById(R.id.card_seat_blue);
        cardSeatYellow = findViewById(R.id.card_seat_yellow);
        tvSeatRedTop = findViewById(R.id.tv_seat_red_top);
        tvSeatRedSub = findViewById(R.id.tv_seat_red_sub);
        tvSeatRedStatus = findViewById(R.id.tv_seat_red_status);
        tvSeatGreenTop = findViewById(R.id.tv_seat_green_top);
        tvSeatGreenSub = findViewById(R.id.tv_seat_green_sub);
        tvSeatGreenStatus = findViewById(R.id.tv_seat_green_status);
        tvSeatBlueTop = findViewById(R.id.tv_seat_blue_top);
        tvSeatBlueSub = findViewById(R.id.tv_seat_blue_sub);
        tvSeatBlueStatus = findViewById(R.id.tv_seat_blue_status);
        tvSeatYellowTop = findViewById(R.id.tv_seat_yellow_top);
        tvSeatYellowSub = findViewById(R.id.tv_seat_yellow_sub);
        tvSeatYellowStatus = findViewById(R.id.tv_seat_yellow_status);

        tvStatTurns = findViewById(R.id.tv_stat_turns);
        tvStatTurnsLbl = findViewById(R.id.tv_stat_turns_lbl);
        tvStatRolls = findViewById(R.id.tv_stat_rolls);
        tvStatRollsLbl = findViewById(R.id.tv_stat_rolls_lbl);
        tvStatSixes = findViewById(R.id.tv_stat_sixes);
        tvStatSixesLbl = findViewById(R.id.tv_stat_sixes_lbl);
        tvStatCaptures = findViewById(R.id.tv_stat_captures);
        tvStatCapturesLbl = findViewById(R.id.tv_stat_captures_lbl);

        tvFeedHeader = findViewById(R.id.tv_feed_header);
        tvFeedRules = findViewById(R.id.tv_feed_rules);
        llFeedEntries = findViewById(R.id.ll_feed_entries);

        boardView.setOnTokenClickListener(this::performMove);
        boardView.setOnDiceClickListener(color -> performRoll());
        diceView.setOnClickListener(v -> performRoll());
        seatDice.put(PlayerColor.RED, findViewById(R.id.dice_seat_red));
        seatDice.put(PlayerColor.GREEN, findViewById(R.id.dice_seat_green));
        seatDice.put(PlayerColor.YELLOW, findViewById(R.id.dice_seat_yellow));
        seatDice.put(PlayerColor.BLUE, findViewById(R.id.dice_seat_blue));
        for (com.kptyagi.ludo.ui.DiceView sd : seatDice.values()) {
            sd.setOnClickListener(v -> performRoll());
        }
        btnRoll.setOnClickListener(v -> performRoll());
        btnStandings.setOnClickListener(v -> showStandings());

        // Tapping a seat opens its player card; standings stay on the Rank button.
        cardSeatRed.setOnClickListener(v -> showSeatCard(PlayerColor.RED));
        cardSeatGreen.setOnClickListener(v -> showSeatCard(PlayerColor.GREEN));
        cardSeatBlue.setOnClickListener(v -> showSeatCard(PlayerColor.BLUE));
        cardSeatYellow.setOnClickListener(v -> showSeatCard(PlayerColor.YELLOW));
        setupSeatRings();
        boardFrame.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, orr, ob) -> applyBoardOrientation());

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

        findViewById(R.id.btn_restart).setOnClickListener(v -> {
            if (online) {
                showToast("Restart is not available in online matches", 0xEB2B1D12, 1600L);
                return;
            }
            new AlertDialog.Builder(this)
                .setTitle("Restart Match?")
                .setMessage("Start a fresh match with the same players and rules?")
                .setPositiveButton("Restart", (d, w) -> restartMatch())
                .setNegativeButton("Cancel", null)
                .show();
        });

        findViewById(R.id.btn_home).setOnClickListener(v -> finish());
    }

    private void seedHistoryFromLog(GameState state) {
        lastDiceByColor.clear();
        recentRolls.clear();
        if (state.log == null) return;

        for (int i = state.log.size() - 1; i >= 0; i--) {
            LogEntry entry = state.log.get(i);
            if (entry.color == null) continue;
            Integer val = null;
            if (entry.kind == LogKind.TRIPLE_SIX) {
                val = 6;
            } else if (entry.kind == LogKind.ROLL || entry.kind == LogKind.SKIP) {
                Matcher m = ROLL_PATTERN.matcher(entry.text);
                if (m.find()) {
                    val = Integer.parseInt(m.group(1));
                }
            }
            if (val != null) {
                if (!lastDiceByColor.containsKey(entry.color)) {
                    lastDiceByColor.put(entry.color, val);
                }
                if (recentRolls.size() < MAX_RECENT_ROLLS) {
                    recentRolls.add(new RecentRoll(entry.color, val));
                }
            }
        }
    }

    private void restartMatch() {
        handler.removeCallbacksAndMessages(null);
        confettiView.clear();
        boardView.clearAnimatedSteps();
        boardView.clearLastMoveHighlight();
        lastDiceByColor.clear();
        recentRolls.clear();
        rolling = false;
        animating = false;
        busy = false;
        lastDisplayedDice = 6;
        gameState = LudoEngine.createGame(storage.loadSetupPlayers(), storage.loadSetupRules());
        persistGame();
        renderAll();
        handler.postDelayed(timerRunnable, 1000L);
        scheduleAIIfNeeded();
    }

    private void applyTheme() {
        boolean emerald = (prefs.theme == TableTheme.EMERALD);
        int cardRes = emerald ? R.drawable.bg_card_emerald : R.drawable.bg_card_daylight;
        int ink = emerald ? 0xFFF6F0E1 : 0xFFF5E6C4;
        int muted = emerald ? 0xFFBFD0C6 : 0xFFC9A96A;

        tvGameTitle.setTextColor(ink);
        tvTurnMeta.setTextColor(muted);
        tvBannerTitle.setTextColor(0xFF3B2500);
        tvBannerSubtitle.setTextColor(0xFF3B2500);
        tvRollsLabel.setTextColor(muted);
        tvLeaderChip.setTextColor(ink);
        tvActiveName.setTextColor(ink);
        tvActiveHint.setTextColor(muted);

        tvStatTurns.setTextColor(ink);
        tvStatRolls.setTextColor(ink);
        tvStatSixes.setTextColor(ink);
        tvStatCaptures.setTextColor(ink);
        tvStatTurnsLbl.setTextColor(muted);
        tvStatRollsLbl.setTextColor(muted);
        tvStatSixesLbl.setTextColor(muted);
        tvStatCapturesLbl.setTextColor(muted);

        tvFeedHeader.setTextColor(ink);
        tvFeedRules.setTextColor(muted);

        panelTurnBanner.setBackgroundResource(R.drawable.bg_gold_pill);
        panelRecentRolls.setBackgroundResource(cardRes);
        panelControls.setBackground(null);
        panelMatchStats.setBackgroundResource(cardRes);
        panelFeed.setBackgroundResource(cardRes);

        int[] iconBtns = {R.id.btn_mute, R.id.btn_guide, R.id.btn_restart};
        for (int id : iconBtns) {
            Button b = findViewById(id);
            if (b != null) {
                b.setBackgroundResource(cardRes);
                b.setTextColor(ink);
            }
        }
    }

    private int dp(int val) {
        return Math.round(val * getResources().getDisplayMetrics().density);
    }

    private String formatElapsed(long startMs, Long endMs) {
        long finish = endMs != null ? endMs : System.currentTimeMillis();
        int totalSec = Math.max(0, (int) ((finish - startMs) / 1000L));
        int mins = totalSec / 60;
        int secs = totalSec % 60;
        return String.format(Locale.US, "%02d:%02d", mins, secs);
    }

    private void updateHeaderTimer() {
        if (gameState == null) return;
        String modeLabel = gameState.rules.mode == BoardMode.QUICK ? "Quick Blitz" : "Classic";
        if (gameState.rules.enableBlockades) modeLabel += " · Wall";
        tvTurnMeta.setText(modeLabel + " · " + formatElapsed(gameState.startedAt, gameState.endedAt));
    }

    private void renderAll() {
        if (gameState == null) return;
        PlayerState active = LudoEngine.getActivePlayer(gameState);
        ColorPalette activePal = GameTypes.getPalette(active.color);
        boolean emerald = (prefs.theme == TableTheme.EMERALD);

        // Seat cards (hearts, names) and board rotation first, so no later step can block them.
        // 4-player seat cards
        updateSeatCountdown(active);
        applyBoardOrientation();
        boardFrame.post(this::applyBoardOrientation); // re-apply once the board has its real size
        updateSeatCard(cardSeatRed, tvSeatRedTop, tvSeatRedSub, tvSeatRedStatus, PlayerColor.RED, active.color, emerald);
        updateSeatCard(cardSeatGreen, tvSeatGreenTop, tvSeatGreenSub, tvSeatGreenStatus, PlayerColor.GREEN, active.color, emerald);
        updateSeatCard(cardSeatBlue, tvSeatBlueTop, tvSeatBlueSub, tvSeatBlueStatus, PlayerColor.BLUE, active.color, emerald);
        updateSeatCard(cardSeatYellow, tvSeatYellowTop, tvSeatYellowSub, tvSeatYellowStatus, PlayerColor.YELLOW, active.color, emerald);

        updateHeaderTimer();
        btnMute.setText(prefs.soundEnabled ? "♪" : "✕");

        boolean canHumanRoll = active.kind == PlayerKind.HUMAN
                && gameState.phase == GamePhase.AWAITING_ROLL
                && !rolling && !animating;
        boolean canSelectToken = active.kind == PlayerKind.HUMAN
                && gameState.phase == GamePhase.AWAITING_MOVE
                && !rolling && !animating;

        // Board view (with per-house names + per-house dice!)
        boardView.setGameState(gameState, canSelectToken);
        boardView.setDiceInfo(lastDiceByColor, rolling, canHumanRoll);

        // Synced big thumb die in bottom control deck
        int diceShown = gameState.diceValue != null
                ? gameState.diceValue
                : (lastDiceByColor.containsKey(active.color) ? lastDiceByColor.get(active.color) : lastDisplayedDice);
        diceView.setDiceState(diceShown, rolling, canHumanRoll, active.color);
        // House dice in each seat card: only the active player's die can be rolled.
        for (java.util.Map.Entry<PlayerColor, com.kptyagi.ludo.ui.DiceView> e : seatDice.entrySet()) {
            PlayerColor c = e.getKey();
            boolean isActiveSeat = (c == active.color);
            Integer last = lastDiceByColor.get(c);
            int shown = last != null ? last : 1;
            e.getValue().setDiceState(shown, rolling && isActiveSeat, canHumanRoll && isActiveSeat, c);
        }

        // Turn banner & control deck dot + accents
        GradientDrawable bannerDotBg = new GradientDrawable();
        bannerDotBg.setShape(GradientDrawable.OVAL);
        bannerDotBg.setColor(activePal.primary);
        viewBannerDot.setBackground(bannerDotBg);

        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(activePal.primary);
        turnDot.setBackground(dotBg);

        String actionHint;
        if (gameState.phase == GamePhase.FINISHED) {
            actionHint = "Match finished! Tap Rank for standings";
        } else if (rolling) {
            actionHint = "Rolling dice...";
        } else if (active.kind == PlayerKind.AI) {
            actionHint = "Bot (" + active.difficulty.label + ") is playing...";
        } else if (gameState.phase == GamePhase.AWAITING_MOVE) {
            actionHint = "Tap a glowing pawn to move " + gameState.diceValue;
        } else {
            actionHint = "Tap " + active.name + "'s house dice or ROLL";
        }

        if (gameState.phase == GamePhase.FINISHED && !gameState.rankings.isEmpty()) {
            PlayerColor winColor = gameState.rankings.get(0);
            String winName = findPlayerName(winColor);
            tvBannerTitle.setText("Champion: " + winName + "!");
        } else {
            tvBannerTitle.setText(active.name + " · " + active.color.label);
        }
        tvBannerSubtitle.setText(actionHint);

        if (gameState.rules.tripleSixForfeit && gameState.consecutiveSixes > 0 && gameState.phase != GamePhase.FINISHED) {
            GradientDrawable streakBg = new GradientDrawable();
            streakBg.setColor(0xFFFACC15);
            streakBg.setCornerRadius(dp(10));
            tvStreakBadge.setBackground(streakBg);
            tvStreakBadge.setText("6×" + gameState.consecutiveSixes);
            tvStreakBadge.setVisibility(View.VISIBLE);
        } else {
            tvStreakBadge.setVisibility(View.GONE);
        }

        GradientDrawable turnChipBg = new GradientDrawable();
        turnChipBg.setColor(activePal.primary);
        turnChipBg.setCornerRadius(dp(10));
        tvTurnChip.setBackground(turnChipBg);
        tvTurnChip.setTextColor(activePal.badgeText);
        tvTurnChip.setText("T" + gameState.turnNumber);

        GradientDrawable bannerBg = new GradientDrawable();
        bannerBg.setColor(emerald ? 0xFF15352A : (gameState.phase != GamePhase.FINISHED ? activePal.soft : 0xFFFFFBF4));
        bannerBg.setCornerRadius(dp(12));
        bannerBg.setStroke(dp(gameState.phase != GamePhase.FINISHED ? 2 : 1),
                gameState.phase != GamePhase.FINISHED ? activePal.primary : (emerald ? 0x40D4AF37 : 0x3378522D));
        panelTurnBanner.setBackground(bannerBg);

        tvActiveName.setText(active.name);
        tvActiveHint.setText(actionHint);
        btnRoll.setVisibility(canHumanRoll ? View.VISIBLE : View.GONE);

        GradientDrawable ctrlBg = new GradientDrawable();
        ctrlBg.setColor(emerald ? 0xFF15352A : 0xFFFFFBF4);
        ctrlBg.setCornerRadius(dp(14));
        ctrlBg.setStroke(dp(gameState.phase != GamePhase.FINISHED ? 2 : 1),
                gameState.phase != GamePhase.FINISHED ? activePal.primary : (emerald ? 0x40D4AF37 : 0x3378522D));
        panelControls.setBackground(ctrlBg);

        // Recent rolls strip & leader chip
        renderRecentRolls(emerald);
        tvLeaderChip.setText(computeLeaderText());


        // Live match totals
        int totalRolls = 0;
        int totalSixes = 0;
        int totalCaptures = 0;
        for (PlayerState p : gameState.players) {
            totalRolls += p.stats.rolls;
            totalSixes += p.stats.sixesRolled;
            totalCaptures += p.stats.captures;
        }
        tvStatTurns.setText(String.valueOf(gameState.turnNumber));
        tvStatRolls.setText(String.valueOf(totalRolls));
        tvStatSixes.setText(String.valueOf(totalSixes));
        tvStatCaptures.setText(String.valueOf(totalCaptures));

        // Active rules chips & live feed
        StringBuilder rulesSb = new StringBuilder();
        rulesSb.append(gameState.rules.tripleSixForfeit ? "Triple-6 ON" : "Triple-6 OFF");
        rulesSb.append(" · ").append(gameState.rules.enableBlockades ? "Blockades ON" : "No Walls");
        rulesSb.append(" · Exact Home");
        tvFeedRules.setText(rulesSb.toString());
        renderMatchFeed(emerald);
    }

    private String findPlayerName(PlayerColor color) {
        for (PlayerState p : gameState.players) {
            if (p.color == color) return p.name;
        }
        return color.label;
    }

    private String computeLeaderText() {
        if (!gameState.rankings.isEmpty()) {
            PlayerColor c = gameState.rankings.get(0);
            return "#1 " + shortName(findPlayerName(c));
        }
        PlayerState best = null;
        int bestScore = -1;
        int bestFinished = 0;
        boolean tied = false;

        for (PlayerState p : gameState.players) {
            int fin = 0;
            int progress = 0;
            for (TokenState t : p.tokens) {
                if (t.step == LudoBoard.FINISH_STEP) fin += 1;
                if (t.step >= 0) progress += (t.step + 1);
            }
            int score = fin * 1000 + progress;
            if (score > bestScore) {
                bestScore = score;
                best = p;
                bestFinished = fin;
                tied = false;
            } else if (score == bestScore) {
                tied = true;
            }
        }
        if (best == null || bestScore == 0) return "Lead: —";
        if (tied) return "Lead: Tie";
        return "Lead: " + shortName(best.name) + " " + bestFinished + "/" + gameState.tokensPerPlayer;
    }

    private String shortName(String name) {
        String clean = name.replace(" (Bot)", "").trim();
        if (clean.length() > 7) return clean.substring(0, 7);
        return clean;
    }

    private void renderRecentRolls(boolean emerald) {
        llRecentRolls.removeAllViews();
        if (recentRolls.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No rolls yet");
            empty.setTextSize(10.5f);
            empty.setTextColor(emerald ? 0xFFBFD0C6 : 0xFFC9A96A);
            llRecentRolls.addView(empty);
            return;
        }
        int showCount = Math.min(7, recentRolls.size());
        for (int i = 0; i < showCount; i++) {
            RecentRoll rr = recentRolls.get(i);
            ColorPalette pal = GameTypes.getPalette(rr.color);
            TextView chip = new TextView(this);
            chip.setText(String.valueOf(rr.value));
            chip.setTextSize(10.5f);
            chip.setTypeface(null, Typeface.BOLD);
            chip.setGravity(Gravity.CENTER);
            chip.setTextColor(pal.badgeText);

            GradientDrawable bg = new GradientDrawable();
            bg.setColor(pal.primary);
            bg.setCornerRadius(dp(6));
            if (i == 0) {
                bg.setStroke(dp(1), 0xFFFACC15);
            }
            chip.setBackground(bg);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(20), dp(20));
            lp.rightMargin = dp(4);
            chip.setLayoutParams(lp);
            chip.setAlpha(i == 0 ? 1f : Math.max(0.55f, 1f - i * 0.08f));
            llRecentRolls.addView(chip);
        }
    }

    private void updateSeatCard(LinearLayout card, TextView topTv, TextView subTv, TextView statusTv,
                                PlayerColor color, PlayerColor activeColor, boolean emerald) {
        PlayerState found = null;
        for (PlayerState p : gameState.players) {
            if (p.color == color) {
                found = p;
                break;
            }
        }
        ColorPalette pal = GameTypes.getPalette(color);

        if (found == null) {
            card.setAlpha(0.45f);
            topTv.setText(color.label + " Off");
            if (statusTv != null) {
                statusTv.setText("● Offline");
                statusTv.setTextColor(0xAAFFFFFF);
            }
            subTv.setText("—");
            return;
        }

        // Eliminated (3 missed turns): name gets an OUT tag and the card is dimmed.
        card.setAlpha(found.eliminated ? 0.6f : 1f);
        topTv.setText(shortName(found.name) + (found.eliminated ? " OUT" : ""));
        boolean darkText = (color == PlayerColor.YELLOW);
        topTv.setTextColor(darkText ? 0xFF3B2500 : 0xFFFFFFFF);

        if (statusTv != null) {
            boolean isWaiting = (found.kind == PlayerKind.HUMAN && online && color != myColor);
            if (found.eliminated) {
                statusTv.setText("● Out");
                statusTv.setTextColor(0xFFFF5555);
            } else {
                String teamTag = gameState.rules.teamMode
                        ? (LudoEngine.teamOf(color) == 0 ? "Team A" : "Team B") : null;
                statusTv.setText(isWaiting ? "● Waiting..." : (teamTag != null ? "● " + teamTag : "● Online"));
                statusTv.setTextColor(isWaiting ? (darkText ? 0xAA3B2500 : 0xCCDDF0) : 0xFF00FF44);
            }
        }

        // Three hearts = three allowed skips. Each timed-out turn greys one heart out.
        android.text.SpannableStringBuilder hearts = new android.text.SpannableStringBuilder();
        for (int i = 0; i < 3; i++) {
            int start = hearts.length();
            hearts.append("\u2665");
            boolean used = i < found.strikes;
            int alive = darkText ? 0xFF3B2500 : 0xFFFFFFFF;
            hearts.setSpan(new android.text.style.ForegroundColorSpan(used ? 0xFF8A8F98 : alive),
                    start, hearts.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (i < 2) hearts.append(" ");
        }
        subTv.setText(hearts);
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        subTv.setVisibility(View.VISIBLE);

        boolean isActive = (color == activeColor && gameState.phase != GamePhase.FINISHED);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{pal.primary, pal.primaryDark});
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(isActive ? 3 : 2), 0xFFF7D774);
        card.setAlpha(isActive ? 1f : 0.88f);
        card.setBackground(bg);
    }

    private void renderMatchFeed(boolean emerald) {
        llFeedEntries.removeAllViews();
        int ink = emerald ? 0xFFF6F0E1 : 0xFFF5E6C4;
        int muted = emerald ? 0xFFBFD0C6 : 0xFFC9A96A;

        if (gameState.log == null || gameState.log.isEmpty()) {
            TextView tv = new TextView(this);
            tv.setText("Match ready! Tap your house dice or ROLL to start.");
            tv.setTextSize(11f);
            tv.setTextColor(muted);
            llFeedEntries.addView(tv);
            return;
        }

        int shown = 0;
        for (int i = gameState.log.size() - 1; i >= 0 && shown < MAX_FEED_ROWS; i--, shown++) {
            LogEntry entry = gameState.log.get(i);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(3);
            row.setLayoutParams(rlp);

            View dot = new View(this);
            GradientDrawable dbg = new GradientDrawable();
            dbg.setShape(GradientDrawable.OVAL);
            dbg.setColor(entry.color != null ? GameTypes.getPalette(entry.color).primary : 0xFFD4AF37);
            dot.setBackground(dbg);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(7), dp(7));
            dlp.rightMargin = dp(6);
            dot.setLayoutParams(dlp);
            row.addView(dot);

            TextView turnTag = new TextView(this);
            turnTag.setText("T" + entry.turn);
            turnTag.setTextSize(9.5f);
            turnTag.setTypeface(null, Typeface.BOLD);
            turnTag.setTextColor(muted);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(dp(26), LinearLayout.LayoutParams.WRAP_CONTENT);
            turnTag.setLayoutParams(tlp);
            row.addView(turnTag);

            TextView msg = new TextView(this);
            msg.setText(entry.text);
            msg.setTextSize(10.8f);
            msg.setMaxLines(2);
            msg.setEllipsize(TextUtils.TruncateAt.END);
            if (shown == 0) {
                msg.setTypeface(null, Typeface.BOLD);
                msg.setTextColor(entry.kind == LogKind.CAPTURE ? 0xFFDC2626
                        : (entry.kind == LogKind.FINISH || entry.kind == LogKind.WIN) ? (emerald ? 0xFFFACC15 : 0xFFB45309)
                        : ink);
            } else {
                msg.setTextColor(muted);
            }
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            msg.setLayoutParams(mlp);
            row.addView(msg);

            llFeedEntries.addView(row);
        }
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
        if (gameState == null || gameState.phase != GamePhase.AWAITING_ROLL || busy || aborted) return;
        if (!isMyTurn()) {
            showNotYourTurn();
            return;
        }
        int rolled = LudoEngine.rollFairDie();
        if (online) {
            JSONObject payload = new JSONObject();
            try {
                payload.put("dice", rolled);
            } catch (Exception ignored) {
            }
            sendOnline("roll", payload);
        }
        startRoll(rolled);
    }

    /** Runs the dice tumble and applies the roll. Used locally and for remote rolls. */
    private void startRoll(final int rolled) {
        busy = true;
        rolling = true;
        sound.playDiceRoll();
        renderAll();

        float speed = prefs.fastAnimations ? 0.52f : 1f;
        long tumbleMs = Math.round(580 * speed);

        handler.postDelayed(() -> {
            if (gameState == null || gameState.phase != GamePhase.AWAITING_ROLL) {
                rolling = false;
                busy = false;
                return;
            }
            PlayerState roller = LudoEngine.getActivePlayer(gameState);
            PlayerColor rollerColor = roller.color;

            RollResult res = LudoEngine.applyRoll(gameState, rolled);
            lastDisplayedDice = res.dice;
            lastDiceByColor.put(rollerColor, res.dice);
            recentRolls.add(0, new RecentRoll(rollerColor, res.dice));
            if (recentRolls.size() > MAX_RECENT_ROLLS) {
                recentRolls.remove(recentRolls.size() - 1);
            }

            rolling = false;
            sound.playDiceSettle(res.dice);

            if (res.tripleSixForfeited) {
                sound.playTripleSix();
                showToast("Three 6s in a row — turn forfeited!", 0xEEB91C1C, 2200L);
                gameState = res.state;
                persistGame();
                renderAll();
                handler.postDelayed(() -> {
                    busy = false;
                    scheduleAIIfNeeded();
                }, Math.round(450 * speed));
                return;
            }

            if (res.noMovesSkipped) {
                sound.playSkip();
                renderAll();
                handler.postDelayed(() -> {
                    gameState = res.state;
                    persistGame();
                    busy = false;
                    renderAll();
                    scheduleAIIfNeeded();
                }, Math.round(500 * speed));
                return;
            }

            gameState = res.state;
            persistGame();
            busy = false;
            renderAll();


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
        if (gameState == null || gameState.phase != GamePhase.AWAITING_MOVE || busy || aborted) return;
        if (!gameState.legalTokenIds.contains(tokenId)) return;
        if (!isMyTurn()) {
            showNotYourTurn();
            return;
        }
        if (online) {
            JSONObject payload = new JSONObject();
            try {
                payload.put("tokenId", tokenId);
            } catch (Exception ignored) {
            }
            sendOnline("move", payload);
        }
        applyMoveLocal(tokenId);
    }

    private void applyMoveLocal(String tokenId) {
        busy = true;
        animating = true;

        final String moverName = LudoEngine.getActivePlayer(gameState).name;
        int moverSlot = 0;
        for (PlayerState ps : gameState.players) {
            for (TokenState ts : ps.tokens) {
                if (ts.id.equals(tokenId)) moverSlot = ts.slot;
            }
        }
        final MoveResult res = LudoEngine.applyMove(gameState, tokenId);
        float speed = prefs.fastAnimations ? 0.55f : 1f;
        long hopMs = Math.round(160 * speed);
        List<Integer> steps = res.pathSteps;

        if (steps.isEmpty()) {
            renderAll();
            finishMoveAnimation(moverName, res, speed);
            return;
        }

        // The board view tweens the pawn smoothly through every cell of the path.
        boardView.startHopAnimation(tokenId, res.color, moverSlot, res.fromStep, steps, hopMs);
        renderAll();

        for (int i = 0; i < steps.size(); i++) {
            final int idx = i;
            handler.postDelayed(() -> {
                if (!res.enteredBoard) {
                    sound.playHop(idx);
                }
            }, idx * hopMs);
        }
        // Land after the last hop, then pause briefly before finishing.
        handler.postDelayed(() -> finishMoveAnimation(moverName, res, speed),
                steps.size() * hopMs + Math.round(130 * speed));
    }

    private void finishMoveAnimation(String moverName, MoveResult res, float speed) {
        boardView.setLastMoveHighlight(res.color, res.toStep);

        if (!res.capturedTokens.isEmpty()) {
            // Each captured pawn slides home over a time based on its distance to base.
            long slideMax = 0L;
            for (CapturedToken victim : res.capturedTokens) {
                int victimSlot = 0;
                for (PlayerState ps : res.state.players) {
                    for (TokenState ts : ps.tokens) {
                        if (ts.id.equals(victim.id)) victimSlot = ts.slot;
                    }
                }
                long slideMs = captureSlideMs(victim.color, victim.fromStep, victimSlot, speed);
                slideMax = Math.max(slideMax, slideMs);
                boardView.startSlideAnimation(victim.id, victim.color, victimSlot, victim.fromStep, slideMs);
            }
            // capture.wav loops while the captured pawns slide home, then stops on arrival.
            sound.startCaptureLoop();
            handler.postDelayed(sound::stopCaptureLoop, slideMax);
            boardView.triggerCaptureBurst(res.color, res.toStep);
            showToast("Captured! Bonus roll earned!", 0xEEB91C1C, 2200L);
            captureSlideMaxMs = slideMax;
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
                if (online) sendOnline("game_over", new JSONObject());
                handler.removeCallbacks(timerRunnable);
                storage.clearSavedGame();
                storage.recordFinishedGame(gameState, countBotStats);
                sound.playVictory();
                confettiView.launch();
                renderAll();
                // Full-screen ad between matches, then standings. Skipped if no ad is ready.
                handler.postDelayed(() -> {
                    if (!AdManager.showInterstitial(this, this::showStandings)) showStandings();
                }, 300L);
            } else {
                if (res.playerWonRank != null && res.playerWonRank == 1) {
                    storage.recordFinishedGame(gameState, countBotStats);
                    sound.playVictory();
                    confettiView.launch();
                }
                persistGame();
                renderAll();
                scheduleAIIfNeeded();
            }
        }, res.capturedTokens.isEmpty() ? Math.round(60 * speed) : captureSlideMaxMs + 40L);
    }

    // ---- online match helpers ------------------------------------------------

    /** Builds the shared starting state from the server roster. Same input on every phone. */
    private GameState buildOnlineGame() {
        JSONArray seats = OnlineSession.matchPlayers();
        if (!OnlineSession.inMatch() || seats == null) return null;
        int count = seats.length();
        if (count < 2 || count > 4) return null;
        // 2 players sit opposite (Red vs Blue), matching the local 2-player preset.
        // 3 players (host started early from the waiting room) use Red, Green, Yellow.
        PlayerColor[] colors = count == 2
                ? new PlayerColor[]{PlayerColor.RED, PlayerColor.BLUE}
                : count == 3
                ? new PlayerColor[]{PlayerColor.RED, PlayerColor.GREEN, PlayerColor.YELLOW}
                : PlayerColor.ORDER;

        List<GameTypes.PlayerConfig> configs = new ArrayList<>();
        seatColor.clear();
        seatFriendCode.clear();
        myColor = null;
        for (int i = 0; i < count; i++) {
            JSONObject seat = seats.optJSONObject(i);
            if (seat == null) return null;
            int id = seat.optInt("id", -1);
            String name = seat.optString("name", "Player");
            PlayerColor color = colors[i];
            seatColor.put(id, color);
            String fc = seat.optString("friendCode", "");
            seatFriendCode.put(color, fc.length() == 6 ? fc : null);
            if (id == OnlineSession.myId()) myColor = color;
            configs.add(new GameTypes.PlayerConfig(color, name, PlayerKind.HUMAN,
                    GameTypes.AIDifficulty.MEDIUM, true));
        }
        if (myColor == null) return null;

        GameTypes.GameRules rules = new GameTypes.GameRules();
        rules.mode = "quick".equals(OnlineSession.matchMode()) ? BoardMode.QUICK : BoardMode.CLASSIC;
        rules.teamMode = "2v2".equals(OnlineSession.matchMode()); // Friend Battle: seats 1+2 vs 3+4
        GameState state = LudoEngine.createGame(configs, rules);
        state.id = "online-" + OnlineSession.matchCode();
        return state;
    }

    private boolean isMyTurn() {
        if (!online) return true;
        if (gameState == null || myColor == null) return false;
        return LudoEngine.getActivePlayer(gameState).color == myColor;
    }

    private void showNotYourTurn() {
        if (gameState == null) return;
        PlayerState active = LudoEngine.getActivePlayer(gameState);
        showToast("Wait for " + active.name + "'s turn", 0xEB2B1D12, 1200L);
    }

    private void sendOnline(String type, JSONObject payload) {
        JSONObject m = new JSONObject();
        try {
            m.put("type", type);
            m.put("payload", payload);
        } catch (Exception ignored) {
        }
        OnlineSession.send(m);
    }

    private void persistGame() {
        if (!online) storage.saveGame(gameState);
    }

    private void handleOnlineMessage(JSONObject msg) {
        if (isFinishing()) return;
        switch (msg.optString("type")) {
            case "roll":
            case "move":
            case "strike":
                remoteQueue.add(msg);
                scheduleDrain(0);
                break;
            case "voice_token":
                if (liveVoice != null) {
                    liveVoice.connect(msg.optString("url"), msg.optString("token"));
                }
                break;
            case "abort_scheduled":
                showAbortScheduled();
                break;
            case "match_aborted":
                showMatchAborted(msg.optInt("winnerId", -1) == OnlineSession.myId());
                break;
            case "error":
                showToast("Online: " + msg.optString("message"), 0xEEB91C1C, 2600L);
                break;
            default:
                break;
        }
    }

    private void showAbortScheduled() {
        if (aborted || abortDialog != null) return;
        abortDialog = new AlertDialog.Builder(this)
                .setTitle("Opponent left")
                .setMessage("The match will end automatically in 1 minute.")
                .setCancelable(false)
                .setPositiveButton("OK", null)
                .show();
    }

    private void showMatchAborted(boolean won) {
        aborted = true;
        if (abortDialog != null) {
            abortDialog.dismiss();
            abortDialog = null;
        }
        handler.removeCallbacksAndMessages(null);
        new AlertDialog.Builder(this)
                .setTitle(won ? "You win!" : "Match ended")
                .setMessage(won
                        ? "Your opponent left and did not come back within 1 minute."
                        : "The match was aborted.")
                .setCancelable(false)
                .setPositiveButton("OK", (d, w) -> finish())
                .show();
    }

    private void scheduleDrain(long delayMs) {
        if (drainScheduled) return;
        drainScheduled = true;
        handler.postDelayed(() -> {
            drainScheduled = false;
            drainRemote();
        }, delayMs);
    }

    private void drainRemote() {
        if (remoteQueue.isEmpty()) return;
        if (busy || rolling || animating) {
            scheduleDrain(60);
            return;
        }
        handleRemote(remoteQueue.poll());
        if (!remoteQueue.isEmpty()) scheduleDrain(60);
    }

    /** Applies a roll or move from another phone, only if it comes from the active seat. */
    private void handleRemote(JSONObject msg) {
        if (aborted || gameState == null || gameState.phase == GamePhase.FINISHED) return;
        PlayerColor from = seatColor.get(msg.optInt("from", -1));
        JSONObject payload = msg.optJSONObject("payload");
        if (from == null || payload == null) return;
        if (LudoEngine.getActivePlayer(gameState).color != from) return;

        if ("strike".equals(msg.optString("type"))) {
            if (gameState.phase != GamePhase.AWAITING_ROLL && gameState.phase != GamePhase.AWAITING_MOVE) return;
            PlayerState before = LudoEngine.getActivePlayer(gameState);
            GameState next = LudoEngine.addStrike(gameState);
            PlayerState after = playerByColor(next, before.color);
            applyStrikeOutcome(next, before.name, after.strikes, after.eliminated, false);
            return;
        }

        if ("roll".equals(msg.optString("type"))) {
            if (gameState.phase != GamePhase.AWAITING_ROLL) return;
            int dice = payload.optInt("dice", 0);
            if (dice < 1 || dice > 6) return;
            startRoll(dice);
        } else if ("move".equals(msg.optString("type"))) {
            if (gameState.phase != GamePhase.AWAITING_MOVE) return;
            String tokenId = payload.optString("tokenId", "");
            if (!gameState.legalTokenIds.contains(tokenId)) return;
            applyMoveLocal(tokenId);
        }
    }

    private void scheduleAIIfNeeded() {
        if (gameState == null || gameState.phase == GamePhase.FINISHED || busy) return;
        if (!isComputerTurn()) return;

        float speed = prefs.fastAnimations ? 0.5f : 1f;
        if (gameState.phase == GamePhase.AWAITING_ROLL) {
            handler.postDelayed(() -> {
                if (!busy && gameState != null && gameState.phase == GamePhase.AWAITING_ROLL
                        && isComputerTurn()) {
                    performRoll();
                }
            }, Math.round(520 * speed));
        } else if (gameState.phase == GamePhase.AWAITING_MOVE) {
            handler.postDelayed(() -> {
                if (!busy && gameState != null && gameState.phase == GamePhase.AWAITING_MOVE
                        && isComputerTurn()) {
                    String pick = LudoAI.chooseAIMove(gameState);
                    performMove(pick);
                }
            }, Math.round(500 * speed));
        }
    }

    /** True when the computer plays the active seat: an AI seat, or a human whose turn timed out. */
    private boolean isComputerTurn() {
        if (gameState == null) return false;
        PlayerState active = LudoEngine.getActivePlayer(gameState);
        if (active.eliminated) return false;
        return active.kind == PlayerKind.AI || autoTurnNumber == gameState.turnNumber;
    }

    /** Runs the 15-second clock for the active human. Online, only the active seat's own phone runs it. */
    private void checkTurnTimer() {
        if (gameState == null || aborted || gameState.phase == GamePhase.FINISHED) return;
        boolean humanDecision = gameState.phase == GamePhase.AWAITING_ROLL
                || gameState.phase == GamePhase.AWAITING_MOVE;
        if (!humanDecision || busy || rolling || animating) {
            turnKey = -1L; // clock restarts once the board is idle again
            return;
        }
        PlayerState active = LudoEngine.getActivePlayer(gameState);
        if (active.kind != PlayerKind.HUMAN || active.eliminated || isComputerTurn()) return;
        if (online && active.color != myColor) return;

        long key = gameState.turnNumber * 4L + gameState.phase.ordinal();
        long now = SystemClock.elapsedRealtime();
        if (key != turnKey) {
            turnKey = key;
            turnDeadlineMs = now + TURN_LIMIT_MS;
            return;
        }
        if (now >= turnDeadlineMs) onTurnTimeout();
    }

    private void onTurnTimeout() {
        turnKey = -1L;
        PlayerState before = LudoEngine.getActivePlayer(gameState);
        GameState next = LudoEngine.addStrike(gameState);
        PlayerState after = playerByColor(next, before.color);
        int strikes = after.strikes;
        boolean out = after.eliminated;
        if (online) {
            JSONObject payload = new JSONObject();
            try {
                payload.put("color", before.color.id);
                payload.put("strikes", strikes);
                payload.put("eliminated", out);
            } catch (Exception ignored) {
            }
            sendOnline("strike", payload);
        }
        applyStrikeOutcome(next, before.name, strikes, out, true);
    }

    /** Applies a strike locally (own timeout or one relayed from the active seat). */
    private void applyStrikeOutcome(GameState next, String who, int strikes, boolean out, boolean ownTimeout) {
        gameState = next;
        sound.playSkip();
        if (out) {
            showToast(who + " is out after " + LudoEngine.MAX_STRIKES + " missed turns", 0xEEB91C1C, 2600L);
        } else {
            showToast(who + " ran out of time (" + strikes + "/" + LudoEngine.MAX_STRIKES
                    + "). Computer played the turn", 0xEEB45309, 2400L);
        }
        if (ownTimeout && !out) autoTurnNumber = next.turnNumber;
        renderAll();
        if (next.phase == GamePhase.FINISHED) {
            handleMatchOver();
            return;
        }
        persistGame();
        scheduleAIIfNeeded();
    }

    private void handleMatchOver() {
        handler.removeCallbacks(timerRunnable);
        if (online) sendOnline("game_over", new JSONObject());
        storage.clearSavedGame();
        storage.recordFinishedGame(gameState, countBotStats);
        sound.playVictory();
        confettiView.launch();
        renderAll();
        handler.postDelayed(() -> {
            if (!AdManager.showInterstitial(this, this::showStandings)) showStandings();
        }, 300L);
    }

    private static PlayerState playerByColor(GameState state, PlayerColor color) {
        for (PlayerState p : state.players) {
            if (p.color == color) return p;
        }
        return null;
    }

    // ---- seat countdown ring + player card ----------------------------------

    private final java.util.Map<PlayerColor, SeatCountdownDrawable> seatRings = new EnumMap<>(PlayerColor.class);
    private final java.util.Map<PlayerColor, LinearLayout> seatCards = new EnumMap<>(PlayerColor.class);
    private ValueAnimator seatAnim;
    private long seatKey = -1L;
    private final java.util.Map<PlayerColor, String> seatFriendCode = new EnumMap<>(PlayerColor.class);

    /** Gives each seat card a border ring that drains with the 15s turn clock. */
    private void setupSeatRings() {
        seatCards.put(PlayerColor.RED, cardSeatRed);
        seatCards.put(PlayerColor.GREEN, cardSeatGreen);
        seatCards.put(PlayerColor.YELLOW, cardSeatYellow);
        seatCards.put(PlayerColor.BLUE, cardSeatBlue);
        for (java.util.Map.Entry<PlayerColor, LinearLayout> e : seatCards.entrySet()) {
            SeatCountdownDrawable ring = new SeatCountdownDrawable(dp(4), dp(18),
                    0xFFFFFFFF, 0xFFEF4444);
            e.getValue().setForeground(ring);
            seatRings.put(e.getKey(), ring);
        }
    }

    /** Restarts the active seat's ring when a new turn starts; other rings stay hidden. */
    private void updateSeatCountdown(PlayerState active) {
        boolean finished = gameState.phase == GamePhase.FINISHED;
        long key = finished ? -2L : gameState.turnNumber * 8L + active.color.ordinal();
        if (key == seatKey) return;
        seatKey = key;
        if (seatAnim != null) seatAnim.cancel();
        for (SeatCountdownDrawable ring : seatRings.values()) ring.setFraction(0f);
        if (finished) return;
        SeatCountdownDrawable ring = seatRings.get(active.color);
        if (ring == null) return;
        seatAnim = ValueAnimator.ofFloat(1f, 0f);
        seatAnim.setDuration(TURN_LIMIT_MS);
        seatAnim.setInterpolator(new LinearInterpolator());
        seatAnim.addUpdateListener(a -> ring.setFraction((float) a.getAnimatedValue()));
        seatAnim.start();
    }

    /**
     * Online only, on this phone only: rotate the whole board area (frame + board + labels) so this
     * player's house sits bottom-left. Default homes: RED top-left, GREEN top-right, BLUE bottom-right,
     * YELLOW bottom-left. Clockwise angles that move each house to bottom-left: YELLOW 0, RED 270,
     * GREEN 180, BLUE 90. Offline: no rotation.
     */
    private void applyBoardOrientation() {
        if (boardFrame == null) return;
        float angle = 0f;
        PlayerColor mySeat = (online || countBotStats) ? localSeatColor() : null;
        if (mySeat != null) {
            switch (mySeat) {
                case RED: angle = 270f; break;
                case GREEN: angle = 180f; break;
                case BLUE: angle = 90f; break;
                default: angle = 0f; break;
            }
        }
        float w = boardFrame.getWidth();
        float h = boardFrame.getHeight();
        // A quarter turn swaps width and height, so shrink to keep the rotated board inside its slot.
        float scale = (angle % 180f == 0f || w <= 0f || h <= 0f) ? 1f : Math.min(w, h) / Math.max(w, h);
        android.util.Log.d("LudoBoard", "online=" + online + " seat=" + mySeat + " angle=" + angle);
        if (boardFrame.getRotation() != angle) boardFrame.setRotation(angle);
        placeSeatCards(mySeat);
        if (boardFrame.getScaleX() != scale) {
            boardFrame.setScaleX(scale);
            boardFrame.setScaleY(scale);
        }
    }

    /**
     * Online/bot-fallback: the seat cards move with the board, so this phone's own seat card sits
     * bottom-left. Cards are only moved to other slots, never rotated, so their text stays upright.
     * Corners clockwise: 0 top-left, 1 top-right, 2 bottom-right, 3 bottom-left. Default: RED 0,
     * GREEN 1, BLUE 2, YELLOW 3. The board turns by steps*90 degrees, so each card shifts by steps.
     */
    private void placeSeatCards(PlayerColor mySeat) {
        if (seatRowTop == null || seatRowBottom == null || cardSeatRed == null) return;
        if (appliedSeatSet && appliedSeatFor == mySeat) return;
        appliedSeatSet = true;
        appliedSeatFor = mySeat;
        int steps = 0;
        if (mySeat != null) {
            switch (mySeat) {
                case RED: steps = 3; break;
                case GREEN: steps = 2; break;
                case BLUE: steps = 1; break;
                default: steps = 0; break;
            }
        }
        LinearLayout[] slot = new LinearLayout[4];
        slot[(0 + steps) % 4] = cardSeatRed;
        slot[(1 + steps) % 4] = cardSeatGreen;
        slot[(2 + steps) % 4] = cardSeatBlue;
        slot[(3 + steps) % 4] = cardSeatYellow;
        seatRowTop.removeAllViews();
        seatRowBottom.removeAllViews();
        seatRowTop.addView(slot[0]);
        seatRowTop.addView(slot[1]);
        seatRowBottom.addView(slot[3]);
        seatRowBottom.addView(slot[2]);
    }

    private PlayerColor localSeatColor() {
        if (online) return myColor;
        for (PlayerState p : gameState.players) {
            if (p.kind == PlayerKind.HUMAN) return p.color;
        }
        return null;
    }

    private void showSeatCard(PlayerColor color) {
        if (gameState == null) return;
        PlayerState p = playerByColor(gameState, color);
        if (p == null) return;
        boolean isMe = color == localSeatColor();
        LifetimeStats career = isMe ? storage.loadStats() : null;
        String myName = null;
        if (isMe) {
            AuthManager.Account acc = new AuthManager(this).getCurrentAccount();
            myName = acc != null ? acc.displayName : null;
        }
        // Opponents' friend codes are not part of the match roster yet, so Add friend stays hidden.
        // Opponents: their server friend code. Bots (online-mode bot matches only): fixed roster code.
        String friendCode = null;
        if (!isMe) {
            if (p.kind == PlayerKind.AI) {
                if (countBotStats) friendCode = BotRoster.codeOf(p.name);
            } else {
                friendCode = seatFriendCode.get(color);
            }
        }
        PlayerCardDialog.show(this, p, isMe, career, myName, friendCode);
    }

    private void showStandings() {
        if (gameState == null) return;
        // This phone's seat: our online colour, or the first human seat offline.
        PlayerColor local = online ? myColor : null;
        if (!online) {
            for (PlayerState p : gameState.players) {
                if (p.kind == PlayerKind.HUMAN) {
                    local = p.color;
                    break;
                }
            }
        }
        DialogHelper.showStandingsDialog(this, gameState, local, new DialogHelper.StandingsCallback() {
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
