package com.kptyagi.ludo.game;

import com.kptyagi.ludo.game.GameTypes.AIDifficulty;
import com.kptyagi.ludo.game.GameTypes.GameState;
import com.kptyagi.ludo.game.GameTypes.PlayerColor;
import com.kptyagi.ludo.game.GameTypes.PlayerState;
import com.kptyagi.ludo.game.GameTypes.TokenState;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Heuristic AI bot supporting Easy, Medium, and Hard difficulty levels.
 */
public final class LudoAI {

    private static final Random RNG = new Random();

    private LudoAI() {}

    private static int trackDistanceBehind(int attackerIdx, int targetIdx) {
        return (targetIdx - attackerIdx + LudoBoard.TRACK_LENGTH) % LudoBoard.TRACK_LENGTH;
    }

    private static int dangerCountAt(GameState state, PlayerColor myColor, int trackIdx) {
        if (LudoBoard.isSafeTrackIndex(trackIdx)) return 0;
        int threats = 0;
        for (PlayerState opponent : state.players) {
            if (opponent.color == myColor || opponent.rank != null || opponent.eliminated
                    || LudoEngine.areTeammates(state.rules, myColor, opponent.color)) continue;
            for (TokenState token : opponent.tokens) {
                if (token.step < 0 || token.step > LudoBoard.MAX_OUTER_STEP) continue;
                Integer oppIdx = LudoBoard.getTrackIndex(opponent.color, token.step);
                if (oppIdx == null) continue;
                int dist = trackDistanceBehind(oppIdx, trackIdx);
                if (dist >= 1 && dist <= 6 && token.step + dist <= LudoBoard.MAX_OUTER_STEP) {
                    threats += 1;
                }
            }
        }
        return threats;
    }

    private static int[] getCapturableOpponents(GameState state, PlayerColor myColor, int trackIdx) {
        if (LudoBoard.isSafeTrackIndex(trackIdx)) return new int[]{0, 0};
        int count = 0;
        int totalProgress = 0;
        for (PlayerState opponent : state.players) {
            if (opponent.color == myColor) continue;
            List<TokenState> victims = new ArrayList<>();
            for (TokenState t : opponent.tokens) {
                Integer tIdx = LudoBoard.getTrackIndex(t.color, t.step);
                if (tIdx != null && tIdx == trackIdx) {
                    victims.add(t);
                }
            }
            if (state.rules.enableBlockades && victims.size() >= 2) continue;
            for (TokenState v : victims) {
                count += 1;
                totalProgress += v.step;
            }
        }
        return new int[]{count, totalProgress};
    }

    private static int friendlyCountOnTrack(GameState state, PlayerColor myColor, int trackIdx, String excludeId) {
        PlayerState me = null;
        for (PlayerState p : state.players) {
            if (p.color == myColor) {
                me = p;
                break;
            }
        }
        if (me == null) return 0;
        int count = 0;
        for (TokenState t : me.tokens) {
            if (t.id.equals(excludeId)) continue;
            Integer tIdx = LudoBoard.getTrackIndex(myColor, t.step);
            if (tIdx != null && tIdx == trackIdx) count += 1;
        }
        return count;
    }

    public static double scoreMove(GameState state, String tokenId, AIDifficulty difficulty) {
        PlayerState active = LudoEngine.getActivePlayer(state);
        if (state.diceValue == null) return Double.NEGATIVE_INFINITY;
        int dice = state.diceValue;

        TokenState token = null;
        for (TokenState t : active.tokens) {
            if (t.id.equals(tokenId)) {
                token = t;
                break;
            }
        }
        if (token == null) return Double.NEGATIVE_INFINITY;

        Set<Integer> blockades = LudoEngine.getOpponentBlockadeIndices(state, active.color);
        Integer destObj = LudoEngine.getTargetStep(state, token, dice, blockades);
        if (destObj == null) return Double.NEGATIVE_INFINITY;
        int dest = destObj;

        if (difficulty == AIDifficulty.EASY) {
            double easyScore = RNG.nextDouble() * 40.0;
            if (dest == LudoBoard.FINISH_STEP) easyScore += 60.0;
            Integer destTrack = LudoBoard.getTrackIndex(active.color, dest);
            if (destTrack != null && getCapturableOpponents(state, active.color, destTrack)[0] > 0) {
                easyScore += 45.0;
            }
            if (token.step == LudoBoard.BASE_STEP) easyScore += 20.0;
            return easyScore;
        }

        Integer fromTrack = LudoBoard.getTrackIndex(active.color, token.step);
        Integer destTrack = LudoBoard.getTrackIndex(active.color, dest);
        double score = 0.0;

        if (dest == LudoBoard.FINISH_STEP) {
            score += 180.0;
            if (state.rules.bonusOnFinish) score += 25.0;
        }

        if (token.step <= LudoBoard.MAX_OUTER_STEP
                && dest >= LudoBoard.HOME_LANE_START_STEP
                && dest < LudoBoard.FINISH_STEP) {
            score += 95.0;
        }

        if (destTrack != null) {
            int[] victims = getCapturableOpponents(state, active.color, destTrack);
            if (victims[0] > 0) {
                score += 120.0 + victims[0] * 25.0 + victims[1] * (difficulty == AIDifficulty.HARD ? 1.8 : 0.8);
                if (state.rules.bonusOnCapture) score += 20.0;
            }
        }

        if (token.step == LudoBoard.BASE_STEP && dest == 0) {
            int activeOnBoard = 0;
            for (TokenState t : active.tokens) {
                if (t.step >= 0 && t.step < LudoBoard.FINISH_STEP) activeOnBoard += 1;
            }
            score += activeOnBoard == 0 ? 110.0 : (difficulty == AIDifficulty.HARD ? 78.0 : 68.0);
        }

        if (destTrack != null && LudoBoard.isSafeTrackIndex(destTrack)) {
            score += 36.0;
        }

        if (fromTrack != null) {
            int currentDanger = dangerCountAt(state, active.color, fromTrack);
            int futureDanger = destTrack != null ? dangerCountAt(state, active.color, destTrack) : 0;

            if (difficulty == AIDifficulty.HARD) {
                double progressFactor = 1.0 + token.step / 35.0;
                if (currentDanger > 0 && futureDanger == 0) {
                    score += 42.0 * progressFactor + currentDanger * 16.0;
                } else {
                    score += (currentDanger - futureDanger) * 24.0 * progressFactor;
                }
                if (LudoBoard.isSafeTrackIndex(fromTrack) && futureDanger > 0) {
                    score -= 20.0 * futureDanger;
                }
            } else {
                score += (currentDanger - futureDanger) * 18.0;
            }
        } else if (destTrack != null && difficulty == AIDifficulty.HARD) {
            score -= dangerCountAt(state, active.color, destTrack) * 14.0;
        }

        if (state.rules.enableBlockades && destTrack != null) {
            int alliesAtDest = friendlyCountOnTrack(state, active.color, destTrack, token.id);
            if (alliesAtDest == 1) {
                score += difficulty == AIDifficulty.HARD ? 42.0 : 24.0;
            }
            if (fromTrack != null) {
                int alliesAtFrom = friendlyCountOnTrack(state, active.color, fromTrack, token.id);
                if (alliesAtFrom == 1 && !LudoBoard.isSafeTrackIndex(fromTrack)) {
                    score -= difficulty == AIDifficulty.HARD ? 22.0 : 10.0;
                }
            }
        }

        if (dest > token.step && token.step != LudoBoard.BASE_STEP) {
            score += dest * (difficulty == AIDifficulty.HARD ? 0.55 : 0.35);
            if (dest >= LudoBoard.HOME_LANE_START_STEP) {
                score += 18.0 + (dest - LudoBoard.HOME_LANE_START_STEP) * 4.0;
            }
        }

        score += RNG.nextDouble() * (difficulty == AIDifficulty.HARD ? 2.5 : 8.0);
        return score;
    }

    public static String chooseAIMove(GameState state) {
        PlayerState active = LudoEngine.getActivePlayer(state);
        if (state.legalTokenIds.isEmpty()) {
            throw new IllegalStateException("No legal moves available for AI.");
        }
        if (state.legalTokenIds.size() == 1) {
            return state.legalTokenIds.get(0);
        }

        String bestId = state.legalTokenIds.get(0);
        double bestScore = Double.NEGATIVE_INFINITY;
        for (String id : state.legalTokenIds) {
            double s = scoreMove(state, id, active.difficulty);
            if (s > bestScore) {
                bestScore = s;
                bestId = id;
            }
        }
        return bestId;
    }
}
