import {
  BASE_STEP,
  FINISH_STEP,
  HOME_LANE_START_STEP,
  MAX_OUTER_STEP,
  TRACK_LENGTH,
  getTrackIndex,
  isSafeTrackIndex,
} from './board';
import { getActivePlayer, getOpponentBlockadeIndices, getTargetStep } from './engine';
import type { AIDifficulty, GameState, PlayerColor } from './types';

function trackDistanceBehind(attackerIdx: number, targetIdx: number): number {
  return (targetIdx - attackerIdx + TRACK_LENGTH) % TRACK_LENGTH;
}

/**
 * Estimate how many opponent tokens are within 1..6 steps behind `trackIdx`
 * and could potentially capture a token sitting there.
 */
function dangerCountAt(state: GameState, myColor: PlayerColor, trackIdx: number): number {
  if (isSafeTrackIndex(trackIdx)) return 0;

  let threats = 0;
  for (const opponent of state.players) {
    if (opponent.color === myColor || opponent.rank !== null) continue;
    for (const token of opponent.tokens) {
      if (token.step < 0 || token.step > MAX_OUTER_STEP) continue;
      const oppIdx = getTrackIndex(opponent.color, token.step);
      if (oppIdx === null) continue;
      const dist = trackDistanceBehind(oppIdx, trackIdx);
      if (dist >= 1 && dist <= 6 && token.step + dist <= MAX_OUTER_STEP) {
        threats += 1;
      }
    }
  }
  return threats;
}

/** Return how many opponent tokens sit on `trackIdx` (with their total progress). */
function getCapturableOpponents(
  state: GameState,
  myColor: PlayerColor,
  trackIdx: number,
): { count: number; totalProgress: number } {
  if (isSafeTrackIndex(trackIdx)) return { count: 0, totalProgress: 0 };
  let count = 0;
  let totalProgress = 0;
  for (const opponent of state.players) {
    if (opponent.color === myColor) continue;
    const victims = opponent.tokens.filter((t) => getTrackIndex(t.color, t.step) === trackIdx);
    if (state.rules.enableBlockades && victims.length >= 2) continue;
    for (const v of victims) {
      count += 1;
      totalProgress += v.step;
    }
  }
  return { count, totalProgress };
}

/** Count how many friendly tokens currently occupy `trackIdx` (excluding `excludeId`). */
function friendlyCountOnTrack(state: GameState, myColor: PlayerColor, trackIdx: number, excludeId: string): number {
  const me = state.players.find((p) => p.color === myColor);
  if (!me) return 0;
  let count = 0;
  for (const t of me.tokens) {
    if (t.id === excludeId) continue;
    if (getTrackIndex(myColor, t.step) === trackIdx) {
      count += 1;
    }
  }
  return count;
}

export function scoreMove(state: GameState, tokenId: string, difficulty: AIDifficulty): number {
  const active = getActivePlayer(state);
  const dice = state.diceValue;
  if (dice === null) return -Infinity;

  const token = active.tokens.find((t) => t.id === tokenId);
  if (!token) return -Infinity;

  const blockades = getOpponentBlockadeIndices(state, active.color);
  const dest = getTargetStep(state, token, dice, blockades);
  if (dest === null) return -Infinity;

  if (difficulty === 'easy') {
    let easyScore = Math.random() * 40;
    if (dest === FINISH_STEP) easyScore += 60;
    const destTrack = getTrackIndex(active.color, dest);
    if (destTrack !== null && getCapturableOpponents(state, active.color, destTrack).count > 0) {
      easyScore += 45;
    }
    if (token.step === BASE_STEP) easyScore += 20;
    return easyScore;
  }

  const fromTrack = getTrackIndex(active.color, token.step);
  const destTrack = getTrackIndex(active.color, dest);
  let score = 0;

  // 1. Finishing a token is highest priority
  if (dest === FINISH_STEP) {
    score += 180;
    if (state.rules.bonusOnFinish) score += 25;
  }

  // 2. Entering the protected home lane
  if (token.step <= MAX_OUTER_STEP && dest >= HOME_LANE_START_STEP && dest < FINISH_STEP) {
    score += 95;
  }

  // 3. Capturing opponent tokens (higher value for knocking back advanced opponents!)
  if (destTrack !== null) {
    const victims = getCapturableOpponents(state, active.color, destTrack);
    if (victims.count > 0) {
      score += 120 + victims.count * 25 + victims.totalProgress * (difficulty === 'hard' ? 1.8 : 0.8);
      if (state.rules.bonusOnCapture) score += 20;
    }
  }

  // 4. Bringing a token out of home base onto the board
  if (token.step === BASE_STEP && dest === 0) {
    const activeOnBoard = active.tokens.filter((t) => t.step >= 0 && t.step < FINISH_STEP).length;
    score += activeOnBoard === 0 ? 110 : difficulty === 'hard' ? 78 : 68;
  }

  // 5. Safety & threat avoidance
  if (destTrack !== null && isSafeTrackIndex(destTrack)) {
    score += 36;
  }

  if (fromTrack !== null) {
    const currentDanger = dangerCountAt(state, active.color, fromTrack);
    const futureDanger = destTrack !== null ? dangerCountAt(state, active.color, destTrack) : 0;

    if (difficulty === 'hard') {
      // Strongly prefer escaping imminent capture, especially for advanced tokens
      const progressFactor = 1 + token.step / 35;
      if (currentDanger > 0 && futureDanger === 0) {
        score += 42 * progressFactor + currentDanger * 16;
      } else {
        score += (currentDanger - futureDanger) * 24 * progressFactor;
      }
      // Penalize abandoning a safe star while an enemy waits right ahead? Slightly only if stepping into danger
      if (isSafeTrackIndex(fromTrack) && futureDanger > 0) {
        score -= 20 * futureDanger;
      }
    } else {
      // Medium
      score += (currentDanger - futureDanger) * 18;
    }
  } else if (destTrack !== null && difficulty === 'hard') {
    const landingDanger = dangerCountAt(state, active.color, destTrack);
    score -= landingDanger * 14;
  }

  // 6. Blockade synergies (when enabled)
  if (state.rules.enableBlockades && destTrack !== null) {
    const alliesAtDest = friendlyCountOnTrack(state, active.color, destTrack, token.id);
    if (alliesAtDest === 1) {
      score += difficulty === 'hard' ? 42 : 24;
    }
    if (fromTrack !== null) {
      const alliesAtFrom = friendlyCountOnTrack(state, active.color, fromTrack, token.id);
      if (alliesAtFrom === 1 && !isSafeTrackIndex(fromTrack)) {
        // Breaking an existing protective pair
        score -= difficulty === 'hard' ? 22 : 10;
      }
    }
  }

  // 7. General progress bonus (nudge tokens forward toward home)
  if (dest > token.step && token.step !== BASE_STEP) {
    score += dest * (difficulty === 'hard' ? 0.55 : 0.35);
    // Slight bonus for getting a token close to home lane entry
    if (dest >= HOME_LANE_START_STEP) {
      score += 18 + (dest - HOME_LANE_START_STEP) * 4;
    }
  }

  // Small tie-breaker jitter so bots don't feel robotic
  score += Math.random() * (difficulty === 'hard' ? 2.5 : 8);

  return score;
}

/** Pick the best legal token ID for an AI player. */
export function chooseAIMove(state: GameState): string {
  const active = getActivePlayer(state);
  if (state.legalTokenIds.length === 0) {
    throw new Error('No legal moves available for AI.');
  }
  if (state.legalTokenIds.length === 1) {
    return state.legalTokenIds[0];
  }

  let bestId = state.legalTokenIds[0];
  let bestScore = -Infinity;

  for (const id of state.legalTokenIds) {
    const s = scoreMove(state, id, active.difficulty);
    if (s > bestScore) {
      bestScore = s;
      bestId = id;
    }
  }
  return bestId;
}
