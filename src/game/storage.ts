import {
  DEFAULT_PLAYER_CONFIGS,
  DEFAULT_PREFERENCES,
  DEFAULT_RULES,
  type GameRules,
  type GameState,
  type LifetimeStats,
  type PlayerConfig,
  type UserPreferences,
} from './types';

const STORAGE_KEYS = {
  savedGame: 'royal-ludo:saved-game:v1',
  preferences: 'royal-ludo:prefs:v1',
  stats: 'royal-ludo:stats:v1',
  setup: 'royal-ludo:setup:v1',
} as const;

function safeGet(key: string): string | null {
  try {
    return typeof window !== 'undefined' ? window.localStorage.getItem(key) : null;
  } catch {
    return null;
  }
}

function safeSet(key: string, value: string): void {
  try {
    if (typeof window !== 'undefined') {
      window.localStorage.setItem(key, value);
    }
  } catch {
    /* quota or private mode — silently ignore */
  }
}

function safeRemove(key: string): void {
  try {
    if (typeof window !== 'undefined') {
      window.localStorage.removeItem(key);
    }
  } catch {
    /* ignore */
  }
}

export function loadSavedGame(): GameState | null {
  const raw = safeGet(STORAGE_KEYS.savedGame);
  if (!raw) return null;
  try {
    const parsed = JSON.parse(raw) as GameState;
    if (!parsed || !Array.isArray(parsed.players) || parsed.players.length < 2) {
      return null;
    }
    if (parsed.phase === 'finished') {
      return null;
    }
    return parsed;
  } catch {
    return null;
  }
}

export function saveGame(state: GameState): void {
  if (state.phase === 'finished') {
    safeRemove(STORAGE_KEYS.savedGame);
    return;
  }
  safeSet(STORAGE_KEYS.savedGame, JSON.stringify(state));
}

export function clearSavedGame(): void {
  safeRemove(STORAGE_KEYS.savedGame);
}

export function loadPreferences(): UserPreferences {
  const raw = safeGet(STORAGE_KEYS.preferences);
  if (!raw) return { ...DEFAULT_PREFERENCES };
  try {
    return { ...DEFAULT_PREFERENCES, ...(JSON.parse(raw) as Partial<UserPreferences>) };
  } catch {
    return { ...DEFAULT_PREFERENCES };
  }
}

export function savePreferences(prefs: UserPreferences): void {
  safeSet(STORAGE_KEYS.preferences, JSON.stringify(prefs));
}

export function loadSetupConfig(): { players: PlayerConfig[]; rules: GameRules } {
  const raw = safeGet(STORAGE_KEYS.setup);
  if (!raw) {
    return { players: DEFAULT_PLAYER_CONFIGS.map((p) => ({ ...p })), rules: { ...DEFAULT_RULES } };
  }
  try {
    const parsed = JSON.parse(raw) as { players?: PlayerConfig[]; rules?: Partial<GameRules> };
    const players =
      Array.isArray(parsed.players) && parsed.players.length === 4
        ? parsed.players
        : DEFAULT_PLAYER_CONFIGS.map((p) => ({ ...p }));
    return { players, rules: { ...DEFAULT_RULES, ...parsed.rules } };
  } catch {
    return { players: DEFAULT_PLAYER_CONFIGS.map((p) => ({ ...p })), rules: { ...DEFAULT_RULES } };
  }
}

export function saveSetupConfig(players: PlayerConfig[], rules: GameRules): void {
  safeSet(STORAGE_KEYS.setup, JSON.stringify({ players, rules }));
}

export function emptyLifetimeStats(): LifetimeStats {
  return {
    gamesPlayed: 0,
    winsByColor: { red: 0, green: 0, yellow: 0, blue: 0 },
    humanWins: 0,
    aiWins: 0,
    totalCaptures: 0,
    totalSixes: 0,
    totalTurns: 0,
    recentMatches: [],
  };
}

export function loadLifetimeStats(): LifetimeStats {
  const raw = safeGet(STORAGE_KEYS.stats);
  if (!raw) return emptyLifetimeStats();
  try {
    const parsed = JSON.parse(raw) as Partial<LifetimeStats>;
    return {
      ...emptyLifetimeStats(),
      ...parsed,
      winsByColor: {
        red: parsed.winsByColor?.red ?? 0,
        green: parsed.winsByColor?.green ?? 0,
        yellow: parsed.winsByColor?.yellow ?? 0,
        blue: parsed.winsByColor?.blue ?? 0,
      },
      recentMatches: Array.isArray(parsed.recentMatches) ? parsed.recentMatches.slice(0, 12) : [],
    };
  } catch {
    return emptyLifetimeStats();
  }
}

export function recordFinishedGame(state: GameState): LifetimeStats {
  const stats = loadLifetimeStats();
  const winnerColor = state.rankings[0];
  const winner = state.players.find((p) => p.color === winnerColor);
  if (!winner) return stats;

  // Guard against double-recording same game ID
  if (stats.recentMatches.some((m) => m.id === state.id)) {
    return stats;
  }

  stats.gamesPlayed += 1;
  stats.winsByColor[winner.color] += 1;
  if (winner.kind === 'human') {
    stats.humanWins += 1;
  } else {
    stats.aiWins += 1;
  }
  stats.totalCaptures += state.players.reduce((sum, p) => sum + p.stats.captures, 0);
  stats.totalSixes += state.players.reduce((sum, p) => sum + p.stats.sixesRolled, 0);
  stats.totalTurns += state.turnNumber;

  const durationSec = Math.max(1, Math.round(((state.endedAt ?? Date.now()) - state.startedAt) / 1000));
  stats.recentMatches = [
    {
      id: state.id,
      date: state.endedAt ?? Date.now(),
      mode: state.rules.mode,
      playerCount: state.players.length,
      winnerColor: winner.color,
      winnerName: winner.name,
      winnerKind: winner.kind,
      turns: state.turnNumber,
      durationSec,
    },
    ...stats.recentMatches,
  ].slice(0, 10);

  safeSet(STORAGE_KEYS.stats, JSON.stringify(stats));
  return stats;
}

export function resetLifetimeStats(): LifetimeStats {
  const empty = emptyLifetimeStats();
  safeSet(STORAGE_KEYS.stats, JSON.stringify(empty));
  return empty;
}
