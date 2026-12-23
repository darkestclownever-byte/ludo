import {
  BASE_STEP,
  FINISH_STEP,
  HOME_LANE_START_STEP,
  MAX_OUTER_STEP,
  getTrackIndex,
  isSafeTrackIndex,
} from './board';
import {
  COLOR_ORDER,
  DEFAULT_RULES,
  type GameRules,
  type GameState,
  type LogEntry,
  type LogEntryKind,
  type MoveResult,
  type PlayerColor,
  type PlayerConfig,
  type PlayerState,
  type RollResult,
  type TokenState,
} from './types';

const MAX_LOG_ENTRIES = 60;

/** Uniform random dice roll 1..6 using crypto.getRandomValues when available. */
export function rollFairDie(): number {
  if (typeof globalThis.crypto !== 'undefined' && typeof globalThis.crypto.getRandomValues === 'function') {
    const buf = new Uint32Array(1);
    const limit = Math.floor(0x100000000 / 6) * 6;
    let value: number;
    do {
      globalThis.crypto.getRandomValues(buf);
      value = buf[0];
    } while (value >= limit);
    return (value % 6) + 1;
  }
  return Math.floor(Math.random() * 6) + 1;
}

function makeGameId(): string {
  return `ludo-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 7)}`;
}

function appendLog(
  state: GameState,
  color: PlayerColor | null,
  kind: LogEntryKind,
  text: string,
): GameState {
  const entry: LogEntry = {
    id: state.nextLogId,
    turn: state.turnNumber,
    color,
    kind,
    text,
    timestamp: Date.now(),
  };
  const nextLog = [...state.log, entry];
  return {
    ...state,
    nextLogId: state.nextLogId + 1,
    log: nextLog.length > MAX_LOG_ENTRIES ? nextLog.slice(nextLog.length - MAX_LOG_ENTRIES) : nextLog,
  };
}

function clonePlayers(players: PlayerState[]): PlayerState[] {
  return players.map((p) => ({
    ...p,
    stats: { ...p.stats },
    tokens: p.tokens.map((t) => ({ ...t })),
  }));
}

export function getActivePlayer(state: GameState): PlayerState {
  return state.players[state.activePlayerIndex];
}

export function getAllTokens(state: GameState): TokenState[] {
  const out: TokenState[] = [];
  for (const player of state.players) {
    for (const token of player.tokens) {
      out.push(token);
    }
  }
  return out;
}

export function findToken(state: GameState, tokenId: string): { player: PlayerState; token: TokenState } | null {
  for (const player of state.players) {
    for (const token of player.tokens) {
      if (token.id === tokenId) {
        return { player, token };
      }
    }
  }
  return null;
}

/**
 * Returns outer track indices that currently hold an opponent blockade (2+ tokens of same opponent color).
 * Empty set if blockades rule is disabled.
 */
export function getOpponentBlockadeIndices(state: GameState, movingColor: PlayerColor): Set<number> {
  const blocked = new Set<number>();
  if (!state.rules.enableBlockades) return blocked;

  const counts = new Map<string, number>();
  for (const player of state.players) {
    if (player.color === movingColor) continue;
    for (const token of player.tokens) {
      const idx = getTrackIndex(token.color, token.step);
      if (idx === null) continue;
      const key = `${player.color}:${idx}`;
      const next = (counts.get(key) ?? 0) + 1;
      counts.set(key, next);
      if (next >= 2) {
        blocked.add(idx);
      }
    }
  }
  return blocked;
}

/** Create a brand-new Ludo game state from player configs and rules. */
export function createGame(configs: PlayerConfig[], rulesInput?: Partial<GameRules>): GameState {
  const rules: GameRules = { ...DEFAULT_RULES, ...rulesInput };
  const tokensPerPlayer = rules.mode === 'quick' ? 2 : 4;

  // Keep canonical clockwise order (red -> green -> yellow -> blue)
  const orderedEnabled = COLOR_ORDER.map((c) => configs.find((cfg) => cfg.color === c)).filter(
    (cfg): cfg is PlayerConfig => Boolean(cfg && cfg.enabled),
  );

  if (orderedEnabled.length < 2) {
    throw new Error('At least 2 players must be enabled to start a Ludo game.');
  }

  const players: PlayerState[] = orderedEnabled.map((cfg) => ({
    color: cfg.color,
    name: cfg.name.trim() || `${cfg.color[0].toUpperCase()}${cfg.color.slice(1)}`,
    kind: cfg.kind,
    difficulty: cfg.difficulty,
    rank: null,
    stats: {
      rolls: 0,
      sixesRolled: 0,
      captures: 0,
      timesCaptured: 0,
      movesMade: 0,
      turnsTaken: 0,
      blockedSkips: 0,
    },
    tokens: Array.from({ length: tokensPerPlayer }, (_, slot) => ({
      id: `${cfg.color}-${slot}`,
      color: cfg.color,
      slot,
      step: BASE_STEP,
    })),
  }));

  let state: GameState = {
    id: makeGameId(),
    rules,
    tokensPerPlayer,
    players,
    activePlayerIndex: 0,
    phase: 'awaiting_roll',
    diceValue: null,
    consecutiveSixes: 0,
    legalTokenIds: [],
    rankings: [],
    turnNumber: 1,
    startedAt: Date.now(),
    endedAt: null,
    log: [],
    nextLogId: 1,
    lastBanner: null,
  };

  state = appendLog(
    state,
    players[0].color,
    'system',
    `Match started (${players.length} players · ${rules.mode === 'quick' ? 'Quick 2-Token' : 'Classic 4-Token'}). ${players[0].name} rolls first!`,
  );

  return state;
}

/** Determine the destination step if a token moves with `dice`. Returns null if illegal. */
export function getTargetStep(
  state: GameState,
  token: TokenState,
  dice: number,
  opponentBlockades?: Set<number>,
): number | null {
  if (dice < 1 || dice > 6) return null;
  if (token.step === FINISH_STEP) return null;

  const blockades = opponentBlockades ?? getOpponentBlockadeIndices(state, token.color);

  // Inside home base yard — can only exit on rolling a 6
  if (token.step === BASE_STEP) {
    if (dice !== 6) return null;
    const startTrackIdx = getTrackIndex(token.color, 0);
    if (startTrackIdx !== null && blockades.has(startTrackIdx)) {
      return null;
    }
    return 0;
  }

  const dest = token.step + dice;
  if (dest > FINISH_STEP) return null;

  // When blockades are enabled, check every outer track square stepped onto or across
  if (blockades.size > 0) {
    for (let s = token.step + 1; s <= Math.min(dest, MAX_OUTER_STEP); s++) {
      const idx = getTrackIndex(token.color, s);
      if (idx !== null && blockades.has(idx)) {
        return null;
      }
    }
  }

  return dest;
}

/** Compute all legal token IDs for the given player and dice value. */
export function getLegalTokenIds(state: GameState, player: PlayerState, dice: number): string[] {
  const blockades = getOpponentBlockadeIndices(state, player.color);
  const legal: string[] = [];
  for (const token of player.tokens) {
    if (getTargetStep(state, token, dice, blockades) !== null) {
      legal.push(token.id);
    }
  }
  return legal;
}

/** Advance turn index to the next player who has not yet finished. */
function getNextActivePlayerIndex(players: PlayerState[], currentIndex: number): number {
  const total = players.length;
  for (let offset = 1; offset <= total; offset++) {
    const idx = (currentIndex + offset) % total;
    if (players[idx].rank === null) {
      return idx;
    }
  }
  return currentIndex;
}

function advanceTurn(state: GameState, players: PlayerState[]): GameState {
  const nextIdx = getNextActivePlayerIndex(players, state.activePlayerIndex);
  return {
    ...state,
    players,
    activePlayerIndex: nextIdx,
    phase: 'awaiting_roll',
    diceValue: null,
    consecutiveSixes: 0,
    legalTokenIds: [],
    turnNumber: state.turnNumber + 1,
  };
}

/**
 * Roll the die for the active player.
 * Pass `forcedValue` (1..6) for deterministic testing.
 */
export function applyRoll(state: GameState, forcedValue?: number): RollResult {
  if (state.phase !== 'awaiting_roll') {
    throw new Error(`Cannot roll during phase "${state.phase}"`);
  }

  const dice = forcedValue ?? rollFairDie();
  if (dice < 1 || dice > 6 || !Number.isInteger(dice)) {
    throw new Error(`Invalid die value: ${dice}`);
  }

  const players = clonePlayers(state.players);
  const active = players[state.activePlayerIndex];

  active.stats.rolls += 1;
  if (state.consecutiveSixes === 0) {
    active.stats.turnsTaken += 1;
  }

  const nextSixStreak = dice === 6 ? state.consecutiveSixes + 1 : 0;
  if (dice === 6) {
    active.stats.sixesRolled += 1;
  }

  // Triple-6 forfeit rule
  if (state.rules.tripleSixForfeit && nextSixStreak >= 3) {
    const banner = `${active.name} rolled three 6s — turn forfeited!`;
    let nextState = advanceTurn(
      { ...state, lastBanner: banner },
      players,
    );
    nextState = appendLog(nextState, active.color, 'triple_six', `${active.name} rolled a third 6 in a row! Turn forfeited.`);
    return {
      state: nextState,
      dice,
      tripleSixForfeited: true,
      noMovesSkipped: false,
      legalTokenIds: [],
    };
  }

  const probeState: GameState = {
    ...state,
    players,
    diceValue: dice,
    consecutiveSixes: nextSixStreak,
  };
  const legalTokenIds = getLegalTokenIds(probeState, active, dice);

  if (legalTokenIds.length === 0) {
    active.stats.blockedSkips += 1;
    const reason =
      active.tokens.every((t) => t.step === BASE_STEP || t.step === FINISH_STEP) && dice !== 6
        ? 'needs a 6 to exit'
        : 'no legal move';
    const banner = `${active.name} rolled ${dice} (${reason}) — turn passed.`;
    let nextState = advanceTurn({ ...probeState, lastBanner: banner }, players);
    nextState = appendLog(nextState, active.color, 'skip', `${active.name} rolled ${dice} — ${reason}.`);
    return {
      state: nextState,
      dice,
      tripleSixForfeited: false,
      noMovesSkipped: true,
      legalTokenIds: [],
    };
  }

  let nextState: GameState = {
    ...probeState,
    phase: 'awaiting_move',
    legalTokenIds,
    lastBanner: dice === 6 ? `${active.name} rolled a 6! Move a token for a bonus roll.` : null,
  };
  nextState = appendLog(
    nextState,
    active.color,
    'roll',
    `${active.name} rolled ${dice}${nextSixStreak === 2 ? ' (double 6!)' : ''}.`,
  );

  return {
    state: nextState,
    dice,
    tripleSixForfeited: false,
    noMovesSkipped: false,
    legalTokenIds,
  };
}

/**
 * Execute a move for `tokenId` using `state.diceValue`.
 * Returns the updated state plus full transition details for animation & SFX.
 */
export function applyMove(state: GameState, tokenId: string): MoveResult {
  if (state.phase !== 'awaiting_move' || state.diceValue === null) {
    throw new Error(`Cannot move during phase "${state.phase}"`);
  }
  if (!state.legalTokenIds.includes(tokenId)) {
    throw new Error(`Token "${tokenId}" is not a legal move for dice ${state.diceValue}`);
  }

  const dice = state.diceValue;
  const players = clonePlayers(state.players);
  const active = players[state.activePlayerIndex];
  const token = active.tokens.find((t) => t.id === tokenId);
  if (!token) {
    throw new Error(`Token "${tokenId}" not found on active player`);
  }

  const fromStep = token.step;
  const targetStep = getTargetStep(state, token, dice);
  if (targetStep === null) {
    throw new Error(`No valid target step for token "${tokenId}" with dice ${dice}`);
  }

  const pathSteps: number[] = [];
  if (fromStep === BASE_STEP) {
    pathSteps.push(0);
  } else {
    for (let s = fromStep + 1; s <= targetStep; s++) {
      pathSteps.push(s);
    }
  }

  token.step = targetStep;
  active.stats.movesMade += 1;

  const enteredBoard = fromStep === BASE_STEP && targetStep === 0;
  const enteredHomeLane = fromStep <= MAX_OUTER_STEP && targetStep >= HOME_LANE_START_STEP && targetStep < FINISH_STEP;
  const finishedToken = targetStep === FINISH_STEP;

  // Determine landing safety & check captures
  const destTrackIdx = getTrackIndex(active.color, targetStep);
  const enteredSafe = destTrackIdx !== null && isSafeTrackIndex(destTrackIdx);
  const capturedTokens: Array<{ id: string; color: PlayerColor; fromStep: number }> = [];

  if (destTrackIdx !== null && !enteredSafe) {
    for (const opponent of players) {
      if (opponent.color === active.color) continue;
      const onCell = opponent.tokens.filter((ot) => getTrackIndex(ot.color, ot.step) === destTrackIdx);
      // With blockades enabled, 2+ tokens on one cell cannot be captured (already blocked upstream)
      if (onCell.length > 0 && !(state.rules.enableBlockades && onCell.length >= 2)) {
        for (const victim of onCell) {
          capturedTokens.push({ id: victim.id, color: victim.color, fromStep: victim.step });
          victim.step = BASE_STEP;
          active.stats.captures += 1;
          opponent.stats.timesCaptured += 1;
        }
      }
    }
  }

  // Check if this player just finished all their tokens
  let rankings = [...state.rankings];
  let playerWonRank: number | null = null;
  let endedAt = state.endedAt;
  let gameOver = false;

  if (active.tokens.every((t) => t.step === FINISH_STEP) && active.rank === null) {
    playerWonRank = rankings.length + 1;
    active.rank = playerWonRank;
    rankings.push(active.color);

    const remainingUnfinished = players.filter((p) => p.rank === null);
    if (remainingUnfinished.length <= 1) {
      // Auto-rank final player so podium is complete
      if (remainingUnfinished.length === 1) {
        const last = remainingUnfinished[0];
        last.rank = rankings.length + 1;
        rankings.push(last.color);
      }
      endedAt = Date.now();
      gameOver = true;
    }
  }

  // Determine bonus turn eligibility
  let bonusReason: 'six' | 'capture' | 'finish' | null = null;
  if (!gameOver && active.rank === null) {
    if (capturedTokens.length > 0 && state.rules.bonusOnCapture) {
      bonusReason = 'capture';
    } else if (finishedToken && state.rules.bonusOnFinish) {
      bonusReason = 'finish';
    } else if (dice === 6) {
      bonusReason = 'six';
    }
  }
  const bonusTurn = bonusReason !== null;

  let nextState: GameState = {
    ...state,
    players,
    rankings,
    endedAt,
  };

  // Log rich narrative entries
  if (enteredBoard) {
    nextState = appendLog(nextState, active.color, 'enter', `${active.name} launched a token onto the board!`);
  } else if (finishedToken) {
    nextState = appendLog(nextState, active.color, 'finish', `${active.name} brought a token safely home!`);
  } else if (enteredHomeLane) {
    nextState = appendLog(nextState, active.color, 'move', `${active.name} moved into their Home Lane (+${dice}).`);
  } else {
    nextState = appendLog(nextState, active.color, 'move', `${active.name} moved forward ${dice} ${dice === 1 ? 'space' : 'spaces'}.`);
  }

  if (capturedTokens.length > 0) {
    const names = capturedTokens
      .map((c) => players.find((p) => p.color === c.color)?.name ?? c.color)
      .join(' & ');
    nextState = appendLog(nextState, active.color, 'capture', `${active.name} captured ${names}! Bonus roll earned.`);
  } else if (enteredSafe && !enteredBoard) {
    nextState = appendLog(nextState, active.color, 'safe', `${active.name} landed on a safe star.`);
  }

  if (playerWonRank !== null) {
    const suffix = playerWonRank === 1 ? '1st' : playerWonRank === 2 ? '2nd' : playerWonRank === 3 ? '3rd' : `${playerWonRank}th`;
    nextState = appendLog(
      nextState,
      active.color,
      'win',
      `${active.name} finished in ${suffix} place!`,
    );
  }

  // Finalize turn transition
  if (gameOver) {
    const winner = players.find((p) => p.color === rankings[0]);
    nextState = {
      ...nextState,
      phase: 'finished',
      diceValue: null,
      legalTokenIds: [],
      consecutiveSixes: 0,
      lastBanner: winner ? `${winner.name} wins the match!` : 'Match complete!',
    };
  } else if (bonusTurn) {
    const reasonText =
      bonusReason === 'capture'
        ? `Capture! ${active.name} gets a bonus roll!`
        : bonusReason === 'finish'
          ? `Home! ${active.name} gets a bonus roll!`
          : `${active.name} rolled a 6 — roll again!`;
    nextState = {
      ...nextState,
      phase: 'awaiting_roll',
      diceValue: null,
      legalTokenIds: [],
      // Keep consecutiveSixes ONLY if the last die was 6; reset if capture/finish gave bonus on non-6
      consecutiveSixes: dice === 6 ? state.consecutiveSixes : 0,
      lastBanner: reasonText,
    };
  } else {
    const nextIdx = getNextActivePlayerIndex(players, state.activePlayerIndex);
    const nextPlayer = players[nextIdx];
    const banner =
      playerWonRank !== null
        ? `${active.name} finished #${playerWonRank}! ${nextPlayer.name}'s turn.`
        : `${nextPlayer.name}'s turn to roll.`;
    nextState = advanceTurn({ ...nextState, lastBanner: banner }, players);
  }

  return {
    state: nextState,
    movedTokenId: tokenId,
    color: active.color,
    fromStep,
    toStep: targetStep,
    pathSteps,
    capturedTokens,
    enteredBoard,
    enteredSafe,
    enteredHomeLane,
    finishedToken,
    playerWonRank,
    bonusTurn,
    bonusReason,
    gameOver,
  };
}

/** Utility: check if two legal tokens are functionally identical (e.g. both in base or on same step). */
export function areLegalMovesEquivalent(state: GameState): boolean {
  if (state.legalTokenIds.length <= 1) return true;
  const active = getActivePlayer(state);
  const steps = new Set(
    state.legalTokenIds
      .map((id) => active.tokens.find((t) => t.id === id)?.step)
      .filter((s): s is number => s !== undefined),
  );
  return steps.size === 1;
}
