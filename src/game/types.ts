export type PlayerColor = 'red' | 'green' | 'yellow' | 'blue';

export type PlayerKind = 'human' | 'ai';

export type AIDifficulty = 'easy' | 'medium' | 'hard';

export type GamePhase = 'awaiting_roll' | 'awaiting_move' | 'finished';

export type TableTheme = 'daylight' | 'emerald';

export type BoardMode = 'classic' | 'quick';

export interface GameRules {
  /** classic = 4 tokens per player, quick = 2 tokens per player */
  mode: BoardMode;
  /** Rolling three consecutive 6s forfeits the turn and cancels the third 6 */
  tripleSixForfeit: boolean;
  /** Two or more same-color tokens on one outer cell form a blockade opponents cannot pass or capture */
  enableBlockades: boolean;
  /** Award an extra roll when capturing an opponent token */
  bonusOnCapture: boolean;
  /** Award an extra roll when bringing a token into the home finish */
  bonusOnFinish: boolean;
}

export const DEFAULT_RULES: GameRules = {
  mode: 'classic',
  tripleSixForfeit: true,
  enableBlockades: false,
  bonusOnCapture: true,
  bonusOnFinish: true,
};

export interface PlayerConfig {
  color: PlayerColor;
  name: string;
  kind: PlayerKind;
  difficulty: AIDifficulty;
  enabled: boolean;
}

export interface TokenState {
  /** Unique id like "red-0" */
  id: string;
  color: PlayerColor;
  /** 0..3 index within player's token set */
  slot: number;
  /**
   * Logical progress along this player's journey:
   * -1     = inside home base yard
   * 0..50  = outer 52-square shared track (relative to player's startIndex)
   * 51..55 = player's private 5-square colored home lane
   * 56     = finished inside center home triangle
   */
  step: number;
}

export interface PlayerStats {
  rolls: number;
  sixesRolled: number;
  captures: number;
  timesCaptured: number;
  movesMade: number;
  turnsTaken: number;
  blockedSkips: number;
}

export interface PlayerState {
  color: PlayerColor;
  name: string;
  kind: PlayerKind;
  difficulty: AIDifficulty;
  tokens: TokenState[];
  /** 1-based rank once finished, null while still playing */
  rank: number | null;
  stats: PlayerStats;
}

export type LogEntryKind =
  | 'roll'
  | 'move'
  | 'capture'
  | 'safe'
  | 'enter'
  | 'finish'
  | 'triple_six'
  | 'skip'
  | 'win'
  | 'system';

export interface LogEntry {
  id: number;
  turn: number;
  color: PlayerColor | null;
  kind: LogEntryKind;
  text: string;
  timestamp: number;
}

export interface GameState {
  id: string;
  rules: GameRules;
  tokensPerPlayer: number;
  players: PlayerState[];
  activePlayerIndex: number;
  phase: GamePhase;
  diceValue: number | null;
  /** How many consecutive 6s the current player has rolled in the current turn */
  consecutiveSixes: number;
  /** Token IDs eligible to move with the current diceValue */
  legalTokenIds: string[];
  /** Finished player colors in exact podium order (1st, 2nd, ...) */
  rankings: PlayerColor[];
  /** Total turns started */
  turnNumber: number;
  /** Started timestamp ms */
  startedAt: number;
  /** Ended timestamp ms, or null if still in progress */
  endedAt: number | null;
  /** Recent events (newest last, capped) */
  log: LogEntry[];
  /** Next unique log entry id */
  nextLogId: number;
  /** Pending bonus reason label for UI feedback */
  lastBanner: string | null;
}

export interface RollResult {
  state: GameState;
  dice: number;
  tripleSixForfeited: boolean;
  noMovesSkipped: boolean;
  legalTokenIds: string[];
}

export interface MoveResult {
  state: GameState;
  movedTokenId: string;
  color: PlayerColor;
  fromStep: number;
  toStep: number;
  /** Intermediate steps traversed (excluding fromStep, including toStep) for hop animation */
  pathSteps: number[];
  /** Captured opponent tokens that were sent back to base */
  capturedTokens: Array<{ id: string; color: PlayerColor; fromStep: number }>;
  enteredBoard: boolean;
  enteredSafe: boolean;
  enteredHomeLane: boolean;
  finishedToken: boolean;
  playerWonRank: number | null;
  bonusTurn: boolean;
  bonusReason: 'six' | 'capture' | 'finish' | null;
  gameOver: boolean;
}

export interface PlayerColorPalette {
  id: PlayerColor;
  label: string;
  primary: string;
  primaryLight: string;
  primaryDark: string;
  deep: string;
  soft: string;
  softBorder: string;
  textOnSoft: string;
  glow: string;
  /** Darker contrast color for badges / pips when yellow is bright */
  badgeText: string;
}

export const COLOR_ORDER: readonly PlayerColor[] = ['red', 'green', 'yellow', 'blue'];

export const COLOR_PALETTES: Record<PlayerColor, PlayerColorPalette> = {
  red: {
    id: 'red',
    label: 'Red',
    primary: '#D62828',
    primaryLight: '#F05454',
    primaryDark: '#9B1C1C',
    deep: '#7A1414',
    soft: '#FDE8E8',
    softBorder: '#F5B5B5',
    textOnSoft: '#8A1919',
    glow: 'rgba(214, 40, 40, 0.45)',
    badgeText: '#FFFFFF',
  },
  green: {
    id: 'green',
    label: 'Green',
    primary: '#16803C',
    primaryLight: '#2FA65A',
    primaryDark: '#105B2B',
    deep: '#0A3E1D',
    soft: '#E3F7EA',
    softBorder: '#A3E0B8',
    textOnSoft: '#0E5226',
    glow: 'rgba(22, 128, 60, 0.45)',
    badgeText: '#FFFFFF',
  },
  yellow: {
    id: 'yellow',
    label: 'Gold',
    primary: '#E5A50A',
    primaryLight: '#F7C948',
    primaryDark: '#B47900',
    deep: '#7B5000',
    soft: '#FEF7DB',
    softBorder: '#F2D57E',
    textOnSoft: '#6E4800',
    glow: 'rgba(229, 165, 10, 0.5)',
    badgeText: '#3B2500',
  },
  blue: {
    id: 'blue',
    label: 'Blue',
    primary: '#1E5CC7',
    primaryLight: '#4A84E8',
    primaryDark: '#164291',
    deep: '#0E2B61',
    soft: '#E4EEFC',
    softBorder: '#ABC5F0',
    textOnSoft: '#153B7D',
    glow: 'rgba(30, 92, 199, 0.45)',
    badgeText: '#FFFFFF',
  },
};

export const DEFAULT_PLAYER_CONFIGS: PlayerConfig[] = [
  { color: 'red', name: 'Aarav', kind: 'human', difficulty: 'medium', enabled: true },
  { color: 'green', name: 'Meera (Bot)', kind: 'ai', difficulty: 'medium', enabled: true },
  { color: 'yellow', name: 'Kabir (Bot)', kind: 'ai', difficulty: 'medium', enabled: true },
  { color: 'blue', name: 'Diya (Bot)', kind: 'ai', difficulty: 'hard', enabled: true },
];

export interface UserPreferences {
  soundEnabled: boolean;
  theme: TableTheme;
  autoMoveSingle: boolean;
  fastAnimations: boolean;
}

export const DEFAULT_PREFERENCES: UserPreferences = {
  soundEnabled: true,
  theme: 'daylight',
  autoMoveSingle: true,
  fastAnimations: false,
};

export interface LifetimeStats {
  gamesPlayed: number;
  winsByColor: Record<PlayerColor, number>;
  humanWins: number;
  aiWins: number;
  totalCaptures: number;
  totalSixes: number;
  totalTurns: number;
  recentMatches: Array<{
    id: string;
    date: number;
    mode: BoardMode;
    playerCount: number;
    winnerColor: PlayerColor;
    winnerName: string;
    winnerKind: PlayerKind;
    turns: number;
    durationSec: number;
  }>;
}
