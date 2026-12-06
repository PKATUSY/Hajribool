package com.pkstudy.carrace;

/**
 * Phase 1 world state. The car drives itself at a comfortable demo speed so the
 * full-screen 3D scene can be inspected. Steering, brakes and physics arrive in
 * the next phases; the HUD already reads all its values from here.
 */
final class GameWorld {

    private static final float DEMO_SPEED_KMH = 150f;

    private volatile float speedKmh;
    private volatile float distanceMeters;
    private volatile float elapsedSeconds;
    private volatile boolean paused;

    GameWorld() {
        reset();
    }

    void update(float dt) {
        if (dt <= 0f) {
            return;
        }
        if (dt > 0.05f) {
            dt = 0.05f;
        }
        if (paused) {
            return;
        }

        // Smoothly build up to the demo cruising speed.
        speedKmh += (DEMO_SPEED_KMH - speedKmh) * Math.min(1f, dt * 0.65f);
        if (speedKmh < 1f) {
            speedKmh = 1f;
        }

        distanceMeters += (speedKmh / 3.6f) * dt;
        elapsedSeconds += dt;
    }

    void reset() {
        speedKmh = 0f;
        distanceMeters = 0f;
        elapsedSeconds = 0f;
        paused = false;
    }

    float getSpeedKmh() {
        return speedKmh;
    }

    float getDistanceMeters() {
        return distanceMeters;
    }

    float getElapsedSeconds() {
        return elapsedSeconds;
    }

    boolean isPaused() {
        return paused;
    }

    void setPaused(boolean value) {
        paused = value;
    }

    float getDemoSpeedKmh() {
        return DEMO_SPEED_KMH;
    }
}
