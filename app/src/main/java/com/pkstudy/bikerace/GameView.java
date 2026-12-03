package com.pkstudy.bikerace;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Main 60 FPS SurfaceView game loop, physics, traffic/coin spawner, and multi-touch controller.
 */
public class GameView extends SurfaceView implements Runnable {

    private static final float[] LANES = new float[]{-0.75f, -0.25f, 0.25f, 0.75f};

    private final SurfaceHolder holder;
    private final BikeData bikeData;
    private final SoundEngine soundEngine;
    private final GameRenderer renderer;
    private final Random random = new Random();

    private volatile boolean running = false;
    private Thread gameThread;

    private GameModels.GameState state = GameModels.GameState.MENU;

    // Player & Bike Physics
    private float playerLaneX = 0.0f;
    private float leanAngle = 0.0f;
    private float speedKmh = 0.0f;
    private float rpm = 1400f;
    private int gear = 1;
    private float nitroCharge = 1.0f;
    private float roadOffset = 0.0f;
    private float wheelBounce = 0.0f;

    // Run Stats
    private int runCoins = 0;
    private int score = 0;
    private float distanceKm = 0f;
    private boolean isNewHigh = false;

    // Timers
    private float trafficSpawnTimer = 0.8f;
    private float coinSpawnTimer = 1.2f;
    private float exhaustTimer = 0f;

    // Entities
    private final List<GameModels.TrafficVehicle> traffic = new ArrayList<>();
    private final List<GameModels.CoinItem> coins = new ArrayList<>();
    private final List<GameModels.Particle> particles = new ArrayList<>();
    private final List<GameModels.FloatingText> floatingTexts = new ArrayList<>();

    // Multi-touch state
    private volatile boolean leftPressed = false;
    private volatile boolean rightPressed = false;
    private volatile boolean gasPressed = false;
    private volatile boolean brakePressed = false;
    private volatile boolean nitroPressed = false;

    private final Comparator<GameModels.TrafficVehicle> zSorter = (a, b) -> Float.compare(a.z, b.z);

    public GameView(Context context) {
        super(context);
        holder = getHolder();
        bikeData = new BikeData(context);
        soundEngine = new SoundEngine();
        renderer = new GameRenderer();
        setFocusable(true);
    }

    public void resume() {
        soundEngine.start();
        soundEngine.setPaused(false);
        if (!running) {
            running = true;
            gameThread = new Thread(this, "MotoGameLoop");
            gameThread.start();
        }
    }

    public void pause() {
        if (state == GameModels.GameState.PLAYING) {
            state = GameModels.GameState.PAUSED;
        }
        soundEngine.setPaused(true);
        running = false;
        if (gameThread != null) {
            try {
                gameThread.join(400);
            } catch (InterruptedException ignored) {
            }
            gameThread = null;
        }
    }

    public void release() {
        pause();
        soundEngine.release();
    }

    private void startNewRun() {
        traffic.clear();
        coins.clear();
        particles.clear();
        floatingTexts.clear();

        playerLaneX = 0.0f;
        leanAngle = 0.0f;
        speedKmh = 45.0f;
        rpm = 2400f;
        gear = 1;
        nitroCharge = 1.0f;
        runCoins = 0;
        score = 0;
        distanceKm = 0f;
        isNewHigh = false;
        trafficSpawnTimer = 0.7f;
        coinSpawnTimer = 0.5f;
        clearControls();
        state = GameModels.GameState.PLAYING;
    }

    private void clearControls() {
        leftPressed = false;
        rightPressed = false;
        gasPressed = false;
        brakePressed = false;
        nitroPressed = false;
    }

    @Override
    public void run() {
        long lastTime = System.nanoTime();

        while (running) {
            long now = System.nanoTime();
            float dt = (now - lastTime) / 1_000_000_000.0f;
            lastTime = now;
            if (dt > 0.05f) dt = 0.05f;

            update(dt);
            drawFrame();
        }
    }

    private void update(float dt) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        renderer.updateLayout(w, h);

        BikeData.BikeSpec bike = bikeData.getSelectedBike();

        if (state == GameModels.GameState.MENU || state == GameModels.GameState.GARAGE) {
            // Live scenic highway idle in menu
            roadOffset += dt * 1.4f;
            soundEngine.setEngineState(1550f, 0.08f, false, !soundEngine.isMuted());
            return;
        }

        if (state == GameModels.GameState.PAUSED || state == GameModels.GameState.GAME_OVER) {
            soundEngine.setEngineState(1200f, 0f, false, false);
            updateParticlesAndText(dt);
            return;
        }

        // PLAYING state physics
        boolean nitroActive = nitroPressed && nitroCharge > 0.03f;
        if (nitroActive) {
            nitroCharge = Math.max(0f, nitroCharge - dt * 0.28f);
        } else {
            float rechargeRate = (bike.id == 2) ? 0.11f : 0.07f;
            nitroCharge = Math.min(1.0f, nitroCharge + dt * rechargeRate);
        }

        float effectiveMaxSpeed = bike.maxSpeedKmh * (nitroActive ? 1.32f : 1.0f);
        if (brakePressed) {
            speedKmh = Math.max(25f, speedKmh - dt * 165f);
        } else if (gasPressed || nitroActive) {
            float accel = (85f * bike.acceleration) * (nitroActive ? 1.65f : 1.0f);
            speedKmh = Math.min(effectiveMaxSpeed, speedKmh + accel * dt);
        } else {
            // Gentle engine braking / coasting cruise
            if (speedKmh > 65f) {
                speedKmh -= dt * 24f;
            } else if (speedKmh < 55f) {
                speedKmh += dt * 20f;
            }
        }

        // 6-speed gearbox & RPM synthesis
        float speedNorm = Math.min(1f, speedKmh / bike.maxSpeedKmh);
        gear = Math.max(1, Math.min(6, 1 + (int) (speedNorm * 5.6f)));
        float gearFloor = (gear - 1) / 6.0f;
        float gearCeil = gear / 6.0f;
        float inGearFrac = Math.max(0f, Math.min(1.1f, (speedNorm - gearFloor) / (gearCeil - gearFloor)));
        rpm = 2200f + inGearFrac * 9800f + (nitroActive ? 1200f : 0f);
        soundEngine.setEngineState(rpm, (gasPressed || nitroActive) ? 1.0f : 0.15f, nitroActive, true);

        // Steering & Realistic Lean
        float steerInput = 0f;
        if (leftPressed) steerInput -= 1f;
        if (rightPressed) steerInput += 1f;

        float steerSpeed = 1.45f * bike.handling;
        playerLaneX += steerInput * steerSpeed * dt;
        playerLaneX = Math.max(-0.86f, Math.min(0.86f, playerLaneX));

        float targetLean = steerInput * 25f;
        leanAngle += (targetLean - leanAngle) * Math.min(1f, dt * 11f);

        // Road & Distance progression
        float speedFactor = speedKmh / 100f;
        roadOffset += dt * speedFactor * 3.8f;
        float deltaDistKm = (speedKmh / 3600f) * dt;
        distanceKm += deltaDistKm;
        score += (int) (speedKmh * dt * 0.65f);

        wheelBounce = (float) Math.sin(roadOffset * 16f) * (1.2f + speedFactor * 1.4f);

        // Exhaust particles
        exhaustTimer -= dt;
        if (exhaustTimer <= 0f) {
            exhaustTimer = nitroActive ? 0.02f : 0.06f;
            float px = renderer.laneToScreenX(playerLaneX, 0.86f, playerLaneX * w * 0.20f) + (h / 720f) * 23f;
            float py = renderer.zToScreenY(0.86f) - (h / 720f) * 22f;
            int pColor = nitroActive ? Color.rgb(56, 189, 248) : Color.argb(140, 203, 213, 225);
            particles.add(new GameModels.Particle(
                    px, py,
                    (random.nextFloat() - 0.5f) * 40f,
                    80f + random.nextFloat() * 70f,
                    0.35f,
                    nitroActive ? 9f : 6f,
                    pColor
            ));
        }

        // Spawn Traffic
        trafficSpawnTimer -= dt * Math.max(0.6f, speedFactor);
        if (trafficSpawnTimer <= 0f) {
            spawnTrafficWave();
            trafficSpawnTimer = Math.max(0.45f, 1.35f - speedNorm * 0.55f);
        }

        // Spawn Coins
        coinSpawnTimer -= dt * Math.max(0.6f, speedFactor);
        if (coinSpawnTimer <= 0f) {
            spawnCoinTrail();
            coinSpawnTimer = 1.4f + random.nextFloat() * 1.0f;
        }

        // Update Coins & Pickups
        float cameraOffsetX = playerLaneX * w * 0.20f;
        Iterator<GameModels.CoinItem> coinIt = coins.iterator();
        while (coinIt.hasNext()) {
            GameModels.CoinItem c = coinIt.next();
            c.z += dt * speedFactor * 0.48f;
            c.spinPhase += dt * 7.5f;

            // Gentle magnet pull
            if (!c.collected && c.z > 0.72f && c.z < 0.94f && Math.abs(c.laneX - playerLaneX) < 0.30f) {
                c.laneX += (playerLaneX - c.laneX) * dt * 8f;
            }

            if (!c.collected && c.z >= 0.79f && c.z <= 0.93f && Math.abs(c.laneX - playerLaneX) < 0.19f) {
                c.collected = true;
                runCoins += 1;
                score += 25;
                soundEngine.playCoin();

                float cx = renderer.laneToScreenX(c.laneX, c.z, cameraOffsetX);
                float cy = renderer.zToScreenY(c.z) - h * 0.05f;
                floatingTexts.add(new GameModels.FloatingText("+1", cx, cy, 0.7f, Color.rgb(253, 224, 71)));
                for (int p = 0; p < 6; p++) {
                    particles.add(new GameModels.Particle(
                            cx, cy,
                            (random.nextFloat() - 0.5f) * 180f,
                            (random.nextFloat() - 0.5f) * 180f,
                            0.35f, 6f, Color.rgb(250, 204, 21)
                    ));
                }
            }

            if (c.collected || c.z > 1.08f) {
                coinIt.remove();
            }
        }

        // Update Traffic & Collisions
        Iterator<GameModels.TrafficVehicle> vehIt = traffic.iterator();
        while (vehIt.hasNext()) {
            GameModels.TrafficVehicle v = vehIt.next();
            float relSpeed = (speedKmh - v.speedKmh) / 100f;
            v.z += dt * Math.max(0.08f, relSpeed * 0.45f);

            // Near-miss bonus
            if (!v.nearMissed && v.z >= 0.80f && v.z <= 0.90f) {
                float dx = Math.abs(v.laneX - playerLaneX);
                if (dx >= 0.21f && dx < 0.36f && speedKmh > 95f) {
                    v.nearMissed = true;
                    runCoins += 5;
                    score += 150;
                    nitroCharge = Math.min(1f, nitroCharge + 0.18f);
                    soundEngine.playNearMiss();
                    float vx = renderer.laneToScreenX(playerLaneX, 0.84f, cameraOffsetX);
                    float vy = renderer.zToScreenY(0.84f) - h * 0.14f;
                    floatingTexts.add(new GameModels.FloatingText("NEAR MISS +5!", vx, vy, 0.9f, Color.rgb(56, 189, 248)));
                }
            }

            // Collision check
            float hitWidth = (v.type == 2) ? 0.21f : 0.185f;
            if (v.z >= 0.81f && v.z <= 0.91f && Math.abs(v.laneX - playerLaneX) < hitWidth) {
                triggerCrash(cameraOffsetX, w, h);
                break;
            }

            if (v.z > 1.10f) {
                vehIt.remove();
            }
        }

        Collections.sort(traffic, zSorter);
        updateParticlesAndText(dt);
    }

    private void updateParticlesAndText(float dt) {
        Iterator<GameModels.Particle> pIt = particles.iterator();
        while (pIt.hasNext()) {
            GameModels.Particle p = pIt.next();
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.life -= dt;
            if (p.life <= 0f) pIt.remove();
        }

        Iterator<GameModels.FloatingText> fIt = floatingTexts.iterator();
        while (fIt.hasNext()) {
            GameModels.FloatingText ft = fIt.next();
            ft.y -= dt * 70f;
            ft.life -= dt;
            if (ft.life <= 0f) fIt.remove();
        }
    }

    private void spawnTrafficWave() {
        // Leave at least 1-2 lanes open
        int laneIdx = random.nextInt(LANES.length);
        float laneX = LANES[laneIdx];

        // Avoid overlapping right at horizon
        for (GameModels.TrafficVehicle existing : traffic) {
            if (existing.z < 0.22f && Math.abs(existing.laneX - laneX) < 0.2f) {
                return;
            }
        }

        int type = random.nextInt(4);
        int color = GameModels.CAR_COLORS[random.nextInt(GameModels.CAR_COLORS.length)];
        float vSpeed = (type == 2) ? (45f + random.nextFloat() * 20f) : (55f + random.nextFloat() * 35f);
        traffic.add(new GameModels.TrafficVehicle(laneX, vSpeed, type, color));
    }

    private void spawnCoinTrail() {
        float laneX = LANES[random.nextInt(LANES.length)];
        int count = 3 + random.nextInt(3);
        for (int i = 0; i < count; i++) {
            coins.add(new GameModels.CoinItem(laneX, 0.02f - i * 0.045f, i * 0.6f));
        }
    }

    private void triggerCrash(float cameraOffsetX, int w, int h) {
        soundEngine.playCrash();
        state = GameModels.GameState.GAME_OVER;
        clearControls();

        bikeData.addCoins(runCoins);
        isNewHigh = bikeData.updateHighScore(score);
        bikeData.updateBestDistance(distanceKm);

        float bx = renderer.laneToScreenX(playerLaneX, 0.86f, cameraOffsetX);
        float by = renderer.zToScreenY(0.86f) - h * 0.06f;
        for (int i = 0; i < 24; i++) {
            particles.add(new GameModels.Particle(
                    bx, by,
                    (random.nextFloat() - 0.5f) * 420f,
                    (random.nextFloat() - 0.5f) * 420f,
                    0.6f, 10f,
                    (i % 2 == 0) ? Color.rgb(249, 115, 22) : Color.rgb(250, 204, 21)
            ));
        }
    }

    private void drawFrame() {
        if (!holder.getSurface().isValid()) return;
        Canvas canvas = null;
        try {
            canvas = holder.lockCanvas();
            if (canvas == null) return;

            int w = canvas.getWidth();
            int h = canvas.getHeight();
            renderer.updateLayout(w, h);

            float cameraOffsetX = (state == GameModels.GameState.PLAYING || state == GameModels.GameState.PAUSED)
                    ? playerLaneX * w * 0.20f : 0f;

            renderer.renderWorld(
                    canvas,
                    roadOffset,
                    cameraOffsetX,
                    bikeData.getSelectedBike(),
                    (state == GameModels.GameState.MENU || state == GameModels.GameState.GARAGE) ? 0f : playerLaneX,
                    (state == GameModels.GameState.MENU || state == GameModels.GameState.GARAGE) ? 0f : leanAngle,
                    speedKmh,
                    rpm,
                    gear,
                    nitroCharge,
                    nitroPressed && nitroCharge > 0.03f,
                    brakePressed,
                    wheelBounce,
                    traffic,
                    coins,
                    particles,
                    floatingTexts
            );

            if (state == GameModels.GameState.PLAYING) {
                renderer.renderHUD(
                        canvas, speedKmh, rpm, gear, nitroCharge,
                        runCoins, score, distanceKm, soundEngine.isMuted(),
                        leftPressed, rightPressed, gasPressed, brakePressed, nitroPressed
                );
            } else if (state == GameModels.GameState.MENU) {
                renderer.renderMenu(canvas, bikeData);
            } else if (state == GameModels.GameState.GARAGE) {
                renderer.renderGarage(canvas, bikeData);
            } else if (state == GameModels.GameState.PAUSED) {
                renderer.renderPause(canvas);
            } else if (state == GameModels.GameState.GAME_OVER) {
                renderer.renderGameOver(canvas, score, runCoins, distanceKm, isNewHigh);
            }
        } finally {
            if (canvas != null) {
                holder.unlockCanvasAndPost(canvas);
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        int actionIndex = event.getActionIndex();
        float ax = event.getX(actionIndex);
        float ay = event.getY(actionIndex);

        if (state == GameModels.GameState.MENU) {
            if (action == MotionEvent.ACTION_UP) {
                if (renderer.btnPlay.contains(ax, ay)) {
                    startNewRun();
                } else if (renderer.btnGarage.contains(ax, ay)) {
                    state = GameModels.GameState.GARAGE;
                }
            }
            return true;
        }

        if (state == GameModels.GameState.GARAGE) {
            if (action == MotionEvent.ACTION_UP) {
                for (int i = 0; i < BikeData.BIKES.length; i++) {
                    if (renderer.btnGarageBikes[i].contains(ax, ay)) {
                        bikeData.buyAndSelectBike(i);
                        soundEngine.playCoin();
                        return true;
                    }
                }
                if (renderer.btnMenu.contains(ax, ay)) {
                    state = GameModels.GameState.MENU;
                }
            }
            return true;
        }

        if (state == GameModels.GameState.PAUSED) {
            if (action == MotionEvent.ACTION_UP) {
                if (renderer.btnResume.contains(ax, ay)) {
                    state = GameModels.GameState.PLAYING;
                } else if (renderer.btnRestart.contains(ax, ay)) {
                    startNewRun();
                } else if (renderer.btnMenu.contains(ax, ay)) {
                    state = GameModels.GameState.MENU;
                }
            }
            return true;
        }

        if (state == GameModels.GameState.GAME_OVER) {
            if (action == MotionEvent.ACTION_UP) {
                if (renderer.btnRestart.contains(ax, ay)) {
                    startNewRun();
                } else if (renderer.btnMenu.contains(ax, ay)) {
                    state = GameModels.GameState.MENU;
                }
            }
            return true;
        }

        // PLAYING multi-touch controls
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            if (renderer.btnPause.contains(ax, ay)) {
                state = GameModels.GameState.PAUSED;
                clearControls();
                return true;
            }
            if (renderer.btnMute.contains(ax, ay)) {
                soundEngine.setMuted(!soundEngine.isMuted());
                return true;
            }
            if (renderer.btnHorn.contains(ax, ay)) {
                soundEngine.playHorn();
            }
        }

        boolean l = false, r = false, g = false, b = false, n = false;
        int count = event.getPointerCount();
        for (int i = 0; i < count; i++) {
            if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP
                    || action == MotionEvent.ACTION_CANCEL) && i == actionIndex) {
                continue;
            }
            float px = event.getX(i);
            float py = event.getY(i);
            if (renderer.btnLeft.contains(px, py)) l = true;
            if (renderer.btnRight.contains(px, py)) r = true;
            if (renderer.btnGas.contains(px, py)) g = true;
            if (renderer.btnBrake.contains(px, py)) b = true;
            if (renderer.btnNitro.contains(px, py)) n = true;
        }

        leftPressed = l;
        rightPressed = r;
        gasPressed = g;
        brakePressed = b;
        nitroPressed = n;
        return true;
    }
}
