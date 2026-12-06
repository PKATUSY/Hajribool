package com.pkstuy.carrace;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Random;

/**
 * The whole Car Race game lives here. It is a custom SurfaceView that runs its
 * own game loop and draws everything with Canvas, so no extra libraries or
 * image assets are needed.
 */
public class GameView extends SurfaceView implements SurfaceHolder.Callback, Runnable {

    private static final int STATE_MENU = 0;
    private static final int STATE_PLAYING = 1;
    private static final int STATE_PAUSED = 2;
    private static final int STATE_GAME_OVER = 3;

    private static final int LANES = 3;

    private static final int COL_GRASS = 0xFF0E2418;
    private static final int COL_GRASS_BAND = 0xFF12301F;
    private static final int COL_ROAD = 0xFF2A2D34;
    private static final int COL_ROAD_EDGE = 0xFF212329;
    private static final int COL_LINE = 0xFFF1F4F8;
    private static final int COL_YELLOW = 0xFFFFC107;
    private static final int COL_GOLD = 0xFFFFD54F;
    private static final int COL_PANEL = 0xB3000000;

    private final SurfaceHolder surfaceHolder;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface fontBlack = Typeface.create("sans-serif-black", Typeface.BOLD);
    private final Typeface fontMedium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final Random random = new Random();
    private final SharedPreferences prefs;

    private ToneGenerator tone;
    private boolean toneReleased;

    private Thread gameThread;
    private volatile boolean running;
    private boolean surfaceReady;
    private volatile int state = STATE_MENU;

    private long lastFrameNs;
    private float time;

    private float w;
    private float h;
    private float density;

    private float roadLeft;
    private float roadRight;
    private float roadWidth;
    private float laneWidth;
    private final float[] laneX = new float[LANES];

    private float carW;
    private float carH;
    private float playerX;
    private float playerY;
    private volatile float targetX;

    private float roadScroll;
    private float groundScroll;
    private float speed;
    private float playTime;
    private float scoreFloat;
    private int score;
    private int coins;
    private int best;
    private boolean newBest;

    private float enemyTimer;
    private float coinTimer;
    private int lastSpawnLane = -1;

    private final ArrayList<Enemy> enemies = new ArrayList<>();
    private final ArrayList<Coin> coinList = new ArrayList<>();
    private final ArrayList<Particle> particles = new ArrayList<>();

    private volatile float crashTimer;
    private float shake;

    public GameView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        surfaceHolder = getHolder();
        surfaceHolder.addCallback(this);
        setFocusable(true);
        setKeepScreenOn(true);
        prefs = context.getSharedPreferences("car_race", Context.MODE_PRIVATE);
        best = prefs.getInt("best", 0);
        try {
            tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 35);
        } catch (Exception ignored) {
            tone = null;
        }
    }

    // ---------------------------------------------------------------- lifecycle

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        surfaceReady = true;
        startLoop();
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        surfaceReady = true;
        startLoop();
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        surfaceReady = false;
        stopLoop();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopLoop();
        super.onDetachedFromWindow();
    }

    public void pauseGame() {
        if (state == STATE_PLAYING) {
            state = STATE_PAUSED;
        }
        stopLoop();
    }

    public void resumeGame() {
        startLoop();
    }

    public void release() {
        stopLoop();
        if (tone != null && !toneReleased) {
            toneReleased = true;
            try {
                tone.release();
            } catch (Exception ignored) {
            }
            tone = null;
        }
    }

    private synchronized void startLoop() {
        if (!surfaceReady || running) {
            return;
        }
        running = true;
        lastFrameNs = System.nanoTime();
        gameThread = new Thread(this, "CarRaceLoop");
        gameThread.start();
    }

    private synchronized void stopLoop() {
        running = false;
        Thread t = gameThread;
        gameThread = null;
        if (t != null) {
            try {
                t.join(400);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public void run() {
        lastFrameNs = System.nanoTime();
        while (running) {
            long frameStart = System.nanoTime();
            float dt = (frameStart - lastFrameNs) / 1_000_000_000f;
            lastFrameNs = frameStart;
            if (dt < 0f) {
                dt = 0f;
            }
            if (dt > 0.05f) {
                dt = 0.05f;
            }

            update(dt);

            Canvas canvas = null;
            try {
                canvas = surfaceHolder.lockCanvas();
                if (canvas != null) {
                    render(canvas);
                }
            } catch (Exception ignored) {
                // Surface went away between lock and draw; loop will be stopped soon.
            } finally {
                if (canvas != null) {
                    try {
                        surfaceHolder.unlockCanvasAndPost(canvas);
                    } catch (Exception ignored) {
                    }
                }
            }

            long elapsed = System.nanoTime() - frameStart;
            long targetFrame = 16_666_667L;
            long sleep = targetFrame - elapsed;
            if (sleep > 0) {
                try {
                    Thread.sleep(sleep / 1_000_000L, (int) (sleep % 1_000_000L));
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    // ---------------------------------------------------------------- sizing

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        w = width;
        h = height;

        roadWidth = w * 0.74f;
        roadLeft = (w - roadWidth) / 2f;
        roadRight = roadLeft + roadWidth;
        laneWidth = roadWidth / LANES;
        for (int i = 0; i < LANES; i++) {
            laneX[i] = roadLeft + laneWidth * (i + 0.5f);
        }

        carW = Math.min(roadWidth * 0.21f, w * 0.17f);
        carH = carW * 1.9f;
        playerY = h * 0.76f;

        if (playerX == 0f) {
            playerX = laneX[LANES / 2];
        }
        playerX = clamp(playerX, minPlayerX(), maxPlayerX());
        targetX = playerX;
    }

    private float minPlayerX() {
        return roadLeft + carW * 0.62f;
    }

    private float maxPlayerX() {
        return roadRight - carW * 0.62f;
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (state == STATE_MENU) {
                    startGame();
                    return true;
                }
                if (state == STATE_GAME_OVER) {
                    if (crashTimer > 0.55f) {
                        startGame();
                    }
                    return true;
                }
                if (state == STATE_PAUSED) {
                    state = STATE_PLAYING;
                    lastFrameNs = System.nanoTime();
                    playSound(ToneGenerator.TONE_PROP_BEEP, 40);
                    return true;
                }
                if (state == STATE_PLAYING) {
                    targetX = clamp(event.getX(), minPlayerX(), maxPlayerX());
                    return true;
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (state == STATE_PLAYING) {
                    targetX = clamp(event.getX(), minPlayerX(), maxPlayerX());
                    return true;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                return true;
            default:
                break;
        }
        return true;
    }

    // ---------------------------------------------------------------- game state

    private void startGame() {
        state = STATE_PLAYING;
        enemies.clear();
        coinList.clear();
        particles.clear();
        score = 0;
        scoreFloat = 0f;
        coins = 0;
        playTime = 0f;
        enemyTimer = 0.9f;
        coinTimer = 1.7f;
        speed = h * 0.62f;
        playerX = laneX[LANES / 2];
        targetX = playerX;
        lastSpawnLane = -1;
        crashTimer = 0f;
        shake = 0f;
        newBest = false;
        lastFrameNs = System.nanoTime();
        playSound(ToneGenerator.TONE_PROP_ACK, 90);
    }

    private void update(float dt) {
        time += dt;

        if (state == STATE_MENU) {
            roadScroll += h * 0.42f * dt;
            groundScroll += h * 0.30f * dt;
            return;
        }

        if (state == STATE_PAUSED) {
            return;
        }

        if (state == STATE_GAME_OVER) {
            crashTimer += dt;
            shake = Math.max(0f, shake - dt * 3.5f);
            updateParticles(dt);
            return;
        }

        // ---- playing
        playTime += dt;
        float difficulty = Math.min(1f, playTime / 50f);
        speed = h * 0.62f + difficulty * h * 0.72f;
        roadScroll += speed * dt;
        groundScroll += speed * 0.78f * dt;

        scoreFloat += dt * (speed / (h * 0.9f)) * 24f;
        score = (int) scoreFloat;

        float ease = 1f - (float) Math.exp(-dt * 13f);
        playerX += (targetX - playerX) * ease;
        playerX = clamp(playerX, minPlayerX(), maxPlayerX());

        // Spawn traffic.
        enemyTimer -= dt;
        if (enemyTimer <= 0f) {
            if (spawnEnemy(difficulty)) {
                float gap = (1.02f - difficulty * 0.48f) * (0.78f + random.nextFloat() * 0.5f);
                enemyTimer = Math.max(0.36f, gap);
            } else {
                enemyTimer = 0.18f;
            }
        }

        // Spawn coins.
        coinTimer -= dt;
        if (coinTimer <= 0f) {
            spawnCoinRow();
            coinTimer = 2.4f + random.nextFloat() * 2.4f;
        }

        // Move traffic.
        for (int i = enemies.size() - 1; i >= 0; i--) {
            Enemy e = enemies.get(i);
            e.y += speed * e.relativeSpeed * dt;
            if (e.y - e.h * 0.6f > h) {
                enemies.remove(i);
                continue;
            }
            if (hitsPlayer(e)) {
                crash(e);
                return;
            }
        }

        // Move coins.
        float coinRadius = carW * 0.22f;
        for (int i = coinList.size() - 1; i >= 0; i--) {
            Coin coin = coinList.get(i);
            coin.y += speed * dt;
            coin.phase += dt * 7f;
            if (coin.y - coinRadius > h) {
                coinList.remove(i);
                continue;
            }
            if (Math.abs(coin.x - playerX) < carW * 0.62f
                    && Math.abs(coin.y - playerY) < carH * 0.58f) {
                coinList.remove(i);
                coins++;
                score += 10;
                scoreFloat = score;
                playSound(ToneGenerator.TONE_PROP_BEEP, 35);
                spawnCoinSparkle(coin.x, coin.y);
            }
        }

        updateParticles(dt);
    }

    private boolean spawnEnemy(float difficulty) {
        int start = random.nextInt(LANES);
        for (int attempt = 0; attempt < LANES; attempt++) {
            int lane = (start + attempt) % LANES;
            if (lane == lastSpawnLane && random.nextFloat() < 0.65f) {
                continue;
            }
            boolean blocked = false;
            for (Enemy e : enemies) {
                if (e.lane == lane && e.y < carH * 2.1f) {
                    blocked = true;
                    break;
                }
            }
            if (blocked) {
                continue;
            }

            Enemy e = new Enemy();
            e.lane = lane;
            e.w = carW * (0.92f + random.nextFloat() * 0.08f);
            e.h = carH * (0.92f + random.nextFloat() * 0.08f);
            e.x = laneX[lane] + (random.nextFloat() - 0.5f) * laneWidth * 0.10f;
            e.y = -e.h * (1.15f + random.nextFloat() * 0.5f);
            e.relativeSpeed = 0.42f + random.nextFloat() * 0.26f;
            e.color = enemyColor();
            enemies.add(e);
            lastSpawnLane = lane;
            return true;
        }
        return false;
    }

    private int enemyColor() {
        int[] colors = {
                0xFFE53935, // red
                0xFF8E24AA, // purple
                0xFF43A047, // green
                0xFFFB8C00, // orange
                0xFF00897B, // teal
                0xFFD81B60, // pink
                0xFF3949AB  // indigo
        };
        return colors[random.nextInt(colors.length)];
    }

    private void spawnCoinRow() {
        int lane = random.nextInt(LANES);
        float radius = carW * 0.22f;
        for (int i = 0; i < 3; i++) {
            Coin coin = new Coin();
            coin.x = laneX[lane];
            coin.y = -radius * 2f - i * radius * 3.2f;
            coin.phase = i * 0.9f;
            coinList.add(coin);
        }
    }

    private boolean hitsPlayer(Enemy e) {
        float pw = carW * 0.78f;
        float ph = carH * 0.84f;
        float ew = e.w * 0.80f;
        float eh = e.h * 0.86f;
        return Math.abs(e.x - playerX) < (pw + ew) * 0.5f
                && Math.abs(e.y - playerY) < (ph + eh) * 0.5f;
    }

    private void crash(Enemy e) {
        state = STATE_GAME_OVER;
        crashTimer = 0f;
        shake = 1f;
        newBest = score > best;
        if (newBest) {
            best = score;
            prefs.edit().putInt("best", best).apply();
        }
        spawnCrashParticles(e.x, (e.y + playerY) * 0.5f);
        playSound(ToneGenerator.TONE_PROP_NACK, 320);
    }

    // ---------------------------------------------------------------- particles

    private void spawnCrashParticles(float x, float y) {
        int[] colors = {0xFFFFC107, 0xFFFF7043, 0xFFFFEB3B, 0xFFE53935, 0xFFFFFFFF, 0xFF9E9E9E};
        for (int i = 0; i < 30; i++) {
            Particle p = new Particle();
            p.x = x + (random.nextFloat() - 0.5f) * carW;
            p.y = y + (random.nextFloat() - 0.5f) * carH * 0.6f;
            float angle = (float) (random.nextFloat() * Math.PI * 2f);
            float velocity = h * (0.12f + random.nextFloat() * 0.35f);
            p.vx = (float) Math.cos(angle) * velocity;
            p.vy = (float) Math.sin(angle) * velocity;
            p.size = carW * (0.04f + random.nextFloat() * 0.12f);
            p.maxLife = 0.55f + random.nextFloat() * 0.6f;
            p.life = p.maxLife;
            p.color = colors[random.nextInt(colors.length)];
            particles.add(p);
        }
    }

    private void spawnCoinSparkle(float x, float y) {
        for (int i = 0; i < 8; i++) {
            Particle p = new Particle();
            p.x = x;
            p.y = y;
            float angle = (float) (random.nextFloat() * Math.PI * 2f);
            float velocity = carW * (0.6f + random.nextFloat() * 0.8f);
            p.vx = (float) Math.cos(angle) * velocity;
            p.vy = (float) Math.sin(angle) * velocity;
            p.size = carW * (0.025f + random.nextFloat() * 0.03f);
            p.maxLife = 0.35f + random.nextFloat() * 0.25f;
            p.life = p.maxLife;
            p.color = 0xFFFFD54F;
            particles.add(p);
        }
    }

    private void updateParticles(float dt) {
        for (int i = particles.size() - 1; i >= 0; i--) {
            Particle p = particles.get(i);
            p.life -= dt;
            if (p.life <= 0f) {
                particles.remove(i);
                continue;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.vx *= 0.97f;
            p.vy *= 0.97f;
        }
    }

    // ---------------------------------------------------------------- rendering

    private void render(Canvas canvas) {
        canvas.drawColor(COL_GRASS);
        if (w <= 0f || h <= 0f) {
            return;
        }

        float shakeX = 0f;
        float shakeY = 0f;
        if (shake > 0.01f) {
            shakeX = (random.nextFloat() - 0.5f) * dp(12f) * shake;
            shakeY = (random.nextFloat() - 0.5f) * dp(12f) * shake;
        }

        canvas.save();
        canvas.translate(shakeX, shakeY);

        drawGround(canvas);
        drawRoad(canvas);
        drawScenery(canvas);

        for (Coin coin : coinList) {
            drawCoin(canvas, coin);
        }
        for (Enemy enemy : enemies) {
            drawCar(canvas, enemy.x, enemy.y, enemy.w, enemy.h, enemy.color, false);
        }
        drawPlayer(canvas);
        drawParticles(canvas);

        canvas.restore();

        if (state == STATE_MENU) {
            drawMenu(canvas);
        } else if (state == STATE_PLAYING) {
            drawHud(canvas);
        } else if (state == STATE_PAUSED) {
            drawHud(canvas);
            drawPause(canvas);
        } else if (state == STATE_GAME_OVER) {
            drawHud(canvas);
            drawGameOver(canvas);
        }
    }

    private void drawGround(Canvas canvas) {
        float band = dp(96f);
        float offset = groundScroll % (band * 2f);
        paint.setColor(COL_GRASS_BAND);
        for (float y = -band * 2f + offset; y < h + band * 2f; y += band * 2f) {
            canvas.drawRect(0f, y, w, y + band, paint);
        }
    }

    private void drawRoad(Canvas canvas) {
        // asphalt
        paint.setColor(COL_ROAD);
        canvas.drawRect(roadLeft, 0f, roadRight, h, paint);

        // darker edge strips on the asphalt
        paint.setColor(COL_ROAD_EDGE);
        canvas.drawRect(roadLeft, 0f, roadLeft + dp(8f), h, paint);
        canvas.drawRect(roadRight - dp(8f), 0f, roadRight, h, paint);

        // red / white curbs
        float segment = dp(46f);
        float curbWidth = dp(10f);
        float offset = roadScroll % (segment * 2f);
        for (float y = -segment * 2f + offset; y < h + segment * 2f; y += segment * 2f) {
            paint.setColor(0xFFE53935);
            canvas.drawRect(roadLeft - curbWidth, y, roadLeft, y + segment, paint);
            canvas.drawRect(roadRight, y, roadRight + curbWidth, y + segment, paint);
            paint.setColor(0xFFECEFF1);
            canvas.drawRect(roadLeft - curbWidth, y + segment, roadLeft, y + segment * 2f, paint);
            canvas.drawRect(roadRight, y + segment, roadRight + curbWidth, y + segment * 2f, paint);
        }

        // solid white edge lines
        paint.setColor(COL_LINE);
        canvas.drawRect(roadLeft + dp(14f), 0f, roadLeft + dp(18f), h, paint);
        canvas.drawRect(roadRight - dp(18f), 0f, roadRight - dp(14f), h, paint);

        // dashed lane dividers
        float dash = dp(56f);
        float gap = dp(44f);
        float period = dash + gap;
        float dashOffset = roadScroll % period;
        paint.setColor(0xE6F1F4F8);
        for (int i = 1; i < LANES; i++) {
            float x = roadLeft + laneWidth * i;
            for (float y = -dash + dashOffset; y < h + dash; y += period) {
                canvas.drawRoundRect(x - dp(3.5f), y, x + dp(3.5f), y + dash,
                        dp(3.5f), dp(3.5f), paint);
            }
        }

        // subtle tyre marks
        paint.setColor(0x14000000);
        for (int i = 0; i < LANES; i++) {
            float center = roadLeft + laneWidth * (i + 0.5f);
            canvas.drawRect(center - carW * 0.34f, 0f, center - carW * 0.20f, h, paint);
            canvas.drawRect(center + carW * 0.20f, 0f, center + carW * 0.34f, h, paint);
        }
    }

    private void drawScenery(Canvas canvas) {
        float spacing = dp(200f);
        float offset = groundScroll % spacing;
        float leftX = roadLeft * 0.5f;
        float rightX = roadRight + (w - roadRight) * 0.5f;
        int index = 0;
        for (float y = -spacing + offset; y < h + spacing * 1.5f; y += spacing) {
            drawTree(canvas, leftX + ((index % 2 == 0) ? -dp(5f) : dp(5f)), y, index % 3);
            drawTree(canvas, rightX + ((index % 2 == 0) ? dp(5f) : -dp(5f)),
                    y + spacing * 0.5f, (index + 1) % 3);
            index++;
        }
    }

    private void drawTree(Canvas canvas, float x, float y, int variant) {
        float size = dp(20f + variant * 6f);
        paint.setColor(0x55000000);
        canvas.drawOval(x - size, y + size * 0.15f, x + size, y + size * 0.55f, paint);
        paint.setColor(0xFF3E2A1A);
        canvas.drawRect(x - dp(3f), y - dp(2f), x + dp(3f), y + size * 0.65f, paint);
        paint.setColor(0xFF14532D);
        canvas.drawCircle(x, y - size * 0.25f, size, paint);
        paint.setColor(0xFF1E7A44);
        canvas.drawCircle(x - size * 0.42f, y - size * 0.42f, size * 0.68f, paint);
        paint.setColor(0xFF2E9E5B);
        canvas.drawCircle(x + size * 0.34f, y - size * 0.60f, size * 0.52f, paint);
    }

    private void drawCoin(Canvas canvas, Coin coin) {
        float radius = carW * 0.22f;
        paint.setColor(0x26FFD54F);
        canvas.drawCircle(coin.x, coin.y, radius * 1.85f, paint);

        float spin = 0.22f + 0.78f * Math.abs((float) Math.cos(coin.phase));
        canvas.save();
        canvas.translate(coin.x, coin.y);
        canvas.scale(spin, 1f);

        paint.setColor(0xFFB8860B);
        canvas.drawCircle(0f, 0f, radius, paint);
        paint.setColor(COL_GOLD);
        canvas.drawCircle(0f, 0f, radius * 0.84f, paint);
        paint.setColor(0xFFFFF3C4);
        canvas.drawCircle(-radius * 0.26f, -radius * 0.26f, radius * 0.22f, paint);
        paint.setColor(0xFF8A6400);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(radius * 0.13f);
        canvas.drawCircle(0f, 0f, radius * 0.60f, paint);
        paint.setStyle(Paint.Style.FILL);

        canvas.restore();
    }

    private void drawPlayer(Canvas canvas) {
        // headlight glow on the road in front of the car
        paint.setColor(0x14FFF8E1);
        canvas.drawOval(playerX - carW * 1.1f, playerY - carH * 1.8f,
                playerX + carW * 1.1f, playerY - carH * 0.3f, paint);

        drawCar(canvas, playerX, playerY, carW, carH, COL_YELLOW, true);
    }

    private void drawCar(Canvas canvas, float cx, float cy, float bw, float bh,
                         int bodyColor, boolean isPlayer) {
        float left = cx - bw * 0.5f;
        float right = cx + bw * 0.5f;
        float top = cy - bh * 0.5f;
        float bottom = cy + bh * 0.5f;

        // shadow
        paint.setColor(0x66000000);
        canvas.drawRoundRect(left - bw * 0.10f, top + bh * 0.055f,
                right + bw * 0.10f, bottom + bh * 0.075f, bw * 0.26f, bw * 0.26f, paint);

        // wheels
        float wheelW = bw * 0.17f;
        float wheelH = bh * 0.20f;
        paint.setColor(0xFF101216);
        canvas.drawRoundRect(left - wheelW * 0.42f, top + bh * 0.12f,
                left + wheelW * 0.58f, top + bh * 0.32f, wheelW * 0.35f, wheelW * 0.35f, paint);
        canvas.drawRoundRect(right - wheelW * 0.58f, top + bh * 0.12f,
                right + wheelW * 0.42f, top + bh * 0.32f, wheelW * 0.35f, wheelW * 0.35f, paint);
        canvas.drawRoundRect(left - wheelW * 0.42f, top + bh * 0.67f,
                left + wheelW * 0.58f, top + bh * 0.87f, wheelW * 0.35f, wheelW * 0.35f, paint);
        canvas.drawRoundRect(right - wheelW * 0.58f, top + bh * 0.67f,
                right + wheelW * 0.42f, top + bh * 0.87f, wheelW * 0.35f, wheelW * 0.35f, paint);

        // body
        paint.setColor(bodyColor);
        canvas.drawRoundRect(left, top, right, bottom, bw * 0.24f, bw * 0.24f, paint);

        // body outline / shade
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.4f));
        paint.setColor(0x40000000);
        canvas.drawRoundRect(left, top, right, bottom, bw * 0.24f, bw * 0.24f, paint);
        paint.setStyle(Paint.Style.FILL);

        // side mirrors
        paint.setColor(shade(bodyColor, 0.72f));
        canvas.drawRoundRect(left - bw * 0.08f, top + bh * 0.40f,
                left + bw * 0.06f, top + bh * 0.46f, bw * 0.03f, bw * 0.03f, paint);
        canvas.drawRoundRect(right - bw * 0.06f, top + bh * 0.40f,
                right + bw * 0.08f, top + bh * 0.46f, bw * 0.03f, bw * 0.03f, paint);

        // racing stripes for the player
        if (isPlayer) {
            paint.setColor(0xE6FFFFFF);
            canvas.drawRect(cx - bw * 0.085f, top + bh * 0.07f,
                    cx - bw * 0.020f, bottom - bh * 0.07f, paint);
            canvas.drawRect(cx + bw * 0.020f, top + bh * 0.07f,
                    cx + bw * 0.085f, bottom - bh * 0.07f, paint);
        }

        // roof
        paint.setColor(shade(bodyColor, 0.70f));
        canvas.drawRoundRect(left + bw * 0.16f, top + bh * 0.29f,
                right - bw * 0.16f, top + bh * 0.66f, bw * 0.16f, bw * 0.16f, paint);

        // windshield
        paint.setColor(0xDD9FD8FF);
        canvas.drawRoundRect(left + bw * 0.21f, top + bh * 0.315f,
                right - bw * 0.21f, top + bh * 0.425f, bw * 0.10f, bw * 0.10f, paint);
        // rear window
        paint.setColor(0xCC7FB6D9);
        canvas.drawRoundRect(left + bw * 0.22f, top + bh * 0.565f,
                right - bw * 0.22f, top + bh * 0.655f, bw * 0.09f, bw * 0.09f, paint);

        // headlights
        paint.setColor(0xFFFFF3B0);
        canvas.drawRoundRect(left + bw * 0.13f, top + bh * 0.045f,
                left + bw * 0.32f, top + bh * 0.09f, bw * 0.03f, bw * 0.03f, paint);
        canvas.drawRoundRect(right - bw * 0.32f, top + bh * 0.045f,
                right - bw * 0.13f, top + bh * 0.09f, bw * 0.03f, bw * 0.03f, paint);

        // tail lights
        paint.setColor(0xFFFF5252);
        canvas.drawRoundRect(left + bw * 0.11f, bottom - bh * 0.075f,
                left + bw * 0.35f, bottom - bh * 0.035f, bw * 0.025f, bw * 0.025f, paint);
        canvas.drawRoundRect(right - bw * 0.35f, bottom - bh * 0.075f,
                right - bw * 0.11f, bottom - bh * 0.035f, bw * 0.025f, bw * 0.025f, paint);

        if (isPlayer) {
            // rear spoiler
            paint.setColor(0xFF263238);
            canvas.drawRoundRect(left - bw * 0.03f, bottom - bh * 0.025f,
                    right + bw * 0.03f, bottom - bh * 0.002f, bw * 0.02f, bw * 0.02f, paint);
            // exhaust flicker
            if (state == STATE_PLAYING && random.nextFloat() < 0.55f) {
                paint.setColor(0x99FF9800);
                float flicker = dp(4f) + random.nextFloat() * dp(5f);
                canvas.drawCircle(cx - bw * 0.16f, bottom + flicker, dp(3f), paint);
                canvas.drawCircle(cx + bw * 0.16f, bottom + flicker, dp(3f), paint);
            }
        }
    }

    private void drawParticles(Canvas canvas) {
        for (Particle p : particles) {
            int alpha = (int) (255f * Math.max(0f, p.life / p.maxLife));
            paint.setColor((p.color & 0x00FFFFFF) | (alpha << 24));
            canvas.drawCircle(p.x, p.y, p.size, paint);
        }
    }

    // ---------------------------------------------------------------- HUD & screens

    private void drawHud(Canvas canvas) {
        float margin = dp(16f);
        float top = dp(14f);
        float panelH = dp(58f);
        float panelW = Math.min(w * 0.40f, dp(160f));

        // score panel
        paint.setColor(COL_PANEL);
        canvas.drawRoundRect(margin, top, margin + panelW, top + panelH,
                dp(15f), dp(15f), paint);
        text(canvas, "SCORE", margin + dp(14f), top + dp(20f), dp(10f),
                0xFF9AA6B8, fontMedium, Paint.Align.LEFT);
        text(canvas, String.valueOf(score), margin + dp(13f), top + dp(48f), dp(25f),
                0xFFFFFFFF, fontBlack, Paint.Align.LEFT);

        // best panel
        float right = w - margin;
        paint.setColor(COL_PANEL);
        canvas.drawRoundRect(right - panelW, top, right, top + panelH,
                dp(15f), dp(15f), paint);
        text(canvas, "BEST", right - dp(14f), top + dp(20f), dp(10f),
                0xFF9AA6B8, fontMedium, Paint.Align.RIGHT);
        text(canvas, String.valueOf(Math.max(best, score)), right - dp(13f), top + dp(48f),
                dp(23f), COL_GOLD, fontBlack, Paint.Align.RIGHT);

        // coins chip
        float chipY = top + panelH + dp(12f);
        float chipW = dp(74f);
        paint.setColor(COL_PANEL);
        canvas.drawRoundRect(margin, chipY, margin + chipW, chipY + dp(30f),
                dp(15f), dp(15f), paint);
        paint.setColor(COL_GOLD);
        canvas.drawCircle(margin + dp(17f), chipY + dp(15f), dp(7.5f), paint);
        text(canvas, "x " + coins, margin + dp(30f), chipY + dp(21f), dp(13f),
                0xFFFFFFFF, fontBlack, Paint.Align.LEFT);

        // speed chip
        int kmh = (int) (speed / Math.max(1f, h) * 165f);
        paint.setColor(COL_PANEL);
        canvas.drawRoundRect(right - dp(86f), chipY, right, chipY + dp(30f),
                dp(15f), dp(15f), paint);
        text(canvas, String.format(Locale.US, "%d km/h", kmh),
                right - dp(43f), chipY + dp(21f), dp(12f), 0xFFE0E6EF, fontMedium,
                Paint.Align.CENTER);
    }

    private void drawMenu(Canvas canvas) {
        paint.setColor(0xCC060A12);
        canvas.drawRect(0f, 0f, w, h, paint);

        float titleSize = Math.min(w * 0.20f, dp(78f));
        textPaint.setShadowLayer(dp(12f), 0f, dp(5f), 0xCC000000);

        text(canvas, "PK STUDY PRESENTS", w * 0.5f, h * 0.13f, dp(11f),
                COL_GOLD, fontMedium, Paint.Align.CENTER);
        text(canvas, "CAR", w * 0.5f, h * 0.235f, titleSize,
                0xFFFFFFFF, fontBlack, Paint.Align.CENTER);
        text(canvas, "RACE", w * 0.5f, h * 0.235f + titleSize * 0.92f, titleSize,
                COL_YELLOW, fontBlack, Paint.Align.CENTER);
        textPaint.setShadowLayer(0f, 0f, 0f, 0);

        paint.setColor(0x66FFC107);
        canvas.drawRect(w * 0.5f - dp(26f), h * 0.405f, w * 0.5f + dp(26f), h * 0.405f + dp(3f), paint);

        text(canvas, "Drag to steer  •  Collect coins  •  Dodge traffic",
                w * 0.5f, h * 0.445f, dp(12.5f), 0xFFD7DEE9, fontMedium, Paint.Align.CENTER);

        text(canvas, "BEST  " + best, w * 0.5f, h * 0.49f, dp(14f),
                COL_GOLD, fontBlack, Paint.Align.CENTER);

        // pulsing start button
        float pulse = 1f + 0.025f * (float) Math.sin(time * 4.2f);
        float btnW = Math.min(w * 0.74f, dp(320f));
        float btnH = dp(62f);
        float btnX = w * 0.5f;
        float btnY = h * 0.575f;

        canvas.save();
        canvas.scale(pulse, pulse, btnX, btnY);
        paint.setColor(0x33FFC107);
        canvas.drawRoundRect(btnX - btnW * 0.5f - dp(5f), btnY - btnH * 0.5f - dp(5f),
                btnX + btnW * 0.5f + dp(5f), btnY + btnH * 0.5f + dp(5f),
                dp(36f), dp(36f), paint);
        paint.setColor(0x66424242);
        canvas.drawRoundRect(btnX - btnW * 0.5f, btnY - btnH * 0.5f + dp(4f),
                btnX + btnW * 0.5f, btnY + btnH * 0.5f + dp(4f),
                dp(32f), dp(32f), paint);
        paint.setColor(COL_YELLOW);
        canvas.drawRoundRect(btnX - btnW * 0.5f, btnY - btnH * 0.5f,
                btnX + btnW * 0.5f, btnY + btnH * 0.5f,
                dp(32f), dp(32f), paint);
        text(canvas, "TAP TO START", btnX, btnY + dp(7f), dp(19f),
                0xFF11151C, fontBlack, Paint.Align.CENTER);
        canvas.restore();

        text(canvas, "Car Race  •  v1.0  •  Java", w * 0.5f, h - dp(22f), dp(10f),
                0xFF7C8AA0, fontMedium, Paint.Align.CENTER);
    }

    private void drawPause(Canvas canvas) {
        paint.setColor(0xB8000000);
        canvas.drawRect(0f, 0f, w, h, paint);

        text(canvas, "PAUSED", w * 0.5f, h * 0.47f, dp(42f), 0xFFFFFFFF,
                fontBlack, Paint.Align.CENTER);
        int alpha = 150 + (int) (105f * (0.5f + 0.5f * Math.sin(time * 4f)));
        text(canvas, "Tap to resume", w * 0.5f, h * 0.53f, dp(15f),
                (alpha << 24) | 0x00D7DEE9, fontMedium, Paint.Align.CENTER);
    }

    private void drawGameOver(Canvas canvas) {
        paint.setColor(0xB0000000);
        canvas.drawRect(0f, 0f, w, h, paint);

        float cardW = Math.min(w * 0.86f, dp(350f));
        float cardH = dp(372f);
        float left = (w - cardW) * 0.5f;
        float top = (h - cardH) * 0.5f;
        if (top < dp(30f)) {
            top = dp(30f);
        }
        float right = left + cardW;
        float bottom = top + cardH;

        // card body
        paint.setColor(0xF2141C2B);
        canvas.drawRoundRect(left, top, right, bottom, dp(26f), dp(26f), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.5f));
        paint.setColor(0xFF2C3A52);
        canvas.drawRoundRect(left, top, right, bottom, dp(26f), dp(26f), paint);
        paint.setStyle(Paint.Style.FILL);

        textPaint.setShadowLayer(dp(12f), 0f, 0f, 0xAAFF1744);
        text(canvas, "CRASH!", w * 0.5f, top + dp(62f), dp(42f), 0xFFFF5252,
                fontBlack, Paint.Align.CENTER);
        textPaint.setShadowLayer(0f, 0f, 0f, 0);

        if (newBest) {
            text(canvas, "NEW HIGH SCORE!", w * 0.5f, top + dp(88f), dp(12f),
                    COL_YELLOW, fontBlack, Paint.Align.CENTER);
        }

        text(canvas, "SCORE", w * 0.5f, top + dp(120f), dp(11f), 0xFF9AA6B8,
                fontMedium, Paint.Align.CENTER);
        text(canvas, String.valueOf(score), w * 0.5f, top + dp(178f), dp(58f),
                0xFFFFFFFF, fontBlack, Paint.Align.CENTER);
        text(canvas, "BEST  " + best + "     •     COINS  " + coins,
                w * 0.5f, top + dp(207f), dp(13f), 0xFFD7DEE9, fontMedium,
                Paint.Align.CENTER);

        float btnW = cardW - dp(48f);
        float btnH = dp(60f);
        float btnX = w * 0.5f;
        float btnY = top + dp(252f);

        paint.setColor(0x33424242);
        canvas.drawRoundRect(btnX - btnW * 0.5f, btnY - btnH * 0.5f + dp(4f),
                btnX + btnW * 0.5f, btnY + btnH * 0.5f + dp(4f),
                dp(30f), dp(30f), paint);
        paint.setColor(COL_YELLOW);
        canvas.drawRoundRect(btnX - btnW * 0.5f, btnY - btnH * 0.5f,
                btnX + btnW * 0.5f, btnY + btnH * 0.5f,
                dp(30f), dp(30f), paint);
        text(canvas, "RACE AGAIN", btnX, btnY + dp(7f), dp(19f),
                0xFF11151C, fontBlack, Paint.Align.CENTER);

        int alpha = 140 + (int) (115f * (0.5f + 0.5f * Math.sin(time * 4.5f)));
        text(canvas, "Tap anywhere to restart", w * 0.5f, bottom - dp(72f),
                dp(12f), (alpha << 24) | 0x00D7DEE9, fontMedium, Paint.Align.CENTER);
        text(canvas, "PK STUDY  •  CAR RACE", w * 0.5f, bottom - dp(42f),
                dp(10f), 0xFF7C8AA0, fontMedium, Paint.Align.CENTER);
    }

    // ---------------------------------------------------------------- helpers

    private void text(Canvas canvas, String value, float x, float y, float sizePx,
                      int color, Typeface typeface, Paint.Align align) {
        textPaint.setTypeface(typeface);
        textPaint.setTextSize(sizePx);
        textPaint.setColor(color);
        textPaint.setTextAlign(align);
        canvas.drawText(value, x, y, textPaint);
    }

    private synchronized void playSound(int toneType, int durationMs) {
        if (tone == null || toneReleased) {
            return;
        }
        try {
            tone.startTone(toneType, durationMs);
        } catch (Exception ignored) {
        }
    }

    private float dp(float value) {
        return value * density;
    }

    private static float clamp(float value, float min, float max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }

    private static int shade(int color, float factor) {
        int r = (int) (Color.red(color) * factor);
        int g = (int) (Color.green(color) * factor);
        int b = (int) (Color.blue(color) * factor);
        return Color.rgb(Math.min(255, r), Math.min(255, g), Math.min(255, b));
    }

    // ---------------------------------------------------------------- model

    private static class Enemy {
        int lane;
        float x;
        float y;
        float w;
        float h;
        float relativeSpeed;
        int color;
    }

    private static class Coin {
        float x;
        float y;
        float phase;
    }

    private static class Particle {
        float x;
        float y;
        float vx;
        float vy;
        float size;
        float life;
        float maxLife;
        int color;
    }
}
