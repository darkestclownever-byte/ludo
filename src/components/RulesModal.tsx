import { useEffect, useState } from 'react';
import {
  COLOR_ORDER,
  COLOR_PALETTES,
  type LifetimeStats,
  type UserPreferences,
} from '../game/types';
import { IconClose, IconShield, IconStar, IconTrophy } from './Icons';

interface RulesModalProps {
  open: boolean;
  initialTab?: 'rules' | 'settings' | 'stats';
  preferences: UserPreferences;
  stats: LifetimeStats;
  onClose: () => void;
  onUpdatePrefs: (patch: Partial<UserPreferences>) => void;
  onResetStats: () => void;
}

export function RulesModal({
  open,
  initialTab = 'rules',
  preferences,
  stats,
  onClose,
  onUpdatePrefs,
  onResetStats,
}: RulesModalProps) {
  const [tab, setTab] = useState<'rules' | 'settings' | 'stats'>(initialTab);

  useEffect(() => {
    if (open) {
      setTab(initialTab);
    }
  }, [open, initialTab]);

  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [open, onClose]);

  if (!open) return null;

  const maxColorWins = Math.max(1, ...COLOR_ORDER.map((c) => stats.winsByColor[c]));

  return (
    <div
      className="fixed inset-0 z-[70] flex items-center justify-center p-4 bg-black/55 backdrop-blur-sm animate-fade-up"
      onClick={onClose}
      role="dialog"
      aria-modal="true"
      aria-label="Rules, Settings and Stats"
    >
      <div
        className="w-full max-w-lg rounded-3xl table-surface-strong overflow-hidden max-h-[86vh] flex flex-col"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="px-5 pt-4 pb-3 border-b border-[var(--surface-border)] flex items-center justify-between gap-2">
          <h2 className="font-display font-bold text-xl">Ludo with friendzzz Guide</h2>
          <button
            type="button"
            onClick={onClose}
            className="w-8 h-8 rounded-full flex items-center justify-center hover:bg-[var(--surface-muted)]"
            aria-label="Close dialog"
          >
            <IconClose className="w-4.5 h-4.5" />
          </button>
        </div>

        {/* Tabs */}
        <div className="px-5 pt-3 flex gap-1.5">
          {(
            [
              { id: 'rules', label: 'How to Play' },
              { id: 'settings', label: 'Settings' },
              { id: 'stats', label: 'Stats' },
            ] as const
          ).map((t) => (
            <button
              key={t.id}
              type="button"
              onClick={() => setTab(t.id)}
              className={`px-3.5 py-1.5 rounded-full text-xs font-bold transition-colors ${
                tab === t.id
                  ? 'bg-amber-500 text-amber-950 shadow-xs'
                  : 'bg-[var(--surface-muted)] text-[var(--ink-muted)] hover:text-[var(--ink)]'
              }`}
            >
              {t.label}
            </button>
          ))}
        </div>

        {/* Body */}
        <div className="p-5 overflow-y-auto thin-scroll flex-1 space-y-3 text-sm">
          {tab === 'rules' && (
            <div className="space-y-3">
              <div className="rounded-2xl p-3 bg-[var(--surface-muted)]">
                <h3 className="font-bold text-xs uppercase tracking-wider text-[var(--ink-muted)] mb-1">Objective</h3>
                <p className="text-xs sm:text-[13px] leading-relaxed">
                  Be the first player to move all of your pawns from your home yard clockwise around the 52-square track, up your colored home lane, and into the center finish triangle.
                </p>
              </div>

              <ul className="space-y-2.5 text-xs sm:text-[13px] leading-relaxed">
                <li className="flex gap-2.5">
                  <span className="w-6 h-6 rounded-full bg-amber-400 text-amber-950 font-black flex items-center justify-center shrink-0 text-xs shadow-xs">6</span>
                  <span><strong>Leaving Home Base:</strong> You must roll a <strong>6</strong> to bring a pawn onto your colored start square. Rolling a 6 also grants an extra roll!</span>
                </li>
                <li className="flex gap-2.5">
                  <span className="w-6 h-6 rounded-full bg-red-600 text-white flex items-center justify-center shrink-0 font-black text-xs shadow-xs">!</span>
                  <span><strong>Triple-6 Rule:</strong> When enabled, rolling three consecutive 6s forfeits the third roll and passes your turn.</span>
                </li>
                <li className="flex gap-2.5">
                  <span className="w-6 h-6 rounded-full bg-amber-300 text-amber-950 flex items-center justify-center shrink-0 shadow-xs">
                    <IconStar className="w-3.5 h-3.5" />
                  </span>
                  <span><strong>Safe Squares:</strong> The 4 colored start arrows and 4 golden star cells are safe zones. Multiple players may share them without being captured.</span>
                </li>
                <li className="flex gap-2.5">
                  <span className="w-6 h-6 rounded-full bg-blue-600 text-white flex items-center justify-center shrink-0 font-black text-xs shadow-xs">×</span>
                  <span><strong>Captures:</strong> Landing on an unprotected opponent pawn sends it back to its home yard and awards you a bonus roll (when enabled).</span>
                </li>
                <li className="flex gap-2.5">
                  <span className="w-6 h-6 rounded-full bg-emerald-600 text-white flex items-center justify-center shrink-0 shadow-xs">
                    <IconShield className="w-3.5 h-3.5" />
                  </span>
                  <span><strong>Blockade Walls (House Rule):</strong> Two pawns of the same color stacked together form an impassable shield wall that opponents cannot jump or capture.</span>
                </li>
                <li className="flex gap-2.5">
                  <span className="w-6 h-6 rounded-full bg-purple-600 text-white flex items-center justify-center shrink-0 font-bold text-xs shadow-xs">◎</span>
                  <span><strong>Exact Roll to Finish:</strong> You must roll the exact number needed to land inside the center triangle.</span>
                </li>
              </ul>

              <div className="rounded-xl p-3 border border-[var(--surface-border)] text-[11.5px] text-[var(--ink-muted)]">
                <strong>Keyboard Shortcuts:</strong> Press <kbd className="px-1.5 py-0.5 rounded bg-[var(--surface-muted)] border border-[var(--surface-border)] font-mono text-[10px]">Space</kbd> or <kbd className="px-1.5 py-0.5 rounded bg-[var(--surface-muted)] border border-[var(--surface-border)] font-mono text-[10px]">Enter</kbd> to roll · <kbd className="px-1.5 py-0.5 rounded bg-[var(--surface-muted)] border border-[var(--surface-border)] font-mono text-[10px]">1–4</kbd> to pick a pawn · <kbd className="px-1.5 py-0.5 rounded bg-[var(--surface-muted)] border border-[var(--surface-border)] font-mono text-[10px]">M</kbd> to mute · <kbd className="px-1.5 py-0.5 rounded bg-[var(--surface-muted)] border border-[var(--surface-border)] font-mono text-[10px]">Esc</kbd> to close modals.
              </div>
            </div>
          )}

          {tab === 'settings' && (
            <div className="space-y-2.5">
              {(
                [
                  {
                    key: 'soundEnabled',
                    title: 'Sound Effects',
                    desc: 'Tactile dice rattle, wooden hops, capture pops, and victory fanfare.',
                    value: preferences.soundEnabled,
                  },
                  {
                    key: 'autoMoveSingle',
                    title: 'Auto-Move Single Choice',
                    desc: 'Automatically move when only one pawn (or identical base pawns) can legally move.',
                    value: preferences.autoMoveSingle,
                  },
                  {
                    key: 'fastAnimations',
                    title: 'Fast Animations',
                    desc: 'Quicker dice tumbles, step hops, and AI turns for speedy matches.',
                    value: preferences.fastAnimations,
                  },
                ] as const
              ).map((item) => (
                <button
                  key={item.key}
                  type="button"
                  role="switch"
                  aria-checked={item.value}
                  onClick={() => onUpdatePrefs({ [item.key]: !item.value })}
                  className="w-full text-left flex items-center justify-between gap-3 rounded-2xl p-3.5 border border-[var(--surface-border)] bg-[var(--surface-muted)]/65 hover:border-[var(--surface-border-strong)]"
                >
                  <div>
                    <div className="font-bold text-xs sm:text-sm">{item.title}</div>
                    <div className="text-[11px] text-[var(--ink-muted)] mt-0.5">{item.desc}</div>
                  </div>
                  <span
                    className="w-10 h-5.5 rounded-full shrink-0 relative transition-colors"
                    style={{ background: item.value ? '#16803C' : 'rgba(120, 95, 70, 0.35)' }}
                  >
                    <span
                      className="absolute top-0.5 w-4.5 h-4.5 rounded-full bg-white shadow transition-transform"
                      style={{ left: item.value ? 20 : 2 }}
                    />
                  </span>
                </button>
              ))}

              <div className="rounded-2xl p-3.5 border border-[var(--surface-border)] bg-[var(--surface-muted)]/65">
                <div className="font-bold text-xs sm:text-sm mb-2">Table Theme</div>
                <div className="grid grid-cols-2 gap-2">
                  {(
                    [
                      { id: 'daylight', label: 'Daylight Wood', swatch: '#EFE6D5' },
                      { id: 'emerald', label: 'Royal Emerald', swatch: '#183D30' },
                    ] as const
                  ).map((th) => (
                    <button
                      key={th.id}
                      type="button"
                      onClick={() => onUpdatePrefs({ theme: th.id })}
                      className={`rounded-xl px-3 py-2 flex items-center gap-2 border-2 text-xs font-bold transition-all ${
                        preferences.theme === th.id ? 'border-amber-500 bg-[var(--surface-strong)]' : 'border-[var(--surface-border)]'
                      }`}
                    >
                      <span
                        className="w-4 h-4 rounded-full border border-black/20 shrink-0"
                        style={{ background: th.swatch }}
                      />
                      {th.label}
                    </button>
                  ))}
                </div>
              </div>
            </div>
          )}

          {tab === 'stats' && (
            <div className="space-y-4">
              {stats.gamesPlayed === 0 ? (
                <div className="text-center py-8 text-[var(--ink-muted)]">
                  <IconTrophy className="w-10 h-10 mx-auto mb-2 opacity-40" />
                  <p className="font-semibold text-sm">No finished matches yet</p>
                  <p className="text-xs mt-1">Complete a match to track wins, captures, and history here.</p>
                </div>
              ) : (
                <>
                  <div className="grid grid-cols-3 gap-2">
                    <div className="rounded-2xl p-3 text-center bg-[var(--surface-muted)]">
                      <div className="text-xl font-extrabold tabular-nums">{stats.gamesPlayed}</div>
                      <div className="text-[10.5px] font-semibold text-[var(--ink-muted)]">Matches</div>
                    </div>
                    <div className="rounded-2xl p-3 text-center bg-[var(--surface-muted)]">
                      <div className="text-xl font-extrabold tabular-nums">{stats.totalCaptures}</div>
                      <div className="text-[10.5px] font-semibold text-[var(--ink-muted)]">Captures</div>
                    </div>
                    <div className="rounded-2xl p-3 text-center bg-[var(--surface-muted)]">
                      <div className="text-xl font-extrabold tabular-nums">{stats.totalSixes}</div>
                      <div className="text-[10.5px] font-semibold text-[var(--ink-muted)]">Sixes Rolled</div>
                    </div>
                  </div>

                  {/* Wins by color bars */}
                  <div className="rounded-2xl p-3.5 bg-[var(--surface-muted)] space-y-2">
                    <div className="flex items-center justify-between text-[11px] font-bold uppercase tracking-wider text-[var(--ink-muted)]">
                      <span>Wins by Color</span>
                      <span>Human {stats.humanWins} · AI {stats.aiWins}</span>
                    </div>
                    {COLOR_ORDER.map((c) => {
                      const p = COLOR_PALETTES[c];
                      const count = stats.winsByColor[c];
                      return (
                        <div key={c} className="flex items-center gap-2.5 text-xs">
                          <span className="w-12 font-semibold">{p.label}</span>
                          <div className="flex-1 h-2.5 rounded-full bg-black/10 overflow-hidden">
                            <div
                              className="h-full rounded-full transition-all"
                              style={{ width: `${(count / maxColorWins) * 100}%`, background: p.primary }}
                            />
                          </div>
                          <span className="w-6 text-right font-bold tabular-nums">{count}</span>
                        </div>
                      );
                    })}
                  </div>

                  {/* Recent matches */}
                  <div className="space-y-1.5">
                    <div className="text-[11px] font-bold uppercase tracking-wider text-[var(--ink-muted)]">
                      Recent Matches
                    </div>
                    {stats.recentMatches.slice(0, 6).map((m) => (
                      <div
                        key={m.id}
                        className="flex items-center justify-between gap-2 text-xs rounded-xl px-3 py-2 border border-[var(--surface-border)] bg-[var(--surface-strong)]"
                      >
                        <div className="flex items-center gap-2 min-w-0">
                          <span
                            className="w-2.5 h-2.5 rounded-full shrink-0"
                            style={{ background: COLOR_PALETTES[m.winnerColor].primary }}
                          />
                          <span className="font-bold truncate">{m.winnerName}</span>
                          <span className="text-[10px] px-1.5 py-0.5 rounded-full bg-[var(--surface-muted)] text-[var(--ink-muted)] shrink-0">
                            {m.mode === 'quick' ? 'Quick' : 'Classic'} · {m.playerCount}P
                          </span>
                        </div>
                        <span className="text-[11px] text-[var(--ink-muted)] tabular-nums shrink-0">
                          {m.turns}t · {Math.floor(m.durationSec / 60)}:{String(m.durationSec % 60).padStart(2, '0')}
                        </span>
                      </div>
                    ))}
                  </div>

                  <div className="pt-1 flex justify-end">
                    <button
                      type="button"
                      onClick={onResetStats}
                      className="text-[11px] font-semibold text-red-600 hover:underline"
                    >
                      Clear lifetime stats
                    </button>
                  </div>
                </>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
