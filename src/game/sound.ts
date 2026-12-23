/**
 * Synthesized Web Audio sound effects for tactile wooden board-game feedback.
 * Zero external audio files required; safely no-ops when AudioContext is unavailable.
 */

class SoundEngine {
  private ctx: AudioContext | null = null;
  private enabled = true;

  public setEnabled(enabled: boolean): void {
    this.enabled = enabled;
  }

  public isEnabled(): boolean {
    return this.enabled;
  }

  private ensureContext(): AudioContext | null {
    if (!this.enabled || typeof window === 'undefined') return null;
    if (!this.ctx) {
      const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
      if (!AudioCtx) return null;
      this.ctx = new AudioCtx();
    }
    if (this.ctx.state === 'suspended') {
      void this.ctx.resume().catch(() => {
        /* ignore autoplay restriction */
      });
    }
    return this.ctx;
  }

  private playTone(
    freqStart: number,
    freqEnd: number,
    duration: number,
    type: OscillatorType,
    volume: number,
    delay = 0,
  ): void {
    const ctx = this.ensureContext();
    if (!ctx) return;

    const now = ctx.currentTime + delay;
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();

    osc.type = type;
    osc.frequency.setValueAtTime(freqStart, now);
    if (freqEnd !== freqStart) {
      osc.frequency.exponentialRampToValueAtTime(Math.max(40, freqEnd), now + duration);
    }

    gain.gain.setValueAtTime(0.0001, now);
    gain.gain.linearRampToValueAtTime(volume, now + Math.min(0.012, duration * 0.25));
    gain.gain.exponentialRampToValueAtTime(0.0001, now + duration);

    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start(now);
    osc.stop(now + duration + 0.02);
  }

  private playClickNoise(duration: number, freq: number, volume: number, delay = 0): void {
    const ctx = this.ensureContext();
    if (!ctx) return;

    const now = ctx.currentTime + delay;
    const bufferSize = Math.max(1, Math.floor(ctx.sampleRate * duration));
    const buffer = ctx.createBuffer(1, bufferSize, ctx.sampleRate);
    const data = buffer.getChannelData(0);
    for (let i = 0; i < bufferSize; i++) {
      data[i] = (Math.random() * 2 - 1) * Math.exp(-i / (bufferSize * 0.3));
    }

    const source = ctx.createBufferSource();
    source.buffer = buffer;

    const filter = ctx.createBiquadFilter();
    filter.type = 'bandpass';
    filter.frequency.setValueAtTime(freq, now);
    filter.Q.setValueAtTime(3.2, now);

    const gain = ctx.createGain();
    gain.gain.setValueAtTime(volume, now);
    gain.gain.exponentialRampToValueAtTime(0.0001, now + duration);

    source.connect(filter);
    filter.connect(gain);
    gain.connect(ctx.destination);
    source.start(now);
  }

  public uiClick(): void {
    this.playTone(540, 380, 0.055, 'triangle', 0.06);
  }

  public diceRoll(): void {
    // Tactile multi-clack wooden dice cup rattle
    const offsets = [0, 0.055, 0.115, 0.18, 0.26, 0.345];
    offsets.forEach((delay, idx) => {
      const pitch = 780 + Math.random() * 520 - idx * 45;
      this.playClickNoise(0.045, pitch, 0.13 - idx * 0.012, delay);
      this.playTone(230 + Math.random() * 110, 140, 0.04, 'triangle', 0.045, delay);
    });
  }

  public diceSettle(value: number): void {
    if (value === 6) {
      // Bright celebratory double chime for rolling a 6
      this.playTone(523.25, 523.25, 0.18, 'triangle', 0.11, 0);
      this.playTone(783.99, 783.99, 0.26, 'sine', 0.12, 0.075);
    } else {
      this.playClickNoise(0.05, 620 + value * 60, 0.09, 0);
    }
  }

  public tokenHop(hopIndex: number): void {
    // Soft rising wooden pawn tap
    const base = 330 + Math.min(hopIndex, 6) * 28;
    this.playTone(base, base * 1.15, 0.065, 'sine', 0.09);
    this.playClickNoise(0.025, 920, 0.05);
  }

  public tokenEnter(): void {
    this.playTone(392, 587.33, 0.14, 'triangle', 0.11, 0);
    this.playTone(587.33, 783.99, 0.18, 'sine', 0.09, 0.07);
  }

  public safeLand(): void {
    this.playTone(659.25, 659.25, 0.18, 'sine', 0.09, 0);
    this.playTone(987.77, 987.77, 0.25, 'sine', 0.08, 0.07);
  }

  public capture(): void {
    // Dramatic pop + descending whistle + punchy low thud
    this.playTone(520, 160, 0.22, 'sawtooth', 0.08, 0);
    this.playTone(190, 95, 0.16, 'triangle', 0.15, 0.02);
    this.playTone(660, 880, 0.16, 'sine', 0.1, 0.17);
  }

  public tokenFinish(): void {
    const notes = [523.25, 659.25, 783.99, 1046.5];
    notes.forEach((n, i) => {
      this.playTone(n, n, 0.26, 'triangle', 0.1, i * 0.065);
    });
  }

  public tripleSix(): void {
    this.playTone(340, 260, 0.15, 'sawtooth', 0.07, 0);
    this.playTone(250, 150, 0.25, 'triangle', 0.09, 0.12);
  }

  public turnSkip(): void {
    this.playTone(280, 220, 0.11, 'sine', 0.07, 0);
  }

  public victory(): void {
    const melody = [
      { f: 523.25, d: 0.18, t: 0 },
      { f: 659.25, d: 0.18, t: 0.12 },
      { f: 783.99, d: 0.2, t: 0.24 },
      { f: 1046.5, d: 0.55, t: 0.36 },
      { f: 783.99, d: 0.18, t: 0.62 },
      { f: 1046.5, d: 0.75, t: 0.74 },
    ];
    for (const note of melody) {
      this.playTone(note.f, note.f, note.d, 'triangle', 0.12, note.t);
      this.playTone(note.f * 0.5, note.f * 0.5, note.d, 'sine', 0.06, note.t);
    }
  }
}

export const soundEngine = new SoundEngine();
