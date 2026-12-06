package com.pkstudy.carrace;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.util.SparseIntArray;
import android.view.DisplayCutout;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;

import java.util.Locale;

/** In-race HUD, touch driving controls, pause menu and classification screen. */
final class HudView extends View {

    interface Listener {
        void onPauseRequested();

        void onResumeRequested();

        void onRestartRequested();

        void onResetCarRequested();

        void onExitToMenuRequested();

        void onGarageRequested();

        void onCameraRequested();

        void onCameraUp();

        void onCameraDown();

        void onTiltToggled(boolean enabled);

        void onHorn();

        void onSoundToggled(boolean enabled);

        void onUiClick();
    }

    private static final int ROLE_STEER = 1;
    private static final int ROLE_GAS = 2;
    private static final int ROLE_BRAKE = 3;
    private static final int ROLE_NITRO = 4;
    private static final int ROLE_TAP_PAUSE = 5;
    private static final int ROLE_TAP_CAMERA = 6;
    private static final int ROLE_TAP_HORN = 7;
    private static final int ROLE_TAP_TILT = 8;
    private static final int ROLE_TAP_CAM_UP = 9;
    private static final int ROLE_TAP_CAM_DOWN = 10;

    private final UiKit ui;
    private final GamePrefs prefs;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final SparseIntArray roles = new SparseIntArray();
    private final RectF pauseRect = new RectF();
    private final RectF infoRect = new RectF();
    private final RectF mapRect = new RectF();
    private final RectF cameraRect = new RectF();
    private final RectF camUpRect = new RectF();
    private final RectF camDownRect = new RectF();
    private final RectF tiltRect = new RectF();
    private final RectF wheelRect = new RectF();
    private final RectF gasRect = new RectF();
    private final RectF brakeRect = new RectF();
    private final RectF nitroRect = new RectF();
    private final RectF hornRect = new RectF();
    private final RectF pauseCard = new RectF();
    private final RectF pauseResume = new RectF();
    private final RectF pauseRestart = new RectF();
    private final RectF pauseReset = new RectF();
    private final RectF pauseSound = new RectF();
    private final RectF pauseExit = new RectF();
    private final RectF resultsCard = new RectF();
    private final RectF resultsRetry = new RectF();
    private final RectF resultsGarage = new RectF();
    private final RectF resultsMenu = new RectF();
    private final int[] order = new int[5];

    private Listener listener;
    private GameSession session;
    private float[] mapPoints;
    private float mapMinX;
    private float mapMaxX;
    private float mapMinZ;
    private float mapMaxZ;

    private float density;
    private float safeLeft;
    private float safeTop;
    private float safeRight;
    private float safeBottom;

    private float displaySteer;
    private float steerLastAngle;
    private float overlayDownX;
    private float overlayDownY;
    private boolean soundOn = true;
    private boolean tiltOn = true;
    private float topSpeed;
    private int lastState = -1;
    private long finishedAt;
    private String toastText;
    private long toastUntil;

    HudView(Context context, GamePrefs prefs) {
        super(context);
        this.prefs = prefs;
        this.ui = new UiKit(context);
        this.density = context.getResources().getDisplayMetrics().density;
        soundOn = prefs.sound();
        tiltOn = prefs.tilt();
        setClickable(true);
        setFocusable(true);
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    void setTiltEnabled(boolean enabled) {
        tiltOn = enabled;
        invalidate();
    }

    void showHint(String text) {
        showToast(text);
    }

    void setSession(GameSession game) {
        session = game;
        roles.clear();
        displaySteer = 0f;
        topSpeed = 0f;
        lastState = -1;
        finishedAt = 0L;
        toastText = null;
        soundOn = prefs.sound();
        tiltOn = prefs.tilt();
        if (game != null) {
            mapPoints = game.track.minimapPoints(120);
            mapMinX = Float.MAX_VALUE;
            mapMaxX = -Float.MAX_VALUE;
            mapMinZ = Float.MAX_VALUE;
            mapMaxZ = -Float.MAX_VALUE;
            for (int i = 0; i < mapPoints.length; i += 2) {
                mapMinX = Math.min(mapMinX, mapPoints[i]);
                mapMaxX = Math.max(mapMaxX, mapPoints[i]);
                mapMinZ = Math.min(mapMinZ, mapPoints[i + 1]);
                mapMaxZ = Math.max(mapMaxZ, mapPoints[i + 1]);
            }
            lastState = game.state;
        }
        invalidate();
    }

    void crashFeedback() {
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
    }

    void finishFeedback() {
        performHapticFeedback(HapticFeedbackConstants.CONFIRM);
    }

    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            DisplayCutout cutout = insets.getDisplayCutout();
            if (cutout != null) {
                safeLeft = Math.min(cutout.getSafeInsetLeft(), ui.dp(36f));
                safeTop = Math.min(cutout.getSafeInsetTop(), ui.dp(30f));
                safeRight = Math.min(cutout.getSafeInsetRight(), ui.dp(36f));
                safeBottom = Math.min(cutout.getSafeInsetBottom(), ui.dp(20f));
            }
        }
        return super.onApplyWindowInsets(insets);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (session == null) {
            return;
        }
        updateState();
        layout();
        drawRaceHud(canvas);
        drawBoostVignette(canvas);
        drawCountdown(canvas);

        if (session.state == GameSession.STATE_FINISHED) {
            long elapsed = SystemClock.uptimeMillis() - finishedAt;
            if (elapsed > 550L) {
                drawResults(canvas, Math.min(1f, (elapsed - 550L) / 320f));
            } else {
                drawFinishFlash(canvas);
            }
        } else if (session.isPaused()) {
            drawPauseOverlay(canvas);
        }

        drawToast(canvas);
        postInvalidateOnAnimation();
    }

    private void updateState() {
        float speed = (float) session.getSpeedKmh();
        if (speed > topSpeed) {
            topSpeed = speed;
        }
        if (session.state == GameSession.STATE_FINISHED
                && lastState != GameSession.STATE_FINISHED) {
            finishedAt = SystemClock.uptimeMillis();
            finishFeedback();
        }
        lastState = session.state;
        displaySteer += (currentSteer() - displaySteer) * 0.22f;
    }

    private float currentSteer() {
        return Math.max(-1f, Math.min(1f, session.input.steer + session.input.tilt));
    }

    // ------------------------------------------------------------ layout

    private void layout() {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) {
            return;
        }
        float left = ui.dp(14f) + safeLeft;
        float right = w - ui.dp(14f) - safeRight;
        float top = ui.dp(10f) + safeTop;
        float bottom = h - ui.dp(8f) - safeBottom;

        float pauseSize = ui.dp(40f);
        pauseRect.set(left, top, left + pauseSize, top + pauseSize);

        float infoW = Math.min(ui.dp(200f), w * 0.33f);
        infoRect.set(pauseRect.right + ui.dp(7f), top,
                pauseRect.right + ui.dp(7f) + infoW, top + ui.dp(60f));

        float mapW = Math.min(ui.dp(138f), w * 0.23f);
        float mapH = Math.min(ui.dp(105f), h * 0.31f);
        mapRect.set(right - mapW, top, right, top + mapH);

        float camSize = ui.dp(36f);
        float camTop = mapRect.bottom + ui.dp(6f);
        float camGap = ui.dp(6f);
        cameraRect.set(right - camSize, camTop, right, camTop + camSize);
        camUpRect.set(cameraRect.left - camGap - camSize, camTop,
                cameraRect.left - camGap, camTop + camSize);
        camDownRect.set(camUpRect.left - camGap - camSize, camTop,
                camUpRect.left - camGap, camTop + camSize);
        tiltRect.set(camDownRect.left - camGap - camSize, camTop,
                camDownRect.left - camGap, camTop + camSize);

        float wheelR = Math.min(h * 0.225f, w * 0.105f);
        float wheelCx = left + wheelR + ui.dp(4f);
        float wheelCy = bottom - wheelR - ui.dp(1f);
        wheelRect.set(wheelCx - wheelR, wheelCy - wheelR,
                wheelCx + wheelR, wheelCy + wheelR);

        float gasR = Math.min(h * 0.104f, ui.dp(40f));
        float gasCx = right - gasR - ui.dp(1f);
        float gasCy = bottom - gasR - ui.dp(1f);
        gasRect.set(gasCx - gasR, gasCy - gasR, gasCx + gasR, gasCy + gasR);

        float brakeR = gasR * 0.82f;
        float brakeCx = gasCx - gasR * 2.35f;
        float brakeCy = bottom - brakeR - ui.dp(2f);
        brakeRect.set(brakeCx - brakeR, brakeCy - brakeR,
                brakeCx + brakeR, brakeCy + brakeR);

        float nitroR = gasR * 0.76f;
        float nitroCx = right - nitroR - ui.dp(5f);
        float nitroCy = gasCy - gasR * 2.18f;
        nitroRect.set(nitroCx - nitroR, nitroCy - nitroR,
                nitroCx + nitroR, nitroCy + nitroR);

        float hornR = gasR * 0.62f;
        float hornCx = nitroCx - nitroR - hornR - ui.dp(8f);
        float hornCy = nitroCy + gasR * 0.28f;
        hornRect.set(hornCx - hornR, hornCy - hornR,
                hornCx + hornR, hornCy + hornR);

        float pauseW = Math.min(w * 0.78f, ui.dp(560f));
        float pauseH = Math.min(h * 0.64f, ui.dp(218f));
        float pauseLeft = (w - pauseW) / 2f;
        float pauseTop = (h - pauseH) / 2f;
        pauseCard.set(pauseLeft, pauseTop, pauseLeft + pauseW, pauseTop + pauseH);
        float inner = ui.dp(18f);
        float gap = ui.dp(10f);
        float usable = pauseW - inner * 2f;
        float row1Top = pauseTop + ui.dp(86f);
        float row1H = ui.dp(37f);
        float row1W = usable - gap * 2f;
        float w1 = row1W * 0.40f;
        float w2 = row1W * 0.28f;
        float w3 = row1W - w1 - w2;
        pauseResume.set(pauseLeft + inner, row1Top,
                pauseLeft + inner + w1, row1Top + row1H);
        pauseRestart.set(pauseResume.right + gap, row1Top,
                pauseResume.right + gap + w2, row1Top + row1H);
        pauseReset.set(pauseRestart.right + gap, row1Top,
                pauseRestart.right + gap + w3, row1Top + row1H);
        float row2Top = row1Top + row1H + gap;
        float row2H = ui.dp(33f);
        float row2W = usable - gap;
        float s1 = row2W * 0.46f;
        pauseSound.set(pauseLeft + inner, row2Top,
                pauseLeft + inner + s1, row2Top + row2H);
        pauseExit.set(pauseSound.right + gap, row2Top,
                pauseSound.right + gap + row2W - s1, row2Top + row2H);

        float resultW = Math.min(w * 0.86f, ui.dp(640f));
        float resultH = Math.min(h * 0.86f, ui.dp(330f));
        float resultLeft = (w - resultW) / 2f;
        float resultTop = (h - resultH) / 2f;
        resultsCard.set(resultLeft, resultTop, resultLeft + resultW, resultTop + resultH);
        float rInner = ui.dp(18f);
        float rGap = ui.dp(9f);
        float rUsable = resultW - rInner * 2f;
        float rButtonTop = resultsCard.bottom - ui.dp(50f);
        float rButtonH = ui.dp(34f);
        float rButtonW = rUsable - rGap * 2f;
        float rw1 = rButtonW * 0.40f;
        float rw2 = rButtonW * 0.30f;
        float rw3 = rButtonW - rw1 - rw2;
        resultsRetry.set(resultLeft + rInner, rButtonTop,
                resultLeft + rInner + rw1, rButtonTop + rButtonH);
        resultsGarage.set(resultsRetry.right + rGap, rButtonTop,
                resultsRetry.right + rGap + rw2, rButtonTop + rButtonH);
        resultsMenu.set(resultsGarage.right + rGap, rButtonTop,
                resultsGarage.right + rGap + rw3, rButtonTop + rButtonH);
    }

    // ------------------------------------------------------------ race HUD

    private void drawRaceHud(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float bottom = h - safeBottom;

        // pause button
        ui.fill(canvas, pauseRect, 12f, 0x8C080D13);
        ui.paint.setStyle(Paint.Style.STROKE);
        ui.paint.setStrokeWidth(ui.dp(1f));
        ui.paint.setColor(0x30FFFFFF);
        canvas.drawRoundRect(pauseRect, ui.dp(12f), ui.dp(12f), ui.paint);
        ui.paint.setStyle(Paint.Style.FILL);
        float barW = ui.dp(3.4f);
        float barH = ui.dp(13f);
        float cx = pauseRect.centerX();
        float cy = pauseRect.centerY();
        ui.paint.setColor(0xFFF5F7FA);
        canvas.drawRoundRect(cx - ui.dp(2.2f) - barW, cy - barH / 2f,
                cx - ui.dp(2.2f), cy + barH / 2f, barW / 2f, barW / 2f, ui.paint);
        canvas.drawRoundRect(cx + ui.dp(2.2f), cy - barH / 2f,
                cx + ui.dp(2.2f) + barW, cy + barH / 2f, barW / 2f, barW / 2f, ui.paint);

        drawInfoPanel(canvas);
        drawMinimap(canvas);
        drawCameraButton(canvas);
        drawCamHeightButtons(canvas);
        drawTiltButton(canvas);
        drawSteeringWheel(canvas);
        drawPedals(canvas);
        drawSpeedometer(canvas, w, bottom);
    }

    private void drawInfoPanel(Canvas canvas) {
        ui.gradientPanel(canvas, infoRect, 13f, 0xC70A1018, 0x8C070B10, 0x2EFFFFFF);
        float x = infoRect.left + ui.dp(11f);
        float right = infoRect.right - ui.dp(10f);
        boolean free = session.mode == GameSession.MODE_FREE;
        String modeName = modeName();
        ui.spaced(canvas, modeName, x, infoRect.top + ui.dp(12f), 7.2f, 0.14f,
                0xE6FFC107, ui.medium, Paint.Align.LEFT);

        String main;
        if (free) {
            main = String.format(Locale.US, "%.2f km", session.player.odometer / 1000f);
        } else {
            main = "LAP " + session.getLap() + "/" + session.getTotalLaps();
        }
        ui.text(canvas, main, x, infoRect.top + ui.dp(31f), 16.5f,
                0xFFF5F7FA, ui.display, Paint.Align.LEFT);

        if (session.mode == GameSession.MODE_QUICK) {
            int pos = session.getPosition();
            int medal = positionColor(pos);
            ui.text(canvas, "P" + pos, right, infoRect.top + ui.dp(31f), 16.5f,
                    medal, ui.display, Paint.Align.RIGHT);
        }

        String time = "TIME " + UiKit.time(session.getRaceTime());
        ui.text(canvas, time, x, infoRect.top + ui.dp(50f), 8.6f,
                0xD9E8EEF6, ui.medium, Paint.Align.LEFT);
        if (!free) {
            String best = session.getBestLap() > 0f
                    ? "BEST " + UiKit.timePrecise(session.getBestLap())
                    : "BEST --:--";
            ui.text(canvas, best, right, infoRect.top + ui.dp(50f), 7.6f,
                    0xFFAAB6C6, ui.medium, Paint.Align.RIGHT);
        }
    }

    private void drawMinimap(Canvas canvas) {
        ui.gradientPanel(canvas, mapRect, 12f, 0xC7080E15, 0x9C05090E, 0x2EFFFFFF);
        ui.spaced(canvas, "CIRCUIT", mapRect.left + ui.dp(10f),
                mapRect.top + ui.dp(13f), 6.8f, 0.15f, 0xB3E8EEF6,
                ui.medium, Paint.Align.LEFT);

        float pad = ui.dp(9f);
        float areaLeft = mapRect.left + pad;
        float areaTop = mapRect.top + ui.dp(18f);
        float areaW = mapRect.width() - pad * 2f;
        float areaH = mapRect.height() - ui.dp(24f);
        if (mapPoints == null || areaW <= 0f || areaH <= 0f) {
            return;
        }
        float spanX = Math.max(1f, mapMaxX - mapMinX);
        float spanZ = Math.max(1f, mapMaxZ - mapMinZ);
        float scale = Math.min(areaW / spanX, areaH / spanZ);
        float offX = areaLeft + (areaW - spanX * scale) / 2f - mapMinX * scale;
        float offZ = areaTop + (areaH - spanZ * scale) / 2f - mapMinZ * scale;

        path.reset();
        for (int i = 0; i < mapPoints.length; i += 2) {
            float x = mapPoints[i] * scale + offX;
            float y = mapPoints[i + 1] * scale + offZ;
            if (i == 0) {
                path.moveTo(x, y);
            } else {
                path.lineTo(x, y);
            }
        }
        path.close();

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(ui.dp(4.4f));
        paint.setColor(0x66000000);
        canvas.drawPath(path, paint);
        paint.setStrokeWidth(ui.dp(1.5f));
        paint.setColor(0xC9E8EEF6);
        canvas.drawPath(path, paint);

        float startX = mapPoints[0] * scale + offX;
        float startY = mapPoints[1] * scale + offZ;
        paint.setColor(0xFFFFC107);
        paint.setStrokeWidth(ui.dp(2.2f));
        canvas.drawCircle(startX, startY, ui.dp(2.2f), paint);

        GameSession.Racer[] racers = session.getRacers();
        for (int i = racers.length - 1; i >= 0; i--) {
            GameSession.Racer r = racers[i];
            float x = r.x * scale + offX;
            float y = r.z * scale + offZ;
            if (r.player) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFFFFC107);
                canvas.drawCircle(x, y, ui.dp(3.8f), paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(ui.dp(1.1f));
                paint.setColor(0xFFFFFFFF);
                canvas.drawCircle(x, y, ui.dp(4.4f), paint);
                paint.setStyle(Paint.Style.FILL);
            } else {
                paint.setColor(r.spec.bodyColor);
                canvas.drawCircle(x, y, ui.dp(2.8f), paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(ui.dp(0.8f));
                paint.setColor(0x99000000);
                canvas.drawCircle(x, y, ui.dp(2.8f), paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }
    }

    private void drawCameraButton(Canvas canvas) {
        ui.fill(canvas, cameraRect, 11f, 0x8C080D13);
        ui.paint.setStyle(Paint.Style.STROKE);
        ui.paint.setStrokeWidth(ui.dp(1f));
        ui.paint.setColor(0x30FFFFFF);
        canvas.drawRoundRect(cameraRect, ui.dp(11f), ui.dp(11f), ui.paint);
        ui.paint.setStyle(Paint.Style.FILL);

        float cx = cameraRect.centerX();
        float cy = cameraRect.centerY() - ui.dp(1f);
        ui.paint.setStyle(Paint.Style.STROKE);
        ui.paint.setStrokeWidth(ui.dp(1.4f));
        ui.paint.setColor(0xFFF5F7FA);
        RectF body = new RectF(cx - ui.dp(8f), cy - ui.dp(5f),
                cx + ui.dp(8f), cy + ui.dp(5f));
        canvas.drawRoundRect(body, ui.dp(2.4f), ui.dp(2.4f), ui.paint);
        canvas.drawCircle(cx, cy, ui.dp(3.1f), ui.paint);
        ui.paint.setStyle(Paint.Style.FILL);
        String cam = cameraName();
        ui.text(canvas, cam, cameraRect.centerX(), cameraRect.bottom + ui.dp(9f),
                6.8f, 0xCCE8EEF6, ui.medium, Paint.Align.CENTER);
    }

    private void drawCamHeightButtons(Canvas canvas) {
        drawCamStep(canvas, camDownRect, false);
        drawCamStep(canvas, camUpRect, true);
        ui.text(canvas, "HEIGHT",
                (camDownRect.centerX() + camUpRect.centerX()) / 2f,
                camDownRect.bottom + ui.dp(9f), 6.2f, 0x99E8EEF6,
                ui.medium, Paint.Align.CENTER);
    }

    private void drawCamStep(Canvas canvas, RectF rect, boolean up) {
        ui.fill(canvas, rect, 11f, 0x8C080D13);
        ui.paint.setStyle(Paint.Style.STROKE);
        ui.paint.setStrokeWidth(ui.dp(1f));
        ui.paint.setColor(0x30FFFFFF);
        canvas.drawRoundRect(rect, ui.dp(11f), ui.dp(11f), ui.paint);
        ui.paint.setStyle(Paint.Style.FILL);

        float cx = rect.centerX();
        float cy = rect.centerY();
        float h = ui.dp(4.6f);
        float w = ui.dp(5.2f);
        path.reset();
        if (up) {
            path.moveTo(cx, cy - h);
            path.lineTo(cx - w, cy + h * 0.55f);
            path.lineTo(cx + w, cy + h * 0.55f);
        } else {
            path.moveTo(cx, cy + h);
            path.lineTo(cx - w, cy - h * 0.55f);
            path.lineTo(cx + w, cy - h * 0.55f);
        }
        path.close();
        ui.paint.setColor(0xFFF5F7FA);
        canvas.drawPath(path, ui.paint);
    }

    private void drawTiltButton(Canvas canvas) {
        ui.fill(canvas, tiltRect, 11f, tiltOn ? 0xB3222A12 : 0x8C080D13);
        ui.paint.setStyle(Paint.Style.STROKE);
        ui.paint.setStrokeWidth(ui.dp(tiltOn ? 1.4f : 1f));
        ui.paint.setColor(tiltOn ? 0xCCFFC107 : 0x30FFFFFF);
        canvas.drawRoundRect(tiltRect, ui.dp(11f), ui.dp(11f), ui.paint);
        ui.paint.setStyle(Paint.Style.FILL);

        float cx = tiltRect.centerX();
        float cy = tiltRect.centerY() - ui.dp(1f);
        canvas.save();
        canvas.rotate(tiltOn ? -16f : 0f, cx, cy);
        ui.paint.setStyle(Paint.Style.STROKE);
        ui.paint.setStrokeWidth(ui.dp(1.4f));
        ui.paint.setColor(tiltOn ? 0xFFFFD54F : 0xFFF5F7FA);
        RectF phone = new RectF(cx - ui.dp(5f), cy - ui.dp(8.5f),
                cx + ui.dp(5f), cy + ui.dp(8.5f));
        canvas.drawRoundRect(phone, ui.dp(2f), ui.dp(2f), ui.paint);
        ui.paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx, cy + ui.dp(6f), ui.dp(0.9f), ui.paint);
        canvas.restore();

        // Live tilt meter: the dot moves as the phone tilts, so the player can
        // see that motion steering is actually receiving sensor data.
        float trackY = tiltRect.top + ui.dp(5f);
        float trackLeft = tiltRect.left + ui.dp(7f);
        float trackRight = tiltRect.right - ui.dp(7f);
        ui.paint.setStyle(Paint.Style.STROKE);
        ui.paint.setStrokeWidth(ui.dp(1f));
        ui.paint.setColor(0x33FFFFFF);
        canvas.drawLine(trackLeft, trackY, trackRight, trackY, ui.paint);
        float tilt = tiltOn && session != null
                ? Math.max(-1f, Math.min(1f, session.input.tilt)) : 0f;
        float dotX = (trackLeft + trackRight) / 2f
                + tilt * (trackRight - trackLeft) / 2f;
        ui.paint.setStyle(Paint.Style.FILL);
        ui.paint.setColor(tiltOn ? 0xFFFFC107 : 0x66FFFFFF);
        canvas.drawCircle(dotX, trackY, ui.dp(1.8f), ui.paint);

        ui.text(canvas, tiltOn ? "TILT ON" : "TILT OFF", tiltRect.centerX(),
                tiltRect.bottom + ui.dp(9f), 6.4f,
                tiltOn ? 0xFFFFD54F : 0x99E8EEF6, ui.medium, Paint.Align.CENTER);
    }

    private void drawSteeringWheel(Canvas canvas) {
        float cx = wheelRect.centerX();
        float cy = wheelRect.centerY();
        float r = wheelRect.width() / 2f;

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx, cy, r * 1.12f,
                0x99101721, 0x44060A0F, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r * 1.1f, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(ui.dp(1f));
        paint.setColor(0x2EFFFFFF);
        canvas.drawCircle(cx, cy, r * 1.1f, paint);

        paint.setStrokeWidth(ui.dp(11f));
        paint.setColor(0xE0121A23);
        canvas.drawCircle(cx, cy, r * 0.78f, paint);
        paint.setStrokeWidth(ui.dp(1.5f));
        paint.setColor(0x55FFFFFF);
        canvas.drawCircle(cx, cy, r * 0.84f, paint);

        canvas.save();
        canvas.rotate((float) Math.toDegrees(displaySteer) * 1.15f, cx, cy);
        paint.setStrokeWidth(ui.dp(6.5f));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(0xFFE8EEF6);
        canvas.drawLine(cx, cy - r * 0.78f, cx, cy - r * 0.20f, paint);
        float angle = (float) Math.toRadians(120f);
        float dx = (float) Math.cos(angle) * r * 0.68f;
        float dy = (float) Math.sin(angle) * r * 0.68f;
        canvas.drawLine(cx, cy, cx - dx, cy - dy, paint);
        canvas.drawLine(cx, cy, cx + dx, cy - dy, paint);
        paint.setStrokeCap(Paint.Cap.BUTT);

        ui.fill(canvas, new RectF(cx - r * 0.17f, cy - r * 0.17f,
                cx + r * 0.17f, cy + r * 0.17f), 20f, 0xFF1B2530);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(ui.dp(1.2f));
        paint.setColor(0x66FFC107);
        canvas.drawCircle(cx, cy, r * 0.17f, paint);
        canvas.restore();

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x99FFC107);
        canvas.drawCircle(cx, cy - r * 0.98f, ui.dp(2.4f), paint);
        ui.spaced(canvas, tiltOn ? "TILT ACTIVE" : "DRAG TO STEER",
                cx, cy + r * 0.55f, 6.6f, 0.12f,
                0x99E8EEF6, ui.medium, Paint.Align.CENTER);
    }

    private void drawPedals(Canvas canvas) {
        drawPedal(canvas, gasRect, "GAS", 0xFF23E37A, session.input.gas, 0);
        drawPedal(canvas, brakeRect, "BRAKE", 0xFFFF5252, session.input.brake, 1);
        drawNitro(canvas);
        drawHorn(canvas);
    }

    private void drawPedal(Canvas canvas, RectF rect, String label, int color,
                           boolean pressed, int icon) {
        float cx = rect.centerX();
        float cy = rect.centerY();
        float r = rect.width() / 2f;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx, cy - r * 0.2f, r * 1.15f,
                ui.withAlpha(color, pressed ? 0.44f : 0.24f),
                ui.withAlpha(color, pressed ? 0.18f : 0.07f), Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(ui.dp(pressed ? 2.2f : 1.2f));
        paint.setColor(ui.withAlpha(color, pressed ? 0.95f : 0.55f));
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.FILL);

        if (icon == 0) {
            paint.setColor(ui.withAlpha(color, 0.9f));
            Path arrow = path;
            arrow.reset();
            arrow.moveTo(cx, cy - ui.dp(17f));
            arrow.lineTo(cx - ui.dp(7f), cy - ui.dp(7f));
            arrow.lineTo(cx + ui.dp(7f), cy - ui.dp(7f));
            arrow.close();
            canvas.drawPath(arrow, paint);
        } else {
            paint.setColor(ui.withAlpha(color, 0.9f));
            canvas.drawRect(cx - ui.dp(6f), cy - ui.dp(15f),
                    cx + ui.dp(6f), cy - ui.dp(11f), paint);
            canvas.drawRect(cx - ui.dp(6f), cy - ui.dp(6f),
                    cx + ui.dp(6f), cy - ui.dp(2f), paint);
        }
        ui.text(canvas, label, cx, cy + ui.dp(12f), label.length() > 4 ? 8.2f : 9.2f,
                0xFFF5F7FA, ui.display, Paint.Align.CENTER);
    }

    private void drawNitro(Canvas canvas) {
        float cx = nitroRect.centerX();
        float cy = nitroRect.centerY();
        float r = nitroRect.width() / 2f;
        boolean active = session.input.nitro;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx, cy - r * 0.2f, r * 1.2f,
                ui.withAlpha(UiKit.CYAN, active ? 0.40f : 0.18f),
                ui.withAlpha(UiKit.CYAN, active ? 0.12f : 0.04f), Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(ui.dp(active ? 2f : 1.2f));
        paint.setColor(ui.withAlpha(UiKit.CYAN, active ? 0.95f : 0.55f));
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(ui.withAlpha(UiKit.CYAN, 0.95f));
        Path bolt = path;
        bolt.reset();
        bolt.moveTo(cx + ui.dp(1f), cy - ui.dp(12f));
        bolt.lineTo(cx - ui.dp(7f), cy + ui.dp(1f));
        bolt.lineTo(cx - ui.dp(1f), cy + ui.dp(1f));
        bolt.lineTo(cx - ui.dp(3f), cy + ui.dp(12f));
        bolt.lineTo(cx + ui.dp(7f), cy - ui.dp(2f));
        bolt.lineTo(cx + ui.dp(1f), cy - ui.dp(2f));
        bolt.close();
        canvas.drawPath(bolt, paint);
        ui.text(canvas, "N2O", cx, cy + r * 0.72f, 7.4f,
                0xFFF5F7FA, ui.display, Paint.Align.CENTER);
    }

    private void drawHorn(Canvas canvas) {
        float cx = hornRect.centerX();
        float cy = hornRect.centerY();
        float r = hornRect.width() / 2f;
        ui.fill(canvas, hornRect, 30f, 0x8C0B1119);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(ui.dp(1f));
        paint.setColor(0x44FFC107);
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStrokeWidth(ui.dp(1.5f));
        paint.setColor(0xFFFFD54F);
        Path horn = path;
        horn.reset();
        horn.moveTo(cx - ui.dp(7f), cy - ui.dp(4f));
        horn.lineTo(cx - ui.dp(2f), cy - ui.dp(4f));
        horn.lineTo(cx + ui.dp(4f), cy - ui.dp(9f));
        horn.lineTo(cx + ui.dp(4f), cy + ui.dp(9f));
        horn.lineTo(cx - ui.dp(2f), cy + ui.dp(4f));
        horn.lineTo(cx - ui.dp(7f), cy + ui.dp(4f));
        horn.close();
        canvas.drawPath(horn, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(ui.dp(1.3f));
        canvas.drawArc(new RectF(cx + ui.dp(1f), cy - ui.dp(7f),
                cx + ui.dp(12f), cy + ui.dp(7f)), -54f, 108f, false, paint);
        paint.setStyle(Paint.Style.FILL);
        ui.text(canvas, "HORN", cx, hornRect.bottom + ui.dp(8f), 6.4f,
                0xCCE8EEF6, ui.medium, Paint.Align.CENTER);
    }

    private void drawSpeedometer(Canvas canvas, float w, float bottom) {
        float cx = w / 2f;
        float cy = bottom - ui.dp(8f);
        float r = Math.min(ui.dp(58f), w * 0.085f);
        float speed = (float) session.getSpeedKmh();
        float fraction = Math.min(1f, speed / 260f);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(ui.dp(5f));
        paint.setStrokeCap(Paint.Cap.ROUND);
        RectF arc = new RectF(cx - r, cy - r, cx + r, cy + r);
        paint.setColor(0x59000000);
        canvas.drawArc(arc, 200f, 140f, false, paint);
        int segments = 24;
        float step = 140f / segments;
        for (int i = 0; i < segments; i++) {
            float t = (i + 0.5f) / segments;
            paint.setColor(t <= fraction ? gaugeColor(t) : 0x33FFFFFF);
            canvas.drawArc(arc, 200f + step * i, step - 1.4f, false, paint);
        }
        paint.setStrokeCap(Paint.Cap.BUTT);

        textPaint.setTypeface(ui.display);
        textPaint.setTextSize(ui.dp(33f));
        textPaint.setColor(0xFFF5F7FA);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setShadowLayer(ui.dp(6f), 0f, ui.dp(2f), 0xAA000000);
        canvas.drawText(String.valueOf(Math.round(speed)), cx, cy - ui.dp(24f), textPaint);
        textPaint.clearShadowLayer();
        ui.text(canvas, "km/h", cx, cy - ui.dp(11f), 7.6f,
                0xCCE8EEF6, ui.medium, Paint.Align.CENTER);

        int gear = session.getGear();
        String gearText = gear < 0 ? "R" : (gear == 0 ? "N" : "G" + gear);
        ui.text(canvas, gearText, cx - r - ui.dp(15f), cy - ui.dp(4f),
                10f, 0xFFFFC107, ui.display, Paint.Align.CENTER);

        float barW = ui.dp(5f);
        float barH = ui.dp(34f);
        float barX = cx + r + ui.dp(11f);
        float barTop = cy - barH;
        ui.text(canvas, "N2O", barX + barW / 2f, barTop - ui.dp(4f), 5.8f,
                0x99E8EEF6, ui.medium, Paint.Align.CENTER);
        ui.fill(canvas, new RectF(barX, barTop, barX + barW, cy), 2.5f, 0x4D000000);
        float nitro = Math.min(1f, session.getNitro() / 100f);
        ui.fill(canvas, new RectF(barX, cy - barH * nitro, barX + barW, cy),
                2.5f, session.isBoosting() ? 0xFFFFFFFF : UiKit.CYAN);
    }

    private void drawBoostVignette(Canvas canvas) {
        if (!session.isBoosting()) {
            return;
        }
        float w = getWidth();
        float h = getHeight();
        float pulse = 0.55f + 0.25f * (float) Math.sin(SystemClock.uptimeMillis() * 0.02f);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0f, 0f, w * 0.22f, 0f,
                ui.withAlpha(UiKit.CYAN, 0.28f * pulse), 0x00000000, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, w * 0.22f, h, paint);
        paint.setShader(new LinearGradient(w, 0f, w * 0.78f, 0f,
                ui.withAlpha(UiKit.CYAN, 0.28f * pulse), 0x00000000, Shader.TileMode.CLAMP));
        canvas.drawRect(w * 0.78f, 0f, w, h, paint);
        paint.setShader(null);
    }

    private void drawCountdown(Canvas canvas) {
        if (session.state == GameSession.STATE_COUNTDOWN) {
            float countdown = session.getCountdown();
            int number = Math.max(1, (int) Math.ceil(countdown));
            float phase = Math.max(0f, Math.min(1f, countdown - (number - 1)));
            float scale = 1.0f + 0.24f * (1f - phase);
            float alpha = 0.30f + 0.70f * (1f - phase);
            textPaint.setTypeface(ui.display);
            textPaint.setTextSize(ui.dp(84f) * scale);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setColor(ui.withAlpha(0xFFFFC107, alpha));
            textPaint.setShadowLayer(ui.dp(18f), 0f, ui.dp(4f), 0xCC000000);
            canvas.drawText(String.valueOf(number), getWidth() / 2f,
                    getHeight() * 0.47f, textPaint);
            textPaint.clearShadowLayer();
            ui.spaced(canvas, "GET READY", getWidth() / 2f,
                    getHeight() * 0.47f + ui.dp(34f), 9f, 0.28f,
                    0xB3E8EEF6, ui.medium, Paint.Align.CENTER);
            ui.spaced(canvas, tiltOn ? "HOLD STILL - TILT TO STEER"
                            : "DRAG THE WHEEL TO STEER",
                    getWidth() / 2f, getHeight() * 0.47f + ui.dp(52f),
                    7.2f, 0.18f, tiltOn ? 0xCCFFD54F : 0x99E8EEF6,
                    ui.medium, Paint.Align.CENTER);
        } else if (session.getGoFlash() > 0f) {
            float t = Math.min(1f, session.getGoFlash() / 1.2f);
            ui.text(canvas, "GO!", getWidth() / 2f, getHeight() * 0.47f,
                    72f * (0.9f + 0.2f * (1f - t)), ui.withAlpha(0xFF23E37A, t),
                    ui.display, Paint.Align.CENTER);
        }
    }

    private void drawFinishFlash(Canvas canvas) {
        long elapsed = SystemClock.uptimeMillis() - finishedAt;
        float alpha = Math.max(0f, 1f - elapsed / 550f);
        ui.text(canvas, "FINISH", getWidth() / 2f, getHeight() * 0.44f,
                46f, ui.withAlpha(0xFFFFC107, alpha), ui.display, Paint.Align.CENTER);
        ui.spaced(canvas, "P" + session.getPlayerFinishPosition(), getWidth() / 2f,
                getHeight() * 0.44f + ui.dp(31f), 14f, 0.18f,
                ui.withAlpha(0xFFF5F7FA, alpha), ui.display, Paint.Align.CENTER);
    }

    private void drawToast(Canvas canvas) {
        if (toastText == null || SystemClock.uptimeMillis() > toastUntil) {
            return;
        }
        float w = getWidth();
        float textSize = 9.5f;
        float tw = ui.measure(toastText, textSize, ui.medium);
        float pad = ui.dp(16f);
        RectF pill = new RectF(w / 2f - tw / 2f - pad,
                safeTop + ui.dp(16f), w / 2f + tw / 2f + pad,
                safeTop + ui.dp(16f) + ui.dp(28f));
        ui.panel(canvas, pill, 14f, 0xD9080E15, 0x44FFFFFF, 1f);
        ui.text(canvas, toastText, w / 2f, pill.centerY() + ui.dp(3.5f),
                textSize, 0xFFF5F7FA, ui.medium, Paint.Align.CENTER);
    }

    // ------------------------------------------------------------ overlays

    private void drawPauseOverlay(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xC7080C12);
        canvas.drawRect(0f, 0f, w, h, paint);
        ui.gradientPanel(canvas, pauseCard, 20f, 0xF20C131C, 0xF2080D14, 0x66FFC107);

        ui.spaced(canvas, "PK STUDY  •  CAR RACE", pauseCard.centerX(),
                pauseCard.top + ui.dp(22f), 7.4f, 0.22f, 0xB3FFC107,
                ui.medium, Paint.Align.CENTER);
        ui.text(canvas, "PAUSED", pauseCard.centerX(), pauseCard.top + ui.dp(55f),
                30f, 0xFFF5F7FA, ui.display, Paint.Align.CENTER);
        String stats = "TIME " + UiKit.time(session.getRaceTime())
                + "     BEST " + (session.getBestLap() > 0f
                ? UiKit.timePrecise(session.getBestLap()) : "--:--")
                + "     SPEED " + Math.round(session.getSpeedKmh()) + " km/h";
        ui.text(canvas, stats, pauseCard.centerX(), pauseCard.top + ui.dp(72f),
                8.4f, 0xFFAAB6C6, ui.medium, Paint.Align.CENTER);

        ui.primaryButton(canvas, pauseResume, "RESUME");
        ui.ghostButton(canvas, pauseRestart, "RESTART", 0xFFF5F7FA);
        ui.ghostButton(canvas, pauseReset, "RESET CAR", 0xFFF5F7FA);
        ui.ghostButton(canvas, pauseSound, soundOn ? "SOUND ON" : "SOUND OFF",
                soundOn ? UiKit.GREEN : 0xFFFF8A80);
        ui.dangerButton(canvas, pauseExit, "EXIT TO MENU");

        ui.text(canvas, "TOUCH RESUME TO CONTINUE", pauseCard.centerX(),
                pauseCard.bottom - ui.dp(9f), 6.6f, 0x66E8EEF6,
                ui.medium, Paint.Align.CENTER);
    }

    private void drawResults(Canvas canvas, float alpha) {
        float w = getWidth();
        float h = getHeight();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(ui.withAlpha(0xFF05080C, 0.88f * alpha));
        canvas.drawRect(0f, 0f, w, h, paint);

        float cardAlpha = alpha;
        ui.gradientPanel(canvas, resultsCard, 20f,
                ui.withAlpha(0xFF0D151F, cardAlpha), ui.withAlpha(0xFF070C12, cardAlpha),
                ui.withAlpha(0xFFFFC107, 0.42f * alpha));

        float left = resultsCard.left + ui.dp(20f);
        float right = resultsCard.right - ui.dp(20f);
        ui.spaced(canvas, "RACE COMPLETE", left, resultsCard.top + ui.dp(24f),
                7.4f, 0.2f, ui.withAlpha(0xFFFFC107, alpha),
                ui.medium, Paint.Align.LEFT);
        ui.text(canvas, modeName(), left, resultsCard.top + ui.dp(43f),
                17f, ui.withAlpha(0xFFF5F7FA, alpha), ui.display, Paint.Align.LEFT);

        int pos = session.getPlayerFinishPosition();
        if (pos <= 0) {
            pos = session.getPosition();
        }
        ui.text(canvas, "P" + pos, right, resultsCard.top + ui.dp(62f),
                40f, ui.withAlpha(positionColor(pos), alpha), ui.display,
                Paint.Align.RIGHT);
        ui.text(canvas, positionLabel(pos), right, resultsCard.top + ui.dp(22f),
                7.4f, ui.withAlpha(0xFFAAB6C6, alpha), ui.medium, Paint.Align.RIGHT);

        float statsTop = resultsCard.top + ui.dp(76f);
        drawResultStat(canvas, left, statsTop, "TOTAL TIME",
                UiKit.timePrecise(session.getPlayerFinishTime() > 0f
                        ? session.getPlayerFinishTime() : session.getRaceTime()), alpha);
        drawResultStat(canvas, left + resultsCard.width() * 0.30f, statsTop,
                "BEST LAP", session.getBestLap() > 0f
                        ? UiKit.timePrecise(session.getBestLap()) : "--:--", alpha);
        drawResultStat(canvas, left + resultsCard.width() * 0.55f, statsTop,
                "TOP SPEED", Math.round(topSpeed) + " km/h", alpha);
        if (session.isNewRecord()) {
            float badgeW = ui.dp(96f);
            RectF badge = new RectF(left, resultsCard.top + ui.dp(49f),
                    left + badgeW, resultsCard.top + ui.dp(66f));
            ui.fill(canvas, badge, 8f, ui.withAlpha(0x33FFC107, alpha));
            ui.text(canvas, "NEW BEST", badge.centerX(), badge.centerY() + ui.dp(3f),
                    7.6f, ui.withAlpha(0xFFFFD54F, alpha), ui.display, Paint.Align.CENTER);
        }

        float tableTop = resultsCard.top + ui.dp(112f);
        float rowH = ui.dp(21f);
        ui.text(canvas, "POS", left, tableTop, 6.8f,
                ui.withAlpha(0xFF9AA8B8, alpha), ui.medium, Paint.Align.LEFT);
        ui.text(canvas, "DRIVER", left + ui.dp(48f), tableTop, 6.8f,
                ui.withAlpha(0xFF9AA8B8, alpha), ui.medium, Paint.Align.LEFT);
        ui.text(canvas, "VEHICLE", left + resultsCard.width() * 0.42f, tableTop,
                6.8f, ui.withAlpha(0xFF9AA8B8, alpha), ui.medium, Paint.Align.LEFT);
        ui.text(canvas, "TIME", right, tableTop, 6.8f,
                ui.withAlpha(0xFF9AA8B8, alpha), ui.medium, Paint.Align.RIGHT);

        int count = buildOrder();
        for (int i = 0; i < count; i++) {
            GameSession.Racer r = session.getRacers()[order[i]];
            float y = tableTop + rowH * (i + 1) + ui.dp(4f);
            int rank = i + 1;
            paint.setColor(ui.withAlpha(rank == 1 ? 0xFFFFC107
                    : (rank == 2 ? 0xFFCFD8DC : (rank == 3 ? 0xFFC67A3A : 0xFF66717E)), alpha));
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(left + ui.dp(4f), y - ui.dp(3f), ui.dp(2.2f), paint);
            ui.text(canvas, String.valueOf(rank), left + ui.dp(13f), y,
                    8.2f, ui.withAlpha(0xFFF5F7FA, alpha), ui.display, Paint.Align.LEFT);
            ui.text(canvas, r.player ? r.name + " (YOU)" : r.name,
                    left + ui.dp(48f), y, 9.2f,
                    ui.withAlpha(r.player ? 0xFFFFD54F : 0xFFE8EEF6, alpha),
                    r.player ? ui.condensed : ui.medium, Paint.Align.LEFT);
            ui.text(canvas, r.spec.name + "  •  " + r.spec.className,
                    left + resultsCard.width() * 0.42f, y, 8.2f,
                    ui.withAlpha(0xFFAAB6C6, alpha), ui.regular, Paint.Align.LEFT);
            ui.text(canvas, racerTimeText(r, i == 0), right, y, 8.6f,
                    ui.withAlpha(0xFFE8EEF6, alpha), ui.medium, Paint.Align.RIGHT);
        }

        ui.primaryButton(canvas, resultsRetry, "RETRY");
        ui.ghostButton(canvas, resultsGarage, "GARAGE", 0xFFF5F7FA);
        ui.ghostButton(canvas, resultsMenu, "MENU", 0xFFF5F7FA);
    }

    private void drawResultStat(Canvas canvas, float x, float y, String label,
                                String value, float alpha) {
        ui.text(canvas, label, x, y, 6.8f,
                ui.withAlpha(0xFF9AA8B8, alpha), ui.medium, Paint.Align.LEFT);
        ui.text(canvas, value, x, y + ui.dp(15f), 13f,
                ui.withAlpha(0xFFF5F7FA, alpha), ui.display, Paint.Align.LEFT);
    }

    private int buildOrder() {
        GameSession.Racer[] racers = session.getRacers();
        int count = racers.length;
        for (int i = 0; i < count; i++) {
            order[i] = i;
        }
        for (int i = 1; i < count; i++) {
            int key = order[i];
            int j = i - 1;
            while (j >= 0 && racerBetter(key, order[j])) {
                order[j + 1] = order[j];
                j--;
            }
            order[j + 1] = key;
        }
        return count;
    }

    private boolean racerBetter(int a, int b) {
        GameSession.Racer ra = session.getRacers()[a];
        GameSession.Racer rb = session.getRacers()[b];
        if (ra.finished && rb.finished) {
            if (ra.finishPosition != rb.finishPosition) {
                return ra.finishPosition < rb.finishPosition;
            }
            return ra.finishTime < rb.finishTime;
        }
        if (ra.finished != rb.finished) {
            return ra.finished;
        }
        return ra.totalProgress(session.track.length) > rb.totalProgress(session.track.length);
    }

    private String racerTimeText(GameSession.Racer racer, boolean leader) {
        if (racer.finished) {
            return UiKit.timePrecise(racer.finishTime);
        }
        if (leader) {
            return "LEADER";
        }
        float leaderTotal = session.getRacers()[order[0]]
                .totalProgress(session.track.length);
        float total = racer.totalProgress(session.track.length);
        float gap = Math.max(0f, leaderTotal - total);
        float speed = Math.max(16f, session.player.speed > 1f
                ? session.player.speed : racer.spec.maxSpeed * 0.7f);
        return String.format(Locale.US, "+%.1fs", gap / speed);
    }

    // ------------------------------------------------------------ input

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (session == null) {
            return super.onTouchEvent(event);
        }
        layout();

        boolean resultsVisible = session.state == GameSession.STATE_FINISHED
                && SystemClock.uptimeMillis() - finishedAt > 700L;
        if (session.isPaused() || resultsVisible) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                overlayDownX = event.getX();
                overlayDownY = event.getY();
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                float x = event.getX();
                float y = event.getY();
                if (Math.abs(x - overlayDownX) < ui.dp(40f)
                        && Math.abs(y - overlayDownY) < ui.dp(40f)) {
                    if (session.isPaused()) {
                        handlePauseTap(x, y);
                    } else {
                        handleResultsTap(x, y);
                    }
                }
                return true;
            }
            return true;
        }

        int action = event.getActionMasked();
        int pointerIndex = event.getActionIndex();
        int pointerId = event.getPointerId(pointerIndex);
        float x = event.getX(pointerIndex);
        float y = event.getY(pointerIndex);

        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            int role = ROLE_STEER;
            if (pauseRect.contains(x, y)) {
                role = ROLE_TAP_PAUSE;
            } else if (cameraRect.contains(x, y)) {
                role = ROLE_TAP_CAMERA;
            } else if (camUpRect.contains(x, y)) {
                role = ROLE_TAP_CAM_UP;
            } else if (camDownRect.contains(x, y)) {
                role = ROLE_TAP_CAM_DOWN;
            } else if (tiltRect.contains(x, y)) {
                role = ROLE_TAP_TILT;
            } else if (hornRect.contains(x, y)) {
                role = ROLE_TAP_HORN;
            } else if (gasRect.contains(x, y)) {
                role = ROLE_GAS;
                session.input.gas = true;
            } else if (brakeRect.contains(x, y)) {
                role = ROLE_BRAKE;
                session.input.brake = true;
            } else if (nitroRect.contains(x, y)) {
                role = ROLE_NITRO;
                session.input.nitro = true;
            } else {
                float dx = x - wheelRect.centerX();
                float dy = y - wheelRect.centerY();
                float radius = wheelRect.width() * 0.5f;
                if (dx * dx + dy * dy > radius * radius * 1.44f) {
                    return true;
                }
                role = ROLE_STEER;
                steerLastAngle = (float) Math.atan2(dy, dx);
            }
            roles.put(pointerId, role);
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            return true;
        }

        if (action == MotionEvent.ACTION_MOVE) {
            for (int h = 0; h < event.getPointerCount(); h++) {
                int id = event.getPointerId(h);
                if (roles.get(id, 0) != ROLE_STEER) {
                    continue;
                }
                float px = event.getX(h);
                float py = event.getY(h);
                float dx = px - wheelRect.centerX();
                float dy = py - wheelRect.centerY();
                float angle = (float) Math.atan2(dy, dx);
                float delta = angle - steerLastAngle;
                while (delta > Math.PI) {
                    delta -= Math.PI * 2f;
                }
                while (delta < -Math.PI) {
                    delta += Math.PI * 2f;
                }
                delta = Math.max(-0.32f, Math.min(0.32f, delta));
                steerLastAngle = angle;
                float steering = session.input.steer + delta / 1.6f;
                steering = Math.max(-1f, Math.min(1f, steering));
                session.input.steer = steering;
            }
            return true;
        }

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP
                || action == MotionEvent.ACTION_CANCEL) {
            if (action == MotionEvent.ACTION_CANCEL) {
                roles.clear();
                session.input.steer = 0f;
                session.input.gas = false;
                session.input.brake = false;
                session.input.nitro = false;
                return true;
            }
            int role = roles.get(pointerId, 0);
            roles.delete(pointerId);
            if (role == ROLE_TAP_PAUSE) {
                click();
                listener.onPauseRequested();
                return true;
            }
            if (role == ROLE_TAP_CAMERA) {
                click();
                listener.onCameraRequested();
                showToast("CAMERA: " + cameraName());
                return true;
            }
            if (role == ROLE_TAP_CAM_UP) {
                click();
                listener.onCameraUp();
                return true;
            }
            if (role == ROLE_TAP_CAM_DOWN) {
                click();
                listener.onCameraDown();
                return true;
            }
            if (role == ROLE_TAP_TILT) {
                click();
                tiltOn = !tiltOn;
                showToast(tiltOn ? "TILT STEERING ON - HOLD PHONE LEVEL"
                        : "TILT STEERING OFF");
                if (listener != null) {
                    listener.onTiltToggled(tiltOn);
                }
                invalidate();
                return true;
            }
            if (role == ROLE_TAP_HORN) {
                click();
                listener.onHorn();
                return true;
            }
            refreshHoldFlags();
            return true;
        }
        return true;
    }

    private void handlePauseTap(float x, float y) {
        if (pauseResume.contains(x, y)) {
            click();
            listener.onResumeRequested();
        } else if (pauseRestart.contains(x, y)) {
            click();
            listener.onRestartRequested();
        } else if (pauseReset.contains(x, y)) {
            click();
            listener.onResetCarRequested();
            showToast("CAR RESET TO TRACK");
        } else if (pauseSound.contains(x, y)) {
            click();
            soundOn = !soundOn;
            prefs.setSound(soundOn);
            listener.onSoundToggled(soundOn);
            showToast(soundOn ? "SOUND ON" : "SOUND OFF");
        } else if (pauseExit.contains(x, y)) {
            click();
            listener.onExitToMenuRequested();
        }
    }

    private void handleResultsTap(float x, float y) {
        if (resultsRetry.contains(x, y)) {
            click();
            listener.onRestartRequested();
        } else if (resultsGarage.contains(x, y)) {
            click();
            listener.onGarageRequested();
        } else if (resultsMenu.contains(x, y)) {
            click();
            listener.onExitToMenuRequested();
        }
    }

    private void refreshHoldFlags() {
        boolean gas = false;
        boolean brake = false;
        boolean nitro = false;
        boolean steering = false;
        for (int i = 0; i < roles.size(); i++) {
            int role = roles.valueAt(i);
            if (role == ROLE_GAS) {
                gas = true;
            } else if (role == ROLE_BRAKE) {
                brake = true;
            } else if (role == ROLE_NITRO) {
                nitro = true;
            } else if (role == ROLE_STEER) {
                steering = true;
            }
        }
        session.input.gas = gas;
        session.input.brake = brake;
        session.input.nitro = nitro;
        if (!steering) {
            session.input.steer = 0f;
        }
    }

    void releaseControls() {
        roles.clear();
        if (session != null) {
            session.input.reset();
        }
        displaySteer = 0f;
    }

    private void click() {
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        if (listener != null) {
            listener.onUiClick();
        }
    }

    private void showToast(String text) {
        toastText = text;
        toastUntil = SystemClock.uptimeMillis() + 1400L;
    }

    // ------------------------------------------------------------ helpers

    private String modeName() {
        if (session == null) {
            return "";
        }
        switch (session.mode) {
            case GameSession.MODE_TIME:
                return "TIME TRIAL";
            case GameSession.MODE_FREE:
                return "FREE DRIVE";
            default:
                return "QUICK RACE";
        }
    }

    private String cameraName() {
        if (session == null) {
            return "CHASE";
        }
        switch (session.getCameraMode()) {
            case GameSession.CAMERA_HOOD:
                return "HOOD";
            case GameSession.CAMERA_DRONE:
                return "DRONE";
            default:
                return "CHASE";
        }
    }

    private static int positionColor(int pos) {
        if (pos == 1) {
            return 0xFFFFC107;
        }
        if (pos == 2) {
            return 0xFFCFD8DC;
        }
        if (pos == 3) {
            return 0xFFC67A3A;
        }
        return 0xFF8C98A6;
    }

    private static String positionLabel(int pos) {
        if (pos == 1) {
            return "VICTORY";
        }
        if (pos == 2) {
            return "PODIUM";
        }
        if (pos == 3) {
            return "PODIUM";
        }
        return "RACE FINISHED";
    }

    private static int gaugeColor(float t) {
        if (t < 0.5f) {
            return UiKit.blend(0xFF00E5FF, 0xFF76FF03, t / 0.5f);
        }
        if (t < 0.8f) {
            return UiKit.blend(0xFF76FF03, 0xFFFFEB3B, (t - 0.5f) / 0.3f);
        }
        return UiKit.blend(0xFFFFEB3B, 0xFFFF1744, (t - 0.8f) / 0.2f);
    }
}
