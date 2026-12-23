# Royal Ludo

A polished, responsive **Classic 15×15 Ludo** web application built with **React**, **TypeScript**, **Vite**, and **Tailwind CSS**. Play local pass-and-play matches or challenge smart heuristic AI bots with authentic classic and customizable house rules.

## Features

- **Classic 15×15 Royal Wood Board** — Mathematically verified 52-square shared track with 4-fold rotational symmetry, colored home lanes, 8 safe cells (4 start arrows + 4 golden stars), glossy 3D pawns, multi-token clustering, and animated step-by-step hops.
- **2–4 Players (Human & AI Mix)** — Quick setup presets (`1 vs 3 Bots`, `2P Duel`, `4P Pass & Play`, `Quick Blitz`), custom player names, and toggleable seats.
- **Smart AI Opponents** — Three difficulty levels (`Easy`, `Medium`, `Hard`) evaluating finishes, captures (weighted by opponent progress), safe squares, danger threats 1–6 squares behind, home-lane entry, and blockades.
- **Classic & House Rules**
  - **Classic Mode** (4 tokens each) & **Quick Blitz Mode** (2 tokens each)
  - **Triple-6 Forfeit** (3 consecutive 6s cancel the third roll and pass the turn)
  - **Blockade Walls** (2+ same-color tokens form an impassable shield)
  - **Bonus Roll on Capture** & **Bonus Roll on Home**
  - Exact roll required to finish inside the center sanctuary
- **3D Tumbling Dice & Web Audio SFX** — True CSS 3D cube dice with pips, bounce/tumble animation, and synthesized wooden board-game sounds (zero external audio assets required).
- **Save / Resume & Lifetime Stats** — Automatic `localStorage` match saving, wins by color, human vs AI tally, captures/sixes totals, and recent match history.
- **Two Tabletop Themes** — Warm **Daylight Wood** and deep **Royal Emerald** velvet.
- **Keyboard Shortcuts** — `Space` / `Enter` to roll, `1–4` to pick a pawn, `M` to mute, `Esc` to close dialogs.
- **Confetti & Podium Standings** — Animated victory celebration and full per-player match statistics.

## Getting Started

```bash
npm install
npm run dev
```

Open the local URL printed by Vite in your browser.

## Scripts

| Command | Description |
| --- | --- |
| `npm run dev` | Start development server |
| `npm run build` | Type-check (`tsc -b`) and create production build in `dist/` |
| `npm run preview` | Preview the production build locally |
| `npm test` | Run the Vitest test suite (geometry, engine rules, AI, 30 full match simulations) |

## Architecture

```text
src/
├── game/
│   ├── types.ts              # Types, palettes, default rules & preferences
│   ├── board.ts              # Verified 15×15 track geometry, safe cells & cluster layout
│   ├── engine.ts             # Pure deterministic game state machine
│   ├── ai.ts                 # Heuristic AI bot (easy / medium / hard)
│   ├── sound.ts              # Web Audio synthesized sound effects
│   ├── storage.ts            # localStorage persistence (save/resume, prefs, stats)
│   └── __tests__/engine.test.ts
├── hooks/
│   └── useLudoGame.ts        # Animation loop, AI turn driver, SFX, keyboard shortcuts
├── components/
│   ├── SetupScreen.tsx       # Player config, presets, rule toggles, resume banner
│   ├── LudoBoard.tsx         # Responsive SVG board + animated 3D pawn overlay
│   ├── DiceCube.tsx          # CSS 3D tumbling cube dice
│   ├── PlayerCard.tsx        # Corner player status card & integrated active dice
│   ├── GameHeader.tsx        # Top bar with quick controls
│   ├── MoveLog.tsx           # Scrollable match feed
│   ├── RulesModal.tsx        # Tabbed Rules / Settings / Lifetime Stats modal
│   ├── VictoryModal.tsx      # Podium standings & stats summary
│   ├── Confetti.tsx          # Canvas confetti celebration
│   └── Icons.tsx             # Inline SVG icons & crest
├── App.tsx
└── main.tsx
```

## License

MIT
