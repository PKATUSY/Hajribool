package com.pkstudy.bikerace;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;

/**
 * Real-time procedural motorcycle engine synthesizer and SFX mixer using AudioTrack.
 * Generates dynamic RPM-responsive exhaust notes, gear-shift pops, coin chimes, horn, and crash sounds.
 */
public class SoundEngine implements Runnable {

    private static final int SAMPLE_RATE = 22050;
    private static final int CHUNK_SAMPLES = 512;

    private volatile boolean running = false;
    private volatile boolean paused = false;
    private volatile boolean muted = false;

    private volatile float targetRpm = 1400f;
    private volatile float targetThrottle = 0f;
    private volatile boolean nitroActive = false;
    private volatile boolean engineActive = true;

    // One-shot SFX triggers
    private volatile int coinTimer = 0;
    private volatile int crashTimer = 0;
    private volatile int nearMissTimer = 0;
    private volatile int hornTimer = 0;

    private Thread audioThread;
    private AudioTrack audioTrack;

    // Internal synthesis state
    private double enginePhase = 0.0;
    private double nitroPhase = 0.0;
    private double coinPhase = 0.0;
    private double hornPhase1 = 0.0;
    private double hornPhase2 = 0.0;
    private float smoothRpm = 1400f;
    private float smoothThrottle = 0f;
    private int rngState = 1337;

    public void start() {
        if (running) return;
        try {
            int minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
            );
            int bufSize = Math.max(minBuf, CHUNK_SAMPLES * 4);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                audioTrack = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(SAMPLE_RATE)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build())
                        .setBufferSizeInBytes(bufSize)
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build();
            } else {
                audioTrack = new AudioTrack(
                        AudioManager.STREAM_MUSIC,
                        SAMPLE_RATE,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufSize,
                        AudioTrack.MODE_STREAM
                );
            }

            if (audioTrack.getState() != AudioTrack.STATE_INITIALIZED) {
                audioTrack.release();
                audioTrack = null;
                return;
            }

            audioTrack.play();
            running = true;
            audioThread = new Thread(this, "MotoSoundEngine");
            audioThread.setPriority(Thread.MAX_PRIORITY);
            audioThread.start();
        } catch (Throwable t) {
            running = false;
            audioTrack = null;
        }
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
    }

    public void setMuted(boolean muted) {
        this.muted = muted;
    }

    public boolean isMuted() {
        return muted;
    }

    public void setEngineState(float rpm, float throttle, boolean nitro, boolean active) {
        this.targetRpm = Math.max(1100f, Math.min(14000f, rpm));
        this.targetThrottle = Math.max(0f, Math.min(1f, throttle));
        this.nitroActive = nitro;
        this.engineActive = active;
    }

    public void playCoin() {
        coinTimer = (int) (SAMPLE_RATE * 0.22f);
        coinPhase = 0.0;
    }

    public void playCrash() {
        crashTimer = (int) (SAMPLE_RATE * 0.45f);
    }

    public void playNearMiss() {
        nearMissTimer = (int) (SAMPLE_RATE * 0.20f);
    }

    public void playHorn() {
        hornTimer = (int) (SAMPLE_RATE * 0.28f);
    }

    private float nextNoise() {
        rngState = rngState * 1664525 + 1013904223;
        return ((rngState >> 16) & 0x7FFF) / 16384.0f - 1.0f;
    }

    @Override
    public void run() {
        short[] buffer = new short[CHUNK_SAMPLES];
        final double twoPi = Math.PI * 2.0;

        while (running) {
            if (paused || muted || audioTrack == null) {
                try {
                    Thread.sleep(25);
                } catch (InterruptedException ignored) {
                    break;
                }
                continue;
            }

            for (int i = 0; i < CHUNK_SAMPLES; i++) {
                smoothRpm += (targetRpm - smoothRpm) * 0.0025f;
                smoothThrottle += (targetThrottle - smoothThrottle) * 0.005f;

                double sample = 0.0;

                if (engineActive) {
                    // Sportbike exhaust fundamental frequency
                    double freq = (smoothRpm / 60.0) * 1.45;
                    double phaseInc = twoPi * freq / SAMPLE_RATE;
                    enginePhase += phaseInc;
                    if (enginePhase > twoPi * 4.0) {
                        enginePhase -= twoPi * 4.0;
                    }

                    double subThump = Math.sin(enginePhase * 0.5) * 0.45;
                    double cylinder = Math.tanh(2.2 * Math.sin(enginePhase)) * 0.38;
                    double harm2 = Math.sin(enginePhase * 2.0) * 0.20;
                    double harm3 = Math.sin(enginePhase * 3.0) * (0.08 + 0.10 * (smoothRpm / 13000.0));
                    double rumble = nextNoise() * (0.07 + 0.08 * smoothThrottle);

                    double engineGain = 0.22 + 0.24 * smoothThrottle + 0.12 * (smoothRpm / 13000.0);
                    sample += (subThump + cylinder + harm2 + harm3 + rumble) * engineGain;

                    if (nitroActive) {
                        double nitroFreq = 380.0 + (smoothRpm / 13000.0) * 420.0;
                        nitroPhase += twoPi * nitroFreq / SAMPLE_RATE;
                        if (nitroPhase > twoPi) nitroPhase -= twoPi;
                        sample += Math.sin(nitroPhase) * 0.14 + nextNoise() * 0.12;
                    }
                }

                // Coin chime (two-step bright bell)
                if (coinTimer > 0) {
                    double progress = 1.0 - (coinTimer / (SAMPLE_RATE * 0.22));
                    double cFreq = (progress < 0.35) ? 987.77 : 1318.51;
                    coinPhase += twoPi * cFreq / SAMPLE_RATE;
                    if (coinPhase > twoPi) coinPhase -= twoPi;
                    double env = Math.sin(Math.PI * Math.min(1.0, coinTimer / (SAMPLE_RATE * 0.22)));
                    sample += (Math.sin(coinPhase) + 0.35 * Math.sin(coinPhase * 2.0)) * 0.35 * env;
                    coinTimer--;
                }

                // Near miss whoosh
                if (nearMissTimer > 0) {
                    double env = nearMissTimer / (SAMPLE_RATE * 0.20);
                    sample += nextNoise() * 0.22 * env;
                    nearMissTimer--;
                }

                // Motorcycle dual-tone horn
                if (hornTimer > 0) {
                    hornPhase1 += twoPi * 415.0 / SAMPLE_RATE;
                    hornPhase2 += twoPi * 523.0 / SAMPLE_RATE;
                    if (hornPhase1 > twoPi) hornPhase1 -= twoPi;
                    if (hornPhase2 > twoPi) hornPhase2 -= twoPi;
                    double env = Math.min(1.0, hornTimer / 400.0);
                    sample += (Math.tanh(1.6 * Math.sin(hornPhase1)) + Math.tanh(1.6 * Math.sin(hornPhase2))) * 0.20 * env;
                    hornTimer--;
                }

                // Crash thud + metallic scrape
                if (crashTimer > 0) {
                    double env = crashTimer / (SAMPLE_RATE * 0.45);
                    double thud = Math.sin(crashTimer * 0.04) * 0.45 * env * env;
                    sample += thud + nextNoise() * 0.48 * env;
                    crashTimer--;
                }

                // Soft limiter to prevent clipping
                sample = Math.tanh(sample);
                buffer[i] = (short) (sample * 28000.0);
            }

            try {
                audioTrack.write(buffer, 0, CHUNK_SAMPLES);
            } catch (Throwable t) {
                break;
            }
        }
    }

    public void release() {
        running = false;
        if (audioThread != null) {
            try {
                audioThread.join(250);
            } catch (InterruptedException ignored) {
            }
            audioThread = null;
        }
        if (audioTrack != null) {
            try {
                audioTrack.stop();
                audioTrack.release();
            } catch (Throwable ignored) {
            }
            audioTrack = null;
        }
    }
}
