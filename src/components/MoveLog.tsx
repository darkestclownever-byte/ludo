import { useEffect, useRef } from 'react';
import { COLOR_PALETTES, type LogEntry } from '../game/types';
import { IconHistory } from './Icons';

interface MoveLogProps {
  entries: LogEntry[];
  maxHeightClass?: string;
}

export function MoveLog({ entries, maxHeightClass = 'max-h-44' }: MoveLogProps) {
  const endRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    endRef.current?.scrollIntoView({ behavior: 'smooth', block: 'end' });
  }, [entries.length]);

  const recent = entries.slice(-18);

  return (
    <section className="table-surface rounded-2xl p-3 flex flex-col">
      <div className="flex items-center gap-1.5 text-[11px] font-bold uppercase tracking-wider text-[var(--ink-muted)] mb-2">
        <IconHistory className="w-3.5 h-3.5" />
        <span>Match Feed</span>
      </div>
      <div className={`overflow-y-auto thin-scroll pr-1 space-y-1.5 ${maxHeightClass}`}>
        {recent.length === 0 ? (
          <p className="text-xs text-[var(--ink-subtle)] italic">Roll the dice to begin!</p>
        ) : (
          recent.map((entry) => {
            const dotColor = entry.color ? COLOR_PALETTES[entry.color].primary : '#8C6220';
            const isHighlight =
              entry.kind === 'capture' ||
              entry.kind === 'finish' ||
              entry.kind === 'win' ||
              entry.kind === 'triple_six';
            return (
              <div
                key={entry.id}
                className={`flex items-start gap-2 text-[11.5px] leading-snug rounded-lg px-2 py-1 ${
                  isHighlight ? 'bg-[var(--surface-muted)] font-semibold' : 'text-[var(--ink-muted)]'
                }`}
              >
                <span
                  className="w-2 h-2 rounded-full mt-1.5 shrink-0"
                  style={{ background: dotColor }}
                />
                <span className="flex-1 min-w-0">{entry.text}</span>
              </div>
            );
          })
        )}
        <div ref={endRef} />
      </div>
    </section>
  );
}
