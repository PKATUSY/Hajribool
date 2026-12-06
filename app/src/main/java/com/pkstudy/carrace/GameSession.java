package com.pkstudy.carrace;

import java.util.Random;

/**
 * Complete arcade race simulation: player physics, AI opponents, lap timing,
 * positions, collisions, nitro and particles. All state is updated on the GL
 * thread by {@link GameRenderer}; the HUD only reads volatile snapshots.
 */
final class GameSession {

    static final int MODE_QUICK = 0;
    static final int MODE_TIME = 1;
    static final int MODE_FREE = 2;

    static final int STATE_COUNTDOWN = 0;
    static final int STATE_RACING = 1;
    static final int STATE_FINISHED = 2;

    static final int CAMERA_CHASE = 0;
    static final int CAMERA_HOOD = 1;
    static final int CAMERA_DRONE = 2;
    static final int CAMERA_COUNT = 3;

    static final int MAX_PARTICLES = 240;

    static final class Input {
        volatile float steer;
        volatile float tilt;
        volatile boolean gas;
        volatile boolean brake;
        volatile boolean nitro;

        void reset() {
            steer = 0f;
            tilt = 0f;
            gas = false;
            brake = false;
            nitro = false;
        }
    }

    static final class Racer {
        final VehicleSpec spec;
        final DriverSpec driver;
        final String name;
        final boolean player;

        float x;
        float z;
        float heading;
        float speed;
        float steerAngle;
        float wheelSpin;
        float odometer;
        int lap;
        float progress;
        float prevProgress;
        int progressIndex;
        float lapStartTime;
        float lastLapTime;
        float nitro = 100f;
        boolean boosting;
        boolean braking;
        boolean finished;
        float finishTime;
        int finishPosition;
        float bumpCooldown;
        boolean wallContact;

        // AI only
        float aiSkill;
        float lane;
        float targetLane;
        float laneTimer;

        Racer(VehicleSpec spec, DriverSpec driver, String name, boolean player) {
            this.spec = spec;
            this.driver = driver;
            this.name = name;
            this.player = player;
        }

        float totalProgress(float trackLength) {
            return lap * trackLength + progress;
        }
    }

    interface FinishListener {
        void onPlayerFinished(GameSession session);
    }

    final Track track;
    final int mode;
    final int totalLaps;
    final Racer player;
    final Racer[] racers;
    final Input input = new Input();

    volatile int state = STATE_COUNTDOWN;
    volatile boolean paused;
    volatile float countdown = 3.0f;
    volatile float goFlash;
    volatile float raceTime;
    volatile float bestLap;
    volatile float lastLap;
    volatile int position = 1;
    volatile int crashCounter;
    volatile int nitroCounter;
    volatile float cameraShake;
    volatile int cameraMode;
    volatile float playerFinishTime;
    volatile int playerFinishPosition;
    volatile boolean newRecord;

    private final float previousBestLap;
    private final Random random = new Random(0xC0FFEE);
    private final float[] tmp = new float[8];
    private final int[] indexTmp = new int[1];
    private final float[] latTmp = new float[1];
    private int finishOrder;
    private float lastLapRaceTime;
    private boolean boostWasOn;
    private FinishListener finishListener;

    // particles (structure of arrays)
    final float[] partX = new float[MAX_PARTICLES];
    final float[] partY = new float[MAX_PARTICLES];
    final float[] partZ = new float[MAX_PARTICLES];
    final float[] partVX = new float[MAX_PARTICLES];
    final float[] partVY = new float[MAX_PARTICLES];
    final float[] partVZ = new float[MAX_PARTICLES];
    final float[] partLife = new float[MAX_PARTICLES];
    final float[] partMaxLife = new float[MAX_PARTICLES];
    final float[] partSize = new float[MAX_PARTICLES];
    final float[] partGravity = new float[MAX_PARTICLES];
    final int[] partColor = new int[MAX_PARTICLES];
    int particleCount;

    GameSession(Track track, int mode, int playerVehicle, int playerDriver,
                float previousBestLap, int cameraMode) {
        this.track = track;
        this.mode = mode;
        this.totalLaps = mode == MODE_FREE ? 9999 : 3;
        this.previousBestLap = previousBestLap;
        this.cameraMode = cameraMode;

        VehicleSpec playerSpec = VehicleSpec.ALL[playerVehicle];
        DriverSpec driver = DriverSpec.ALL[playerDriver];
        player = new Racer(playerSpec, driver, driver.name, true);

        int aiCount = mode == MODE_QUICK ? 3 : 0;
        racers = new Racer[1 + aiCount];
        racers[0] = player;
        VehicleSpec[] aiSpecs = VehicleSpec.aiVehicles(playerVehicle);
        String[] aiNames = {"VEGA", "RONIN", "NOVA"};

        float l = track.length;
        float[] gridS = {l - 10f, l - 18f, l - 26f, l - 34f};
        float[] gridLat = {3.1f, -3.1f, 1.5f, -1.5f};

        for (int i = 0; i < aiCount; i++) {
            Racer ai = new Racer(aiSpecs[i], DriverSpec.ALL[i % 3], aiNames[i], false);
            ai.aiSkill = 0.837f - i * 0.014f;
            racers[1 + i] = ai;
            placeOnTrack(ai, gridS[i], gridLat[i]);
            ai.lane = gridLat[i];
            ai.targetLane = gridLat[i];
            ai.laneTimer = 2.5f + i;
        }

        if (aiCount > 0) {
            placeOnTrack(player, gridS[3], gridLat[3]);
            player.lane = gridLat[3];
        } else {
            placeOnTrack(player, l - 8f, 0f);
        }
        player.lane = 0f;
        player.targetLane = 0f;
    }

    void setFinishListener(FinishListener listener) {
        this.finishListener = listener;
    }

    private void placeOnTrack(Racer r, float s, float lateral) {
        track.sampleAt(s, tmp);
        r.x = tmp[0] + tmp[4] * lateral;
        r.z = tmp[1] + tmp[5] * lateral;
        r.heading = (float) Math.atan2(tmp[2], -tmp[3]);
        r.progress = track.wrap(s);
        r.prevProgress = r.progress;
        r.progressIndex = track.nearestIndex(r.x, r.z, -1);
    }

    Track getTrack() {
        return track;
    }

    Racer[] getRacers() {
        return racers;
    }

    int getRacerCount() {
        return racers.length;
    }

    float getSpeedKmh() {
        return Math.abs(player.speed) * 3.6f;
    }

    float getNitro() {
        return player.nitro;
    }

    boolean isBoosting() {
        return player.boosting;
    }

    int getLap() {
        if (mode == MODE_FREE) {
            return 0;
        }
        if (player.finished) {
            return totalLaps;
        }
        return Math.max(1, Math.min(player.lap, totalLaps));
    }

    int getTotalLaps() {
        return totalLaps;
    }

    int getPosition() {
        return position;
    }

    float getRaceTime() {
        return raceTime;
    }

    float getBestLap() {
        return bestLap;
    }

    float getLastLap() {
        return lastLap;
    }

    float getCountdown() {
        return countdown;
    }

    float getGoFlash() {
        return goFlash;
    }

    int getCameraMode() {
        return cameraMode;
    }

    void setCameraMode(int mode) {
        cameraMode = (mode % CAMERA_COUNT + CAMERA_COUNT) % CAMERA_COUNT;
    }

    int getCrashCounter() {
        return crashCounter;
    }

    int getNitroCounter() {
        return nitroCounter;
    }

    float getCameraShake() {
        return cameraShake;
    }

    float getPlayerFinishTime() {
        return playerFinishTime;
    }

    int getPlayerFinishPosition() {
        return playerFinishPosition;
    }

    boolean isNewRecord() {
        return newRecord;
    }

    int getGear() {
        if (player.speed < -0.6f) {
            return -1;
        }
        if (Math.abs(player.speed) < 0.6f) {
            return 0;
        }
        return Math.min(6, 1 + (int) (Math.abs(player.speed) / 10f));
    }

    boolean isPaused() {
        return paused;
    }

    void setPaused(boolean value) {
        if (state == STATE_FINISHED) {
            paused = false;
            return;
        }
        paused = value;
        if (value) {
            input.reset();
        }
    }

    void setTilt(float value) {
        input.tilt = Math.max(-1f, Math.min(1f, value));
    }

    /** Put the player back on the centreline without resetting the race. */
    void resetPlayer() {
        if (player.finished) {
            return;
        }
        track.sampleAt(player.progress, tmp);
        player.x = tmp[0];
        player.z = tmp[1];
        player.heading = (float) Math.atan2(tmp[2], -tmp[3]);
        player.speed = 0f;
        player.steerAngle = 0f;
        player.prevProgress = player.progress;
        player.progressIndex = track.nearestIndex(player.x, player.z, -1);
        player.bumpCooldown = 0.5f;
        player.wallContact = false;
        input.reset();
        cameraShake = 0.6f;
    }

    // ------------------------------------------------------------ update

    void update(float dt) {
        if (dt <= 0f || paused) {
            return;
        }
        dt = Math.min(dt, 0.05f);

        if (state == STATE_COUNTDOWN) {
            countdown -= dt;
            if (countdown <= 0f) {
                countdown = 0f;
                state = STATE_RACING;
                goFlash = 1.2f;
                raceTime = 0f;
                for (Racer r : racers) {
                    r.lapStartTime = 0f;
                }
            }
            updateParticles(dt * 0.3f);
            return;
        }

        if (state == STATE_FINISHED) {
            updateParticles(dt);
            cameraShake = Math.max(0f, cameraShake - dt * 2.5f);
            return;
        }

        if (goFlash > 0f) {
            goFlash = Math.max(0f, goFlash - dt);
        }
        raceTime += dt;

        float remaining = dt;
        while (remaining > 0.0001f) {
            float step = Math.min(remaining, 0.02f);
            stepPlayer(step);
            remaining -= step;
        }

        for (Racer r : racers) {
            if (r != player) {
                updateAI(r, dt);
            }
        }
        collidePlayerWithAI();
        updateRanking();
        updateParticles(dt);
        cameraShake = Math.max(0f, cameraShake - dt * 2.4f);

        if (player.boosting && !boostWasOn) {
            nitroCounter++;
        }
        boostWasOn = player.boosting;
    }

    private void stepPlayer(float dt) {
        Racer p = player;
        float steerInput = clamp(input.steer + input.tilt, -1f, 1f);
        p.braking = input.brake;

        boolean wantBoost = input.nitro && p.nitro > 0.5f;
        p.boosting = wantBoost;
        if (wantBoost) {
            p.nitro = Math.max(0f, p.nitro - 30f * dt);
        } else {
            p.nitro = Math.min(100f, p.nitro + 8f * dt);
        }

        float maxSpeed = p.spec.maxSpeed * (p.boosting ? 1.22f : 1f);
        float accel = p.spec.accel * (p.boosting ? 1.6f : 1f);

        if (input.gas) {
            float headroom = 1f - Math.min(0.94f, Math.max(0f, p.speed) / maxSpeed);
            p.speed += accel * headroom * dt;
        } else {
            p.speed -= 2.2f * dt;
        }
        if (input.brake) {
            if (p.speed > 0.3f) {
                p.speed = Math.max(0f, p.speed - p.spec.brake * dt);
            } else {
                p.speed = Math.max(-8f, p.speed - 6f * dt);
            }
        }
        if (p.speed > maxSpeed) {
            p.speed -= (p.speed - maxSpeed) * 2.2f * dt;
        }

        float speedFactor = Math.min(1f, Math.abs(p.speed) / p.spec.maxSpeed);
        // Gentler steering: less lock at speed and a slower turn-in, so the
        // car sweeps left/right instead of darting across the road.
        float maxSteer = (0.46f + (0.085f - 0.46f) * speedFactor) * p.spec.grip;
        p.steerAngle += (steerInput * maxSteer - p.steerAngle)
                * Math.min(1f, dt * 6.5f);
        float yawRate = (p.speed / p.spec.wheelBase) * (float) Math.tan(p.steerAngle);
        float maxYaw = 1.25f;
        yawRate = clamp(yawRate, -maxYaw, maxYaw);
        p.heading += yawRate * dt;

        p.x += (float) Math.sin(p.heading) * p.speed * dt;
        p.z += -(float) Math.cos(p.heading) * p.speed * dt;
        p.odometer += Math.abs(p.speed) * dt;
        p.wheelSpin += p.speed * dt / 0.42f;

        p.prevProgress = p.progress;
        p.progress = track.progressAt(p.x, p.z, p.progressIndex, indexTmp, latTmp);
        p.progressIndex = indexTmp[0];
        float lateral = latTmp[0];

        p.bumpCooldown = Math.max(0f, p.bumpCooldown - dt);

        if (Math.abs(lateral) > Track.DRIVE_LIMIT) {
            float side = lateral > 0 ? 1f : -1f;
            float clamped = side * Track.DRIVE_LIMIT;
            track.sampleAt(p.progress, tmp);
            p.x = tmp[0] + tmp[4] * clamped;
            p.z = tmp[1] + tmp[5] * clamped;

            // Instead of stopping dead against the rail, cancel the sideways
            // push and let the car scrape forward along the barrier. The nose
            // eases parallel to the rail so it keeps making progress.
            float fwdX = (float) Math.sin(p.heading);
            float fwdZ = -(float) Math.cos(p.heading);
            float intoWall = (fwdX * tmp[4] + fwdZ * tmp[5]) * side;
            if (p.speed > 2f && intoWall > 0.03f) {
                float railX = tmp[2];
                float railZ = tmp[3];
                if (fwdX * railX + fwdZ * railZ < 0f) {
                    railX = -railX;
                    railZ = -railZ;
                }
                float targetHeading = (float) Math.atan2(railX, -railZ);
                float diff = targetHeading - p.heading;
                while (diff > Math.PI) {
                    diff -= Math.PI * 2f;
                }
                while (diff < -Math.PI) {
                    diff += Math.PI * 2f;
                }
                p.heading += diff * Math.min(1f, dt * 3.2f);
            }

            if (!p.wallContact) {
                // One solid hit costs speed and shakes the camera; staying in
                // contact only adds light scraping friction so the car never
                // freezes against the railing.
                p.wallContact = true;
                p.speed *= 0.86f;
                p.bumpCooldown = 0.35f;
                crashCounter++;
                cameraShake = 1f;
                spawnBarrierSparks(p.x, p.z, -side);
            } else {
                p.speed *= 1f - 0.30f * dt;
            }
        } else {
            // Keep the contact flag until the car is clearly away from the
            // rail, otherwise tiny curve wobbles would count as fresh hits.
            if (Math.abs(lateral) < Track.DRIVE_LIMIT - 0.6f) {
                p.wallContact = false;
            }
            if (Math.abs(lateral) > 7.15f && Math.abs(p.speed) > 7f) {
                p.speed *= 1f - 0.9f * dt;
                if (random.nextFloat() < dt * 22f) {
                    spawnDust(p, 0xBCA98C);
                }
            }
        }

        // exhaust / flame particles
        if (p.boosting && random.nextFloat() < dt * 55f) {
            float backX = p.x - (float) Math.sin(p.heading) * (p.spec.halfLength + 0.25f);
            float backZ = p.z + (float) Math.cos(p.heading) * (p.spec.halfLength + 0.25f);
            spawn(
                    backX + (random.nextFloat() - 0.5f) * 0.5f,
                    0.5f + random.nextFloat() * 0.15f,
                    backZ + (random.nextFloat() - 0.5f) * 0.5f,
                    (random.nextFloat() - 0.5f) * 1.5f,
                    1.2f + random.nextFloat(),
                    (random.nextFloat() - 0.5f) * 1.5f,
                    0.35f + random.nextFloat() * 0.2f,
                    0.16f + random.nextFloat() * 0.12f,
                    random.nextBoolean() ? 0x40C4FF : 0xFF6D00,
                    0f);
        }

        // tyre smoke while cornering hard
        if (Math.abs(p.steerAngle) > 0.22f && Math.abs(p.speed) > 16f
                && random.nextFloat() < dt * 26f) {
            float side = random.nextBoolean() ? 1f : -1f;
            float rx = p.x + (float) Math.cos(p.heading) * side * p.spec.halfWidth
                    - (float) Math.sin(p.heading) * p.spec.halfLength * 0.7f;
            float rz = p.z + (float) Math.sin(p.heading) * side * p.spec.halfWidth
                    + (float) Math.cos(p.heading) * p.spec.halfLength * 0.7f;
            spawn(rx, 0.2f, rz,
                    (random.nextFloat() - 0.5f) * 1.4f, 1.4f + random.nextFloat(),
                    (random.nextFloat() - 0.5f) * 1.4f,
                    0.55f + random.nextFloat() * 0.4f,
                    0.3f + random.nextFloat() * 0.25f, 0x9E9E9E, 0f);
        }

        checkPlayerLap();
    }

    private void checkPlayerLap() {
        Racer p = player;
        float l = track.length;
        boolean forward = p.prevProgress > l * 0.72f && p.progress < l * 0.28f;
        if (!forward || p.speed <= 0f) {
            return;
        }
        if (p.lap > 0 && raceTime - lastLapRaceTime < 12f) {
            return;
        }
        p.lap++;
        lastLapRaceTime = raceTime;
        if (p.lap > 1) {
            float lapTime = raceTime - p.lapStartTime;
            p.lastLapTime = lapTime;
            lastLap = lapTime;
            if (lapTime > 8f && (bestLap <= 0f || lapTime < bestLap)) {
                bestLap = lapTime;
            }
        }
        p.lapStartTime = raceTime;
        if (p.lap > totalLaps) {
            finishRacer(p);
        }
    }

    private void updateAI(Racer ai, float dt) {
        if (ai.finished) {
            ai.speed = Math.max(10f, ai.speed - 4f * dt);
            advanceAI(ai, dt);
            return;
        }

        float s = ai.progress;
        float corner = 1000f;
        for (int k = 0; k < 4; k++) {
            track.sampleAt(s + 8f + k * 11f, tmp);
            float kk = Math.abs(tmp[6]);
            if (kk > 0.0005f) {
                corner = Math.min(corner, (float) Math.sqrt(17.5f / kk) * 0.995f);
            }
        }
        float target = ai.spec.maxSpeed * ai.aiSkill;
        target = Math.min(target, corner);

        float playerTotal = player.totalProgress(track.length);
        float aiTotal = ai.totalProgress(track.length);
        float gap = playerTotal - aiTotal;
        if (gap > 70f) {
            // player is ahead: rivals push a little harder
            target *= 1.05f;
        } else if (gap < -120f) {
            // rivals are far ahead: ease off so the pack stays together
            target *= 0.94f;
        }
        target = Math.min(target, ai.spec.maxSpeed * 0.99f);

        if (ai.speed < target) {
            ai.speed = Math.min(target, ai.speed + ai.spec.accel * 0.82f * dt);
        } else {
            ai.speed = Math.max(target, ai.speed - 20f * dt);
        }

        // occasional lane changes and basic avoidance of the player
        ai.laneTimer -= dt;
        if (ai.laneTimer <= 0f) {
            ai.targetLane = (random.nextFloat() * 2f - 1f) * 3.8f;
            ai.laneTimer = 3f + random.nextFloat() * 4f;
        }
        float dx = player.x - ai.x;
        float dz = player.z - ai.z;
        if (dx * dx + dz * dz < 180f && !player.finished) {
            float playerLat = track.lateralAt(player.x, player.z, ai.progress);
            if (Math.abs(playerLat - ai.lane) < 2.4f) {
                ai.targetLane = playerLat > 0f ? -3.4f : 3.4f;
            }
        }
        ai.targetLane = clamp(ai.targetLane, -4.2f, 4.2f);
        ai.lane += (ai.targetLane - ai.lane) * Math.min(1f, dt * 1.5f);

        advanceAI(ai, dt);
    }

    private void advanceAI(Racer ai, float dt) {
        float old = ai.progress;
        float next = old + ai.speed * dt;
        if (next >= track.length) {
            next -= track.length;
            if (!ai.finished) {
                ai.lap++;
                if (ai.lap > totalLaps) {
                    finishRacer(ai);
                }
            }
        }
        ai.progress = next;
        ai.prevProgress = old;
        ai.odometer += ai.speed * dt;
        ai.wheelSpin += ai.speed * dt / 0.42f;

        float oldHeading = ai.heading;
        track.sampleAt(next, tmp);
        ai.x = tmp[0] + tmp[4] * ai.lane;
        ai.z = tmp[1] + tmp[5] * ai.lane;
        ai.heading = (float) Math.atan2(tmp[2], -tmp[3]);
        float laneDelta = ai.targetLane - ai.lane;
        ai.heading += laneDelta * 0.035f * Math.min(1f, ai.speed / 20f);

        float turn = ai.heading - oldHeading;
        while (turn > Math.PI) {
            turn -= Math.PI * 2f;
        }
        while (turn < -Math.PI) {
            turn += Math.PI * 2f;
        }
        float yawRate = turn / Math.max(0.001f, dt);
        float steer = (float) Math.atan(ai.spec.wheelBase * yawRate
                / Math.max(4f, Math.abs(ai.speed)));
        ai.steerAngle = clamp(steer, -0.5f, 0.5f);
    }

    private void finishRacer(Racer r) {
        if (r.finished) {
            return;
        }
        r.finished = true;
        r.finishTime = raceTime;
        r.finishPosition = ++finishOrder;
        if (r.player) {
            state = STATE_FINISHED;
            playerFinishTime = raceTime;
            playerFinishPosition = r.finishPosition;
            position = r.finishPosition;
            newRecord = bestLap > 0f
                    && (previousBestLap <= 0f || bestLap < previousBestLap);
            input.reset();
            if (finishListener != null) {
                finishListener.onPlayerFinished(this);
            }
        }
    }

    private void collidePlayerWithAI() {
        if (mode != MODE_QUICK) {
            return;
        }
        for (Racer ai : racers) {
            if (ai == player || ai.finished) {
                continue;
            }
            float dx = player.x - ai.x;
            float dz = player.z - ai.z;
            float distSq = dx * dx + dz * dz;
            float radius = player.spec.halfWidth + ai.spec.halfWidth + 0.15f;
            if (distSq > radius * radius || distSq < 1e-6f) {
                continue;
            }
            float dist = (float) Math.sqrt(distSq);
            float nx = dx / dist;
            float nz = dz / dist;
            float overlap = radius - dist;
            player.x += nx * overlap * 0.65f;
            player.z += nz * overlap * 0.65f;
            player.speed *= 0.86f;
            ai.speed *= 0.9f;
            ai.lane = clamp(ai.lane - nx * 0.7f, -4.2f, 4.2f);
            ai.targetLane = ai.lane;

            if (player.bumpCooldown <= 0f) {
                player.bumpCooldown = 0.4f;
                cameraShake = 0.8f;
                crashCounter++;
                for (int i = 0; i < 8; i++) {
                    spawn((player.x + ai.x) * 0.5f, 0.6f, (player.z + ai.z) * 0.5f,
                            (random.nextFloat() - 0.5f) * 4f,
                            1f + random.nextFloat() * 3f,
                            (random.nextFloat() - 0.5f) * 4f,
                            0.4f + random.nextFloat() * 0.3f,
                            0.1f + random.nextFloat() * 0.08f,
                            random.nextBoolean() ? 0xFFC107 : 0xFF7043,
                            -9.8f);
                }
            }
        }
    }

    private void spawnBarrierSparks(float x, float z, float inwardSign) {
        for (int i = 0; i < 12; i++) {
            spawn(x, 0.5f + random.nextFloat() * 0.4f, z,
                    inwardSign * (1.5f + random.nextFloat() * 4f),
                    1f + random.nextFloat() * 4f,
                    (random.nextFloat() - 0.5f) * 5f,
                    0.35f + random.nextFloat() * 0.35f,
                    0.08f + random.nextFloat() * 0.1f,
                    random.nextBoolean() ? 0xFFD54F : 0xFF7043,
                    -9.8f);
        }
    }

    private void spawnDust(Racer r, int color) {
        spawn(r.x + (random.nextFloat() - 0.5f) * 1.6f,
                0.15f,
                r.z + (random.nextFloat() - 0.5f) * 2.2f,
                (random.nextFloat() - 0.5f) * 1.5f,
                0.9f + random.nextFloat() * 1.2f,
                (random.nextFloat() - 0.5f) * 1.5f,
                0.5f + random.nextFloat() * 0.4f,
                0.25f + random.nextFloat() * 0.2f,
                color, 0f);
    }

    private void updateRanking() {
        if (mode != MODE_QUICK) {
            position = 1;
            return;
        }
        if (player.finished) {
            position = player.finishPosition;
            return;
        }
        float l = track.length;
        float mine = player.totalProgress(l);
        int ahead = 0;
        for (Racer r : racers) {
            if (r == player) {
                continue;
            }
            if (r.finished) {
                ahead++;
            } else if (r.totalProgress(l) > mine + 0.01f) {
                ahead++;
            }
        }
        position = ahead + 1;
    }

    // ------------------------------------------------------------ particles

    private void spawn(float x, float y, float z,
                       float vx, float vy, float vz,
                       float life, float size, int color, float gravity) {
        int i;
        if (particleCount < MAX_PARTICLES) {
            i = particleCount++;
        } else {
            i = random.nextInt(MAX_PARTICLES);
        }
        partX[i] = x;
        partY[i] = y;
        partZ[i] = z;
        partVX[i] = vx;
        partVY[i] = vy;
        partVZ[i] = vz;
        partLife[i] = life;
        partMaxLife[i] = life;
        partSize[i] = size;
        partColor[i] = color;
        partGravity[i] = gravity;
    }

    private void updateParticles(float dt) {
        for (int i = 0; i < particleCount; i++) {
            partLife[i] -= dt;
            if (partLife[i] <= 0f) {
                int last = --particleCount;
                if (i != last) {
                    partX[i] = partX[last];
                    partY[i] = partY[last];
                    partZ[i] = partZ[last];
                    partVX[i] = partVX[last];
                    partVY[i] = partVY[last];
                    partVZ[i] = partVZ[last];
                    partLife[i] = partLife[last];
                    partMaxLife[i] = partMaxLife[last];
                    partSize[i] = partSize[last];
                    partGravity[i] = partGravity[last];
                    partColor[i] = partColor[last];
                }
                i--;
                continue;
            }
            partX[i] += partVX[i] * dt;
            partY[i] += partVY[i] * dt;
            partZ[i] += partVZ[i] * dt;
            partVY[i] += partGravity[i] * dt;
            partVX[i] *= 1f - 0.8f * dt;
            partVZ[i] *= 1f - 0.8f * dt;
            if (partY[i] < 0.05f) {
                partY[i] = 0.05f;
                partVY[i] = Math.abs(partVY[i]) * 0.2f;
            }
        }
    }

    private static float clamp(float v, float min, float max) {
        return v < min ? min : (v > max ? max : v);
    }
}
