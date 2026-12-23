# Ludo with friendzzz

**Package ID:** `com.kptyagi.ludo`  
**App Name:** `Ludo with friendzzz`

A polished, responsive **Classic 15×15 Ludo** game built with **React**, **TypeScript**, **Vite**, **Tailwind CSS**, and **Capacitor Android (Gradle)**. Play in the browser or build natively as an Android APK using Android Studio or Gradle.

## Features

- **Classic 15×15 Royal Wood Board** — Mathematically verified 52-square shared track with 4-fold rotational symmetry, colored home lanes, 8 safe cells (4 start arrows + 4 golden stars), glossy 3D crown pawns, multi-token clustering, and animated step-by-step hops.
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
- **Android Native Project (`android/`)** — Ready-to-build Gradle project (Capacitor 9, Gradle 8.14.3, AGP 8.13.0, Java 21, `minSdk 24`, `targetSdk 36`, `compileSdk 36`) with custom wood-and-gold launcher icons, adaptive icons, and splash screens.

## Android Build (Gradle / Android Studio)

Prerequisites: **Node.js 22+**, **Java 21**, and **Android Studio** (or Android SDK).

### 1. Build web assets and sync into Android

```bash
npm install
npm run android:sync
```

### 2. Build APK via Gradle

```bash
cd android
./gradlew assembleDebug
```

Windows:

```bat
cd android
gradlew.bat assembleDebug
```

The debug APK will be created at:

```text
android/app/build/outputs/apk/debug/app-debug.apk
```

### 3. Open in Android Studio

```bash
npm run android:open
```

Or open the `android/` directory directly in Android Studio, wait for Gradle sync, and click **Run**.

### 4. Automated APK via GitHub Actions

This repo includes `.github/workflows/android-build.yml`, which automatically runs tests, syncs Capacitor, builds the debug APK with Gradle, and uploads **`ludo-with-friendzzz-debug-apk`** as a downloadable artifact on every push to `main` (or manual `workflow_dispatch`).

## Web Development

```bash
npm install
npm run dev
```

## Scripts

| Command | Description |
| --- | --- |
| `npm run dev` | Start Vite web development server |
| `npm run build` | Type-check (`tsc -b`) and build web bundle to `dist/` |
| `npm run preview` | Preview the production web build locally |
| `npm test` | Run the Vitest test suite (geometry, engine rules, AI, 30 full match simulations) |
| `npm run android:sync` | Build `dist/` and sync web assets into `android/` |
| `npm run android:open` | Open `android/` in Android Studio |

## License

MIT
