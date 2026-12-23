import { describe, expect, it } from 'vitest';
import {
  BASE_STEP,
  FINISH_STEP,
  HOME_LANES,
  HOME_LANE_LENGTH,
  HOME_LANE_START_STEP,
  MAX_OUTER_STEP,
  OUTER_TRACK,
  SAFE_TRACK_INDICES,
  START_TRACK_INDEX,
  TRACK_LENGTH,
  getCellKey,
  getTrackIndex,
  isSafeTrackIndex,
} from '../board';
import { chooseAIMove } from '../ai';
import {
  applyMove,
  applyRoll,
  areLegalMovesEquivalent,
  createGame,
  getActivePlayer,
  getLegalTokenIds,
} from '../engine';
import { COLOR_ORDER, type PlayerConfig } from '../types';

function makePlayers(count = 4, allHuman = true): PlayerConfig[] {
  const configs: PlayerConfig[] = [
    { color: 'red', name: 'Red', kind: allHuman ? 'human' : 'ai', difficulty: 'hard', enabled: true },
    { color: 'green', name: 'Green', kind: allHuman ? 'human' : 'ai', difficulty: 'medium', enabled: count >= 3 },
    { color: 'yellow', name: 'Yellow', kind: allHuman ? 'human' : 'ai', difficulty: 'hard', enabled: true },
    { color: 'blue', name: 'Blue', kind: allHuman ? 'human' : 'ai', difficulty: 'easy', enabled: count >= 4 },
  ];
  return configs;
}

describe('Board geometry invariants', () => {
  it('has 52 unique valid outer track coordinates', () => {
    expect(OUTER_TRACK).toHaveLength(TRACK_LENGTH);
    const seen = new Set<string>();
    for (const { row, col } of OUTER_TRACK) {
      expect(row).toBeGreaterThanOrEqual(0);
      expect(row).toBeLessThan(15);
      expect(col).toBeGreaterThanOrEqual(0);
      expect(col).toBeLessThan(15);
      const key = `${row},${col}`;
      expect(seen.has(key)).toBe(false);
      seen.add(key);
    }
  });

  it('keeps outer track strictly disjoint from all home lanes', () => {
    const outerSet = new Set(OUTER_TRACK.map((c) => `${c.row},${c.col}`));
    const homeSet = new Set<string>();
    for (const color of COLOR_ORDER) {
      const lane = HOME_LANES[color];
      expect(lane).toHaveLength(HOME_LANE_LENGTH);
      for (const cell of lane) {
        const key = `${cell.row},${cell.col}`;
        expect(outerSet.has(key)).toBe(false);
        expect(homeSet.has(key)).toBe(false);
        homeSet.add(key);
      }
    }
  });

  it('preserves exact 90-degree clockwise rotational symmetry', () => {
    for (let i = 0; i < TRACK_LENGTH; i++) {
      const a = OUTER_TRACK[i];
      const b = OUTER_TRACK[(i + 13) % TRACK_LENGTH];
      // 90° clockwise rotation in 15x15 grid: (r, c) -> (c, 14 - r)
      expect(b.row).toBe(a.col);
      expect(b.col).toBe(14 - a.row);
    }
  });

  it('has 8 safe squares matching starts and stars', () => {
    expect(SAFE_TRACK_INDICES.size).toBe(8);
    expect([...SAFE_TRACK_INDICES].sort((a, b) => a - b)).toEqual([0, 8, 13, 21, 26, 34, 39, 47]);
    for (const color of COLOR_ORDER) {
      expect(isSafeTrackIndex(START_TRACK_INDEX[color])).toBe(true);
    }
  });

  it('maps step 50 to the gate immediately adjacent to home lane slot 0', () => {
    for (const color of COLOR_ORDER) {
      const gateIdx = getTrackIndex(color, MAX_OUTER_STEP)!;
      const gate = OUTER_TRACK[gateIdx];
      const firstLane = HOME_LANES[color][0];
      const manhattan = Math.abs(gate.row - firstLane.row) + Math.abs(gate.col - firstLane.col);
      expect(manhattan).toBe(1);
    }
  });
});

describe('Core Ludo engine rules', () => {
  it('skips turn when all tokens are in base and roll is not 6', () => {
    const game = createGame(makePlayers(4));
    const rolled = applyRoll(game, 4);
    expect(rolled.noMovesSkipped).toBe(true);
    expect(rolled.legalTokenIds).toEqual([]);
    expect(getActivePlayer(rolled.state).color).toBe('green');
  });

  it('allows exiting base only on a 6 and awards a bonus roll', () => {
    const game = createGame(makePlayers(2));
    const rolled = applyRoll(game, 6);
    expect(rolled.noMovesSkipped).toBe(false);
    expect(rolled.legalTokenIds).toEqual(['red-0', 'red-1', 'red-2', 'red-3']);
    expect(areLegalMovesEquivalent(rolled.state)).toBe(true);

    const moved = applyMove(rolled.state, 'red-0');
    expect(moved.enteredBoard).toBe(true);
    expect(moved.toStep).toBe(0);
    expect(moved.bonusTurn).toBe(true);
    expect(moved.bonusReason).toBe('six');
    expect(getActivePlayer(moved.state).color).toBe('red');
    expect(moved.state.phase).toBe('awaiting_roll');
  });

  it('forfeits turn on three consecutive 6s when tripleSixForfeit is enabled', () => {
    let state = createGame(makePlayers(2), { tripleSixForfeit: true });
    let r = applyRoll(state, 6);
    state = applyMove(r.state, 'red-0').state;
    expect(state.consecutiveSixes).toBe(1);

    r = applyRoll(state, 6);
    state = applyMove(r.state, 'red-0').state;
    expect(state.consecutiveSixes).toBe(2);

    r = applyRoll(state, 6);
    expect(r.tripleSixForfeited).toBe(true);
    expect(getActivePlayer(r.state).color).toBe('yellow');
    expect(r.state.consecutiveSixes).toBe(0);
  });

  it('captures unprotected opponent tokens and awards bonus roll', () => {
    let state = createGame(makePlayers(2), { bonusOnCapture: true });
    // Red puts token 0 at step 1 -> track 1
    state.players[0].tokens[0].step = 1;
    // Yellow puts token 0 at step 25 -> track (26+25)%52 = 51 -> moving 2 lands on track 1!
    state.players[1].tokens[0].step = 25;
    state.activePlayerIndex = 1; // Yellow

    const rolled = applyRoll(state, 2);
    const moved = applyMove(rolled.state, 'yellow-0');
    expect(moved.capturedTokens).toHaveLength(1);
    expect(moved.capturedTokens[0].id).toBe('red-0');
    expect(moved.bonusTurn).toBe(true);
    expect(moved.bonusReason).toBe('capture');
    expect(moved.state.players[0].tokens[0].step).toBe(BASE_STEP);
    expect(moved.state.players[0].stats.timesCaptured).toBe(1);
    expect(moved.state.players[1].stats.captures).toBe(1);
  });

  it('prevents capture on safe star squares and start squares', () => {
    let state = createGame(makePlayers(2));
    // Red token sits on star square track index 8 (step 8)
    state.players[0].tokens[0].step = 8;
    // Yellow token at step 32 -> track (26+32)%52 = 6; rolling 2 lands on track 8
    state.players[1].tokens[0].step = 32;
    state.activePlayerIndex = 1;

    const rolled = applyRoll(state, 2);
    const moved = applyMove(rolled.state, 'yellow-0');
    expect(moved.enteredSafe).toBe(true);
    expect(moved.capturedTokens).toHaveLength(0);
    expect(moved.state.players[0].tokens[0].step).toBe(8);
    expect(moved.state.players[1].tokens[0].step).toBe(34);
    expect(getCellKey('red', 8, 0)).toBe(getCellKey('yellow', 34, 0));
  });

  it('enforces exact roll to finish inside the center triangle', () => {
    const state = createGame(makePlayers(2));
    state.players[0].tokens[0].step = 54; // Needs 2 or less
    expect(getLegalTokenIds(state, state.players[0], 3)).toEqual([]);
    expect(getLegalTokenIds(state, state.players[0], 2)).toEqual(['red-0']);

    const rolled = applyRoll(state, 2);
    const moved = applyMove(rolled.state, 'red-0');
    expect(moved.finishedToken).toBe(true);
    expect(moved.toStep).toBe(FINISH_STEP);
    expect(moved.bonusTurn).toBe(true);
    expect(moved.bonusReason).toBe('finish');
  });

  it('enforces blockade passing and landing protection when enabled', () => {
    const state = createGame(makePlayers(2), { enableBlockades: true });
    // Yellow places 2 tokens on track index 3 -> relative step (3 - 26 + 52) % 52 = 29
    state.players[1].tokens[0].step = 29;
    state.players[1].tokens[1].step = 29;
    // Red token at step 1 -> track 1
    state.players[0].tokens[0].step = 1;

    // Rolling 2 would land on track 3 (blocked), rolling 4 would jump over track 3 (blocked)
    expect(getLegalTokenIds(state, state.players[0], 2)).toEqual([]);
    expect(getLegalTokenIds(state, state.players[0], 4)).toEqual([]);
    // Rolling 1 lands on track 2 (allowed)
    expect(getLegalTokenIds(state, state.players[0], 1)).toEqual(['red-0']);

    // When disabled, jumping/capturing is permitted
    const openState = createGame(makePlayers(2), { enableBlockades: false });
    openState.players[1].tokens[0].step = 29;
    openState.players[1].tokens[1].step = 29;
    openState.players[0].tokens[0].step = 1;
    expect(getLegalTokenIds(openState, openState.players[0], 2)).toEqual(['red-0']);
    expect(getLegalTokenIds(openState, openState.players[0], 4)).toEqual(['red-0']);
  });

  it('supports quick 2-token mode and completes 2-player win accurately', () => {
    let state = createGame(makePlayers(2), { mode: 'quick' });
    expect(state.tokensPerPlayer).toBe(2);
    state.players[0].tokens[0].step = FINISH_STEP;
    state.players[0].tokens[1].step = FINISH_STEP - 1;

    const r = applyRoll(state, 1);
    const m = applyMove(r.state, 'red-1');
    expect(m.gameOver).toBe(true);
    expect(m.playerWonRank).toBe(1);
    expect(m.state.phase).toBe('finished');
    expect(m.state.rankings).toEqual(['red', 'yellow']);
    expect(m.state.players[1].rank).toBe(2);
  });

  it('computes accurate pathSteps when crossing from outer track into home lane', () => {
    const state = createGame(makePlayers(2));
    state.players[0].tokens[0].step = 49;
    const r = applyRoll(state, 4);
    const m = applyMove(r.state, 'red-0');
    expect(m.enteredHomeLane).toBe(true);
    expect(m.pathSteps).toEqual([50, HOME_LANE_START_STEP, 52, 53]);
  });
});

describe('AI bot & full-match simulation stress test', () => {
  it('completes 30 full 4-player matches with zero invalid states or deadlocks', () => {
    for (let gameIdx = 0; gameIdx < 30; gameIdx++) {
      let state = createGame(makePlayers(4, false), {
        mode: gameIdx % 2 === 0 ? 'classic' : 'quick',
        enableBlockades: gameIdx % 3 === 0,
        tripleSixForfeit: true,
      });

      const expectedTotalTokens = state.players.length * state.tokensPerPlayer;
      let steps = 0;

      while (state.phase !== 'finished' && steps < 4000) {
        if (state.phase === 'awaiting_roll') {
          const rolled = applyRoll(state);
          state = rolled.state;
        } else if (state.phase === 'awaiting_move') {
          const pick = chooseAIMove(state);
          expect(state.legalTokenIds).toContain(pick);
          const moved = applyMove(state, pick);
          state = moved.state;
        }

        // Token conservation & range invariant (plain throws avoid Vitest matcher overhead in hot loop)
        const allTokens = state.players.flatMap((p) => p.tokens);
        if (allTokens.length !== expectedTotalTokens) {
          throw new Error(`Token conservation violated: ${allTokens.length} !== ${expectedTotalTokens}`);
        }
        for (const t of allTokens) {
          if (t.step < BASE_STEP || t.step > FINISH_STEP) {
            throw new Error(`Token ${t.id} out of range: ${t.step}`);
          }
        }
        steps += 1;
      }

      expect(state.phase).toBe('finished');
      expect(state.rankings).toHaveLength(4);
      expect(new Set(state.rankings).size).toBe(4);
    }
  }, 15000);

  it('hard AI prioritizes finishing and capturing over plain progress', () => {
    const state = createGame(makePlayers(2, false));
    state.players[0].tokens[0].step = 55; // 1 away from finish
    state.players[0].tokens[1].step = 10; // plain move
    const r = applyRoll(state, 1);
    expect(chooseAIMove(r.state)).toBe('red-0');

    const capState = createGame(makePlayers(2, false));
    // Red token 0 at step 10, Yellow token at step 12 -> track (26+12)%52=38; wait Red step 10 is track 10.
    // Put Yellow at track 13 (wait safe!) -> track 14! Yellow relative step = (14 - 26 + 52) % 52 = 40.
    capState.players[0].tokens[0].step = 10; // rolling 4 -> track 14 -> CAPTURE!
    capState.players[0].tokens[1].step = 20; // rolling 4 -> track 24 (no capture)
    capState.players[1].tokens[0].step = 40; // track 14 (non-safe!)
    const capRoll = applyRoll(capState, 4);
    expect(chooseAIMove(capRoll.state)).toBe('red-0');
  });
});
