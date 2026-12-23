import { useMemo } from 'react';
import {
  BASE_SLOTS,
  GATE_ARROW_ANGLE,
  GATE_TRACK_INDEX,
  HOME_LANES,
  OUTER_TRACK,
  STAR_TRACK_INDICES,
  START_ARROW_ANGLE,
  START_TRACK_INDEX,
  YARD_ORIGIN,
  getCellKey,
  getClusterLayout,
  getTokenBoardPoint,
  getTrackIndex,
} from '../game/board';
import { COLOR_ORDER, COLOR_PALETTES, type GameState, type PlayerColor, type TokenState } from '../game/types';

export interface CaptureBurst {
  id: number;
  x: number;
  y: number;
  color: PlayerColor;
}

interface LudoBoardProps {
  state: GameState;
  /** Animated step overrides keyed by tokenId (used during hop-by-hop movement) */
  animatedSteps: Record<string, number>;
  /** Token ID currently mid-hop for bounce elevation */
  hoppingTokenId: string | null;
  /** Tokens currently flying back to base after capture */
  returningTokenIds: ReadonlySet<string>;
  /** Active capture burst rings */
  captureBursts: CaptureBurst[];
  /** Whether human input is currently allowed to pick a legal token */
  canSelectToken: boolean;
  onSelectToken: (tokenId: string) => void;
}

function EightPointStar({ cx, cy, rOuter, rInner, fill, stroke }: { cx: number; cy: number; rOuter: number; rInner: number; fill: string; stroke: string }) {
  const points: string[] = [];
  for (let i = 0; i < 16; i++) {
    const angle = (i * Math.PI) / 8 - Math.PI / 2;
    const r = i % 2 === 0 ? rOuter : rInner;
    points.push(`${(cx + Math.cos(angle) * r).toFixed(1)},${(cy + Math.sin(angle) * r).toFixed(1)}`);
  }
  return <polygon points={points.join(' ')} fill={fill} stroke={stroke} strokeWidth="3.5" strokeLinejoin="round" />;
}

function DirectionChevron({ cx, cy, angleDeg, color }: { cx: number; cy: number; angleDeg: number; color: string }) {
  return (
    <g transform={`translate(${cx}, ${cy}) rotate(${angleDeg})`}>
      <path
        d="M -18 -16 L 10 0 L -18 16 L -8 0 Z"
        fill={color}
        fillOpacity="0.9"
      />
    </g>
  );
}

/** Crisp glossy 3D crown pawn rendered inside each token button */
function PawnSvg({
  tokenId,
  color,
  isLegal,
  isBlockadeMember,
}: {
  tokenId: string;
  color: PlayerColor;
  isLegal: boolean;
  isBlockadeMember: boolean;
}) {
  const p = COLOR_PALETTES[color];
  const gradId = `pawn-body-${tokenId}`;
  const rimId = `pawn-rim-${tokenId}`;

  return (
    <svg viewBox="0 0 64 76" className="w-full h-full overflow-visible" aria-hidden="true">
      <defs>
        <radialGradient id={gradId} cx="35%" cy="28%" r="72%">
          <stop offset="0%" stopColor="#FFFFFF" stopOpacity="0.72" />
          <stop offset="28%" stopColor={p.primaryLight} />
          <stop offset="72%" stopColor={p.primary} />
          <stop offset="100%" stopColor={p.deep} />
        </radialGradient>
        <linearGradient id={rimId} x1="0%" y1="0%" x2="0%" y2="100%">
          <stop offset="0%" stopColor="#FFF8E1" />
          <stop offset="100%" stopColor="#C9A238" />
        </linearGradient>
      </defs>

      {/* Contact shadow on parchment tile */}
      <ellipse cx="32" cy="67" rx="20" ry="7" fill="rgba(26, 14, 6, 0.36)" />

      {/* Outer golden base collar when legal */}
      {isLegal && (
        <ellipse
          cx="32"
          cy="61"
          rx="24"
          ry="10"
          fill="none"
          stroke="#FACC15"
          strokeWidth="3.5"
        />
      )}

      {/* Lower plinth */}
      <ellipse cx="32" cy="61" rx="19" ry="7.5" fill={p.deep} stroke="#FFF6DF" strokeWidth="2.4" />

      {/* Sculpted teardrop pawn body */}
      <path
        d="M 15 58 C 15 44, 22 33, 32 14 C 42 33, 49 44, 49 58 C 49 63, 15 63, 15 58 Z"
        fill={`url(#${gradId})`}
        stroke={isBlockadeMember ? '#F5C542' : '#FFFFFF'}
        strokeWidth={isBlockadeMember ? '3.4' : '2.4'}
        strokeLinejoin="round"
      />

      {/* Specular gloss arc */}
      <path
        d="M 22 52 C 22 43, 25 36, 29 25"
        fill="none"
        stroke="#FFFFFF"
        strokeOpacity="0.52"
        strokeWidth="3"
        strokeLinecap="round"
      />

      {/* Top sphere crown */}
      <circle
        cx="32"
        cy="17"
        r="11.5"
        fill={`url(#${gradId})`}
        stroke="#FFFFFF"
        strokeWidth="2.4"
      />
      <circle cx="27.8" cy="12.8" r="3.2" fill="#FFFFFF" fillOpacity="0.65" />

      {/* Brass collar ring around neck */}
      <ellipse
        cx="32"
        cy="28"
        rx="7.5"
        ry="2.6"
        fill={`url(#${rimId})`}
        stroke={p.deep}
        strokeWidth="1"
      />
    </svg>
  );
}

export function LudoBoard({
  state,
  animatedSteps,
  hoppingTokenId,
  returningTokenIds,
  captureBursts,
  canSelectToken,
  onSelectToken,
}: LudoBoardProps) {
  const legalSet = useMemo(() => new Set(canSelectToken ? state.legalTokenIds : []), [canSelectToken, state.legalTokenIds]);

  const startColorByTrackIndex = useMemo(() => {
    const map = new Map<number, PlayerColor>();
    for (const c of COLOR_ORDER) {
      map.set(START_TRACK_INDEX[c], c);
    }
    return map;
  }, []);

  const gateColorByTrackIndex = useMemo(() => {
    const map = new Map<number, PlayerColor>();
    for (const c of COLOR_ORDER) {
      map.set(GATE_TRACK_INDEX[c], c);
    }
    return map;
  }, []);

  const starSet = useMemo(() => new Set(STAR_TRACK_INDICES), []);

  // Build rendered tokens list with animated step overrides and occupancy clustering
  const { renderedTokens, blockadeCells } = useMemo(() => {
    const all: Array<{ token: TokenState; effectiveStep: number }> = [];
    for (const player of state.players) {
      for (const token of player.tokens) {
        const effectiveStep = animatedSteps[token.id] ?? token.step;
        all.push({ token, effectiveStep });
      }
    }

    // Group by rendered cell so overlapping tokens fan out clearly
    const groups = new Map<string, Array<{ token: TokenState; effectiveStep: number }>>();
    const colorTrackCounts = new Map<string, number>();

    for (const item of all) {
      const key = getCellKey(item.token.color, item.effectiveStep, item.token.slot);
      const list = groups.get(key);
      if (list) list.push(item);
      else groups.set(key, [item]);

      const tIdx = getTrackIndex(item.token.color, item.effectiveStep);
      if (tIdx !== null && state.rules.enableBlockades) {
        const ck = `${item.token.color}:${tIdx}`;
        colorTrackCounts.set(ck, (colorTrackCounts.get(ck) ?? 0) + 1);
      }
    }

    const activeBlockadeTracks = new Set<string>();
    const blockadeList: Array<{ trackIdx: number; color: PlayerColor }> = [];
    if (state.rules.enableBlockades) {
      for (const [ck, count] of colorTrackCounts.entries()) {
        if (count >= 2) {
          activeBlockadeTracks.add(ck);
          const [color, idxStr] = ck.split(':');
          blockadeList.push({ color: color as PlayerColor, trackIdx: Number(idxStr) });
        }
      }
    }

    const positioned = all.map(({ token, effectiveStep }) => {
      const key = getCellKey(token.color, effectiveStep, token.slot);
      const group = groups.get(key) ?? [];
      const indexInGroup = group.findIndex((g) => g.token.id === token.id);
      const basePt = getTokenBoardPoint(token.color, effectiveStep, token.slot);
      const layout = getClusterLayout(group.length, indexInGroup);
      const trackIdx = getTrackIndex(token.color, effectiveStep);
      const isBlockadeMember = trackIdx !== null && activeBlockadeTracks.has(`${token.color}:${trackIdx}`);
      const isLegal = legalSet.has(token.id);
      const isHopping = hoppingTokenId === token.id;
      const isReturning = returningTokenIds.has(token.id);

      // Compute clear z-index so lower-row & legal tokens sit cleanly in front
      const yLayer = Math.round(basePt.y * 10);
      const zIndex = isHopping ? 45 : isReturning ? 42 : isLegal ? 30 + indexInGroup : 10 + (yLayer % 18) + indexInGroup;

      return {
        token,
        effectiveStep,
        x: basePt.x + layout.dx,
        y: basePt.y + layout.dy,
        scale: layout.scale,
        zIndex,
        isLegal,
        isHopping,
        isReturning,
        isBlockadeMember,
        stackCount: group.length,
      };
    });

    return { renderedTokens: positioned, blockadeCells: blockadeList };
  }, [state.players, state.rules.enableBlockades, animatedSteps, legalSet, hoppingTokenId, returningTokenIds]);

  const activePlayer = state.players[state.activePlayerIndex];

  return (
    <div className="board-frame relative w-full aspect-square rounded-[22px] sm:rounded-[28px] p-2.5 sm:p-3.5 md:p-4 select-none">
      {/* Decorative corner brass rivets */}
      <span className="pointer-events-none absolute top-2 left-2 w-2 h-2 rounded-full bg-amber-300/80 shadow-inner" />
      <span className="pointer-events-none absolute top-2 right-2 w-2 h-2 rounded-full bg-amber-300/80 shadow-inner" />
      <span className="pointer-events-none absolute bottom-2 left-2 w-2 h-2 rounded-full bg-amber-300/80 shadow-inner" />
      <span className="pointer-events-none absolute bottom-2 right-2 w-2 h-2 rounded-full bg-amber-300/80 shadow-inner" />

      <div className="board-inlay relative w-full h-full rounded-[12px] sm:rounded-[16px] overflow-hidden bg-[#FAF5E9]">
        {/* Static Crisp 15x15 SVG Ludo Board */}
        <svg
          viewBox="0 0 1500 1500"
          className="absolute inset-0 w-full h-full block"
          role="img"
          aria-label="Classic 15 by 15 Ludo board"
        >
          <defs>
            {COLOR_ORDER.map((c) => {
              const p = COLOR_PALETTES[c];
              return (
                <linearGradient key={c} id={`yard-grad-${c}`} x1="0%" y1="0%" x2="100%" y2="100%">
                  <stop offset="0%" stopColor={p.primaryLight} />
                  <stop offset="55%" stopColor={p.primary} />
                  <stop offset="100%" stopColor={p.primaryDark} />
                </linearGradient>
              );
            })}
            <radialGradient id="parchment-bg" cx="50%" cy="50%" r="65%">
              <stop offset="0%" stopColor="#FFFDF7" />
              <stop offset="100%" stopColor="#F3EAD6" />
            </radialGradient>
            <radialGradient id="medallion-gold" cx="35%" cy="30%" r="75%">
              <stop offset="0%" stopColor="#FFF5CC" />
              <stop offset="55%" stopColor="#E5B63A" />
              <stop offset="100%" stopColor="#9C6F11" />
            </radialGradient>
          </defs>

          {/* Parchment base */}
          <rect x="0" y="0" width="1500" height="1500" fill="url(#parchment-bg)" />

          {/* Four 6x6 Corner Home Yards */}
          {COLOR_ORDER.map((c) => {
            const origin = YARD_ORIGIN[c];
            const palette = COLOR_PALETTES[c];
            const isActiveYard = activePlayer?.color === c && state.phase !== 'finished';
            const x = origin.col * 100;
            const y = origin.row * 100;
            const pads = BASE_SLOTS[c];

            return (
              <g key={`yard-${c}`}>
                <rect x={x} y={y} width="600" height="600" fill={`url(#yard-grad-${c})`} />
                {/* Subtle inner frame highlight when it's this player's turn */}
                {isActiveYard && (
                  <rect
                    x={x + 14}
                    y={y + 14}
                    width="572"
                    height="572"
                    rx="34"
                    fill="none"
                    stroke="#FFF6C9"
                    strokeWidth="12"
                    strokeOpacity="0.82"
                  />
                )}
                {/* Inner recessed cream pawn yard card */}
                <rect
                  x={x + 76}
                  y={y + 76}
                  width="448"
                  height="448"
                  rx="62"
                  fill="#FFFBF2"
                  stroke={palette.deep}
                  strokeWidth="8"
                  strokeOpacity="0.22"
                />
                {/* Delicate dashed decorative trim inside yard */}
                <rect
                  x={x + 98}
                  y={y + 98}
                  width="404"
                  height="404"
                  rx="48"
                  fill="none"
                  stroke={palette.primary}
                  strokeWidth="3.5"
                  strokeOpacity="0.2"
                  strokeDasharray="14 10"
                />
                {/* 4 circular pawn resting pads */}
                {pads.map((pt, idx) => (
                  <g key={`${c}-pad-${idx}`}>
                    <circle
                      cx={pt.x * 100}
                      cy={pt.y * 100}
                      r="56"
                      fill={palette.soft}
                      stroke={palette.primary}
                      strokeWidth="6"
                    />
                    <circle
                      cx={pt.x * 100}
                      cy={pt.y * 100}
                      r="39"
                      fill="#FFFDF8"
                      stroke={palette.softBorder}
                      strokeWidth="4"
                    />
                  </g>
                ))}
              </g>
            );
          })}

          {/* 52 Outer Track Tiles */}
          {OUTER_TRACK.map((cell, trackIdx) => {
            const startColor = startColorByTrackIndex.get(trackIdx);
            const gateColor = gateColorByTrackIndex.get(trackIdx);
            const isStar = starSet.has(trackIdx);
            const x = cell.col * 100;
            const y = cell.row * 100;
            const cx = x + 50;
            const cy = y + 50;

            let fill = (trackIdx % 2 === 0) ? '#FCF7EC' : '#F4ECDA';
            if (startColor) fill = COLOR_PALETTES[startColor].primary;
            else if (isStar) fill = '#FDF3D1';

            return (
              <g key={`track-${trackIdx}`}>
                <rect
                  x={x}
                  y={y}
                  width="100"
                  height="100"
                  fill={fill}
                  stroke="#C4B69D"
                  strokeWidth="3"
                />
                {startColor && (
                  <>
                    <rect
                      x={x + 6}
                      y={y + 6}
                      width="88"
                      height="88"
                      rx="10"
                      fill="none"
                      stroke="#FFF6DF"
                      strokeWidth="3"
                      strokeOpacity="0.45"
                    />
                    <DirectionChevron
                      cx={cx}
                      cy={cy}
                      angleDeg={START_ARROW_ANGLE[startColor]}
                      color="#FFFBF0"
                    />
                  </>
                )}
                {gateColor && !startColor && (
                  <DirectionChevron
                    cx={cx}
                    cy={cy}
                    angleDeg={GATE_ARROW_ANGLE[gateColor]}
                    color={COLOR_PALETTES[gateColor].primary}
                  />
                )}
                {isStar && (
                  <EightPointStar
                    cx={cx}
                    cy={cy}
                    rOuter={34}
                    rInner={16}
                    fill="#EAB308"
                    stroke="#8A5600"
                  />
                )}
              </g>
            );
          })}

          {/* Four 5-cell Colored Home Lanes */}
          {COLOR_ORDER.map((c) => {
            const p = COLOR_PALETTES[c];
            return HOME_LANES[c].map((cell, idx) => {
              const x = cell.col * 100;
              const y = cell.row * 100;
              return (
                <g key={`lane-${c}-${idx}`}>
                  <rect
                    x={x}
                    y={y}
                    width="100"
                    height="100"
                    fill={p.primary}
                    stroke="#FFF7E2"
                    strokeWidth="3"
                    strokeOpacity="0.65"
                  />
                  <rect
                    x={x + 12}
                    y={y + 12}
                    width="76"
                    height="76"
                    rx="10"
                    fill={p.primaryLight}
                    fillOpacity="0.3"
                  />
                  {/* Subtle guiding dot */}
                  <circle cx={x + 50} cy={y + 50} r="7" fill="#FFFBF0" fillOpacity="0.42" />
                </g>
              );
            });
          })}

          {/* Center 3x3 Home Triangle Sanctuary */}
          <g>
            <polygon points="600,600 750,750 600,900" fill={`url(#yard-grad-red)`} stroke="#FFF7E2" strokeWidth="4" />
            <polygon points="600,600 900,600 750,750" fill={`url(#yard-grad-green)`} stroke="#FFF7E2" strokeWidth="4" />
            <polygon points="900,600 900,900 750,750" fill={`url(#yard-grad-yellow)`} stroke="#FFF7E2" strokeWidth="4" />
            <polygon points="600,900 900,900 750,750" fill={`url(#yard-grad-blue)`} stroke="#FFF7E2" strokeWidth="4" />
            <rect x="600" y="600" width="300" height="300" fill="none" stroke="#8C6220" strokeWidth="5" />
            {/* Gold Compass Rosette Center */}
            <circle cx="750" cy="750" r="44" fill="url(#medallion-gold)" stroke="#6E4409" strokeWidth="4" />
            <EightPointStar cx={750} cy={750} rOuter={26} rInner={12} fill="#FFF8DC" stroke="#8A5600" />
          </g>

          {/* Blockade Shield Highlights when Blockades house rule is ON */}
          {blockadeCells.map(({ trackIdx, color }) => {
            const cell = OUTER_TRACK[trackIdx];
            return (
              <rect
                key={`block-${trackIdx}-${color}`}
                x={cell.col * 100 + 5}
                y={cell.row * 100 + 5}
                width="90"
                height="90"
                rx="14"
                fill={COLOR_PALETTES[color].primary}
                fillOpacity="0.18"
                stroke={COLOR_PALETTES[color].primaryDark}
                strokeWidth="7"
                strokeDasharray="16 8"
              />
            );
          })}

          {/* Subtle cross-grid crisp perimeter frame */}
          <rect x="0" y="0" width="1500" height="1500" fill="none" stroke="#7A5630" strokeWidth="8" strokeOpacity="0.4" />
        </svg>

        {/* Capture Burst Visual Feedback */}
        {captureBursts.map((burst) => (
          <div
            key={burst.id}
            className="capture-burst pointer-events-none absolute rounded-full z-30"
            style={{
              left: `${(burst.x / 15) * 100}%`,
              top: `${(burst.y / 15) * 100}%`,
              width: '10%',
              height: '10%',
              border: `4px solid ${COLOR_PALETTES[burst.color].primary}`,
              background: `${COLOR_PALETTES[burst.color].primary}33`,
            }}
          />
        ))}

        {/* Interactive Animated Pawn Tokens Overlay */}
        {renderedTokens.map(({ token, x, y, scale, zIndex, isLegal, isHopping, isReturning, isBlockadeMember }) => {
          const palette = COLOR_PALETTES[token.color];
          const canDim = canSelectToken && !isLegal && token.color === activePlayer.color;
          const label = `${palette.label} token ${token.slot + 1}${isLegal ? ' — click to move' : ''}`;

          return (
            <button
              key={token.id}
              type="button"
              disabled={!isLegal}
              onClick={() => isLegal && onSelectToken(token.id)}
              aria-label={label}
              className={`token-button ${isLegal ? 'token-legal' : ''} ${isHopping ? 'token-hopping' : ''} ${
                isReturning ? 'token-captured' : ''
              }`}
              style={
                {
                  left: `${(x / 15) * 100}%`,
                  top: `${(y / 15) * 100}%`,
                  width: '6.8%',
                  height: '8.1%',
                  zIndex,
                  opacity: canDim ? 0.62 : 1,
                  '--token-scale': scale,
                  cursor: isLegal ? 'pointer' : 'default',
                } as React.CSSProperties
              }
            >
              {/* Pulsing golden selection halo under legal tokens */}
              {isLegal && (
                <span
                  className="token-legal-ring pointer-events-none absolute left-1/2 top-[72%] w-[135%] h-[115%] rounded-full"
                  style={{
                    border: '3px solid #FACC15',
                    boxShadow: `0 0 12px ${palette.glow}`,
                  }}
                />
              )}

              {/* Focus ring for keyboard navigation */}
              <span
                className="token-focus-ring pointer-events-none absolute inset-[-4px] rounded-full opacity-0 transition-opacity"
                style={{ border: '2.5px solid #2563EB' }}
              />

              <PawnSvg tokenId={token.id} color={token.color} isLegal={isLegal} isBlockadeMember={isBlockadeMember} />
            </button>
          );
        })}
      </div>
    </div>
  );
}
