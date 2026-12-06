package com.pkstudy.carrace;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;

/** Synthesised engine, horn, nitro and UI sounds played through SoundPool. */
final class SoundManager {

    private final SoundPool pool;
    private final int engineSample;
    private final int hornSample;
    private final int nitroSample;
    private final int crashSample;
    private final int clickSample;
    private final int beepSample;
    private final int goSample;
    private final int finishSample;

    private boolean enabled = true;
    private boolean appPaused;
    private boolean engineWanted;
    private boolean engineLoaded;
    private boolean released;
    private int engineStream;
    private float lastRate = -1f;
    private float lastVolume = -1f;

    SoundManager(Context context) {
        AudioAttributes attributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        pool = new SoundPool.Builder()
                .setMaxStreams(10)
                .setAudioAttributes(attributes)
                .build();

        engineSample = pool.load(context, R.raw.engine_loop, 1);
        hornSample = pool.load(context, R.raw.horn, 1);
        nitroSample = pool.load(context, R.raw.nitro, 1);
        crashSample = pool.load(context, R.raw.crash, 1);
        clickSample = pool.load(context, R.raw.click, 1);
        beepSample = pool.load(context, R.raw.beep, 1);
        goSample = pool.load(context, R.raw.go, 1);
        finishSample = pool.load(context, R.raw.finish, 1);

        pool.setOnLoadCompleteListener(new SoundPool.OnLoadCompleteListener() {
            @Override
            public void onLoadComplete(SoundPool soundPool, int sampleId, int status) {
                if (status == 0 && sampleId == engineSample) {
                    engineLoaded = true;
                    if (engineWanted && enabled && !appPaused) {
                        startEngineStream();
                    }
                }
            }
        });
    }

    void setEnabled(boolean value) {
        enabled = value;
        if (released) {
            return;
        }
        if (!enabled) {
            pool.autoPause();
        } else if (!appPaused) {
            pool.autoResume();
            if (engineWanted) {
                startEngineStream();
            }
        }
    }

    boolean isEnabled() {
        return enabled;
    }

    void startEngine() {
        engineWanted = true;
        if (!released && enabled && !appPaused && engineLoaded) {
            startEngineStream();
        }
    }

    void stopEngine() {
        engineWanted = false;
        stopEngineStream();
    }

    void pauseEngine() {
        if (!released) {
            stopEngineStream();
        }
    }

    void resumeEngine() {
        if (!released && engineWanted && enabled && !appPaused) {
            startEngineStream();
        }
    }

    private void startEngineStream() {
        if (released || engineStream != 0 || !engineLoaded) {
            return;
        }
        lastRate = 0.62f;
        lastVolume = 0.32f;
        engineStream = pool.play(engineSample, lastVolume, lastVolume, 2, -1, lastRate);
    }

    private void stopEngineStream() {
        if (engineStream != 0) {
            pool.stop(engineStream);
            engineStream = 0;
        }
    }

    void updateEngine(float speedKmh, boolean gas, boolean boosting) {
        if (!enabled || appPaused || engineStream == 0) {
            return;
        }
        float speedFactor = Math.min(1.35f, Math.max(0f, speedKmh) / 195f);
        float rate = 0.62f + speedFactor * 1.12f + (gas ? 0.04f : 0f) + (boosting ? 0.11f : 0f);
        rate = Math.max(0.5f, Math.min(2.0f, rate));
        float volume = 0.26f + speedFactor * 0.31f + (gas ? 0.05f : 0f)
                + (boosting ? 0.06f : 0f);
        volume = Math.max(0.2f, Math.min(0.72f, volume));
        if (Math.abs(rate - lastRate) > 0.018f) {
            pool.setRate(engineStream, rate);
            lastRate = rate;
        }
        if (Math.abs(volume - lastVolume) > 0.035f) {
            pool.setVolume(engineStream, volume, volume);
            lastVolume = volume;
        }
    }

    void playHorn() {
        play(hornSample, 0.62f, 1f);
    }

    void playNitro() {
        play(nitroSample, 0.55f, 1f);
    }

    void playCrash() {
        play(crashSample, 0.7f, 1f);
    }

    void playClick() {
        play(clickSample, 0.45f, 1f);
    }

    void playCountdown(boolean go) {
        play(go ? goSample : beepSample, go ? 0.7f : 0.55f, 1f);
    }

    void playFinish() {
        play(finishSample, 0.7f, 1f);
    }

    private void play(int sample, float volume, float rate) {
        if (released || !enabled || appPaused || dropped(sample)) {
            return;
        }
        pool.play(sample, volume, volume, 1, 0, rate);
    }

    private boolean dropped(int sample) {
        return sample == 0 || (sample == engineSample && !engineLoaded);
    }

    void pauseAll() {
        appPaused = true;
        if (!released) {
            pool.autoPause();
        }
    }

    void resumeAll() {
        appPaused = false;
        if (released) {
            return;
        }
        if (enabled) {
            pool.autoResume();
        }
        if (engineWanted && engineLoaded) {
            startEngineStream();
        }
    }

    void release() {
        if (released) {
            return;
        }
        released = true;
        stopEngineStream();
        pool.release();
    }
}
