import { useState } from 'react';
import { Confetti } from './components/Confetti';
import { DiceCube } from './components/DiceCube';
import { GameHeader } from './components/GameHeader';
import { LudoBoard } from './components/LudoBoard';
import { MoveLog } from './components/MoveLog';
import { PlayerCard } from './components/PlayerCard';
import { RulesModal } from './components/RulesModal';
import { SetupScreen } from './components/SetupScreen';
import { VictoryModal } from './components/VictoryModal';
import { getActivePlayer } from './game/engine';
import { COLOR_PALETTES, type PlayerColor } from './game/types';
import { useLudoGame } from './hooks/useLudoGame';

function EmptySeatCard({ color }: { color: PlayerColor }) {
  const p = COLOR_PALETTES[color];
  return (
    <div className="rounded-2xl p-3.5 border border-dashed border-[var(--surface-border)] bg-[var(--surface-muted)]/35 flex items-center gap-2.5 opacity-55">
      <span className="w-3.5 h-3.5 rounded-full border-2" style={{ borderColor: p.primary }} />
      <span className="text-xs font-semibold text-[var(--ink-muted)]">{p.label} — Not Playing</span>
    </div>
  );
}

export function App() {
  const game = useLudoGame();
  const [rulesModalOpen, setRulesModalOpen] = useState(false);
  const [rulesTab, setRulesTab] = useState<'rules' | 'settings' | 'stats'>('rules');

  const openRules = (tab: 'rules' | 'settings' | 'stats' = 'rules') => {
    setRulesTab(tab);
    setRulesModalOpen(true);
  };

  const toggleTheme = () => {
    game.updatePreferences({
      theme: game.preferences.theme === 'daylight' ? 'emerald' : 'daylight',
    });
  };

  const toggleSound = () => {
    game.updatePreferences({
      soundEnabled: !game.preferences.soundEnabled,
    });
  };

  if (game.screen === 'setup' || !game.gameState) {
    return (
      <div className="table-grain min-h-screen relative">
        <SetupScreen
          players={game.setupPlayers}
          rules={game.setupRules}
          theme={game.preferences.theme}
          hasSavedGame={game.savedGameAvailable}
          stats={game.lifetimeStats}
          onUpdatePlayer={game.updateSetupPlayer}
          onApplyPreset={game.applyPreset}
          onUpdateRules={game.updateSetupRules}
          onToggleTheme={toggleTheme}
          onOpenStats={() => openRules(game.lifetimeStats.gamesPlayed > 0 ? 'stats' : 'rules')}
          onResumeGame={game.resumeSavedGame}
          onDiscardSavedGame={game.discardSavedGame}
          onStartGame={game.startGame}
        />
        <RulesModal
          open={rulesModalOpen}
          initialTab={rulesTab}
          preferences={game.preferences}
          stats={game.lifetimeStats}
          onClose={() => setRulesModalOpen(false)}
          onUpdatePrefs={game.updatePreferences}
          onResetStats={game.handleResetStats}
        />
      </div>
    );
  }

  const state = game.gameState;
  const activePlayer = getActivePlayer(state);
  const activePalette = COLOR_PALETTES[activePlayer.color];
  const playerByColor = (c: PlayerColor) => state.players.find((p) => p.color === c) ?? null;

  const canHumanRoll =
    activePlayer.kind === 'human' &&
    state.phase === 'awaiting_roll' &&
    !game.rolling &&
    !game.animating;
  const canSelectToken =
    activePlayer.kind === 'human' &&
    state.phase === 'awaiting_move' &&
    !game.rolling &&
    !game.animating;

  const modeLabel = [
    state.rules.mode === 'quick' ? 'Quick Blitz' : 'Classic',
    state.rules.enableBlockades ? 'Blockades' : null,
  ]
    .filter(Boolean)
    .join(' · ');

  const renderSeatCard = (color: PlayerColor) => {
    const p = playerByColor(color);
    if (!p) return <EmptySeatCard color={color} />;
    return (
      <PlayerCard
        player={p}
        isActive={activePlayer.color === color}
        phase={state.phase}
        diceValue={state.diceValue}
        lastDisplayedDice={game.lastDisplayedDice}
        consecutiveSixes={state.consecutiveSixes}
        tripleSixEnabled={state.rules.tripleSixForfeit}
        rolling={game.rolling}
        animating={game.animating}
        onRoll={game.performRoll}
      />
    );
  };

  return (
    <div className="table-grain min-h-screen flex flex-col relative">
      <Confetti active={state.phase === 'finished'} />

      <GameHeader
        turnNumber={state.turnNumber}
        modeLabel={modeLabel}
        soundEnabled={game.preferences.soundEnabled}
        theme={game.preferences.theme}
        hasAnyWinner={state.rankings.length > 0}
        onToggleSound={toggleSound}
        onToggleTheme={toggleTheme}
        onOpenRules={() => openRules('rules')}
        onOpenStandings={() => game.setShowStandingsModal(true)}
        onRestart={game.restartMatch}
        onGoHome={game.goToSetup}
      />

      {/* Floating event toast */}
      {game.toast && (
        <div className="pointer-events-none fixed top-16 left-1/2 -translate-x-1/2 z-[60] px-4">
          <div
            className="animate-fade-up px-4 py-2 rounded-full text-xs sm:text-sm font-bold shadow-xl border backdrop-blur-md"
            style={{
              background:
                game.toast.tone === 'danger'
                  ? 'rgba(185, 28, 28, 0.94)'
                  : game.toast.tone === 'gold'
                    ? 'rgba(202, 138, 4, 0.96)'
                    : game.toast.tone === 'success'
                      ? 'rgba(21, 128, 60, 0.94)'
                      : 'rgba(43, 29, 18, 0.92)',
              color: '#FFFBEB',
              borderColor: 'rgba(255, 248, 220, 0.35)',
            }}
          >
            {game.toast.text}
          </div>
        </div>
      )}

      {/* Main Responsive Stage */}
      <main className="relative z-10 flex-1 w-full max-w-[1400px] mx-auto px-3 sm:px-5 pb-5 pt-1 flex flex-col justify-center">
        {/* Desktop 3-column Royal Tabletop layout */}
        <div className="hidden lg:grid grid-cols-[minmax(225px,270px)_auto_minmax(225px,270px)] gap-5 xl:gap-7 items-stretch justify-center">
          {/* Left Rail: Red (top-left) & Blue (bottom-left) */}
          <aside className="flex flex-col justify-between gap-4 py-1">
            {renderSeatCard('red')}

            {/* Compact active rules chip */}
            <div className="table-surface rounded-2xl p-3 text-[11px] space-y-1.5 text-[var(--ink-muted)]">
              <div className="font-bold uppercase tracking-wider text-[10px] text-[var(--ink)]">Active Rules</div>
              <div className="flex flex-wrap gap-1.5">
                <span className="px-2 py-0.5 rounded-full bg-[var(--surface-muted)] font-semibold">
                  {state.rules.mode === 'quick' ? '2 Pawns' : '4 Pawns'}
                </span>
                {state.rules.tripleSixForfeit && (
                  <span className="px-2 py-0.5 rounded-full bg-[var(--surface-muted)] font-semibold">
                    Triple-6 Out
                  </span>
                )}
                {state.rules.enableBlockades && (
                  <span className="px-2 py-0.5 rounded-full bg-amber-400 text-amber-950 font-semibold">
                    Blockades
                  </span>
                )}
                {state.rules.bonusOnCapture && (
                  <span className="px-2 py-0.5 rounded-full bg-[var(--surface-muted)] font-semibold">
                    Capture +1
                  </span>
                )}
              </div>
              <p className="text-[10.5px] leading-snug opacity-80 pt-0.5">
                <strong>Space</strong> Roll · <strong>1–4</strong> Pick pawn · <strong>M</strong> Mute
              </p>
            </div>

            {renderSeatCard('blue')}
          </aside>

          {/* Center Board */}
          <div className="flex items-center justify-center">
            <div className="w-[min(calc(100vh-112px),55vw,690px)] min-w-[440px]">
              <LudoBoard
                state={state}
                animatedSteps={game.animatedSteps}
                hoppingTokenId={game.hoppingTokenId}
                returningTokenIds={game.returningTokenIds}
                captureBursts={game.captureBursts}
                canSelectToken={canSelectToken}
                onSelectToken={game.performMove}
              />
            </div>
          </div>

          {/* Right Rail: Green (top-right), Match Feed, Yellow (bottom-right) */}
          <aside className="flex flex-col justify-between gap-4 py-1">
            {renderSeatCard('green')}
            <MoveLog entries={state.log} maxHeightClass="max-h-[210px]" />
            {renderSeatCard('yellow')}
          </aside>
        </div>

        {/* Mobile / Tablet Stacked Layout */}
        <div className="lg:hidden flex flex-col gap-3 max-w-[560px] w-full mx-auto">
          {/* 2x2 Compact Players Strip */}
          <div className="grid grid-cols-2 gap-2">
            {state.players.map((p) => (
              <PlayerCard
                key={p.color}
                player={p}
                isActive={activePlayer.color === p.color}
                phase={state.phase}
                diceValue={state.diceValue}
                lastDisplayedDice={game.lastDisplayedDice}
                consecutiveSixes={state.consecutiveSixes}
                tripleSixEnabled={state.rules.tripleSixForfeit}
                rolling={game.rolling}
                animating={game.animating}
                onRoll={game.performRoll}
                compact
              />
            ))}
          </div>

          {/* Full-width Board */}
          <LudoBoard
            state={state}
            animatedSteps={game.animatedSteps}
            hoppingTokenId={game.hoppingTokenId}
            returningTokenIds={game.returningTokenIds}
            captureBursts={game.captureBursts}
            canSelectToken={canSelectToken}
            onSelectToken={game.performMove}
          />

          {/* Ergonomic Bottom Turn & Dice Control Bar */}
          <div
            className="table-surface rounded-2xl px-3.5 py-2.5 flex items-center justify-between gap-3"
            style={{
              borderColor: state.phase !== 'finished' ? activePalette.primary : undefined,
              borderWidth: state.phase !== 'finished' ? 2 : 1,
            }}
          >
            <div className="min-w-0 flex-1">
              <div className="flex items-center gap-2">
                <span
                  className="w-3 h-3 rounded-full shrink-0"
                  style={{ background: activePalette.primary }}
                />
                <span className="font-bold text-sm truncate">{activePlayer.name}</span>
                {state.rules.tripleSixForfeit && state.consecutiveSixes > 0 && (
                  <span className="text-[10px] font-bold px-1.5 py-0.5 rounded-full bg-red-600 text-white shrink-0">
                    {state.consecutiveSixes}×6
                  </span>
                )}
              </div>
              <p className="text-xs text-[var(--ink-muted)] mt-0.5 truncate">
                {state.phase === 'finished'
                  ? 'Match complete!'
                  : game.rolling
                    ? 'Rolling dice...'
                    : activePlayer.kind === 'ai'
                      ? 'Bot is playing...'
                      : state.phase === 'awaiting_move'
                        ? `Tap a glowing pawn to move ${state.diceValue}`
                        : 'Tap the dice to roll'}
              </p>
            </div>

            <div className="flex items-center gap-2.5 shrink-0">
              <DiceCube
                value={state.diceValue ?? game.lastDisplayedDice}
                rolling={game.rolling}
                canRoll={canHumanRoll}
                onRoll={canHumanRoll ? game.performRoll : undefined}
                size={46}
                activeColor={activePlayer.color}
              />
              {canHumanRoll && (
                <button
                  type="button"
                  onClick={game.performRoll}
                  className="px-3.5 py-2.5 rounded-xl text-xs font-extrabold uppercase tracking-wide shadow transition-transform active:scale-95"
                  style={{ background: activePalette.primary, color: activePalette.badgeText }}
                >
                  Roll
                </button>
              )}
            </div>
          </div>

          <MoveLog entries={state.log} maxHeightClass="max-h-32" />
        </div>
      </main>

      <RulesModal
        open={rulesModalOpen}
        initialTab={rulesTab}
        preferences={game.preferences}
        stats={game.lifetimeStats}
        onClose={() => setRulesModalOpen(false)}
        onUpdatePrefs={game.updatePreferences}
        onResetStats={game.handleResetStats}
      />

      <VictoryModal
        open={game.showStandingsModal}
        state={state}
        onClose={state.phase !== 'finished' ? () => game.setShowStandingsModal(false) : undefined}
        onPlayAgain={game.restartMatch}
        onNewSetup={game.goToSetup}
      />
    </div>
  );
}

export default App;
