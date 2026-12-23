import type { PlayerColor } from '../game/types';
import { COLOR_PALETTES } from '../game/types';

interface DiceCubeProps {
  value: number | null;
  rolling: boolean;
  canRoll: boolean;
  onRoll?: () => void;
  size?: number;
  activeColor?: PlayerColor;
  label?: string;
}

/** Map 1..6 dice value to exact 3x3 grid positions (0..8) */
const PIP_LAYOUTS: Record<number, number[]> = {
  1: [4],
  2: [0, 8],
  3: [0, 4, 8],
  4: [0, 2, 6, 8],
  5: [0, 2, 4, 6, 8],
  6: [0, 2, 3, 5, 6, 8],
};

/** Exact CSS 3D rotation to bring each cube face forward */
const FACE_ROTATIONS: Record<number, string> = {
  1: 'rotateX(0deg) rotateY(0deg)',
  2: 'rotateX(0deg) rotateY(-90deg)',
  3: 'rotateX(-90deg) rotateY(0deg)',
  4: 'rotateX(90deg) rotateY(0deg)',
  5: 'rotateX(0deg) rotateY(90deg)',
  6: 'rotateX(180deg) rotateY(0deg)',
};

function DiceFace({ face, transform }: { face: number; transform: string }) {
  const pips = PIP_LAYOUTS[face];
  return (
    <div className="dice-face" style={{ transform }}>
      {Array.from({ length: 9 }, (_, idx) => {
        const hasPip = pips.includes(idx);
        return (
          <div key={idx} className="flex items-center justify-center">
            {hasPip && (
              <span
                className={`dice-pip ${face === 1 ? 'dice-pip-one' : ''} ${face === 6 ? 'dice-pip-six' : ''}`}
              />
            )}
          </div>
        );
      })}
    </div>
  );
}

export function DiceCube({
  value,
  rolling,
  canRoll,
  onRoll,
  size = 56,
  activeColor = 'yellow',
  label,
}: DiceCubeProps) {
  const displayed = value ?? 6;
  const half = size / 2;
  const palette = COLOR_PALETTES[activeColor];

  const cube = (
    <div className="dice-scene" style={{ width: size, height: size }}>
      <div
        className={`dice-cube ${rolling ? 'rolling' : ''}`}
        style={{
          transform: rolling ? undefined : FACE_ROTATIONS[displayed],
        }}
      >
        <DiceFace face={1} transform={`translateZ(${half}px)`} />
        <DiceFace face={6} transform={`rotateY(180deg) translateZ(${half}px)`} />
        <DiceFace face={2} transform={`rotateY(90deg) translateZ(${half}px)`} />
        <DiceFace face={5} transform={`rotateY(-90deg) translateZ(${half}px)`} />
        <DiceFace face={3} transform={`rotateX(90deg) translateZ(${half}px)`} />
        <DiceFace face={4} transform={`rotateX(-90deg) translateZ(${half}px)`} />
      </div>
    </div>
  );

  if (onRoll) {
    return (
      <button
        type="button"
        onClick={onRoll}
        disabled={!canRoll || rolling}
        aria-label={label ?? (canRoll ? 'Roll the dice' : `Dice shows ${displayed}`)}
        className={`relative rounded-[18px] p-1.5 transition-transform duration-150 focus:outline-none focus-visible:ring-2 focus-visible:ring-offset-2 ${
          canRoll && !rolling ? 'dice-ready hover:scale-105 active:scale-95 cursor-pointer' : 'opacity-90'
        }`}
        style={{
          background: canRoll ? `linear-gradient(145deg, ${palette.primaryLight}33, ${palette.primary}22)` : 'transparent',
          border: canRoll ? `2px solid ${palette.primary}` : '2px solid transparent',
        }}
      >
        {cube}
      </button>
    );
  }

  return <div className="p-1">{cube}</div>;
}
