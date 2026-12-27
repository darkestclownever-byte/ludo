package com.kptyagi.ludo.game;

import com.kptyagi.ludo.game.GameTypes.BoardMode;
import com.kptyagi.ludo.game.GameTypes.CapturedToken;
import com.kptyagi.ludo.game.GameTypes.GamePhase;
import com.kptyagi.ludo.game.GameTypes.GameRules;
import com.kptyagi.ludo.game.GameTypes.GameState;
import com.kptyagi.ludo.game.GameTypes.LogEntry;
import com.kptyagi.ludo.game.GameTypes.LogKind;
import com.kptyagi.ludo.game.GameTypes.MoveResult;
import com.kptyagi.ludo.game.GameTypes.PlayerColor;
import com.kptyagi.ludo.game.GameTypes.PlayerConfig;
import com.kptyagi.ludo.game.GameTypes.PlayerState;
import com.kptyagi.ludo.game.GameTypes.PlayerStats;
import com.kptyagi.ludo.game.GameTypes.RollResult;
import com.kptyagi.ludo.game.GameTypes.TokenState;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure deterministic Ludo game engine (no Android UI dependencies).
 */
public final class LudoEngine {

    private static final int MAX_LOG_ENTRIES = 60;
    private static final SecureRandom RNG = new SecureRandom();

    private LudoEngine() {}

    public static int rollFairDie() {
        return RNG.nextInt(6) + 1;
    }

    private static String makeGameId() {
        return "ludo-" + Long.toString(System.currentTimeMillis(), 36) + "-" + Integer.toString(RNG.nextInt(1_000_000), 36);
    }

    private static void appendLog(GameState state, PlayerColor color, LogKind kind, String text) {
        state.log.add(new LogEntry(state.nextLogId++, state.turnNumber, color, kind, text, System.currentTimeMillis()));
        if (state.log.size() > MAX_LOG_ENTRIES) {
            state.log.remove(0);
        }
    }

    public static PlayerState getActivePlayer(GameState state) {
        return state.players.get(state.activePlayerIndex);
    }

    public static Set<Integer> getOpponentBlockadeIndices(GameState state, PlayerColor movingColor) {
        Set<Integer> blocked = new HashSet<>();
        if (!state.rules.enableBlockades) return blocked;

        Map<String, Integer> counts = new HashMap<>();
        for (PlayerState player : state.players) {
            if (player.color == movingColor || areTeammates(state.rules, movingColor, player.color)) continue;
            for (TokenState token : player.tokens) {
                Integer idx = LudoBoard.getTrackIndex(token.color, token.step);
                if (idx == null) continue;
                String key = player.color.id + ":" + idx;
                int next = counts.containsKey(key) ? counts.get(key) + 1 : 1;
                counts.put(key, next);
                if (next >= 2) {
                    blocked.add(idx);
                }
            }
        }
        return blocked;
    }

    private static int indexInOrder(PlayerColor color) {
        for (int i = 0; i < PlayerColor.ORDER.length; i++) {
            if (PlayerColor.ORDER[i] == color) return i;
        }
        return -1;
    }

    public static GameState createGame(List<PlayerConfig> configs, GameRules rulesInput) {
        GameRules rules = rulesInput != null ? rulesInput.copy() : new GameRules();
        int tokensPerPlayer = rules.mode == BoardMode.QUICK ? 2 : 4;

        List<PlayerConfig> orderedEnabled = new ArrayList<>();
        for (PlayerColor color : PlayerColor.ORDER) {
            for (PlayerConfig cfg : configs) {
                if (cfg.color == color && cfg.enabled) {
                    orderedEnabled.add(cfg);
                    break;
                }
            }
        }

        if (orderedEnabled.size() < 2) {
            throw new IllegalArgumentException("At least 2 players must be enabled to start a Ludo game.");
        }
        if (rules.teamMode && orderedEnabled.size() != 4) {
            throw new IllegalArgumentException("Friend Battle needs all four players.");
        }
        if (!rules.teamMode && orderedEnabled.size() == 2) {
            // 2 players sit in opposite (cross) houses only: Red-Yellow or Green-Blue.
            int a = indexInOrder(orderedEnabled.get(0).color);
            int b = indexInOrder(orderedEnabled.get(1).color);
            if ((a + 2) % 4 != b) {
                throw new IllegalArgumentException("2 players must sit in opposite houses (Red-Yellow or Green-Blue).");
            }
        }

        List<PlayerState> players = new ArrayList<>();
        for (PlayerConfig cfg : orderedEnabled) {
            String cleanName = cfg.name != null ? cfg.name.trim() : "";
            if (cleanName.isEmpty()) cleanName = cfg.color.label;
            List<TokenState> tokens = new ArrayList<>(tokensPerPlayer);
            for (int slot = 0; slot < tokensPerPlayer; slot++) {
                tokens.add(new TokenState(cfg.color.id + "-" + slot, cfg.color, slot, LudoBoard.BASE_STEP));
            }
            players.add(new PlayerState(cfg.color, cleanName, cfg.kind, cfg.difficulty, tokens, null, new PlayerStats()));
        }

        GameState state = new GameState();
        state.id = makeGameId();
        state.rules = rules;
        state.tokensPerPlayer = tokensPerPlayer;
        state.players = players;
        state.activePlayerIndex = 0;
        state.phase = GamePhase.AWAITING_ROLL;
        state.diceValue = null;
        state.consecutiveSixes = 0;
        state.legalTokenIds = new ArrayList<>();
        state.rankings = new ArrayList<>();
        state.turnNumber = 1;
        state.startedAt = System.currentTimeMillis();
        state.endedAt = null;
        state.log = new ArrayList<>();
        state.nextLogId = 1;
        state.lastBanner = players.get(0).name + " rolls first!";

        appendLog(state, players.get(0).color, LogKind.SYSTEM,
                "Match started (" + players.size() + " players · "
                        + (rules.mode == BoardMode.QUICK ? "Quick Blitz" : "Classic")
                        + "). " + players.get(0).name + " rolls first!");
        return state;
    }

    public static Integer getTargetStep(GameState state, TokenState token, int dice, Set<Integer> opponentBlockades) {
        if (dice < 1 || dice > 6) return null;
        if (token.step == LudoBoard.FINISH_STEP) return null;

        Set<Integer> blockades = opponentBlockades != null
                ? opponentBlockades
                : getOpponentBlockadeIndices(state, token.color);

        if (token.step == LudoBoard.BASE_STEP) {
            if (dice != 6) return null;
            Integer startIdx = LudoBoard.getTrackIndex(token.color, 0);
            if (startIdx != null && blockades.contains(startIdx)) return null;
            return 0;
        }

        int dest = token.step + dice;
        if (dest > LudoBoard.FINISH_STEP) return null;

        if (!blockades.isEmpty()) {
            int limit = Math.min(dest, LudoBoard.MAX_OUTER_STEP);
            for (int s = token.step + 1; s <= limit; s++) {
                Integer idx = LudoBoard.getTrackIndex(token.color, s);
                if (idx != null && blockades.contains(idx)) {
                    return null;
                }
            }
        }
        return dest;
    }

    public static List<String> getLegalTokenIds(GameState state, PlayerState player, int dice) {
        Set<Integer> blockades = getOpponentBlockadeIndices(state, player.color);
        List<String> legal = new ArrayList<>();
        for (TokenState token : player.tokens) {
            if (getTargetStep(state, token, dice, blockades) != null) {
                legal.add(token.id);
            }
        }
        return legal;
    }

    private static int getNextActivePlayerIndex(List<PlayerState> players, int currentIndex) {
        int total = players.size();
        for (int offset = 1; offset <= total; offset++) {
            int idx = (currentIndex + offset) % total;
            if (players.get(idx).rank == null && !players.get(idx).eliminated) return idx;
        }
        return currentIndex;
    }

    /** Team index for Friend Battle: Red and Green are team 0, Yellow and Blue are team 1. */
    public static int teamOf(PlayerColor color) {
        return (color == PlayerColor.RED || color == PlayerColor.GREEN) ? 0 : 1;
    }

    /** True only in Friend Battle for two different players on the same team (friends, not rivals). */
    public static boolean areTeammates(GameRules rules, PlayerColor a, PlayerColor b) {
        if (rules == null || !rules.teamMode || a == null || b == null || a == b) return false;
        return teamOf(a) == teamOf(b);
    }

    /**
     * Friend Battle: a team is done when both members have finished or are out.
     * Players still playing get the places that remain. Returns true when the match is decided.
     */
    private static boolean resolveTeamMatch(GameState next) {
        boolean done = false;
        for (int team = 0; team < 2; team++) {
            boolean allOut = true;
            for (PlayerState q : next.players) {
                if (teamOf(q.color) == team && q.rank == null && !q.eliminated) allOut = false;
            }
            if (allOut) done = true;
        }
        if (!done) return false;
        for (PlayerState q : next.players) {
            if (q.rank == null && !q.eliminated) {
                q.rank = next.rankings.size() + 1;
                next.rankings.add(q.color);
            }
        }
        return true;
    }

    /** Ends the match: out players take the last places and the banner names the winner. */
    private static void finishMatch(GameState next) {
        rankEliminatedPlayers(next);
        next.endedAt = System.currentTimeMillis();
        next.phase = GamePhase.FINISHED;
        next.diceValue = null;
        next.legalTokenIds = new ArrayList<>();
        next.consecutiveSixes = 0;
        if (next.rules.teamMode && !next.rankings.isEmpty()) {
            int team = teamOf(next.rankings.get(0));
            List<String> names = new ArrayList<>();
            for (PlayerState q : next.players) {
                if (teamOf(q.color) == team) names.add(q.name);
            }
            next.lastBanner = String.join(" & ", names) + " win the match!";
        } else {
            String champName = next.rankings.isEmpty() ? "" : nameOf(next, next.rankings.get(0));
            next.lastBanner = champName + " wins the match!";
        }
    }

    public static final int MAX_STRIKES = 3;

    /** Records one turn that ran out of time. Below MAX_STRIKES the computer plays that turn; at MAX_STRIKES the player is out. */
    public static GameState addStrike(GameState input) {
        GameState next = input.copy();
        PlayerState active = getActivePlayer(next);
        active.strikes += 1;
        if (active.strikes < MAX_STRIKES) {
            appendLog(next, active.color, LogKind.SKIP,
                    active.name + " missed the turn (" + active.strikes + "/" + MAX_STRIKES + ")");
            return next;
        }
        eliminatePlayer(next, active);
        return next;
    }

    private static void eliminatePlayer(GameState next, PlayerState p) {
        p.eliminated = true;
        p.eliminatedTurn = next.turnNumber;
        for (TokenState t : p.tokens) t.step = LudoBoard.BASE_STEP;
        appendLog(next, p.color, LogKind.SYSTEM, p.name + " is out after " + MAX_STRIKES + " missed turns");

        if (next.rules.teamMode) {
            if (resolveTeamMatch(next)) {
                finishMatch(next);
                return;
            }
        } else {
            List<PlayerState> remaining = new ArrayList<>();
            for (PlayerState q : next.players) {
                if (q.rank == null && !q.eliminated) remaining.add(q);
            }
            if (remaining.size() <= 1) {
                if (remaining.size() == 1) {
                    PlayerState last = remaining.get(0);
                    last.rank = next.rankings.size() + 1;
                    next.rankings.add(last.color);
                }
                finishMatch(next);
                return;
            }
        }
        if (next.players.get(next.activePlayerIndex) == p) advanceTurnInPlace(next);
    }

    /** Eliminated players take the places below everyone else; the one removed last ranks highest. */
    private static void rankEliminatedPlayers(GameState next) {
        List<PlayerState> outs = new ArrayList<>();
        for (PlayerState p : next.players) {
            if (p.eliminated && p.rank == null) outs.add(p);
        }
        outs.sort((a, b) -> Integer.compare(b.eliminatedTurn, a.eliminatedTurn));
        for (PlayerState p : outs) {
            p.rank = next.rankings.size() + 1;
            next.rankings.add(p.color);
        }
    }

    private static String nameOf(GameState state, PlayerColor color) {
        for (PlayerState p : state.players) {
            if (p.color == color) return p.name;
        }
        return color.label;
    }

    private static void advanceTurnInPlace(GameState state) {
        state.activePlayerIndex = getNextActivePlayerIndex(state.players, state.activePlayerIndex);
        state.phase = GamePhase.AWAITING_ROLL;
        state.diceValue = null;
        state.consecutiveSixes = 0;
        state.legalTokenIds = new ArrayList<>();
        state.turnNumber += 1;
    }

    public static RollResult applyRoll(GameState input) {
        return applyRoll(input, null);
    }

    public static RollResult applyRoll(GameState input, Integer forcedValue) {
        if (input.phase != GamePhase.AWAITING_ROLL) {
            throw new IllegalStateException("Cannot roll during phase " + input.phase);
        }

        int dice = forcedValue != null ? forcedValue : rollFairDie();
        if (dice < 1 || dice > 6) {
            throw new IllegalArgumentException("Invalid die value: " + dice);
        }

        GameState next = input.copy();
        PlayerState active = next.players.get(next.activePlayerIndex);
        active.stats.rolls += 1;
        if (next.consecutiveSixes == 0) {
            active.stats.turnsTaken += 1;
        }

        int nextSixStreak = dice == 6 ? next.consecutiveSixes + 1 : 0;
        if (dice == 6) active.stats.sixesRolled += 1;

        if (next.rules.tripleSixForfeit && nextSixStreak >= 3) {
            next.lastBanner = active.name + " rolled three 6s — turn forfeited!";
            PlayerColor actorColor = active.color;
            String actorName = active.name;
            advanceTurnInPlace(next);
            appendLog(next, actorColor, LogKind.TRIPLE_SIX, actorName + " rolled three 6s in a row! Turn forfeited.");
            return new RollResult(next, dice, true, false, new ArrayList<>());
        }

        next.diceValue = dice;
        next.consecutiveSixes = nextSixStreak;
        List<String> legal = getLegalTokenIds(next, active, dice);

        if (legal.isEmpty()) {
            active.stats.blockedSkips += 1;
            boolean allHomeOrBase = true;
            for (TokenState t : active.tokens) {
                if (t.step != LudoBoard.BASE_STEP && t.step != LudoBoard.FINISH_STEP) {
                    allHomeOrBase = false;
                    break;
                }
            }
            String reason = (allHomeOrBase && dice != 6) ? "needs a 6 to exit" : "no legal move";
            PlayerColor actorColor = active.color;
            String actorName = active.name;
            next.lastBanner = actorName + " rolled " + dice + " (" + reason + ").";
            advanceTurnInPlace(next);
            appendLog(next, actorColor, LogKind.SKIP, actorName + " rolled " + dice + " — " + reason + ".");
            return new RollResult(next, dice, false, true, new ArrayList<>());
        }

        next.phase = GamePhase.AWAITING_MOVE;
        next.legalTokenIds = legal;
        next.lastBanner = dice == 6
                ? active.name + " rolled a 6! Pick a pawn for a bonus roll."
                : active.name + " rolled " + dice + " — pick a glowing pawn.";
        appendLog(next, active.color, LogKind.ROLL,
                active.name + " rolled " + dice + (nextSixStreak == 2 ? " (double 6!)" : "") + ".");

        return new RollResult(next, dice, false, false, new ArrayList<>(legal));
    }

    public static MoveResult applyMove(GameState input, String tokenId) {
        if (input.phase != GamePhase.AWAITING_MOVE || input.diceValue == null) {
            throw new IllegalStateException("Cannot move during phase " + input.phase);
        }
        if (!input.legalTokenIds.contains(tokenId)) {
            throw new IllegalArgumentException("Token " + tokenId + " is not legal for dice " + input.diceValue);
        }

        int dice = input.diceValue;
        GameState next = input.copy();
        PlayerState active = next.players.get(next.activePlayerIndex);

        TokenState token = null;
        for (TokenState t : active.tokens) {
            if (t.id.equals(tokenId)) {
                token = t;
                break;
            }
        }
        if (token == null) {
            throw new IllegalArgumentException("Token not found: " + tokenId);
        }

        int fromStep = token.step;
        Integer targetObj = getTargetStep(input, token, dice, null);
        if (targetObj == null) {
            throw new IllegalStateException("No target step for token " + tokenId);
        }
        int targetStep = targetObj;

        List<Integer> pathSteps = new ArrayList<>();
        if (fromStep == LudoBoard.BASE_STEP) {
            pathSteps.add(0);
        } else {
            for (int s = fromStep + 1; s <= targetStep; s++) {
                pathSteps.add(s);
            }
        }

        token.step = targetStep;
        active.stats.movesMade += 1;

        boolean enteredBoard = (fromStep == LudoBoard.BASE_STEP && targetStep == 0);
        boolean enteredHomeLane = (fromStep <= LudoBoard.MAX_OUTER_STEP
                && targetStep >= LudoBoard.HOME_LANE_START_STEP
                && targetStep < LudoBoard.FINISH_STEP);
        boolean finishedToken = (targetStep == LudoBoard.FINISH_STEP);

        Integer destTrack = LudoBoard.getTrackIndex(active.color, targetStep);
        boolean enteredSafe = (destTrack != null && LudoBoard.isSafeTrackIndex(destTrack));

        List<CapturedToken> capturedTokens = new ArrayList<>();
        if (destTrack != null && !enteredSafe) {
            for (PlayerState opponent : next.players) {
                if (opponent.color == active.color || areTeammates(next.rules, active.color, opponent.color)) continue;
                List<TokenState> onCell = new ArrayList<>();
                for (TokenState ot : opponent.tokens) {
                    Integer oIdx = LudoBoard.getTrackIndex(ot.color, ot.step);
                    if (oIdx != null && oIdx.intValue() == destTrack.intValue()) {
                        onCell.add(ot);
                    }
                }
                if (!onCell.isEmpty() && !(next.rules.enableBlockades && onCell.size() >= 2)) {
                    for (TokenState victim : onCell) {
                        capturedTokens.add(new CapturedToken(victim.id, victim.color, victim.step));
                        victim.step = LudoBoard.BASE_STEP;
                        active.stats.captures += 1;
                        opponent.stats.timesCaptured += 1;
                    }
                }
            }
        }

        boolean allFinished = true;
        for (TokenState t : active.tokens) {
            if (t.step != LudoBoard.FINISH_STEP) {
                allFinished = false;
                break;
            }
        }

        Integer playerWonRank = null;
        boolean gameOver = false;
        if (allFinished && active.rank == null) {
            playerWonRank = next.rankings.size() + 1;
            active.rank = playerWonRank;
            next.rankings.add(active.color);

            List<PlayerState> remaining = new ArrayList<>();
            for (PlayerState p : next.players) {
                if (p.rank == null && !p.eliminated) remaining.add(p);
            }
            if (next.rules.teamMode ? resolveTeamMatch(next) : remaining.size() <= 1) {
                if (!next.rules.teamMode && remaining.size() == 1) {
                    PlayerState last = remaining.get(0);
                    last.rank = next.rankings.size() + 1;
                    next.rankings.add(last.color);
                }
                rankEliminatedPlayers(next);
                next.endedAt = System.currentTimeMillis();
                gameOver = true;
            }
        }

        String bonusReason = null;
        if (!gameOver && active.rank == null) {
            if (!capturedTokens.isEmpty() && next.rules.bonusOnCapture) {
                bonusReason = "capture";
            } else if (finishedToken && next.rules.bonusOnFinish) {
                bonusReason = "finish";
            } else if (dice == 6) {
                bonusReason = "six";
            }
        }
        boolean bonusTurn = bonusReason != null;

        if (enteredBoard) {
            appendLog(next, active.color, LogKind.ENTER, active.name + " launched a pawn onto the board!");
        } else if (finishedToken) {
            appendLog(next, active.color, LogKind.FINISH, active.name + " brought a pawn safely home!");
        } else if (enteredHomeLane) {
            appendLog(next, active.color, LogKind.MOVE, active.name + " entered their Home Lane (+" + dice + ").");
        } else {
            appendLog(next, active.color, LogKind.MOVE,
                    active.name + " moved " + dice + (dice == 1 ? " space." : " spaces."));
        }

        if (!capturedTokens.isEmpty()) {
            StringBuilder names = new StringBuilder();
            for (int i = 0; i < capturedTokens.size(); i++) {
                if (i > 0) names.append(" & ");
                PlayerColor vc = capturedTokens.get(i).color;
                String vName = vc.label;
                for (PlayerState p : next.players) {
                    if (p.color == vc) {
                        vName = p.name;
                        break;
                    }
                }
                names.append(vName);
            }
            appendLog(next, active.color, LogKind.CAPTURE,
                    active.name + " captured " + names + "! Bonus roll earned.");
        } else if (enteredSafe && !enteredBoard) {
            appendLog(next, active.color, LogKind.SAFE, active.name + " landed on a safe star.");
        }

        if (playerWonRank != null) {
            String suffix = playerWonRank == 1 ? "1st" : playerWonRank == 2 ? "2nd" : playerWonRank == 3 ? "3rd" : playerWonRank + "th";
            appendLog(next, active.color, LogKind.WIN, active.name + " finished in " + suffix + " place!");
        }

        if (gameOver) {
            PlayerColor champColor = next.rankings.get(0);
            String champName = champColor.label;
            for (PlayerState p : next.players) {
                if (p.color == champColor) {
                    champName = p.name;
                    break;
                }
            }
            next.phase = GamePhase.FINISHED;
            next.diceValue = null;
            next.legalTokenIds = new ArrayList<>();
            next.consecutiveSixes = 0;
            next.lastBanner = champName + " wins the match!";
        } else if (bonusTurn) {
            next.phase = GamePhase.AWAITING_ROLL;
            next.diceValue = null;
            next.legalTokenIds = new ArrayList<>();
            next.consecutiveSixes = dice == 6 ? input.consecutiveSixes : 0;
            if ("capture".equals(bonusReason)) {
                next.lastBanner = "Capture! " + active.name + " gets a bonus roll!";
            } else if ("finish".equals(bonusReason)) {
                next.lastBanner = "Home! " + active.name + " gets a bonus roll!";
            } else {
                next.lastBanner = active.name + " rolled a 6 — roll again!";
            }
        } else {
            int nextIdx = getNextActivePlayerIndex(next.players, next.activePlayerIndex);
            String nextName = next.players.get(nextIdx).name;
            next.lastBanner = playerWonRank != null
                    ? active.name + " finished #" + playerWonRank + "! " + nextName + "'s turn."
                    : nextName + "'s turn to roll.";
            advanceTurnInPlace(next);
        }

        return new MoveResult(
                next, tokenId, active.color, fromStep, targetStep, pathSteps,
                capturedTokens, enteredBoard, enteredSafe, enteredHomeLane,
                finishedToken, playerWonRank, bonusTurn, bonusReason, gameOver);
    }

    public static boolean areLegalMovesEquivalent(GameState state) {
        if (state.legalTokenIds.size() <= 1) return true;
        PlayerState active = getActivePlayer(state);
        Set<Integer> steps = new HashSet<>();
        for (String id : state.legalTokenIds) {
            for (TokenState t : active.tokens) {
                if (t.id.equals(id)) {
                    steps.add(t.step);
                    break;
                }
            }
        }
        return steps.size() == 1;
    }
}
