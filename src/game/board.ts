import type { PlayerColor, TokenState } from './types';

export interface GridCoord {
  /** 0-indexed row from top (0..14) */
  row: number;
  /** 0-indexed column from left (0..14) */
  col: number;
}

export interface Point {
  /** Fractional board coordinate in cell units (0..15) where cell (r,c) center is (x=c+0.5, y=r+0.5) */
  x: number;
  y: number;
}

export const BOARD_SIZE = 15;
export const TRACK_LENGTH = 52;
export const HOME_LANE_LENGTH = 5;
export const MAX_OUTER_STEP = 50;
export const HOME_LANE_START_STEP = 51;
export const FINISH_STEP = 56;
export const BASE_STEP = -1;

/**
 * 52-square clockwise shared outer track in (row, col) coordinates.
 * Index 0 is Red's start square (6, 1).
 * Verified 4-fold rotational symmetry: (r, c) -> (c, 14 - r) shifts index by +13.
 */
export const OUTER_TRACK: readonly GridCoord[] = [
  // Red leg (0..12)
  { row: 6, col: 1 },  // 0  - Red Start (safe)
  { row: 6, col: 2 },  // 1
  { row: 6, col: 3 },  // 2
  { row: 6, col: 4 },  // 3
  { row: 6, col: 5 },  // 4
  { row: 5, col: 6 },  // 5
  { row: 4, col: 6 },  // 6
  { row: 3, col: 6 },  // 7
  { row: 2, col: 6 },  // 8  - Star (safe)
  { row: 1, col: 6 },  // 9
  { row: 0, col: 6 },  // 10
  { row: 0, col: 7 },  // 11 - Green home-lane gate
  { row: 0, col: 8 },  // 12

  // Green leg (13..25)
  { row: 1, col: 8 },  // 13 - Green Start (safe)
  { row: 2, col: 8 },  // 14
  { row: 3, col: 8 },  // 15
  { row: 4, col: 8 },  // 16
  { row: 5, col: 8 },  // 17
  { row: 6, col: 9 },  // 18
  { row: 6, col: 10 }, // 19
  { row: 6, col: 11 }, // 20
  { row: 6, col: 12 }, // 21 - Star (safe)
  { row: 6, col: 13 }, // 22
  { row: 6, col: 14 }, // 23
  { row: 7, col: 14 }, // 24 - Yellow home-lane gate
  { row: 8, col: 14 }, // 25

  // Yellow leg (26..38)
  { row: 8, col: 13 }, // 26 - Yellow Start (safe)
  { row: 8, col: 12 }, // 27
  { row: 8, col: 11 }, // 28
  { row: 8, col: 10 }, // 29
  { row: 8, col: 9 },  // 30
  { row: 9, col: 8 },  // 31
  { row: 10, col: 8 }, // 32
  { row: 11, col: 8 }, // 33
  { row: 12, col: 8 }, // 34 - Star (safe)
  { row: 13, col: 8 }, // 35
  { row: 14, col: 8 }, // 36
  { row: 14, col: 7 }, // 37 - Blue home-lane gate
  { row: 14, col: 6 }, // 38

  // Blue leg (39..51)
  { row: 13, col: 6 }, // 39 - Blue Start (safe)
  { row: 12, col: 6 }, // 40
  { row: 11, col: 6 }, // 41
  { row: 10, col: 6 }, // 42
  { row: 9, col: 6 },  // 43
  { row: 8, col: 5 },  // 44
  { row: 8, col: 4 },  // 45
  { row: 8, col: 3 },  // 46
  { row: 8, col: 2 },  // 47 - Star (safe)
  { row: 8, col: 1 },  // 48
  { row: 8, col: 0 },  // 49
  { row: 7, col: 0 },  // 50 - Red home-lane gate
  { row: 6, col: 0 },  // 51
];

export const START_TRACK_INDEX: Record<PlayerColor, number> = {
  red: 0,
  green: 13,
  yellow: 26,
  blue: 39,
};

export const GATE_TRACK_INDEX: Record<PlayerColor, number> = {
  red: 50,
  green: 11,
  yellow: 24,
  blue: 37,
};

/** 8 classic safe squares on the outer track (4 starts + 4 stars) */
export const STAR_TRACK_INDICES: readonly number[] = [8, 21, 34, 47];
export const START_TRACK_INDICES: readonly number[] = [0, 13, 26, 39];
export const SAFE_TRACK_INDICES: ReadonlySet<number> = new Set([
  ...START_TRACK_INDICES,
  ...STAR_TRACK_INDICES,
]);

/** 5 colored home-lane cells leading into the center triangle (indices 0..4 correspond to steps 51..55) */
export const HOME_LANES: Record<PlayerColor, readonly GridCoord[]> = {
  red: [
    { row: 7, col: 1 },
    { row: 7, col: 2 },
    { row: 7, col: 3 },
    { row: 7, col: 4 },
    { row: 7, col: 5 },
  ],
  green: [
    { row: 1, col: 7 },
    { row: 2, col: 7 },
    { row: 3, col: 7 },
    { row: 4, col: 7 },
    { row: 5, col: 7 },
  ],
  yellow: [
    { row: 7, col: 13 },
    { row: 7, col: 12 },
    { row: 7, col: 11 },
    { row: 7, col: 10 },
    { row: 7, col: 9 },
  ],
  blue: [
    { row: 13, col: 7 },
    { row: 12, col: 7 },
    { row: 11, col: 7 },
    { row: 10, col: 7 },
    { row: 9, col: 7 },
  ],
};

/** Corner yard origin [row, col] for each player's 6x6 home yard */
export const YARD_ORIGIN: Record<PlayerColor, GridCoord> = {
  red: { row: 0, col: 0 },
  green: { row: 0, col: 9 },
  yellow: { row: 9, col: 9 },
  blue: { row: 9, col: 0 },
};

/** Exact fractional centers of the 4 circular pads inside each 6x6 home yard */
export const BASE_SLOTS: Record<PlayerColor, readonly Point[]> = {
  red: [
    { x: 2.05, y: 2.05 },
    { x: 3.95, y: 2.05 },
    { x: 2.05, y: 3.95 },
    { x: 3.95, y: 3.95 },
  ],
  green: [
    { x: 11.05, y: 2.05 },
    { x: 12.95, y: 2.05 },
    { x: 11.05, y: 3.95 },
    { x: 12.95, y: 3.95 },
  ],
  yellow: [
    { x: 11.05, y: 11.05 },
    { x: 12.95, y: 11.05 },
    { x: 11.05, y: 12.95 },
    { x: 12.95, y: 12.95 },
  ],
  blue: [
    { x: 2.05, y: 11.05 },
    { x: 3.95, y: 11.05 },
    { x: 2.05, y: 12.95 },
    { x: 3.95, y: 12.95 },
  ],
};

/** Resting positions inside each player's colored center finish triangle (for up to 4 tokens) */
export const FINISH_SLOTS: Record<PlayerColor, readonly Point[]> = {
  red: [
    { x: 6.45, y: 7.5 },
    { x: 6.42, y: 6.82 },
    { x: 6.42, y: 8.18 },
    { x: 6.92, y: 7.5 },
  ],
  green: [
    { x: 7.5, y: 6.45 },
    { x: 6.82, y: 6.42 },
    { x: 8.18, y: 6.42 },
    { x: 7.5, y: 6.92 },
  ],
  yellow: [
    { x: 8.55, y: 7.5 },
    { x: 8.58, y: 6.82 },
    { x: 8.58, y: 8.18 },
    { x: 8.08, y: 7.5 },
  ],
  blue: [
    { x: 7.5, y: 8.55 },
    { x: 6.82, y: 8.58 },
    { x: 8.18, y: 8.58 },
    { x: 7.5, y: 8.08 },
  ],
};

/** Map a player's relative step (0..50) to the shared outer track index (0..51). Returns null outside outer track. */
export function getTrackIndex(color: PlayerColor, step: number): number | null {
  if (step < 0 || step > MAX_OUTER_STEP) return null;
  return (START_TRACK_INDEX[color] + step) % TRACK_LENGTH;
}

/** Check if a shared outer track index is safe from capture. */
export function isSafeTrackIndex(trackIndex: number): boolean {
  return SAFE_TRACK_INDICES.has(((trackIndex % TRACK_LENGTH) + TRACK_LENGTH) % TRACK_LENGTH);
}

/** Returns a unique occupancy key for any token on the board (used for stacking & collisions). */
export function getCellKey(color: PlayerColor, step: number, slot: number): string {
  if (step === BASE_STEP) return `base-${color}-${slot}`;
  if (step === FINISH_STEP) return `finish-${color}-${slot}`;
  if (step >= HOME_LANE_START_STEP) return `home-${color}-${step - HOME_LANE_START_STEP}`;
  const idx = getTrackIndex(color, step);
  return `track-${idx}`;
}

/** Convert a token's logical state to its exact center point in 15x15 board units. */
export function getTokenBoardPoint(color: PlayerColor, step: number, slot: number): Point {
  if (step === BASE_STEP) {
    return BASE_SLOTS[color][slot] ?? BASE_SLOTS[color][0];
  }
  if (step === FINISH_STEP) {
    return FINISH_SLOTS[color][slot] ?? FINISH_SLOTS[color][0];
  }
  if (step >= HOME_LANE_START_STEP) {
    const laneIdx = Math.min(HOME_LANES[color].length - 1, step - HOME_LANE_START_STEP);
    const cell = HOME_LANES[color][laneIdx];
    return { x: cell.col + 0.5, y: cell.row + 0.5 };
  }
  const trackIdx = getTrackIndex(color, step)!;
  const cell = OUTER_TRACK[trackIdx];
  return { x: cell.col + 0.5, y: cell.row + 0.5 };
}

/** Return visual offsets & scale when multiple tokens share the same tile. */
export function getClusterLayout(count: number, index: number): { dx: number; dy: number; scale: number } {
  if (count <= 1) {
    return { dx: 0, dy: 0, scale: 1 };
  }
  if (count === 2) {
    const offsets = [
      { dx: -0.2, dy: -0.05 },
      { dx: 0.2, dy: 0.05 },
    ];
    return { ...offsets[index % 2], scale: 0.78 };
  }
  if (count === 3) {
    const offsets = [
      { dx: 0, dy: -0.2 },
      { dx: -0.21, dy: 0.16 },
      { dx: 0.21, dy: 0.16 },
    ];
    return { ...offsets[index % 3], scale: 0.68 };
  }
  // 4 or more tokens packed tightly in a balanced ring/grid
  const ringOffsets = [
    { dx: -0.2, dy: -0.2 },
    { dx: 0.2, dy: -0.2 },
    { dx: -0.2, dy: 0.2 },
    { dx: 0.2, dy: 0.2 },
  ];
  if (count === 4) {
    return { ...ringOffsets[index % 4], scale: 0.62 };
  }
  const angle = (index / count) * Math.PI * 2 - Math.PI / 2;
  const radius = 0.24;
  return {
    dx: Math.cos(angle) * radius,
    dy: Math.sin(angle) * radius,
    scale: 0.54,
  };
}

/** Return the start direction angle (in degrees, 0 = right, 90 = down) for rendering arrow markers on start cells. */
export const START_ARROW_ANGLE: Record<PlayerColor, number> = {
  red: 0,
  green: 90,
  yellow: 180,
  blue: -90,
};

/** Direction angle pointing from a player's gate cell into their colored home lane. */
export const GATE_ARROW_ANGLE: Record<PlayerColor, number> = {
  red: 0,
  green: 90,
  yellow: 180,
  blue: -90,
};

/** Convenience helper to group active tokens by occupancy key. */
export function groupTokensByCell(tokens: TokenState[]): Map<string, TokenState[]> {
  const map = new Map<string, TokenState[]>();
  for (const token of tokens) {
    const key = getCellKey(token.color, token.step, token.slot);
    const group = map.get(key);
    if (group) {
      group.push(token);
    } else {
      map.set(key, [token]);
    }
  }
  return map;
}
