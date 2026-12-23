import { COLOR_PALETTES, type GameState } from '../game/types';
import { IconBot, IconClose, IconCrown, IconHome, IconRestart, IconTrophy, IconUser } from './Icons';

interface VictoryModalProps {
  open: boolean;
  state: GameState;
  onClose?: () => void;
  onPlayAgain: () => void;
  onNewSetup: () => void;
}

const MEDAL_STYLES: Record<number, { bg: string; text: string; label: string }> = {
  1: { bg: '#FACC15', text: '#422006', label: '1st' },
  2: { bg: '#CBD5E1', text: '#1E293B', label: '2nd' },
  3: { bg: '#D97706', text: '#FFFBEB', label: '3rd' },
  4: { bg: '#64748B', text: '#F8FAFC', label: '4th' },
};

export function VictoryModal({ open, state, onClose, onPlayAgain, onNewSetup }: VictoryModalProps) {
  if (!open) return null;

  const isGameOver = state.phase === 'finished';
  const sortedPlayers = [...state.players].sort((a, b) => {
    const ra = a.rank ?? 99;
    const rb = b.rank ?? 99;
    return ra - rb;
  });
  const champion = sortedPlayers[0];
  const champPalette = champion ? COLOR_PALETTES[champion.color] : COLOR_PALETTES.yellow;
  const durationSec = Math.max(1, Math.round(((state.endedAt ?? Date.now()) - state.startedAt) / 1000));
  const durationLabel = `${Math.floor(durationSec / 60)}m ${String(durationSec % 60).padStart(2, '0')}s`;

  return (
    <div
      className="fixed inset-0 z-[80] flex items-center justify-center p-4 bg-black/60 backdrop-blur-sm animate-fade-up"
      role="dialog"
      aria-modal="true"
      aria-label="Match standings"
    >
      <div className="relative w-full max-w-md rounded-3xl table-surface-strong overflow-hidden border-2 border-amber-400/70">
        {!isGameOver && onClose && (
          <button
            type="button"
            onClick={onClose}
            className="absolute top-3 right-3 z-10 w-8 h-8 rounded-full flex items-center justify-center bg-black/20 text-white hover:bg-black/35"
            aria-label="Keep playing"
          >
            <IconClose className="w-4 h-4" />
          </button>
        )}

        {/* Champion Banner */}
        <div
          className="px-6 pt-6 pb-5 text-center text-white relative overflow-hidden"
          style={{
            background: `linear-gradient(135deg, ${champPalette.primaryDark} 0%, ${champPalette.primary} 55%, ${champPalette.primaryLight} 100%)`,
          }}
        >
          <div className="w-14 h-14 mx-auto rounded-full bg-amber-300 text-amber-950 flex items-center justify-center shadow-lg border-4 border-white/80 mb-2.5">
            {isGameOver ? <IconCrown className="w-8 h-8" /> : <IconTrophy className="w-7 h-7" />}
          </div>
          <p className="text-[11px] font-bold uppercase tracking-[0.2em] text-amber-100">
            {isGameOver ? 'Champion Crowned' : 'Live Standings'}
          </p>
          <h2 className="font-display font-bold text-2xl sm:text-3xl mt-1 drop-shadow-sm">
            {champion?.name}
          </h2>
          <p className="text-xs text-white/90 mt-1">
            {state.turnNumber} turns · {durationLabel} · {state.rules.mode === 'quick' ? 'Quick Blitz' : 'Classic'}
          </p>
        </div>

        {/* Standings Table */}
        <div className="p-5 space-y-2">
          <div className="grid grid-cols-12 text-[10px] font-bold uppercase tracking-wider text-[var(--ink-muted)] px-2.5 pb-1">
            <span className="col-span-6">Player</span>
            <span className="col-span-2 text-center">6s</span>
            <span className="col-span-2 text-center">Caps</span>
            <span className="col-span-2 text-center">Lost</span>
          </div>

          {sortedPlayers.map((player) => {
            const p = COLOR_PALETTES[player.color];
            const medal = player.rank !== null ? MEDAL_STYLES[player.rank] : null;
            return (
              <div
                key={player.color}
                className="grid grid-cols-12 items-center rounded-2xl px-2.5 py-2.5 border border-[var(--surface-border)] bg-[var(--surface-muted)]/70"
              >
                <div className="col-span-6 flex items-center gap-2 min-w-0">
                  {medal ? (
                    <span
                      className="w-8 h-6 rounded-full text-[10px] font-black flex items-center justify-center shrink-0 shadow-xs"
                      style={{ background: medal.bg, color: medal.text }}
                    >
                      {medal.label}
                    </span>
                  ) : (
                    <span className="w-8 text-center text-[10px] font-semibold text-[var(--ink-muted)] shrink-0">
                      —
                    </span>
                  )}
                  <span
                    className="w-3 h-3 rounded-full shrink-0"
                    style={{ background: p.primary }}
                  />
                  <div className="min-w-0">
                    <div className="text-xs font-bold truncate leading-tight">{player.name}</div>
                    <div className="text-[10px] text-[var(--ink-muted)] flex items-center gap-0.5">
                      {player.kind === 'ai' ? <IconBot className="w-2.5 h-2.5" /> : <IconUser className="w-2.5 h-2.5" />}
                      {player.kind === 'ai' ? player.difficulty : 'Human'}
                    </div>
                  </div>
                </div>
                <span className="col-span-2 text-center text-xs font-bold tabular-nums">{player.stats.sixesRolled}</span>
                <span className="col-span-2 text-center text-xs font-bold tabular-nums">{player.stats.captures}</span>
                <span className="col-span-2 text-center text-xs font-bold tabular-nums">{player.stats.timesCaptured}</span>
              </div>
            );
          })}

          <div className="pt-3 flex items-center gap-2.5">
            {!isGameOver && onClose ? (
              <button
                type="button"
                onClick={onClose}
                className="flex-1 py-2.5 rounded-xl text-xs font-bold bg-amber-400 text-amber-950 hover:bg-amber-300 shadow"
              >
                Continue Playing
              </button>
            ) : (
              <button
                type="button"
                onClick={onPlayAgain}
                className="flex-1 py-3 rounded-xl text-sm font-bold text-amber-50 flex items-center justify-center gap-1.5 shadow-lg hover:brightness-110"
                style={{ background: 'linear-gradient(145deg, #7A3E1D 0%, #522610 100%)' }}
              >
                <IconRestart className="w-4 h-4 text-amber-300" />
                Play Again
              </button>
            )}
            <button
              type="button"
              onClick={onNewSetup}
              className="px-4 py-3 rounded-xl text-sm font-bold border border-[var(--surface-border-strong)] bg-[var(--surface)] hover:bg-[var(--surface-muted)] flex items-center gap-1.5"
            >
              <IconHome className="w-4 h-4" />
              Setup
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
