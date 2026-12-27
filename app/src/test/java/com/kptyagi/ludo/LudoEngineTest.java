package com.kptyagi.ludo;

import com.kptyagi.ludo.game.GameTypes.AIDifficulty;
import com.kptyagi.ludo.game.GameTypes.BoardMode;
import com.kptyagi.ludo.game.GameTypes.GamePhase;
import com.kptyagi.ludo.game.GameTypes.GameRules;
import com.kptyagi.ludo.game.GameTypes.GameState;
import com.kptyagi.ludo.game.GameTypes.MoveResult;
import com.kptyagi.ludo.game.GameTypes.PlayerColor;
import com.kptyagi.ludo.game.GameTypes.PlayerConfig;
import com.kptyagi.ludo.game.GameTypes.PlayerKind;
import com.kptyagi.ludo.game.GameTypes.PlayerState;
import com.kptyagi.ludo.game.GameTypes.RollResult;
import com.kptyagi.ludo.game.GameTypes.TokenState;
import com.kptyagi.ludo.game.LudoAI;
import com.kptyagi.ludo.game.LudoBoard;
import com.kptyagi.ludo.game.LudoBoard.GridCoord;
import com.kptyagi.ludo.game.LudoEngine;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LudoEngineTest {

    private List<PlayerConfig> makePlayers(int count, boolean allHuman) {
        List<PlayerConfig> list = new ArrayList<>();
        list.add(new PlayerConfig(PlayerColor.RED, "Red", allHuman ? PlayerKind.HUMAN : PlayerKind.AI, AIDifficulty.HARD, true));
        list.add(new PlayerConfig(PlayerColor.GREEN, "Green", allHuman ? PlayerKind.HUMAN : PlayerKind.AI, AIDifficulty.MEDIUM, count >= 3));
        list.add(new PlayerConfig(PlayerColor.YELLOW, "Yellow", allHuman ? PlayerKind.HUMAN : PlayerKind.AI, AIDifficulty.HARD, count >= 3));
        list.add(new PlayerConfig(PlayerColor.BLUE, "Blue", allHuman ? PlayerKind.HUMAN : PlayerKind.AI, AIDifficulty.EASY, count >= 4 || count == 2));
        return list;
    }

    @Test
    public void outerTrackHas52UniqueValidCoords() {
        assertEquals(LudoBoard.TRACK_LENGTH, LudoBoard.OUTER_TRACK.length);
        Set<String> seen = new HashSet<>();
        for (GridCoord c : LudoBoard.OUTER_TRACK) {
            assertTrue(c.row >= 0 && c.row < 15);
            assertTrue(c.col >= 0 && c.col < 15);
            assertTrue(seen.add(c.row + "," + c.col));
        }
    }

    @Test
    public void outerTrackDisjointFromHomeLanes() {
        Set<String> outer = new HashSet<>();
        for (GridCoord c : LudoBoard.OUTER_TRACK) outer.add(c.row + "," + c.col);
        Set<String> homes = new HashSet<>();
        for (PlayerColor color : PlayerColor.ORDER) {
            GridCoord[] lane = LudoBoard.HOME_LANES.get(color);
            assertEquals(LudoBoard.HOME_LANE_LENGTH, lane.length);
            for (GridCoord c : lane) {
                String k = c.row + "," + c.col;
                assertFalse(outer.contains(k));
                assertTrue(homes.add(k));
            }
        }
    }

    @Test
    public void preserves90DegreeRotationalSymmetry() {
        for (int i = 0; i < LudoBoard.TRACK_LENGTH; i++) {
            GridCoord a = LudoBoard.OUTER_TRACK[i];
            GridCoord b = LudoBoard.OUTER_TRACK[(i + 13) % LudoBoard.TRACK_LENGTH];
            assertEquals(a.col, b.row);
            assertEquals(14 - a.row, b.col);
        }
    }

    @Test
    public void safeSquaresAndGateAdjacency() {
        assertEquals(8, LudoBoard.SAFE_TRACK_INDICES.size());
        for (PlayerColor color : PlayerColor.ORDER) {
            assertTrue(LudoBoard.isSafeTrackIndex(LudoBoard.START_TRACK_INDEX.get(color)));
            int gateIdx = LudoBoard.getTrackIndex(color, LudoBoard.MAX_OUTER_STEP);
            GridCoord gate = LudoBoard.OUTER_TRACK[gateIdx];
            GridCoord lane0 = LudoBoard.HOME_LANES.get(color)[0];
            int manhattan = Math.abs(gate.row - lane0.row) + Math.abs(gate.col - lane0.col);
            assertEquals(1, manhattan);
        }
    }

    @Test
    public void skipsTurnWhenInBaseWithoutSix() {
        GameState game = LudoEngine.createGame(makePlayers(4, true), new GameRules());
        RollResult res = LudoEngine.applyRoll(game, 4);
        assertTrue(res.noMovesSkipped);
        assertEquals(PlayerColor.GREEN, LudoEngine.getActivePlayer(res.state).color);
    }

    @Test
    public void exitsBaseOnlyOnSixAndGrantsBonusRoll() {
        GameState game = LudoEngine.createGame(makePlayers(2, true), new GameRules());
        RollResult res = LudoEngine.applyRoll(game, 6);
        assertFalse(res.noMovesSkipped);
        assertEquals(4, res.legalTokenIds.size());
        assertTrue(LudoEngine.areLegalMovesEquivalent(res.state));

        MoveResult mv = LudoEngine.applyMove(res.state, "red-0");
        assertTrue(mv.enteredBoard);
        assertEquals(0, mv.toStep);
        assertTrue(mv.bonusTurn);
        assertEquals("six", mv.bonusReason);
        assertEquals(PlayerColor.RED, LudoEngine.getActivePlayer(mv.state).color);
    }

    @Test
    public void tripleSixForfeitsTurn() {
        GameRules rules = new GameRules();
        rules.tripleSixForfeit = true;
        GameState st = LudoEngine.createGame(makePlayers(2, true), rules);
        st = LudoEngine.applyMove(LudoEngine.applyRoll(st, 6).state, "red-0").state;
        st = LudoEngine.applyMove(LudoEngine.applyRoll(st, 6).state, "red-0").state;
        RollResult third = LudoEngine.applyRoll(st, 6);
        assertTrue(third.tripleSixForfeited);
        assertEquals(PlayerColor.BLUE, LudoEngine.getActivePlayer(third.state).color);
    }

    @Test
    public void captureSendsOpponentHomeAndAwardsBonus() {
        GameState st = LudoEngine.createGame(makePlayers(2, true), new GameRules());
        st.players.get(0).tokens.get(0).step = 1;  // track 1
        st.players.get(1).tokens.get(0).step = 25; // track 51 -> +2 = track 1
        st.activePlayerIndex = 1;

        RollResult r = LudoEngine.applyRoll(st, 2);
        MoveResult m = LudoEngine.applyMove(r.state, "yellow-0");
        assertEquals(1, m.capturedTokens.size());
        assertEquals("red-0", m.capturedTokens.get(0).id);
        assertEquals(LudoBoard.BASE_STEP, m.state.players.get(0).tokens.get(0).step);
        assertTrue(m.bonusTurn);
        assertEquals("capture", m.bonusReason);
    }

    @Test
    public void safeStarPreventsCapture() {
        GameState st = LudoEngine.createGame(makePlayers(2, true), new GameRules());
        st.players.get(0).tokens.get(0).step = 8;  // track 8 (star)
        st.players.get(1).tokens.get(0).step = 32; // track 6 -> +2 = track 8
        st.activePlayerIndex = 1;

        RollResult r = LudoEngine.applyRoll(st, 2);
        MoveResult m = LudoEngine.applyMove(r.state, "yellow-0");
        assertTrue(m.enteredSafe);
        assertTrue(m.capturedTokens.isEmpty());
        assertEquals(8, m.state.players.get(0).tokens.get(0).step);
    }

    @Test
    public void exactRollRequiredToFinish() {
        GameState st = LudoEngine.createGame(makePlayers(2, true), new GameRules());
        st.players.get(0).tokens.get(0).step = 54;
        assertTrue(LudoEngine.getLegalTokenIds(st, st.players.get(0), 3).isEmpty());
        assertEquals(Arrays.asList("red-0"), LudoEngine.getLegalTokenIds(st, st.players.get(0), 2));
        MoveResult m = LudoEngine.applyMove(LudoEngine.applyRoll(st, 2).state, "red-0");
        assertTrue(m.finishedToken);
        assertEquals(LudoBoard.FINISH_STEP, m.toStep);
        assertTrue(m.bonusTurn);
    }

    @Test
    public void blockadesPreventPassingAndLanding() {
        GameRules rules = new GameRules();
        rules.enableBlockades = true;
        GameState st = LudoEngine.createGame(makePlayers(2, true), rules);
        st.players.get(1).tokens.get(0).step = 29; // track 3
        st.players.get(1).tokens.get(1).step = 29; // track 3
        st.players.get(0).tokens.get(0).step = 1;  // track 1

        assertTrue(LudoEngine.getLegalTokenIds(st, st.players.get(0), 2).isEmpty());
        assertTrue(LudoEngine.getLegalTokenIds(st, st.players.get(0), 4).isEmpty());
        assertEquals(Arrays.asList("red-0"), LudoEngine.getLegalTokenIds(st, st.players.get(0), 1));
    }

    @Test
    public void quickModeWinEndsTwoPlayerGame() {
        GameRules rules = new GameRules();
        rules.mode = BoardMode.QUICK;
        GameState st = LudoEngine.createGame(makePlayers(2, true), rules);
        assertEquals(2, st.tokensPerPlayer);
        st.players.get(0).tokens.get(0).step = LudoBoard.FINISH_STEP;
        st.players.get(0).tokens.get(1).step = LudoBoard.FINISH_STEP - 1;

        MoveResult m = LudoEngine.applyMove(LudoEngine.applyRoll(st, 1).state, "red-1");
        assertTrue(m.gameOver);
        assertEquals(GamePhase.FINISHED, m.state.phase);
        assertEquals(Arrays.asList(PlayerColor.RED, PlayerColor.BLUE), m.state.rankings);
    }

    @Test
    public void completesThirtyFullFourPlayerAIMatches() {
        for (int g = 0; g < 30; g++) {
            GameRules rules = new GameRules();
            rules.mode = (g % 2 == 0) ? BoardMode.CLASSIC : BoardMode.QUICK;
            rules.enableBlockades = (g % 3 == 0);
            rules.tripleSixForfeit = true;

            GameState st = LudoEngine.createGame(makePlayers(4, false), rules);
            int totalTokens = st.players.size() * st.tokensPerPlayer;
            int steps = 0;

            while (st.phase != GamePhase.FINISHED && steps < 4000) {
                if (st.phase == GamePhase.AWAITING_ROLL) {
                    st = LudoEngine.applyRoll(st).state;
                } else {
                    String pick = LudoAI.chooseAIMove(st);
                    assertTrue(st.legalTokenIds.contains(pick));
                    st = LudoEngine.applyMove(st, pick).state;
                }

                int count = 0;
                for (PlayerState p : st.players) {
                    for (TokenState t : p.tokens) {
                        count += 1;
                        assertTrue(t.step >= LudoBoard.BASE_STEP && t.step <= LudoBoard.FINISH_STEP);
                    }
                }
                assertEquals(totalTokens, count);
                steps += 1;
            }
            assertEquals(GamePhase.FINISHED, st.phase);
            assertEquals(4, new HashSet<>(st.rankings).size());
        }
    }

    @Test
    public void hardAIPrioritizesFinishAndCapture() {
        GameState fin = LudoEngine.createGame(makePlayers(2, false), new GameRules());
        fin.players.get(0).tokens.get(0).step = 55;
        fin.players.get(0).tokens.get(1).step = 10;
        assertEquals("red-0", LudoAI.chooseAIMove(LudoEngine.applyRoll(fin, 1).state));

        GameState cap = LudoEngine.createGame(makePlayers(2, false), new GameRules());
        cap.players.get(0).tokens.get(0).step = 10; // +4 -> track 14 (captures)
        cap.players.get(0).tokens.get(1).step = 20;
        cap.players.get(1).tokens.get(0).step = 40; // track 14
        assertEquals("red-0", LudoAI.chooseAIMove(LudoEngine.applyRoll(cap, 4).state));
    }

    @Test
    public void twoPlayerCrossHousesAreOppositeCorners() {
        assertEquals(PlayerColor.BLUE, PlayerColor.RED.opposite());
        assertEquals(PlayerColor.YELLOW, PlayerColor.GREEN.opposite());
    }

    @Test(expected = IllegalArgumentException.class)
    public void twoPlayersOnSideHousesAreRejected() {
        List<PlayerConfig> list = makePlayers(2, true);
        list.set(1, new PlayerConfig(PlayerColor.GREEN, "Green", PlayerKind.HUMAN, AIDifficulty.MEDIUM, true));
        list.set(3, new PlayerConfig(PlayerColor.BLUE, "Blue", PlayerKind.HUMAN, AIDifficulty.EASY, false));
        LudoEngine.createGame(list, new GameRules());
    }
}
