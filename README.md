# Ludo with friendzzz

**Pure Native Android (Java + Gradle) Ludo Game**

- **App Name:** `Ludo with friendzzz`
- **Package ID:** `com.kptyagi.ludo`
- **Build System:** Root-level Android Gradle (`Gradle 8.14.3`, `AGP 8.13.0`, `Java 17+`)
- **SDK:** `minSdk 24` · `targetSdk 36` · `compileSdk 36`
- **Zero Web / Node.js / Capacitor dependencies** — open the root repository directly in **Android Studio** and run!

## Features

- **Classic 15×15 Royal Wood Board (`LudoBoardView`)** — Anti-aliased Android `Canvas` rendering with carved walnut frame, brass corner rivets, gold inlay, parchment grid, 8 safe cells (4 start arrows + 4 golden stars), colored home lanes, center compass medallion, glossy 3D crown pawns, pulsing golden legal-move halos, multi-token clustering, blockade wall shields, capture bursts, and step-by-step hop animations.
- **2–4 Players (Human & Bot Mix)** — Quick setup presets (`1 vs 3 Bots`, `2P Duel`, `4P Local`, `Quick Blitz`), custom player names, and toggleable seats.
- **Smart AI Opponents (`LudoAI`)** — `Easy`, `Medium`, and `Hard` difficulty evaluating finishes, captures, safe squares, threats 1–6 steps behind, home-lane entry, and blockades.
- **Classic & House Rules (`LudoEngine`)** — Classic (4 pawns) & Quick Blitz (2 pawns), Triple-6 forfeit, optional Blockade Walls, Bonus Roll on Capture / Home, and exact roll required to finish.
- **Animated Dice (`DiceView`) & Synthesized Audio (`SoundManager`)** — Tumbling ivory die with crimson `1` and gold `6`, plus procedural PCM sound effects via `AudioTrack` (zero external MP3/WAV files needed).
- **Save / Resume & Lifetime Stats (`StorageManager`)** — Auto-saves active match, preferences, and match history via `SharedPreferences`.
- **Two Tabletop Themes** — **Daylight Wood** and **Royal Emerald** velvet.
- **Confetti & Podium Standings** — Particle celebration overlay (`ConfettiView`) and ranked stats dialog (`DialogHelper`).

## Project Structure

```text
ludo/
├── build.gradle
├── settings.gradle
├── gradle.properties
├── gradlew
├── gradlew.bat
├── gradle/wrapper/
│   ├── gradle-wrapper.jar
│   └── gradle-wrapper.properties
├── .github/workflows/android-build.yml
└── app/
    ├── build.gradle
    ├── proguard-rules.pro
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── java/com/kptyagi/ludo/
        │   │   ├── MainActivity.java
        │   │   ├── GameActivity.java
        │   │   ├── game/
        │   │   │   ├── GameTypes.java
        │   │   │   ├── LudoBoard.java
        │   │   │   ├── LudoEngine.java
        │   │   │   ├── LudoAI.java
        │   │   │   ├── SoundManager.java
        │   │   │   └── StorageManager.java
        │   │   └── ui/
        │   │       ├── LudoBoardView.java
        │   │       ├── DiceView.java
        │   │       ├── ConfettiView.java
        │   │       └── DialogHelper.java
        │   └── res/
        │       ├── layout/ (activity_main.xml, activity_game.xml)
        │       ├── values/ (strings.xml, colors.xml, styles.xml, ic_launcher_background.xml)
        │       ├── drawable*/ (custom backgrounds, buttons, vector foreground & splash PNGs)
        │       └── mipmap*/ (custom walnut-and-gold launcher icons)
        ├── test/java/com/kptyagi/ludo/LudoEngineTest.java
        └── androidTest/java/com/kptyagi/ludo/ExampleInstrumentedTest.java
```

## Build & Run

### Option 1: Android Studio
1. Open this **root folder** (`ludo/`) directly in Android Studio.
2. Wait for Gradle sync to finish.
3. Click **Run** to install on an emulator or Android device.

### Option 2: Command Line (Gradle)
```bash
./gradlew testDebugUnitTest assembleDebug
```
Windows:
```bat
gradlew.bat testDebugUnitTest assembleDebug
```
APK output:
```text
app/build/outputs/apk/debug/app-debug.apk
```

### Option 3: GitHub Actions
Push to `main` (or open a pull request / run manually from the **Actions** tab) to run unit tests and download the built **`ludo-with-friendzzz-debug-apk`** artifact.

## License

MIT
