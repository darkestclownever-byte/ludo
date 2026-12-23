import { useCallback, useEffect, useRef, useState } from 'react';
import { chooseAIMove } from '../game/ai';
import { getTokenBoardPoint } from '../game/board';
import {
  applyMove,
  applyRoll,
  areLegalMovesEquivalent,
  createGame,
  getActivePlayer,
  rollFairDie,
} from '../game/engine';
import { soundEngine } from '../game/sound';
import {
  clearSavedGame,
  loadLifetimeStats,
  loadPreferences,
  loadSavedGame,
  loadSetupConfig,
  recordFinishedGame,
  resetLifetimeStats,
  saveGame,
  savePreferences,
  saveSetupConfig,
} from '../game/storage';
import type {
  GameRules,
  GameState,
  LifetimeStats,
  PlayerConfig,
  UserPreferences,
} from '../game/types';
import type { CaptureBurst } from '../components/LudoBoard';

type Screen = 'setup' | 'playing';

export function useLudoGame() {
  const initialSetup = useRef(loadSetupConfig());
  const [screen, setScreen] = useState<Screen>('setup');
  const [setupPlayers, setSetupPlayers] = useState<PlayerConfig[]>(initialSetup.current.players);
  const [setupRules, setSetupRules] = useState<GameRules>(initialSetup.current.rules);
  const [preferences, setPreferences] = useState<UserPreferences>(() => loadPreferences());
  const [lifetimeStats, setLifetimeStats] = useState<LifetimeStats>(() => loadLifetimeStats());
  const [savedGameAvailable, setSavedGameAvailable] = useState<boolean>(() => Boolean(loadSavedGame()));

  const [gameState, setGameState] = useState<GameState | null>(null);
  const [rolling, setRolling] = useState(false);
  const [animating, setAnimating] = useState(false);
  const [lastDisplayedDice, setLastDisplayedDice] = useState(6);
  const [animatedSteps, setAnimatedSteps] = useState<Record<string, number>>({});
  const [hoppingTokenId, setHoppingTokenId] = useState<string | null>(null);
  const [returningTokenIds, setReturningTokenIds] = useState<Set<string>>(new Set());
  const [captureBursts, setCaptureBursts] = useState<CaptureBurst[]>([]);
  const [showStandingsModal, setShowStandingsModal] = useState(false);
  const [toast, setToast] = useState<{ id: number; text: string; tone: 'neutral' | 'gold' | 'danger' | 'success' } | null>(null);

  const timersRef = useRef<number[]>([]);
  const burstIdRef = useRef(1);
  const toastIdRef = useRef(1);
  const stateRef = useRef<GameState | null>(null);
  const prefsRef = useRef<UserPreferences>(preferences);
  const busyRef = useRef(false);

  stateRef.current = gameState;
  prefsRef.current = preferences;

  const schedule = useCallback((fn: () => void, ms: number) => {
    const id = window.setTimeout(() => {
      timersRef.current = timersRef.current.filter((t) => t !== id);
      fn();
    }, ms);
    timersRef.current.push(id);
    return id;
  }, []);

  const clearAllTimers = useCallback(() => {
    for (const id of timersRef.current) {
      window.clearTimeout(id);
    }
    timersRef.current = [];
  }, []);

  const pushToast = useCallback(
    (text: string, tone: 'neutral' | 'gold' | 'danger' | 'success' = 'neutral', duration = 2200) => {
      const id = toastIdRef.current++;
      setToast({ id, text, tone });
      schedule(() => {
        setToast((prev) => (prev && prev.id === id ? null : prev));
      }, duration);
    },
    [schedule],
  );

  // Sync audio & theme side effects
  useEffect(() => {
    soundEngine.setEnabled(preferences.soundEnabled);
    savePreferences(preferences);
    document.documentElement.setAttribute('data-theme', preferences.theme);
  }, [preferences]);

  // Persist active game safely
  useEffect(() => {
    if (screen === 'playing' && gameState) {
      if (gameState.phase === 'finished') {
        clearSavedGame();
        setSavedGameAvailable(false);
      } else {
        saveGame(gameState);
        setSavedGameAvailable(true);
      }
    }
  }, [screen, gameState]);

  // Cleanup timers on unmount
  useEffect(() => {
    return () => {
      clearAllTimers();
    };
  }, [clearAllTimers]);

  const updateSetupPlayer = useCallback((index: number, patch: Partial<PlayerConfig>) => {
    setSetupPlayers((prev) => {
      const next = prev.map((p, i) => (i === index ? { ...p, ...patch } : p));
      // Guarantee at least 2 enabled players
      if (next.filter((p) => p.enabled).length < 2) return prev;
      saveSetupConfig(next, setupRules);
      return next;
    });
  }, [setupRules]);

  const updateSetupRules = useCallback((patch: Partial<GameRules>) => {
    setSetupRules((prev) => {
      const next = { ...prev, ...patch };
      saveSetupConfig(setupPlayers, next);
      return next;
    });
  }, [setupPlayers]);

  const applyPreset = useCallback((preset: '1v3' | '2p_duel' | '4p_local' | 'blitz') => {
    soundEngine.uiClick();
    let players: PlayerConfig[];
    let rules: GameRules = { ...setupRules };
    if (preset === '1v3') {
      players = [
        { color: 'red', name: 'Aarav', kind: 'human', difficulty: 'medium', enabled: true },
        { color: 'green', name: 'Meera (Bot)', kind: 'ai', difficulty: 'medium', enabled: true },
        { color: 'yellow', name: 'Kabir (Bot)', kind: 'ai', difficulty: 'medium', enabled: true },
        { color: 'blue', name: 'Diya (Bot)', kind: 'ai', difficulty: 'hard', enabled: true },
      ];
      rules.mode = 'classic';
    } else if (preset === '2p_duel') {
      players = [
        { color: 'red', name: 'Player 1', kind: 'human', difficulty: 'medium', enabled: true },
        { color: 'green', name: 'Green', kind: 'ai', difficulty: 'medium', enabled: false },
        { color: 'yellow', name: 'Player 2', kind: 'human', difficulty: 'medium', enabled: true },
        { color: 'blue', name: 'Blue', kind: 'ai', difficulty: 'medium', enabled: false },
      ];
      rules.mode = 'classic';
    } else if (preset === '4p_local') {
      players = [
        { color: 'red', name: 'Red', kind: 'human', difficulty: 'medium', enabled: true },
        { color: 'green', name: 'Green', kind: 'human', difficulty: 'medium', enabled: true },
        { color: 'yellow', name: 'Gold', kind: 'human', difficulty: 'medium', enabled: true },
        { color: 'blue', name: 'Blue', kind: 'human', difficulty: 'medium', enabled: true },
      ];
      rules.mode = 'classic';
    } else {
      players = [
        { color: 'red', name: 'Aarav', kind: 'human', difficulty: 'medium', enabled: true },
        { color: 'green', name: 'Meera (Bot)', kind: 'ai', difficulty: 'hard', enabled: true },
        { color: 'yellow', name: 'Kabir (Bot)', kind: 'ai', difficulty: 'medium', enabled: true },
        { color: 'blue', name: 'Diya (Bot)', kind: 'ai', difficulty: 'hard', enabled: true },
      ];
      rules.mode = 'quick';
    }
    setSetupPlayers(players);
    setSetupRules(rules);
    saveSetupConfig(players, rules);
  }, [setupRules]);

  const resetVisualTransientState = useCallback(() => {
    setRolling(false);
    setAnimating(false);
    setAnimatedSteps({});
    setHoppingTokenId(null);
    setReturningTokenIds(new Set());
    setCaptureBursts([]);
    setShowStandingsModal(false);
    setToast(null);
    busyRef.current = false;
  }, []);

  const startGame = useCallback(() => {
    clearAllTimers();
    resetVisualTransientState();
    soundEngine.uiClick();
    const fresh = createGame(setupPlayers, setupRules);
    setGameState(fresh);
    setLastDisplayedDice(6);
    setScreen('playing');
  }, [clearAllTimers, resetVisualTransientState, setupPlayers, setupRules]);

  const restartMatch = useCallback(() => {
    clearAllTimers();
    resetVisualTransientState();
    soundEngine.uiClick();
    const fresh = createGame(setupPlayers, setupRules);
    setGameState(fresh);
    setLastDisplayedDice(6);
    setScreen('playing');
  }, [clearAllTimers, resetVisualTransientState, setupPlayers, setupRules]);

  const resumeSavedGame = useCallback(() => {
    const saved = loadSavedGame();
    if (!saved) {
      setSavedGameAvailable(false);
      return;
    }
    clearAllTimers();
    resetVisualTransientState();
    soundEngine.uiClick();
    setGameState(saved);
    setLastDisplayedDice(saved.diceValue ?? 6);
    setScreen('playing');
  }, [clearAllTimers, resetVisualTransientState]);

  const discardSavedGame = useCallback(() => {
    clearSavedGame();
    setSavedGameAvailable(false);
    soundEngine.uiClick();
  }, []);

  const goToSetup = useCallback(() => {
    clearAllTimers();
    resetVisualTransientState();
    soundEngine.uiClick();
    setSavedGameAvailable(Boolean(loadSavedGame()));
    setScreen('setup');
  }, [clearAllTimers, resetVisualTransientState]);

  const updatePreferences = useCallback((patch: Partial<UserPreferences>) => {
    setPreferences((prev) => ({ ...prev, ...patch }));
  }, []);

  const handleResetStats = useCallback(() => {
    const empty = resetLifetimeStats();
    setLifetimeStats(empty);
  }, []);

  /** Animate token movement step-by-step and commit the final state cleanly */
  const performMove = useCallback(
    (tokenId: string) => {
      const current = stateRef.current;
      if (!current || current.phase !== 'awaiting_move' || busyRef.current) return;
      if (!current.legalTokenIds.includes(tokenId)) return;

      busyRef.current = true;
      setAnimating(true);

      const result = applyMove(current, tokenId);
      const speed = prefsRef.current.fastAnimations ? 0.55 : 1;
      const hopMs = Math.round(170 * speed);

      const steps = result.pathSteps;

      const finishAnimation = () => {
        setHoppingTokenId(null);

        // Handle capture burst + return-to-base animation
        if (result.capturedTokens.length > 0) {
          soundEngine.capture();
          const victimIds = new Set(result.capturedTokens.map((v) => v.id));
          setReturningTokenIds(victimIds);

          const targetPt = getTokenBoardPoint(result.color, result.toStep, 0);
          const burstId = burstIdRef.current++;
          setCaptureBursts((prev) => [...prev, { id: burstId, x: targetPt.x, y: targetPt.y, color: result.color }]);
          schedule(() => {
            setCaptureBursts((prev) => prev.filter((b) => b.id !== burstId));
          }, 560);

          // Keep victims momentarily at old square then glide them home
          const tempOverrides: Record<string, number> = { [tokenId]: result.toStep };
          for (const v of result.capturedTokens) {
            tempOverrides[v.id] = v.fromStep;
          }
          setAnimatedSteps(tempOverrides);
          pushToast('Captured! Bonus roll earned!', 'danger', 2300);

          schedule(() => {
            setGameState(result.state);
            setAnimatedSteps({});
            schedule(() => {
              setReturningTokenIds(new Set());
              setAnimating(false);
              busyRef.current = false;
              if (result.gameOver) {
                soundEngine.victory();
                setLifetimeStats(recordFinishedGame(result.state));
                setShowStandingsModal(true);
              }
            }, Math.round(360 * speed));
          }, Math.round(120 * speed));
          return;
        }

        // Non-capture landing feedback
        if (result.finishedToken) {
          soundEngine.tokenFinish();
          pushToast(
            result.playerWonRank !== null
              ? `${current.players[current.activePlayerIndex].name} finished #${result.playerWonRank}!`
              : 'Safely home! Bonus roll!',
            'gold',
            2400,
          );
        } else if (result.enteredBoard) {
          soundEngine.tokenEnter();
        } else if (result.enteredSafe) {
          soundEngine.safeLand();
          pushToast('Safe star reached!', 'success', 1600);
        }

        setGameState(result.state);
        setAnimatedSteps({});
        setAnimating(false);
        busyRef.current = false;

        if (result.gameOver) {
          soundEngine.victory();
          setLifetimeStats(recordFinishedGame(result.state));
          schedule(() => {
            setShowStandingsModal(true);
          }, 260);
        } else if (result.playerWonRank === 1 && !result.gameOver) {
          soundEngine.victory();
          setLifetimeStats(recordFinishedGame(result.state));
        }
      };

      // Step-by-step hop sequence along pathSteps
      if (steps.length === 0) {
        finishAnimation();
        return;
      }

      setHoppingTokenId(tokenId);
      steps.forEach((stepValue, idx) => {
        schedule(() => {
          setAnimatedSteps((prev) => ({ ...prev, [tokenId]: stepValue }));
          if (!result.enteredBoard) {
            soundEngine.tokenHop(idx);
          }
          if (idx === steps.length - 1) {
            schedule(finishAnimation, Math.round(150 * speed));
          }
        }, idx * hopMs);
      });
    },
    [schedule, pushToast],
  );

  /** Roll the dice with 3D tumble animation */
  const performRoll = useCallback(() => {
    const current = stateRef.current;
    if (!current || current.phase !== 'awaiting_roll' || busyRef.current) return;

    busyRef.current = true;
    setRolling(true);
    soundEngine.diceRoll();

    const rolledValue = rollFairDie();
    const speed = prefsRef.current.fastAnimations ? 0.52 : 1;
    const tumbleDuration = Math.round(620 * speed);

    schedule(() => {
      const latest = stateRef.current;
      if (!latest || latest.phase !== 'awaiting_roll') {
        setRolling(false);
        busyRef.current = false;
        return;
      }

      const rollRes = applyRoll(latest, rolledValue);
      setLastDisplayedDice(rollRes.dice);
      setRolling(false);
      soundEngine.diceSettle(rollRes.dice);

      if (rollRes.tripleSixForfeited) {
        soundEngine.tripleSix();
        pushToast('Three 6s in a row — turn forfeited!', 'danger', 2400);
        setGameState(rollRes.state);
        schedule(() => {
          busyRef.current = false;
        }, Math.round(480 * speed));
        return;
      }

      if (rollRes.noMovesSkipped) {
        soundEngine.turnSkip();
        const actor = latest.players[latest.activePlayerIndex];
        pushToast(`${actor.name} rolled ${rollRes.dice} — no moves`, 'neutral', 1750);
        // Briefly hold the rolled die visually before swapping turn
        schedule(() => {
          setGameState(rollRes.state);
          busyRef.current = false;
        }, Math.round(540 * speed));
        return;
      }

      setGameState(rollRes.state);
      busyRef.current = false;

      if (rollRes.dice === 6) {
        pushToast('Six! Bonus roll after moving.', 'gold', 1800);
      }

      // Auto-move for human when enabled and only 1 distinct legal destination exists
      const activeAfter = getActivePlayer(rollRes.state);
      if (
        activeAfter.kind === 'human' &&
        prefsRef.current.autoMoveSingle &&
        areLegalMovesEquivalent(rollRes.state)
      ) {
        schedule(() => {
          const check = stateRef.current;
          if (
            check &&
            check.phase === 'awaiting_move' &&
            check.id === rollRes.state.id &&
            check.turnNumber === rollRes.state.turnNumber &&
            check.consecutiveSixes === rollRes.state.consecutiveSixes &&
            !busyRef.current
          ) {
            performMove(rollRes.legalTokenIds[0]);
          }
        }, Math.round(380 * speed));
      }
    }, tumbleDuration);
  }, [schedule, pushToast, performMove]);

  // AI Turn Driver
  useEffect(() => {
    if (screen !== 'playing' || !gameState || gameState.phase === 'finished') return;
    if (rolling || animating || busyRef.current) return;

    const active = getActivePlayer(gameState);
    if (active.kind !== 'ai') return;

    const speed = preferences.fastAnimations ? 0.5 : 1;

    if (gameState.phase === 'awaiting_roll') {
      const delay = Math.round(560 * speed);
      const id = schedule(() => {
        if (!busyRef.current) performRoll();
      }, delay);
      return () => {
        window.clearTimeout(id);
        timersRef.current = timersRef.current.filter((t) => t !== id);
      };
    }

    if (gameState.phase === 'awaiting_move') {
      const delay = Math.round(540 * speed);
      const id = schedule(() => {
        const cur = stateRef.current;
        if (!cur || cur.phase !== 'awaiting_move' || busyRef.current) return;
        const pick = chooseAIMove(cur);
        performMove(pick);
      }, delay);
      return () => {
        window.clearTimeout(id);
        timersRef.current = timersRef.current.filter((t) => t !== id);
      };
    }
  }, [screen, gameState, rolling, animating, preferences.fastAnimations, schedule, performRoll, performMove]);

  // Keyboard shortcuts
  useEffect(() => {
    if (screen !== 'playing' || !gameState) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.target instanceof HTMLInputElement || e.target instanceof HTMLTextAreaElement) return;
      if (e.key === 'm' || e.key === 'M') {
        setPreferences((prev) => ({ ...prev, soundEnabled: !prev.soundEnabled }));
        return;
      }
      if (showStandingsModal) return;

      const active = getActivePlayer(gameState);
      if (active.kind !== 'human' || rolling || animating) return;

      if ((e.key === ' ' || e.key === 'Enter') && gameState.phase === 'awaiting_roll') {
        e.preventDefault();
        performRoll();
      } else if (gameState.phase === 'awaiting_move' && ['1', '2', '3', '4'].includes(e.key)) {
        const slot = Number(e.key) - 1;
        const token = active.tokens.find((t) => t.slot === slot);
        if (token && gameState.legalTokenIds.includes(token.id)) {
          e.preventDefault();
          performMove(token.id);
        }
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [screen, gameState, rolling, animating, showStandingsModal, performRoll, performMove]);

  return {
    screen,
    setupPlayers,
    setupRules,
    preferences,
    lifetimeStats,
    savedGameAvailable,
    gameState,
    rolling,
    animating,
    lastDisplayedDice,
    animatedSteps,
    hoppingTokenId,
    returningTokenIds,
    captureBursts,
    showStandingsModal,
    setShowStandingsModal,
    toast,
    updateSetupPlayer,
    updateSetupRules,
    applyPreset,
    startGame,
    restartMatch,
    resumeSavedGame,
    discardSavedGame,
    goToSetup,
    updatePreferences,
    handleResetStats,
    performRoll,
    performMove,
  };
}
