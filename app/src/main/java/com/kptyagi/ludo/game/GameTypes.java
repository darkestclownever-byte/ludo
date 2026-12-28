package com.kptyagi.ludo.game;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class GameTypes {

    private GameTypes() {}

    public enum PlayerColor {
        RED("red", "Red"),
        GREEN("green", "Green"),
        YELLOW("yellow", "Gold"),
        BLUE("blue", "Blue");

        public final String id;
        public final String label;

        PlayerColor(String id, String label) {
            this.id = id;
            this.label = label;
        }

        public static final PlayerColor[] ORDER = {RED, GREEN, YELLOW, BLUE};

        /**
         * The house across the board's diagonal (board corners: Red top-left, Green top-right,
         * Yellow bottom-left, Blue bottom-right). 2-player games may only use opposite houses.
         */
        public PlayerColor opposite() {
            switch (this) {
                case RED: return BLUE;
                case BLUE: return RED;
                case GREEN: return YELLOW;
                default: return GREEN;
            }
        }

        public static PlayerColor fromId(String id) {
            for (PlayerColor c : values()) {
                if (c.id.equals(id)) return c;
            }
            return RED;
        }
    }

    public enum PlayerKind {
        HUMAN("human"),
        AI("ai");

        public final String id;

        PlayerKind(String id) {
            this.id = id;
        }

        public static PlayerKind fromId(String id) {
            return "ai".equals(id) ? AI : HUMAN;
        }
    }

    public enum AIDifficulty {
        EASY("easy", "Easy"),
        MEDIUM("medium", "Medium"),
        HARD("hard", "Hard");

        public final String id;
        public final String label;

        AIDifficulty(String id, String label) {
            this.id = id;
            this.label = label;
        }

        public static AIDifficulty fromId(String id) {
            for (AIDifficulty d : values()) {
                if (d.id.equals(id)) return d;
            }
            return MEDIUM;
        }
    }

    public enum GamePhase {
        AWAITING_ROLL("awaiting_roll"),
        AWAITING_MOVE("awaiting_move"),
        FINISHED("finished");

        public final String id;

        GamePhase(String id) {
            this.id = id;
        }

        public static GamePhase fromId(String id) {
            for (GamePhase p : values()) {
                if (p.id.equals(id)) return p;
            }
            return AWAITING_ROLL;
        }
    }

    public enum BoardMode {
        CLASSIC("classic"),
        QUICK("quick");

        public final String id;

        BoardMode(String id) {
            this.id = id;
        }

        public static BoardMode fromId(String id) {
            return "quick".equals(id) ? QUICK : CLASSIC;
        }
    }

    public enum TableTheme {
        DAYLIGHT("daylight"),
        EMERALD("emerald");

        public final String id;

        TableTheme(String id) {
            this.id = id;
        }

        public static TableTheme fromId(String id) {
            return "emerald".equals(id) ? EMERALD : DAYLIGHT;
        }
    }

    public enum LogKind {
        ROLL("roll"),
        MOVE("move"),
        CAPTURE("capture"),
        SAFE("safe"),
        ENTER("enter"),
        FINISH("finish"),
        TRIPLE_SIX("triple_six"),
        SKIP("skip"),
        WIN("win"),
        SYSTEM("system");

        public final String id;

        LogKind(String id) {
            this.id = id;
        }

        public static LogKind fromId(String id) {
            for (LogKind k : values()) {
                if (k.id.equals(id)) return k;
            }
            return SYSTEM;
        }
    }

    public static final class ColorPalette {
        public final int primary;
        public final int primaryLight;
        public final int primaryDark;
        public final int deep;
        public final int soft;
        public final int softBorder;
        public final int badgeText;

        public ColorPalette(int primary, int primaryLight, int primaryDark, int deep,
                            int soft, int softBorder, int badgeText) {
            this.primary = primary;
            this.primaryLight = primaryLight;
            this.primaryDark = primaryDark;
            this.deep = deep;
            this.soft = soft;
            this.softBorder = softBorder;
            this.badgeText = badgeText;
        }
    }

    private static final Map<PlayerColor, ColorPalette> PALETTES = new EnumMap<>(PlayerColor.class);

    static {
        // Board colors follow the reference art: vivid red, green, gold-yellow, blue.
        PALETTES.put(PlayerColor.RED, new ColorPalette(
                0xFFE3262B, 0xFFFF5C5C, 0xFFA3141A, 0xFF7A0E12,
                0xFFFDE8E8, 0xFFF5B5B5, 0xFFFFFFFF));
        PALETTES.put(PlayerColor.GREEN, new ColorPalette(
                0xFF1FA64A, 0xFF3CC36A, 0xFF0F7533, 0xFF0A4D22,
                0xFFE3F7EA, 0xFFA3E0B8, 0xFFFFFFFF));
        PALETTES.put(PlayerColor.YELLOW, new ColorPalette(
                0xFFF5B800, 0xFFFFD43B, 0xFFB7830A, 0xFF7A5600,
                0xFFFEF7DB, 0xFFF2D57E, 0xFF3B2500));
        PALETTES.put(PlayerColor.BLUE, new ColorPalette(
                0xFF1F6FE0, 0xFF3A7FEE, 0xFF0F4DB0, 0xFF0A3176,
                0xFFE4EEFC, 0xFFABC5F0, 0xFFFFFFFF));
    }

    public static ColorPalette getPalette(PlayerColor color) {
        return PALETTES.get(color);
    }

    public static final class GameRules {
        public BoardMode mode = BoardMode.CLASSIC;
        public boolean tripleSixForfeit = true;
        public boolean enableBlockades = false;
        public boolean bonusOnCapture = true;
        public boolean bonusOnFinish = true;
        public boolean teamMode = false; // Friend Battle: 2 teams of 2 friends (Red+Green vs Yellow+Blue)

        public GameRules copy() {
            GameRules r = new GameRules();
            r.mode = this.mode;
            r.tripleSixForfeit = this.tripleSixForfeit;
            r.enableBlockades = this.enableBlockades;
            r.bonusOnCapture = this.bonusOnCapture;
            r.bonusOnFinish = this.bonusOnFinish;
            r.teamMode = this.teamMode;
            return r;
        }
    }

    public static final class PlayerConfig {
        public PlayerColor color;
        public String name;
        public PlayerKind kind;
        public AIDifficulty difficulty;
        public boolean enabled;

        public PlayerConfig(PlayerColor color, String name, PlayerKind kind,
                            AIDifficulty difficulty, boolean enabled) {
            this.color = color;
            this.name = name;
            this.kind = kind;
            this.difficulty = difficulty;
            this.enabled = enabled;
        }

        public PlayerConfig copy() {
            return new PlayerConfig(color, name, kind, difficulty, enabled);
        }
    }

    public static List<PlayerConfig> defaultPlayerConfigs() {
        List<PlayerConfig> list = new ArrayList<>();
        list.add(new PlayerConfig(PlayerColor.RED, "Aarav", PlayerKind.HUMAN, AIDifficulty.MEDIUM, true));
        List<String> bots = BotRoster.pickNames(3, new java.util.Random());
        list.add(new PlayerConfig(PlayerColor.GREEN, bots.get(0), PlayerKind.AI, AIDifficulty.MEDIUM, true));
        list.add(new PlayerConfig(PlayerColor.YELLOW, bots.get(1), PlayerKind.AI, AIDifficulty.MEDIUM, true));
        list.add(new PlayerConfig(PlayerColor.BLUE, bots.get(2), PlayerKind.AI, AIDifficulty.HARD, true));
        return list;
    }

    public static final class TokenState {
        public final String id;
        public final PlayerColor color;
        public final int slot;
        public int step;

        public TokenState(String id, PlayerColor color, int slot, int step) {
            this.id = id;
            this.color = color;
            this.slot = slot;
            this.step = step;
        }

        public TokenState copy() {
            return new TokenState(id, color, slot, step);
        }
    }

    public static final class PlayerStats {
        public int rolls = 0;
        public int sixesRolled = 0;
        public int captures = 0;
        public int timesCaptured = 0;
        public int movesMade = 0;
        public int turnsTaken = 0;
        public int blockedSkips = 0;

        public PlayerStats copy() {
            PlayerStats s = new PlayerStats();
            s.rolls = rolls;
            s.sixesRolled = sixesRolled;
            s.captures = captures;
            s.timesCaptured = timesCaptured;
            s.movesMade = movesMade;
            s.turnsTaken = turnsTaken;
            s.blockedSkips = blockedSkips;
            return s;
        }
    }

    public static final class PlayerState {
        public final PlayerColor color;
        public final String name;
        public final PlayerKind kind;
        public final AIDifficulty difficulty;
        public final List<TokenState> tokens;
        public Integer rank; // null while unfinished
        public final PlayerStats stats;
        public int strikes = 0;        // turns that ran out of time this match
        public boolean eliminated = false; // out after MAX_STRIKES; no more turns
        public int eliminatedTurn = 0; // turn number when eliminated (orders places)

        public PlayerState(PlayerColor color, String name, PlayerKind kind,
                           AIDifficulty difficulty, List<TokenState> tokens,
                           Integer rank, PlayerStats stats) {
            this.color = color;
            this.name = name;
            this.kind = kind;
            this.difficulty = difficulty;
            this.tokens = tokens;
            this.rank = rank;
            this.stats = stats;
        }

        public PlayerState copy() {
            List<TokenState> clonedTokens = new ArrayList<>(tokens.size());
            for (TokenState t : tokens) {
                clonedTokens.add(t.copy());
            }
            PlayerState c = new PlayerState(color, name, kind, difficulty, clonedTokens, rank, stats.copy());
            c.strikes = strikes;
            c.eliminated = eliminated;
            c.eliminatedTurn = eliminatedTurn;
            return c;
        }
    }

    public static final class LogEntry {
        public final int id;
        public final int turn;
        public final PlayerColor color; // nullable
        public final LogKind kind;
        public final String text;
        public final long timestamp;

        public LogEntry(int id, int turn, PlayerColor color, LogKind kind, String text, long timestamp) {
            this.id = id;
            this.turn = turn;
            this.color = color;
            this.kind = kind;
            this.text = text;
            this.timestamp = timestamp;
        }
    }

    public static final class GameState {
        public String id;
        public GameRules rules;
        public int tokensPerPlayer;
        public List<PlayerState> players;
        public int activePlayerIndex;
        public GamePhase phase;
        public Integer diceValue; // nullable
        public int consecutiveSixes;
        public List<String> legalTokenIds;
        public List<PlayerColor> rankings;
        public int turnNumber;
        public long startedAt;
        public Long endedAt; // nullable
        public List<LogEntry> log;
        public int nextLogId;
        public String lastBanner;

        public GameState copy() {
            GameState g = new GameState();
            g.id = id;
            g.rules = rules.copy();
            g.tokensPerPlayer = tokensPerPlayer;
            g.players = new ArrayList<>(players.size());
            for (PlayerState p : players) {
                g.players.add(p.copy());
            }
            g.activePlayerIndex = activePlayerIndex;
            g.phase = phase;
            g.diceValue = diceValue;
            g.consecutiveSixes = consecutiveSixes;
            g.legalTokenIds = new ArrayList<>(legalTokenIds);
            g.rankings = new ArrayList<>(rankings);
            g.turnNumber = turnNumber;
            g.startedAt = startedAt;
            g.endedAt = endedAt;
            g.log = new ArrayList<>(log);
            g.nextLogId = nextLogId;
            g.lastBanner = lastBanner;
            return g;
        }
    }

    public static final class RollResult {
        public final GameState state;
        public final int dice;
        public final boolean tripleSixForfeited;
        public final boolean noMovesSkipped;
        public final List<String> legalTokenIds;

        public RollResult(GameState state, int dice, boolean tripleSixForfeited,
                          boolean noMovesSkipped, List<String> legalTokenIds) {
            this.state = state;
            this.dice = dice;
            this.tripleSixForfeited = tripleSixForfeited;
            this.noMovesSkipped = noMovesSkipped;
            this.legalTokenIds = legalTokenIds;
        }
    }

    public static final class CapturedToken {
        public final String id;
        public final PlayerColor color;
        public final int fromStep;

        public CapturedToken(String id, PlayerColor color, int fromStep) {
            this.id = id;
            this.color = color;
            this.fromStep = fromStep;
        }
    }

    public static final class MoveResult {
        public final GameState state;
        public final String movedTokenId;
        public final PlayerColor color;
        public final int fromStep;
        public final int toStep;
        public final List<Integer> pathSteps;
        public final List<CapturedToken> capturedTokens;
        public final boolean enteredBoard;
        public final boolean enteredSafe;
        public final boolean enteredHomeLane;
        public final boolean finishedToken;
        public final Integer playerWonRank;
        public final boolean bonusTurn;
        public final String bonusReason; // "six", "capture", "finish", or null
        public final boolean gameOver;

        public MoveResult(GameState state, String movedTokenId, PlayerColor color,
                          int fromStep, int toStep, List<Integer> pathSteps,
                          List<CapturedToken> capturedTokens, boolean enteredBoard,
                          boolean enteredSafe, boolean enteredHomeLane, boolean finishedToken,
                          Integer playerWonRank, boolean bonusTurn, String bonusReason,
                          boolean gameOver) {
            this.state = state;
            this.movedTokenId = movedTokenId;
            this.color = color;
            this.fromStep = fromStep;
            this.toStep = toStep;
            this.pathSteps = pathSteps;
            this.capturedTokens = capturedTokens;
            this.enteredBoard = enteredBoard;
            this.enteredSafe = enteredSafe;
            this.enteredHomeLane = enteredHomeLane;
            this.finishedToken = finishedToken;
            this.playerWonRank = playerWonRank;
            this.bonusTurn = bonusTurn;
            this.bonusReason = bonusReason;
            this.gameOver = gameOver;
        }
    }

    public static final class UserPreferences {
        public boolean soundEnabled = true;
        public TableTheme theme = TableTheme.DAYLIGHT;
        public boolean autoMoveSingle = true;
        public boolean fastAnimations = false;
    }

    public static final class MatchRecord {
        public String id;
        public long date;
        public BoardMode mode;
        public int playerCount;
        public PlayerColor winnerColor;
        public String winnerName;
        public PlayerKind winnerKind;
        public int turns;
        public int durationSec;
    }

    public static final class LifetimeStats {
        public int gamesPlayed = 0;
        public final Map<PlayerColor, Integer> winsByColor = new EnumMap<>(PlayerColor.class);
        public int humanWins = 0;
        public int aiWins = 0;
        public int totalCaptures = 0;
        public int totalSixes = 0;
        public int totalTurns = 0;
        public final List<MatchRecord> recentMatches = new ArrayList<>();

        public LifetimeStats() {
            for (PlayerColor c : PlayerColor.ORDER) {
                winsByColor.put(c, 0);
            }
        }
    }
}
