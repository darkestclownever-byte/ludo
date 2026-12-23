import type { TableTheme } from '../game/types';
import {
  IconBook,
  IconHome,
  IconMoon,
  IconRestart,
  IconSun,
  IconTrophy,
  IconVolumeOff,
  IconVolumeOn,
  LudoCrest,
} from './Icons';

interface GameHeaderProps {
  turnNumber: number;
  modeLabel: string;
  soundEnabled: boolean;
  theme: TableTheme;
  hasAnyWinner: boolean;
  onToggleSound: () => void;
  onToggleTheme: () => void;
  onOpenRules: () => void;
  onOpenStandings: () => void;
  onRestart: () => void;
  onGoHome: () => void;
}

export function GameHeader({
  turnNumber,
  modeLabel,
  soundEnabled,
  theme,
  hasAnyWinner,
  onToggleSound,
  onToggleTheme,
  onOpenRules,
  onOpenStandings,
  onRestart,
  onGoHome,
}: GameHeaderProps) {
  const iconBtnClass =
    'w-9 h-9 rounded-xl flex items-center justify-center transition-colors border border-[var(--surface-border)] bg-[var(--surface)] hover:bg-[var(--surface-strong)] hover:border-[var(--surface-border-strong)] text-[var(--ink)]';

  return (
    <header className="relative z-20 w-full max-w-[1400px] mx-auto px-3 sm:px-5 pt-2.5 pb-1.5 flex items-center justify-between gap-3">
      <div className="flex items-center gap-2.5 min-w-0">
        <button
          type="button"
          onClick={onGoHome}
          className="flex items-center gap-2.5 group focus:outline-none focus-visible:ring-2 focus-visible:ring-amber-500 rounded-xl pr-2"
          title="Return to Setup"
        >
          <LudoCrest className="w-8 h-8 sm:w-9 sm:h-9 shrink-0 transition-transform group-hover:scale-105" />
          <div className="text-left min-w-0">
            <h1 className="font-display font-bold text-base sm:text-lg leading-none tracking-tight">
              Ludo with friendzzz
            </h1>
            <div className="flex items-center gap-1.5 mt-0.5 text-[11px] text-[var(--ink-muted)] font-medium">
              <span>{modeLabel}</span>
              <span>·</span>
              <span className="tabular-nums">Turn {turnNumber}</span>
            </div>
          </div>
        </button>
      </div>

      <div className="flex items-center gap-1.5 sm:gap-2 shrink-0">
        {hasAnyWinner && (
          <button
            type="button"
            onClick={onOpenStandings}
            className="h-9 px-3 rounded-xl flex items-center gap-1.5 text-xs font-bold bg-amber-400 text-amber-950 shadow-sm hover:bg-amber-300 transition-colors"
          >
            <IconTrophy className="w-4 h-4" />
            <span className="hidden sm:inline">Standings</span>
          </button>
        )}

        <button
          type="button"
          onClick={onToggleSound}
          className={iconBtnClass}
          title={soundEnabled ? 'Mute sound (M)' : 'Unmute sound (M)'}
          aria-label={soundEnabled ? 'Mute sound' : 'Unmute sound'}
        >
          {soundEnabled ? <IconVolumeOn className="w-4.5 h-4.5" /> : <IconVolumeOff className="w-4.5 h-4.5 opacity-60" />}
        </button>

        <button
          type="button"
          onClick={onToggleTheme}
          className={iconBtnClass}
          title={theme === 'daylight' ? 'Switch to Royal Emerald table' : 'Switch to Daylight Wood table'}
          aria-label="Switch table theme"
        >
          {theme === 'daylight' ? <IconMoon className="w-4.5 h-4.5" /> : <IconSun className="w-4.5 h-4.5" />}
        </button>

        <button
          type="button"
          onClick={onOpenRules}
          className={iconBtnClass}
          title="Rules, Settings & Stats"
          aria-label="Rules, settings and stats"
        >
          <IconBook className="w-4.5 h-4.5" />
        </button>

        <button
          type="button"
          onClick={onRestart}
          className={iconBtnClass}
          title="Restart Match"
          aria-label="Restart match"
        >
          <IconRestart className="w-4.5 h-4.5" />
        </button>

        <button
          type="button"
          onClick={onGoHome}
          className={iconBtnClass}
          title="Setup Screen"
          aria-label="Open setup screen"
        >
          <IconHome className="w-4.5 h-4.5" />
        </button>
      </div>
    </header>
  );
}
