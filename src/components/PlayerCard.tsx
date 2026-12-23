import { FINISH_STEP, BASE_STEP } from '../game/board';
import { COLOR_PALETTES, type GamePhase, type PlayerState } from '../game/types';
import { DiceCube } from './DiceCube';
import { IconBot, IconCrown, IconUser } from './Icons';

interface PlayerCardProps {
  player: PlayerState;
  isActive: boolean;
  phase: GamePhase;
  diceValue: number | null;
  lastDisplayedDice: number;
  consecutiveSixes: number;
  tripleSixEnabled: boolean;
  rolling: boolean;
  animating: boolean;
  onRoll: () => void;
  /** Compact variant for mobile 2x2 player strip */
  compact?: boolean;
}

const RANK_LABELS: Record<number, string> = {
  1: '1st',
  2: '2nd',
  3: '3rd',
  4: '4th',
};

export function PlayerCard({
  player,
  isActive,
  phase,
  diceValue,
  lastDisplayedDice,
  consecutiveSixes,
  tripleSixEnabled,
  rolling,
  animating,
  onRoll,
  compact = false,
}: PlayerCardProps) {
  const palette = COLOR_PALETTES[player.color];
  const finishedCount = player.tokens.filter((t) => t.step === FINISH_STEP).length;
  const inBaseCount = player.tokens.filter((t) => t.step === BASE_STEP).length;
  const totalTokens = player.tokens.length;
  const progressPct = Math.round(
    (player.tokens.reduce((sum, t) => sum + Math.max(0, t.step), 0) / (totalTokens * FINISH_STEP)) * 100,
  );

  const canHumanRoll = isActive && player.kind === 'human' && phase === 'awaiting_roll' && !rolling && !animating;
  const showPickHint = isActive && player.kind === 'human' && phase === 'awaiting_move' && !animating;
  const showBotThinking = isActive && player.kind === 'ai' && phase !== 'finished';

  if (compact) {
    return (
      <div
        className="relative rounded-xl px-2.5 py-2 transition-all duration-200 table-surface"
        style={{
          borderColor: isActive ? palette.primary : undefined,
          borderWidth: isActive ? 2 : 1,
          boxShadow: isActive ? `0 0 0 3px ${palette.glow}` : undefined,
        }}
      >
        <div className="flex items-center gap-2 min-w-0">
          <span
            className="w-3.5 h-3.5 rounded-full shrink-0 ring-2 ring-white shadow-sm"
            style={{ background: palette.primary }}
          />
          <span className="font-semibold text-xs truncate flex-1">{player.name}</span>
          {player.rank !== null ? (
            <span
              className="text-[10px] font-bold px-1.5 py-0.5 rounded-full flex items-center gap-0.5 shrink-0"
              style={{ background: '#FACC15', color: '#422006' }}
            >
              <IconCrown className="w-2.5 h-2.5" />
              {RANK_LABELS[player.rank]}
            </span>
          ) : (
            <span className="text-[10px] font-semibold tabular-nums opacity-70 shrink-0">
              {finishedCount}/{totalTokens}
            </span>
          )}
        </div>
        <div className="mt-1.5 flex items-center justify-between gap-2">
          <div className="flex items-center gap-1">
            {player.tokens.map((t) => (
              <span
                key={t.id}
                className="w-2.5 h-2.5 rounded-full border"
                style={{
                  background: t.step === FINISH_STEP ? palette.primary : t.step >= 0 ? palette.primaryLight : 'transparent',
                  borderColor: palette.primary,
                }}
              />
            ))}
          </div>
          <span className="text-[10px] font-medium flex items-center gap-1 opacity-75">
            {player.kind === 'ai' ? <IconBot className="w-3 h-3" /> : <IconUser className="w-3 h-3" />}
            {isActive && phase !== 'finished' ? (showPickHint ? 'Move' : showBotThinking ? '...' : 'Turn') : `${progressPct}%`}
          </span>
        </div>
      </div>
    );
  }

  return (
    <div
      className="relative rounded-2xl p-3.5 transition-all duration-200 table-surface overflow-hidden"
      style={{
        borderColor: isActive && phase !== 'finished' ? palette.primary : undefined,
        borderWidth: isActive && phase !== 'finished' ? 2 : 1,
        boxShadow: isActive && phase !== 'finished' ? `0 12px 28px -10px ${palette.glow}, 0 0 0 1px ${palette.primary}55` : undefined,
      }}
    >
      {/* Top accent strip */}
      <div
        className="absolute inset-x-0 top-0 h-1.5"
        style={{
          background: `linear-gradient(90deg, ${palette.primaryDark}, ${palette.primaryLight}, ${palette.primary})`,
          opacity: isActive && phase !== 'finished' ? 1 : 0.45,
        }}
      />

      <div className="flex items-start justify-between gap-2 pt-1">
        <div className="min-w-0 flex-1">
          <div className="flex items-center gap-2">
            <span
              className="w-4 h-4 rounded-full shrink-0 ring-2 ring-white shadow"
              style={{ background: `linear-gradient(145deg, ${palette.primaryLight}, ${palette.primaryDark})` }}
            />
            <h3 className="font-bold text-sm truncate leading-tight">{player.name}</h3>
          </div>
          <div className="mt-1 flex items-center gap-1.5 flex-wrap">
            <span
              className="inline-flex items-center gap-1 text-[11px] font-semibold px-2 py-0.5 rounded-full"
              style={{ background: palette.soft, color: palette.textOnSoft, border: `1px solid ${palette.softBorder}` }}
            >
              {player.kind === 'ai' ? <IconBot className="w-3 h-3" /> : <IconUser className="w-3 h-3" />}
              {player.kind === 'ai' ? `${player.difficulty[0].toUpperCase()}${player.difficulty.slice(1)} AI` : 'Human'}
            </span>
            {player.rank !== null && (
              <span className="inline-flex items-center gap-1 text-[11px] font-bold px-2 py-0.5 rounded-full bg-amber-400 text-amber-950 shadow-xs">
                <IconCrown className="w-3 h-3" />
                {RANK_LABELS[player.rank]}
              </span>
            )}
          </div>
        </div>

        {/* Active player 3D Dice slot */}
        <div className="shrink-0">
          {isActive && phase !== 'finished' ? (
            <DiceCube
              value={diceValue ?? lastDisplayedDice}
              rolling={rolling}
              canRoll={canHumanRoll}
              onRoll={canHumanRoll ? onRoll : undefined}
              size={50}
              activeColor={player.color}
              label={`Roll dice for ${player.name}`}
            />
          ) : (
            <div className="w-[58px] h-[58px] rounded-2xl flex flex-col items-center justify-center bg-[var(--surface-muted)] border border-[var(--surface-border)]">
              <span className="text-lg font-extrabold tabular-nums leading-none" style={{ color: palette.primary }}>
                {finishedCount}/{totalTokens}
              </span>
              <span className="text-[9px] font-semibold uppercase tracking-wide opacity-65 mt-0.5">Home</span>
            </div>
          )}
        </div>
      </div>

      {/* Token status pips + progress bar */}
      <div className="mt-3 flex items-center justify-between gap-2">
        <div className="flex items-center gap-1.5" aria-label={`${finishedCount} home, ${inBaseCount} in yard`}>
          {player.tokens.map((t) => {
            const isDone = t.step === FINISH_STEP;
            const isOut = t.step >= 0 && !isDone;
            return (
              <span
                key={t.id}
                title={isDone ? 'Finished home' : isOut ? `On step ${t.step + 1}/56` : 'Waiting in yard'}
                className="w-3.5 h-3.5 rounded-full border-2 transition-all flex items-center justify-center"
                style={{
                  borderColor: isDone ? '#C9921A' : palette.primary,
                  background: isDone ? '#FACC15' : isOut ? palette.primary : 'transparent',
                }}
              />
            );
          })}
        </div>
        <span className="text-[11px] font-semibold tabular-nums text-[var(--ink-muted)]">
          {progressPct}%
        </span>
      </div>

      <div className="mt-1.5 h-1.5 rounded-full bg-[var(--surface-muted)] overflow-hidden">
        <div
          className="h-full rounded-full transition-all duration-300"
          style={{
            width: `${progressPct}%`,
            background: `linear-gradient(90deg, ${palette.primaryDark}, ${palette.primaryLight})`,
          }}
        />
      </div>

      {/* Active turn action strip OR compact stats */}
      <div className="mt-2.5 flex items-center justify-between gap-2 min-h-[24px]">
        {isActive && phase !== 'finished' ? (
          <>
            <span className="text-[11px] font-bold" style={{ color: palette.primary }}>
              {rolling
                ? 'Rolling...'
                : canHumanRoll
                  ? 'Tap dice or press Space'
                  : showPickHint
                    ? `Pick a glowing token (${diceValue})`
                    : showBotThinking
                      ? 'Thinking...'
                      : 'Moving...'}
            </span>
            {tripleSixEnabled && consecutiveSixes > 0 && (
              <div className="flex items-center gap-1" title="Consecutive 6s (3 forfeits turn)">
                {[0, 1, 2].map((i) => (
                  <span
                    key={i}
                    className="w-2.5 h-2.5 rounded-full border text-[0px]"
                    style={{
                      borderColor: '#DC2626',
                      background: i < consecutiveSixes ? '#DC2626' : 'transparent',
                    }}
                  />
                ))}
              </div>
            )}
          </>
        ) : (
          <div className="flex items-center gap-3 text-[11px] text-[var(--ink-muted)] font-medium">
            <span>Captures: <strong className="text-[var(--ink)] tabular-nums">{player.stats.captures}</strong></span>
            <span>6s: <strong className="text-[var(--ink)] tabular-nums">{player.stats.sixesRolled}</strong></span>
          </div>
        )}
      </div>
    </div>
  );
}
