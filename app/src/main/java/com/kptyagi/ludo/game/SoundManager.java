package com.kptyagi.ludo.game;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.SoundPool;

import com.kptyagi.ludo.R;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Sound effects. Uses the bundled clips in res/raw (dice_rolling, pawns_movemnet, capture,
 * ui_click) through SoundPool; any effect without a clip falls back to the synthesized tones.
 */
public final class SoundManager {

    private static final int SAMPLE_RATE = 22050;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Random rng = new Random();
    private volatile boolean enabled = true;

    private final SoundPool pool;
    private final Map<Integer, Integer> soundIds = new HashMap<>();
    private final HashSet<Integer> readyIds = new HashSet<>();
    private int captureStreamId = 0;

    public SoundManager(Context context) {
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        pool = new SoundPool.Builder().setMaxStreams(6).setAudioAttributes(attrs).build();
        pool.setOnLoadCompleteListener((sp, sampleId, status) -> {
            if (status == 0) readyIds.add(sampleId);
        });
        Context app = context.getApplicationContext();
        soundIds.put(R.raw.dice_rolling, pool.load(app, R.raw.dice_rolling, 1));
        soundIds.put(R.raw.pawns_movemnet, pool.load(app, R.raw.pawns_movemnet, 1));
        soundIds.put(R.raw.capture, pool.load(app, R.raw.capture, 1));
        soundIds.put(R.raw.ui_click, pool.load(app, R.raw.ui_click, 1));
    }

    /** Plays a bundled clip. Returns true if handled (played or muted), false to use the fallback tone. */
    private boolean playRaw(int resId) {
        if (!enabled) return true;
        Integer id = soundIds.get(resId);
        if (id == null || !readyIds.contains(id)) return false;
        pool.play(id, 1f, 1f, 1, 0, 1f);
        return true;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void release() {
        executor.shutdownNow();
        pool.release();
    }

    private void playSamplesAsync(short[] samples) {
        if (!enabled || samples.length == 0) return;
        executor.execute(() -> {
            AudioTrack track = null;
            try {
                int byteLen = samples.length * 2;
                int minBuf = AudioTrack.getMinBufferSize(
                        SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                int bufferSize = Math.max(byteLen, minBuf);

                track = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(SAMPLE_RATE)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build())
                        .setBufferSizeInBytes(bufferSize)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build();

                track.write(samples, 0, samples.length);
                track.play();
                long sleepMs = (long) ((samples.length * 1000.0) / SAMPLE_RATE) + 40L;
                Thread.sleep(sleepMs);
            } catch (Throwable ignored) {
                // Gracefully ignore audio errors on headless/muted devices
            } finally {
                if (track != null) {
                    try {
                        track.stop();
                        track.release();
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
    }

    private static void mixTone(float[] buf, float startSec, float durSec, float fStart, float fEnd, float vol) {
        int start = Math.max(0, (int) (startSec * SAMPLE_RATE));
        int count = Math.max(1, (int) (durSec * SAMPLE_RATE));
        double phase = 0.0;
        for (int i = 0; i < count && (start + i) < buf.length; i++) {
            float t = i / (float) count;
            float env = Math.min(1f, i / (SAMPLE_RATE * 0.008f)) * (float) Math.exp(-t * 4.5);
            float freq = fStart + (fEnd - fStart) * t;
            phase += (2.0 * Math.PI * freq) / SAMPLE_RATE;
            buf[start + i] += (float) Math.sin(phase) * env * vol;
        }
    }

    private void mixNoiseClick(float[] buf, float startSec, float durSec, float vol) {
        int start = Math.max(0, (int) (startSec * SAMPLE_RATE));
        int count = Math.max(1, (int) (durSec * SAMPLE_RATE));
        float last = 0f;
        for (int i = 0; i < count && (start + i) < buf.length; i++) {
            float t = i / (float) count;
            float env = (float) Math.exp(-t * 6.5);
            float white = rng.nextFloat() * 2f - 1f;
            float band = white - last * 0.65f;
            last = white;
            buf[start + i] += band * env * vol;
        }
    }

    private static short[] toPcm16(float[] buf) {
        short[] out = new short[buf.length];
        for (int i = 0; i < buf.length; i++) {
            float v = Math.max(-0.98f, Math.min(0.98f, buf[i]));
            out[i] = (short) (v * Short.MAX_VALUE);
        }
        return out;
    }

    public void playClick() {
        if (playRaw(R.raw.ui_click)) return;
        float[] buf = new float[(int) (SAMPLE_RATE * 0.07f)];
        mixTone(buf, 0f, 0.06f, 540f, 380f, 0.22f);
        playSamplesAsync(toPcm16(buf));
    }

    public void playDiceRoll() {
        if (playRaw(R.raw.dice_rolling)) return;
        float[] buf = new float[(int) (SAMPLE_RATE * 0.42f)];
        float[] offsets = {0f, 0.055f, 0.115f, 0.18f, 0.26f, 0.34f};
        for (int i = 0; i < offsets.length; i++) {
            mixNoiseClick(buf, offsets[i], 0.04f, 0.26f - i * 0.025f);
            mixTone(buf, offsets[i], 0.045f, 220f + rng.nextInt(100), 135f, 0.12f);
        }
        playSamplesAsync(toPcm16(buf));
    }

    public void playDiceSettle(int value) {
        if (value == 6) {
            float[] buf = new float[(int) (SAMPLE_RATE * 0.34f)];
            mixTone(buf, 0f, 0.18f, 523.25f, 523.25f, 0.28f);
            mixTone(buf, 0.08f, 0.24f, 783.99f, 783.99f, 0.30f);
            playSamplesAsync(toPcm16(buf));
        } else {
            float[] buf = new float[(int) (SAMPLE_RATE * 0.06f)];
            mixNoiseClick(buf, 0f, 0.045f, 0.18f);
            playSamplesAsync(toPcm16(buf));
        }
    }

    public void playHop(int hopIndex) {
        if (playRaw(R.raw.pawns_movemnet)) return;
        float base = 330f + Math.min(hopIndex, 6) * 28f;
        float[] buf = new float[(int) (SAMPLE_RATE * 0.08f)];
        mixTone(buf, 0f, 0.065f, base, base * 1.16f, 0.22f);
        mixNoiseClick(buf, 0f, 0.02f, 0.08f);
        playSamplesAsync(toPcm16(buf));
    }

    public void playEnter() {
        float[] buf = new float[(int) (SAMPLE_RATE * 0.26f)];
        mixTone(buf, 0f, 0.14f, 392f, 587.33f, 0.25f);
        mixTone(buf, 0.07f, 0.17f, 587.33f, 783.99f, 0.24f);
        playSamplesAsync(toPcm16(buf));
    }

    public void playSafe() {
        float[] buf = new float[(int) (SAMPLE_RATE * 0.32f)];
        mixTone(buf, 0f, 0.18f, 659.25f, 659.25f, 0.22f);
        mixTone(buf, 0.07f, 0.24f, 987.77f, 987.77f, 0.20f);
        playSamplesAsync(toPcm16(buf));
    }

    /**
     * Starts capture.wav looping. It keeps looping until stopCaptureLoop() is called
     * (when the captured pawn reaches its base), even if the clip is longer than that.
     */
    public void startCaptureLoop() {
        if (!enabled) return;
        Integer id = soundIds.get(R.raw.capture);
        if (id == null || !readyIds.contains(id)) {
            playCapture();
            return;
        }
        stopCaptureLoop();
        captureStreamId = pool.play(id, 1f, 1f, 1, -1, 1f);
    }

    /** Stops the capture loop immediately, whether or not the clip has finished. */
    public void stopCaptureLoop() {
        if (captureStreamId != 0) {
            pool.stop(captureStreamId);
            captureStreamId = 0;
        }
    }

    public void playCapture() {
        if (playRaw(R.raw.capture)) return;
        float[] buf = new float[(int) (SAMPLE_RATE * 0.38f)];
        mixTone(buf, 0f, 0.22f, 520f, 150f, 0.30f);
        mixTone(buf, 0.02f, 0.16f, 180f, 90f, 0.26f);
        mixTone(buf, 0.17f, 0.19f, 660f, 880f, 0.26f);
        playSamplesAsync(toPcm16(buf));
    }

    public void playFinish() {
        float[] notes = {523.25f, 659.25f, 783.99f, 1046.5f};
        float[] buf = new float[(int) (SAMPLE_RATE * 0.55f)];
        for (int i = 0; i < notes.length; i++) {
            mixTone(buf, i * 0.07f, 0.26f, notes[i], notes[i], 0.25f);
        }
        playSamplesAsync(toPcm16(buf));
    }

    public void playTripleSix() {
        float[] buf = new float[(int) (SAMPLE_RATE * 0.38f)];
        mixTone(buf, 0f, 0.15f, 340f, 250f, 0.24f);
        mixTone(buf, 0.13f, 0.24f, 240f, 145f, 0.26f);
        playSamplesAsync(toPcm16(buf));
    }

    public void playSkip() {
        float[] buf = new float[(int) (SAMPLE_RATE * 0.14f)];
        mixTone(buf, 0f, 0.12f, 280f, 210f, 0.18f);
        playSamplesAsync(toPcm16(buf));
    }

    public void playVictory() {
        float[] freqs = {523.25f, 659.25f, 783.99f, 1046.5f, 783.99f, 1046.5f};
        float[] starts = {0f, 0.12f, 0.24f, 0.36f, 0.60f, 0.72f};
        float[] durs = {0.18f, 0.18f, 0.20f, 0.45f, 0.18f, 0.62f};
        float[] buf = new float[(int) (SAMPLE_RATE * 1.40f)];
        for (int i = 0; i < freqs.length; i++) {
            mixTone(buf, starts[i], durs[i], freqs[i], freqs[i], 0.25f);
            mixTone(buf, starts[i], durs[i], freqs[i] * 0.5f, freqs[i] * 0.5f, 0.12f);
        }
        playSamplesAsync(toPcm16(buf));
    }
}
