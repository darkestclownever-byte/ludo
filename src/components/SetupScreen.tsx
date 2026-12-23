import {
  COLOR_PALETTES,
  type AIDifficulty,
  type GameRules,
  type LifetimeStats,
  type PlayerConfig,
  type PlayerKind,
  type TableTheme,
} from '../game/types';
import {
  IconBolt,
  IconBook,
  IconBot,
  IconMoon,
  IconPlay,
  IconShield,
  IconSun,
  IconTrophy,
  IconUser,
  LudoCrest,
} from './Icons';

interface SetupScreenProps {
  players: PlayerConfig[];
  rules: GameRules;
  theme: TableTheme;
  hasSavedGame: boolean;
  stats: LifetimeStats;
  onUpdatePlayer: (index: number, patch: Partial<PlayerConfig>) => void;
  onApplyPreset: (preset: '1v3' | '2p_duel' | '4p_local' | 'blitz') => void;
  onUpdateRules: (patch: Partial<GameRules>) => void;
  onToggleTheme: () => void;
  onOpenStats: () => void;
  onResumeGame: () => void;
  onDiscardSavedGame: () => void;
  onStartGame: () => void;
}

interface RuleToggleProps {
  title: string;
  description: string;
  checked: boolean;
  onChange: (checked: boolean) => void;
  icon?: React.ReactNode;
}

function RuleToggle({ title, description, checked, onChange, icon }: RuleToggleProps) {
  return (
    <button
      type="button"
      onClick={() => onChange(!checked)}
      role="switch"
      aria-checked={checked}
      className="w-full text-left flex items-center justify-between gap-3 rounded-xl px-3 py-2.5 transition-colors border border-[var(--surface-border)] hover:border-[var(--surface-border-strong)] bg-[var(--surface-muted)]/60"
    >
      <div className="min-w-0">
        <div className="flex items-center gap-1.5 text-xs font-bold">
          {icon}
          <span>{title}</span>
        </div>
        <p className="text-[11px] text-[var(--ink-muted)] mt-0.5 leading-snug">{description}</p>
      </div>
      <span
        className="w-10 h-5.5 rounded-full shrink-0 relative transition-colors"
        style={{ background: checked ? '#16803C' : 'rgba(120, 95, 70, 0.35)' }}
      >
        <span
          className="absolute top-0.5 w-4.5 h-4.5 rounded-full bg-white shadow transition-transform"
          style={{ left: checked ? 20 : 2 }}
        />
      </span>
    </button>
  );
}

export function SetupScreen({
  players,
  rules,
  theme,
  hasSavedGame,
  stats,
  onUpdatePlayer,
  onApplyPreset,
  onUpdateRules,
  onToggleTheme,
  onOpenStats,
  onResumeGame,
  onDiscardSavedGame,
  onStartGame,
}: SetupScreenProps) {
  const enabledCount = players.filter((p) => p.enabled).length;

  return (
    <main className="relative z-10 min-h-screen flex flex-col items-center justify-center px-3 sm:px-6 py-6 sm:py-8">
      <div className="w-full max-w-[960px] animate-fade-up">
        {/* Top bar */}
        <div className="flex items-center justify-between gap-3 mb-5">
          <div className="flex items-center gap-3">
            <LudoCrest className="w-11 h-11 sm:w-12 sm:h-12 shadow-lg rounded-2xl" />
            <div>
              <h1 className="font-display font-bold text-2xl sm:text-3xl tracking-tight leading-none">
                Ludo with friendzzz
              </h1>
              <p className="text-xs sm:text-sm text-[var(--ink-muted)] mt-1">
                Classic 15×15 tabletop strategy — Pass & Play or Smart AI
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2">
            {stats.gamesPlayed > 0 && (
              <button
                type="button"
                onClick={onOpenStats}
                className="h-9 px-3 rounded-xl flex items-center gap-1.5 text-xs font-bold table-surface hover:border-[var(--surface-border-strong)]"
              >
                <IconTrophy className="w-4 h-4 text-amber-600" />
                <span className="hidden sm:inline">{stats.gamesPlayed} Played</span>
              </button>
            )}
            <button
              type="button"
              onClick={onOpenStats}
              className="h-9 px-3 rounded-xl flex items-center gap-1.5 text-xs font-bold table-surface hover:border-[var(--surface-border-strong)]"
              title="Rules & Stats"
            >
              <IconBook className="w-4 h-4" />
              <span className="hidden sm:inline">Rules</span>
            </button>
            <button
              type="button"
              onClick={onToggleTheme}
              className="w-9 h-9 rounded-xl flex items-center justify-center table-surface hover:border-[var(--surface-border-strong)]"
              aria-label="Switch table theme"
              title="Toggle Daylight / Emerald table"
            >
              {theme === 'daylight' ? <IconMoon className="w-4.5 h-4.5" /> : <IconSun className="w-4.5 h-4.5" />}
            </button>
          </div>
        </div>

        {/* Saved match resume banner */}
        {hasSavedGame && (
          <div className="mb-4 rounded-2xl p-3.5 sm:px-5 flex flex-col sm:flex-row sm:items-center justify-between gap-3 border-2 border-amber-500/60 bg-amber-500/12 backdrop-blur">
            <div>
              <p className="text-sm font-bold">Unfinished match found</p>
              <p className="text-xs text-[var(--ink-muted)]">Your last match was saved automatically. Pick up right where you left off.</p>
            </div>
            <div className="flex items-center gap-2 shrink-0">
              <button
                type="button"
                onClick={onDiscardSavedGame}
                className="px-3 py-2 rounded-xl text-xs font-semibold border border-[var(--surface-border-strong)] hover:bg-[var(--surface-muted)]"
              >
                Discard
              </button>
              <button
                type="button"
                onClick={onResumeGame}
                className="px-4 py-2 rounded-xl text-xs font-bold bg-amber-500 text-amber-950 hover:bg-amber-400 shadow flex items-center gap-1.5"
              >
                <IconPlay className="w-3.5 h-3.5" />
                Resume Match
              </button>
            </div>
          </div>
        )}

        {/* Quick presets */}
        <div className="flex items-center gap-2 flex-wrap mb-4">
          <span className="text-[11px] font-bold uppercase tracking-wider text-[var(--ink-muted)] mr-1">
            Quick Setup:
          </span>
          {(
            [
              { id: '1v3', label: '1 vs 3 Bots' },
              { id: '2p_duel', label: '2P Duel' },
              { id: '4p_local', label: '4P Pass & Play' },
              { id: 'blitz', label: 'Quick Blitz' },
            ] as const
          ).map((preset) => (
            <button
              key={preset.id}
              type="button"
              onClick={() => onApplyPreset(preset.id)}
              className="px-3 py-1.5 rounded-full text-xs font-semibold table-surface hover:bg-[var(--surface-strong)] hover:border-amber-500/60 transition-colors"
            >
              {preset.label}
            </button>
          ))}
        </div>

        {/* Main 2-column setup card */}
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-4">
          {/* Players panel */}
          <section className="lg:col-span-7 table-surface rounded-3xl p-4 sm:p-5">
            <div className="flex items-center justify-between mb-3.5">
              <h2 className="font-display font-bold text-lg">Players</h2>
              <span className="text-xs font-semibold px-2.5 py-1 rounded-full bg-[var(--surface-muted)] text-[var(--ink-muted)]">
                {enabledCount} / 4 active
              </span>
            </div>

            <div className="space-y-2.5">
              {players.map((p, idx) => {
                const palette = COLOR_PALETTES[p.color];
                const canDisable = !p.enabled || enabledCount > 2;

                return (
                  <div
                    key={p.color}
                    className={`rounded-2xl p-3 border transition-all ${p.enabled ? '' : 'opacity-55'}`}
                    style={{
                      background: p.enabled ? 'var(--surface-strong)' : 'var(--surface-muted)',
                      borderColor: p.enabled ? palette.softBorder : 'var(--surface-border)',
                    }}
                  >
                    <div className="flex items-center gap-2.5 flex-wrap sm:flex-nowrap">
                      {/* Active toggle swatch */}
                      <button
                        type="button"
                        disabled={!canDisable}
                        onClick={() => onUpdatePlayer(idx, { enabled: !p.enabled })}
                        title={p.enabled ? (canDisable ? `Remove ${palette.label}` : 'At least 2 players required') : `Add ${palette.label}`}
                        className="w-8 h-8 rounded-full shrink-0 flex items-center justify-center border-2 transition-transform hover:scale-105 disabled:hover:scale-100"
                        style={{
                          background: p.enabled ? `linear-gradient(145deg, ${palette.primaryLight}, ${palette.primaryDark})` : 'transparent',
                          borderColor: palette.primary,
                          color: palette.badgeText,
                        }}
                      >
                        {p.enabled ? <span className="text-xs font-black">✓</span> : <span className="text-xs font-bold opacity-60">+</span>}
                      </button>

                      {/* Name input */}
                      <input
                        type="text"
                        maxLength={18}
                        disabled={!p.enabled}
                        value={p.name}
                        onChange={(e) => onUpdatePlayer(idx, { name: e.target.value })}
                        placeholder={palette.label}
                        aria-label={`${palette.label} player name`}
                        className="flex-1 min-w-[110px] bg-transparent border border-[var(--surface-border)] focus:border-amber-500 rounded-xl px-2.5 py-1.5 text-sm font-semibold focus:outline-none"
                      />

                      {/* Human / AI toggle */}
                      <div className="flex items-center rounded-xl p-0.5 bg-[var(--surface-muted)] border border-[var(--surface-border)] shrink-0">
                        {(['human', 'ai'] as PlayerKind[]).map((kind) => {
                          const selected = p.kind === kind;
                          return (
                            <button
                              key={kind}
                              type="button"
                              disabled={!p.enabled}
                              onClick={() => onUpdatePlayer(idx, { kind })}
                              className={`px-2.5 py-1 rounded-lg text-[11px] font-bold flex items-center gap-1 transition-all ${
                                selected ? 'shadow-xs' : 'opacity-65 hover:opacity-100'
                              }`}
                              style={
                                selected
                                  ? { background: palette.primary, color: palette.badgeText }
                                  : undefined
                              }
                            >
                              {kind === 'human' ? <IconUser className="w-3 h-3" /> : <IconBot className="w-3 h-3" />}
                              <span>{kind === 'human' ? 'Human' : 'Bot'}</span>
                            </button>
                          );
                        })}
                      </div>
                    </div>

                    {/* Bot difficulty row */}
                    {p.enabled && p.kind === 'ai' && (
                      <div className="mt-2 pl-10 flex items-center gap-1.5">
                        <span className="text-[11px] text-[var(--ink-muted)] font-medium mr-1">Bot Skill:</span>
                        {(['easy', 'medium', 'hard'] as AIDifficulty[]).map((diff) => {
                          const selected = p.difficulty === diff;
                          return (
                            <button
                              key={diff}
                              type="button"
                              onClick={() => onUpdatePlayer(idx, { difficulty: diff })}
                              className={`px-2.5 py-0.5 rounded-full text-[11px] font-semibold capitalize border transition-colors ${
                                selected
                                  ? 'bg-amber-400/90 text-amber-950 border-amber-500'
                                  : 'border-[var(--surface-border)] text-[var(--ink-muted)] hover:border-[var(--surface-border-strong)]'
                              }`}
                            >
                              {diff}
                            </button>
                          );
                        })}
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          </section>

          {/* Rules panel */}
          <section className="lg:col-span-5 table-surface rounded-3xl p-4 sm:p-5 flex flex-col justify-between gap-4">
            <div>
              <h2 className="font-display font-bold text-lg mb-3.5">Rules & Mode</h2>

              {/* Mode selector pills */}
              <div className="grid grid-cols-2 gap-2 mb-3">
                {(
                  [
                    { id: 'classic', label: 'Classic', sub: '4 tokens each' },
                    { id: 'quick', label: 'Quick Blitz', sub: '2 tokens each' },
                  ] as const
                ).map((m) => {
                  const selected = rules.mode === m.id;
                  return (
                    <button
                      key={m.id}
                      type="button"
                      onClick={() => onUpdateRules({ mode: m.id })}
                      className={`rounded-xl px-3 py-2.5 text-left border-2 transition-all ${
                        selected
                          ? 'border-amber-500 bg-amber-400/18 shadow-xs'
                          : 'border-[var(--surface-border)] bg-[var(--surface-muted)]/60 hover:border-[var(--surface-border-strong)]'
                      }`}
                    >
                      <div className="text-xs font-bold flex items-center gap-1">
                        {m.id === 'quick' && <IconBolt className="w-3.5 h-3.5 text-amber-600" />}
                        {m.label}
                      </div>
                      <div className="text-[11px] text-[var(--ink-muted)]">{m.sub}</div>
                    </button>
                  );
                })}
              </div>

              <div className="space-y-2">
                <RuleToggle
                  title="Triple-6 Forfeit"
                  description="Rolling three consecutive 6s cancels the third roll and passes the turn."
                  checked={rules.tripleSixForfeit}
                  onChange={(v) => onUpdateRules({ tripleSixForfeit: v })}
                />
                <RuleToggle
                  title="Blockade Walls"
                  description="Two same-color tokens on one square block opponents from passing or capturing."
                  checked={rules.enableBlockades}
                  onChange={(v) => onUpdateRules({ enableBlockades: v })}
                  icon={<IconShield className="w-3.5 h-3.5 text-amber-600" />}
                />
                <RuleToggle
                  title="Bonus Roll on Capture"
                  description="Earn an extra roll whenever you knock an opponent back to base."
                  checked={rules.bonusOnCapture}
                  onChange={(v) => onUpdateRules({ bonusOnCapture: v })}
                />
                <RuleToggle
                  title="Bonus Roll on Home"
                  description="Earn an extra roll when a token reaches the center finish triangle."
                  checked={rules.bonusOnFinish}
                  onChange={(v) => onUpdateRules({ bonusOnFinish: v })}
                />
              </div>
            </div>

            <button
              type="button"
              onClick={onStartGame}
              className="w-full py-3.5 px-6 rounded-2xl font-display font-bold text-lg tracking-wide text-amber-50 shadow-lg transition-all hover:brightness-110 active:scale-[0.98] flex items-center justify-center gap-2 border-2 border-amber-300/60"
              style={{
                background: 'linear-gradient(145deg, #7A3E1D 0%, #522610 100%)',
                boxShadow: '0 10px 24px -8px rgba(74, 35, 13, 0.55)',
              }}
            >
              <IconPlay className="w-5 h-5 text-amber-300" />
              <span>Start Match</span>
            </button>
          </section>
        </div>

        <p className="text-center text-[11px] text-[var(--ink-muted)] mt-4">
          Shortcuts: <strong>Space / Enter</strong> to roll · <strong>1–4</strong> to pick a pawn · <strong>M</strong> to mute
        </p>
      </div>
    </main>
  );
}
