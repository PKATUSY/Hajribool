package com.pkstudy.carrace;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.view.DisplayCutout;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;

import java.util.Locale;

/** Showroom main menu, garage, settings and race-mode selection. */
final class MenuView extends View {

    interface Listener {
        void onStartRace(int mode);

        void onExitApp();

        void onShowroomSelection(int vehicle, int driver);

        void onSoundToggled(boolean enabled);

        void onUiClick();
    }

    private static final int STATE_MAIN = 0;
    private static final int STATE_MODES = 1;
    private static final int STATE_GARAGE = 2;
    private static final int STATE_SETTINGS = 3;
    private static final int STATE_EXIT = 4;

    private final UiKit ui;
    private final GamePrefs prefs;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF raceButton = new RectF();
    private final RectF garageButton = new RectF();
    private final RectF settingsButton = new RectF();
    private final RectF exitButton = new RectF();
    private final RectF backRect = new RectF();
    private final RectF[] modeCards = {new RectF(), new RectF(), new RectF()};
    private final RectF[] vehicleCards = {new RectF(), new RectF(), new RectF(), new RectF()};
    private final RectF[] driverCards = {new RectF(), new RectF(), new RectF()};
    private final RectF garageStats = new RectF();
    private final RectF settingsCard = new RectF();
    private final RectF soundRow = new RectF();
    private final RectF tiltRow = new RectF();
    private final RectF tiltFlipChip = new RectF();
    private final RectF cameraRow = new RectF();
    private final RectF[] cameraChips = {new RectF(), new RectF(), new RectF()};
    private final RectF resetRow = new RectF();
    private final RectF clearRecordsButton = new RectF();
    private final RectF exitCard = new RectF();
    private final RectF exitYes = new RectF();
    private final RectF exitNo = new RectF();

    private Listener listener;
    private int state = STATE_MAIN;
    private int selectedVehicle;
    private int selectedDriver;
    private boolean soundOn;
    private boolean tiltOn;
    private boolean tiltInvertOn;
    private int cameraMode;
    private float safeBottom;
    private float safeLeft;
    private float safeTop;
    private float safeRight;
    private float menuLeft;
    private float menuTop;
    private float edgeRight;
    private float sheetLeft;
    private float downX;
    private float downY;
    private long lastFrame;
    private float clock;
    private String toastText;
    private long toastUntil;

    MenuView(Context context, GamePrefs prefs) {
        super(context);
        this.prefs = prefs;
        this.ui = new UiKit(context);
        refreshFromPrefs();
        setClickable(true);
        setFocusable(true);
        lastFrame = System.nanoTime();
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            DisplayCutout cutout = insets.getDisplayCutout();
            if (cutout != null) {
                safeLeft = Math.min(cutout.getSafeInsetLeft(), ui.dp(40f));
                safeTop = Math.min(cutout.getSafeInsetTop(), ui.dp(30f));
                safeRight = Math.min(cutout.getSafeInsetRight(), ui.dp(40f));
                safeBottom = Math.min(cutout.getSafeInsetBottom(), ui.dp(20f));
            }
        }
        return super.onApplyWindowInsets(insets);
    }

    void refreshFromPrefs() {
        selectedVehicle = prefs.vehicle();
        selectedDriver = prefs.driver();
        soundOn = prefs.sound();
        tiltOn = prefs.tilt();
        tiltInvertOn = prefs.tiltInvert();
        cameraMode = prefs.camera();
        invalidate();
    }

    void showMain() {
        state = STATE_MAIN;
        refreshFromPrefs();
        if (listener != null) {
            listener.onShowroomSelection(selectedVehicle, selectedDriver);
        }
        notifyBias();
        invalidate();
    }

    void showGarage() {
        state = STATE_GARAGE;
        refreshFromPrefs();
        if (listener != null) {
            listener.onShowroomSelection(selectedVehicle, selectedDriver);
        }
        notifyBias();
        invalidate();
    }

    /** Returns true when the back press is fully handled. */
    boolean handleBack() {
        if (state == STATE_EXIT) {
            state = STATE_MAIN;
            notifyBias();
            invalidate();
            return true;
        }
        if (state != STATE_MAIN) {
            state = STATE_MAIN;
            notifyBias();
            invalidate();
            return true;
        }
        state = STATE_EXIT;
        invalidate();
        return true;
    }

    private void notifyBias() {
        if (listener == null) {
            return;
        }
        // The car sits right of centre on the main menu, centred everywhere else.
        float bias = state == STATE_MAIN ? 1f : 0f;
        if (getContext() instanceof MainActivity) {
            ((MainActivity) getContext()).setShowroomBias(bias);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        long now = System.nanoTime();
        float dt = (now - lastFrame) / 1_000_000_000f;
        lastFrame = now;
        if (dt > 0f && dt < 0.2f) {
            clock += dt;
        }
        layout();
        if (state == STATE_MAIN) {
            drawMain(canvas);
        } else if (state == STATE_MODES) {
            drawModes(canvas);
        } else if (state == STATE_GARAGE) {
            drawGarage(canvas);
        } else if (state == STATE_SETTINGS) {
            drawSettings(canvas);
        } else {
            drawExitConfirm(canvas);
        }
        drawToast(canvas);
        postInvalidateOnAnimation();
    }

    // ------------------------------------------------------------ layout

    private void layout() {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) {
            return;
        }
        float left = ui.dp(28f) + safeLeft;
        float top = ui.dp(24f) + safeTop;
        menuLeft = left;
        menuTop = top;
        edgeRight = w - ui.dp(24f) - safeRight;
        float buttonW = Math.min(ui.dp(232f), w * 0.37f);

        // Keep the four menu buttons inside short landscape screens (320dp)
        // and away from the footer text when a top cutout is present.
        boolean compact = h - safeTop - safeBottom < ui.dp(352f);
        float start = compact ? ui.dp(100f) : ui.dp(108f);
        float raceH = compact ? ui.dp(38f) : ui.dp(46f);
        float gap1 = compact ? ui.dp(7f) : ui.dp(10f);
        float smallH = compact ? ui.dp(32f) : ui.dp(38f);
        float midH = compact ? ui.dp(38f) : ui.dp(46f);
        float exitButtonH = compact ? ui.dp(35f) : ui.dp(42f);

        raceButton.set(left, top + start, left + buttonW, top + start + raceH);
        garageButton.set(left, raceButton.bottom + gap1,
                left + buttonW, raceButton.bottom + gap1 + smallH);
        settingsButton.set(left, garageButton.bottom + gap1,
                left + buttonW, garageButton.bottom + gap1 + midH);
        exitButton.set(left, settingsButton.bottom + gap1,
                left + buttonW, settingsButton.bottom + gap1 + exitButtonH);

        float backTop = ui.dp(16f) + safeTop;
        backRect.set(edgeRight - ui.dp(72f), backTop,
                edgeRight, backTop + ui.dp(30f));

        float cardGap = ui.dp(11f);
        float modeLeft = left;
        float modeRight = w - ui.dp(28f) - safeRight;
        float modeW = (modeRight - modeLeft - cardGap * 2f) / 3f;
        float modeTop = ui.dp(70f) + safeTop;
        float modeH = Math.min(ui.dp(190f), h * 0.55f);
        for (int i = 0; i < 3; i++) {
            float x = modeLeft + i * (modeW + cardGap);
            modeCards[i].set(x, modeTop, x + modeW, modeTop + modeH);
        }

        float sheetTop = h - safeBottom - ui.dp(152f);
        sheetLeft = ui.dp(18f) + safeLeft;
        float usable = w - sheetLeft - ui.dp(18f) - safeRight;
        float vGap = ui.dp(8f);
        float vW = (usable - vGap * 3f) / 4f;
        float vTop = sheetTop + ui.dp(23f);
        for (int i = 0; i < 4; i++) {
            float x = sheetLeft + i * (vW + vGap);
            vehicleCards[i].set(x, vTop, x + vW, vTop + ui.dp(60f));
        }
        float dTop = sheetTop + ui.dp(104f);
        float dW = (usable - vGap * 2f) / 3f;
        for (int i = 0; i < 3; i++) {
            float x = sheetLeft + i * (dW + vGap);
            driverCards[i].set(x, dTop, x + dW, dTop + ui.dp(36f));
        }

        garageStats.set(edgeRight - ui.dp(194f), ui.dp(54f) + safeTop,
                edgeRight, ui.dp(54f) + safeTop + ui.dp(86f));

        float settingsW = Math.min(ui.dp(520f), w * 0.74f);
        float settingsH = Math.min(ui.dp(310f), h * 0.82f);
        float settingsLeft = (w - settingsW) / 2f;
        float settingsTop = (h - settingsH) / 2f;
        settingsCard.set(settingsLeft, settingsTop,
                settingsLeft + settingsW, settingsTop + settingsH);
        float inner = ui.dp(22f);
        soundRow.set(settingsLeft + inner, settingsTop + ui.dp(60f),
                settingsLeft + settingsW - inner, settingsTop + ui.dp(96f));
        tiltRow.set(soundRow.left, soundRow.bottom + ui.dp(4f),
                soundRow.right, soundRow.bottom + ui.dp(40f));
        tiltFlipChip.set(tiltRow.right - ui.dp(108f), tiltRow.centerY() - ui.dp(11f),
                tiltRow.right - ui.dp(60f), tiltRow.centerY() + ui.dp(11f));
        cameraRow.set(soundRow.left, tiltRow.bottom + ui.dp(6f),
                soundRow.right, tiltRow.bottom + ui.dp(44f));
        float chipW = (cameraRow.width() - ui.dp(116f) - ui.dp(12f)) / 3f;
        float chipLeft = cameraRow.right - chipW * 3f - ui.dp(6f) * 2f;
        for (int i = 0; i < 3; i++) {
            float x = chipLeft + i * (chipW + ui.dp(6f));
            cameraChips[i].set(x, cameraRow.centerY() - ui.dp(11f),
                    x + chipW, cameraRow.centerY() + ui.dp(11f));
        }
        resetRow.set(soundRow.left, cameraRow.bottom + ui.dp(10f),
                soundRow.right, cameraRow.bottom + ui.dp(46f));
        clearRecordsButton.set(resetRow.right - ui.dp(82f),
                resetRow.centerY() - ui.dp(11f), resetRow.right - ui.dp(8f),
                resetRow.centerY() + ui.dp(11f));

        float exitW = Math.min(ui.dp(420f), w * 0.62f);
        float exitH = ui.dp(176f);
        float exitLeft = (w - exitW) / 2f;
        float exitTop = (h - exitH) / 2f;
        exitCard.set(exitLeft, exitTop, exitLeft + exitW, exitTop + exitH);
        float btnW = (exitW - ui.dp(44f) - ui.dp(9f)) / 2f;
        exitYes.set(exitLeft + ui.dp(22f), exitCard.bottom - ui.dp(52f),
                exitLeft + ui.dp(22f) + btnW, exitCard.bottom - ui.dp(16f));
        exitNo.set(exitYes.right + ui.dp(9f), exitYes.top,
                exitYes.right + ui.dp(9f) + btnW, exitYes.bottom);
    }

    // ------------------------------------------------------------ main menu

    private void drawMain(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float panelW = Math.min(ui.dp(430f), w * 0.62f);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0f, 0f, panelW, 0f,
                0xF2070B11, 0x00070B11, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, panelW, h, paint);
        paint.setShader(new LinearGradient(0f, h * 0.48f, 0f, h,
                0x00000000, 0xB3000000, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, h * 0.48f, w, h, paint);
        paint.setShader(null);

        float x = menuLeft;
        float top = menuTop;
        ui.spaced(canvas, "PK STUDY", x, top + ui.dp(10f), 8.2f, 0.34f,
                0xE6FFC107, ui.medium, Paint.Align.LEFT);

        float titleSize = 47f;
        ui.text(canvas, "CAR", x, top + ui.dp(66f), titleSize,
                0xFFF5F7FA, ui.display, Paint.Align.LEFT);
        float carW = ui.measure("CAR", titleSize, ui.display);
        ui.text(canvas, "RACE", x + carW + ui.dp(9f), top + ui.dp(66f), titleSize,
                0xFFFFC107, ui.display, Paint.Align.LEFT);

        ui.spaced(canvas, "COASTAL CIRCUIT", x, top + ui.dp(86f), 8.4f, 0.26f,
                0xCCE8EEF6, ui.medium, Paint.Align.LEFT);
        float dividerY = top + ui.dp(94f);
        paint.setStrokeWidth(ui.dp(1.4f));
        paint.setColor(0x66FFC107);
        canvas.drawLine(x, dividerY, x + ui.dp(150f), dividerY, paint);
        paint.setStrokeWidth(ui.dp(1f));
        paint.setColor(0x33FFFFFF);
        canvas.drawLine(x + ui.dp(154f), dividerY, x + ui.dp(232f), dividerY, paint);

        boolean pulse = (clock * 1.6f) % 2f < 1f;
        if (pulse) {
            RectF glow = new RectF(raceButton);
            glow.inset(-ui.dp(3f), -ui.dp(3f));
            ui.fill(canvas, glow, 17f, 0x22FFC107);
        }
        ui.primaryButton(canvas, raceButton, "RACE");
        ui.ghostButton(canvas, garageButton, "GARAGE", 0xFFF5F7FA);
        ui.ghostButton(canvas, settingsButton, "SETTINGS", 0xFFF5F7FA);
        ui.dangerButton(canvas, exitButton, "EXIT");

        drawSpecCard(canvas, vehicleStatsRect(canvas), true);

        VehicleSpec spec = VehicleSpec.ALL[selectedVehicle];
        DriverSpec driver = DriverSpec.ALL[selectedDriver];
        float footerY = h - ui.dp(14f) - safeBottom;
        ui.text(canvas, spec.name + "  •  " + driver.name, x, footerY - ui.dp(13f),
                8.4f, 0xFFE8EEF6, ui.medium, Paint.Align.LEFT);
        float best = prefs.bestLap(GameSession.MODE_QUICK);
        ui.text(canvas, best > 0f ? "BEST LAP " + UiKit.timePrecise(best)
                        : "SET A LAP RECORD", x, footerY,
                6.8f, 0xFF9AA8B8, ui.medium, Paint.Align.LEFT);
        ui.text(canvas, "TOUCH CONTROLS  •  3D AUDIO", edgeRight, footerY,
                6.4f, 0x66E8EEF6, ui.medium, Paint.Align.RIGHT);
    }

    private RectF vehicleStatsRect(Canvas canvas) {
        float h = getHeight();
        return new RectF(edgeRight - ui.dp(240f), h - safeBottom - ui.dp(122f),
                edgeRight, h - safeBottom - ui.dp(18f));
    }

    private void drawSpecCard(Canvas canvas, RectF rect, boolean large) {
        ui.gradientPanel(canvas, rect, 15f, 0xD90C141D, 0xD9070C12, 0x33FFFFFF);
        VehicleSpec spec = VehicleSpec.ALL[selectedVehicle];
        DriverSpec driver = DriverSpec.ALL[selectedDriver];
        float x = rect.left + ui.dp(14f);
        float y = rect.top + ui.dp(15f);
        ui.spaced(canvas, spec.className, x, y, 6.5f, 0.16f,
                0xE6FFC107, ui.medium, Paint.Align.LEFT);
        ui.text(canvas, spec.name, x, y + ui.dp(16f), large ? 15f : 12f,
                0xFFF5F7FA, ui.display, Paint.Align.LEFT);
        ui.text(canvas, driver.name, rect.right - ui.dp(14f), y + ui.dp(16f),
                large ? 8.5f : 7.5f, 0xFFAAB6C8, ui.medium, Paint.Align.RIGHT);

        float barWidth = rect.width() - ui.dp(28f);
        float barTop = rect.top + ui.dp(45f);
        float rowGap = large ? ui.dp(20f) : ui.dp(15f);
        float barH = large ? 4f : 3f;
        ui.statBar(canvas, x, barTop, barWidth, barH, "TOP SPEED",
                spec.maxSpeed / 68f, UiKit.GOLD);
        ui.statBar(canvas, x, barTop + rowGap, barWidth, barH, "ACCELERATION",
                spec.accel / 17f, UiKit.GREEN);
        ui.statBar(canvas, x, barTop + rowGap * 2f, barWidth, barH, "GRIP",
                spec.grip / 1.30f, UiKit.CYAN);
        if (large) {
            ui.text(canvas, Math.round(spec.maxSpeedKmh()) + " km/h", rect.right - ui.dp(14f),
                    rect.top + ui.dp(12f), 6.6f, 0xFF9AA8B8, ui.medium,
                    Paint.Align.RIGHT);
        }
    }

    // ------------------------------------------------------------ modes

    private void drawModes(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xB305080C);
        canvas.drawRect(0f, 0f, w, h, paint);
        drawBack(canvas);

        float x = menuLeft;
        ui.spaced(canvas, "CHOOSE YOUR CHALLENGE", x, safeTop + ui.dp(32f), 8f, 0.26f,
                0xE6FFC107, ui.medium, Paint.Align.LEFT);
        ui.text(canvas, "RACE MODE", x, safeTop + ui.dp(56f), 25f,
                0xFFF5F7FA, ui.display, Paint.Align.LEFT);

        String[] titles = {"QUICK RACE", "TIME TRIAL", "FREE DRIVE"};
        String[] numbers = {"01", "02", "03"};
        int[] accents = {0xFFFFC107, 0xFF00E5FF, 0xFF23E37A};
        String[][] descriptions = {
                {"3 LAPS  •  4 RACERS", "Beat the pack on the", "coastal circuit."},
                {"3 LAPS  •  SOLO", "Chase the perfect", "lap against the clock."},
                {"OPEN ISLAND", "No limits. Explore", "the coast at your pace."}
        };
        int[] modes = {GameSession.MODE_QUICK, GameSession.MODE_TIME, GameSession.MODE_FREE};

        for (int i = 0; i < 3; i++) {
            RectF card = modeCards[i];
            boolean primary = i == 0;
            ui.gradientPanel(canvas, card, 18f,
                    primary ? 0xE61A1710 : 0xE60B131C, 0xE6070C12,
                    primary ? 0x88FFC107 : 0x33FFFFFF);
            float cardX = card.left + ui.dp(16f);
            ui.spaced(canvas, numbers[i], cardX, card.top + ui.dp(20f),
                    7.5f, 0.2f, accents[i], ui.medium, Paint.Align.LEFT);
            ui.text(canvas, titles[i], cardX, card.top + ui.dp(46f),
                    17f, 0xFFF5F7FA, ui.display, Paint.Align.LEFT);
            paint.setColor(ui.withAlpha(accents[i], 0.55f));
            paint.setStrokeWidth(ui.dp(1.4f));
            canvas.drawLine(cardX, card.top + ui.dp(55f),
                    cardX + ui.dp(38f), card.top + ui.dp(55f), paint);
            for (int line = 0; line < 3; line++) {
                ui.text(canvas, descriptions[i][line], cardX,
                        card.top + ui.dp(75f + line * 13f), 7.2f,
                        line == 0 ? 0xFFB9C5D2 : 0xFF9AA8B8,
                        line == 0 ? ui.condensed : ui.regular, Paint.Align.LEFT);
            }
            float best = prefs.bestLap(modes[i]);
            ui.text(canvas, best > 0f
                            ? "BEST  " + UiKit.timePrecise(best) : "NO RECORD YET",
                    cardX, card.top + ui.dp(122f), 7.4f,
                    0xCCFFC107, ui.medium, Paint.Align.LEFT);
            RectF action = new RectF(card.left + ui.dp(14f),
                    card.bottom - ui.dp(40f), card.right - ui.dp(14f),
                    card.bottom - ui.dp(12f));
            if (primary) {
                ui.primaryButton(canvas, action, "START");
            } else {
                ui.ghostButton(canvas, action, "START", accents[i]);
            }
        }

        VehicleSpec spec = VehicleSpec.ALL[selectedVehicle];
        DriverSpec driver = DriverSpec.ALL[selectedDriver];
        ui.text(canvas, spec.name + "  •  " + driver.name, menuLeft,
                h - safeBottom - ui.dp(12f), 7.6f, 0xFFAAB6C6,
                ui.medium, Paint.Align.LEFT);
    }

    // ------------------------------------------------------------ garage

    private void drawGarage(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x26000000);
        canvas.drawRect(0f, 0f, w, h, paint);
        drawBack(canvas);

        float top = ui.dp(28f) + safeTop;
        ui.spaced(canvas, "PERSONALISE YOUR RIDE", ui.dp(24f) + safeLeft, top, 7.4f, 0.24f,
                0xE6FFC107, ui.medium, Paint.Align.LEFT);
        ui.text(canvas, "GARAGE", ui.dp(24f) + safeLeft, top + ui.dp(26f), 25f,
                0xFFF5F7FA, ui.display, Paint.Align.LEFT);

        drawSpecCard(canvas, garageStats, false);

        float sheetTop = h - safeBottom - ui.dp(152f);
        RectF sheet = new RectF(0f, sheetTop, w, h);
        ui.gradientPanel(canvas, sheet, 0f, 0xE60A1119, 0xF2060A10, 0x44FFC107);
        ui.spaced(canvas, "VEHICLE", sheetLeft, sheetTop + ui.dp(14f),
                6.8f, 0.2f, 0xFF9AA8B8, ui.medium, Paint.Align.LEFT);

        for (int i = 0; i < 4; i++) {
            VehicleSpec spec = VehicleSpec.ALL[i];
            RectF card = vehicleCards[i];
            boolean selected = i == selectedVehicle;
            ui.gradientPanel(canvas, card, 10f,
                    selected ? 0xE61A2230 : 0xD9101720,
                    selected ? 0xE60E141D : 0xD90A1017,
                    selected ? 0xAAFFC107 : 0x22FFFFFF);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(spec.bodyColor);
            canvas.drawRoundRect(card.left + ui.dp(7f), card.top + ui.dp(7f),
                    card.left + ui.dp(10f), card.bottom - ui.dp(7f),
                    ui.dp(2f), ui.dp(2f), paint);
            float tx = card.left + ui.dp(15f);
            ui.text(canvas, spec.name, tx, card.top + ui.dp(18f), 8.8f,
                    selected ? 0xFFFFF3C4 : 0xFFF5F7FA, ui.display, Paint.Align.LEFT);
            ui.text(canvas, spec.className, tx, card.top + ui.dp(30f), 6.2f,
                    0xFF9AA8B8, ui.medium, Paint.Align.LEFT);
            ui.text(canvas, Math.round(spec.maxSpeedKmh()) + " km/h", tx,
                    card.top + ui.dp(46f), 6.8f,
                    selected ? 0xFFFFD54F : 0xFFAAB6C6, ui.medium, Paint.Align.LEFT);
            if (selected) {
                ui.text(canvas, "SELECTED", card.right - ui.dp(8f),
                        card.top + ui.dp(12f), 5.3f, 0xFFFFC107,
                        ui.medium, Paint.Align.RIGHT);
            }
        }

        ui.spaced(canvas, "DRIVER", sheetLeft, sheetTop + ui.dp(97f),
                6.8f, 0.2f, 0xFF9AA8B8, ui.medium, Paint.Align.LEFT);
        for (int i = 0; i < 3; i++) {
            DriverSpec driver = DriverSpec.ALL[i];
            RectF card = driverCards[i];
            boolean selected = i == selectedDriver;
            ui.panel(canvas, card, 10f,
                    selected ? 0xE616202B : 0xB30C1219,
                    selected ? 0xAAFFC107 : 0x22FFFFFF, 1f);
            float cy = card.centerY();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(driver.suitColor);
            canvas.drawCircle(card.left + ui.dp(17f), cy, ui.dp(9f), paint);
            paint.setColor(driver.helmetColor);
            canvas.drawCircle(card.left + ui.dp(17f), cy - ui.dp(3f), ui.dp(4.5f), paint);
            paint.setColor(0xCC000000);
            canvas.drawRect(card.left + ui.dp(14f), cy - ui.dp(1f),
                    card.left + ui.dp(20f), cy + ui.dp(2f), paint);
            ui.text(canvas, driver.name, card.left + ui.dp(31f), cy + ui.dp(3f),
                    8.2f, selected ? 0xFFFFF3C4 : 0xFFE8EEF6,
                    ui.display, Paint.Align.LEFT);
            ui.text(canvas, driver.tagline, card.right - ui.dp(8f), cy + ui.dp(3f),
                    6.6f, 0xFF9AA8B8, ui.regular, Paint.Align.RIGHT);
        }
    }

    // ------------------------------------------------------------ settings

    private void drawSettings(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xB305080C);
        canvas.drawRect(0f, 0f, w, h, paint);
        drawBack(canvas);
        ui.gradientPanel(canvas, settingsCard, 20f, 0xF20C141E, 0xF2070B11, 0x44FFC107);

        float x = settingsCard.left + ui.dp(24f);
        ui.spaced(canvas, "PK STUDY  •  CAR RACE", x, settingsCard.top + ui.dp(24f),
                6.8f, 0.22f, 0xB3FFC107, ui.medium, Paint.Align.LEFT);
        ui.text(canvas, "SETTINGS", x, settingsCard.top + ui.dp(48f), 23f,
                0xFFF5F7FA, ui.display, Paint.Align.LEFT);

        drawSettingRow(canvas, soundRow, "SOUND", "Synthesised engine & effects", soundOn);
        drawSettingRow(canvas, tiltRow, "TILT STEERING",
                "Tilt phone to steer", tiltOn);
        ui.chip(canvas, tiltFlipChip, "FLIP", tiltInvertOn, UiKit.GOLD);

        ui.panel(canvas, cameraRow, 10f, 0x66101822, 0x22FFFFFF, 1f);
        ui.text(canvas, "CAMERA", cameraRow.left + ui.dp(13f),
                cameraRow.centerY() + ui.dp(3f), 8.6f,
                0xFFE8EEF6, ui.condensed, Paint.Align.LEFT);
        String[] labels = {"CHASE", "HOOD", "DRONE"};
        for (int i = 0; i < 3; i++) {
            ui.chip(canvas, cameraChips[i], labels[i], cameraMode == i, UiKit.GOLD);
        }

        ui.panel(canvas, resetRow, 10f, 0x66101822, 0x22FFFFFF, 1f);
        ui.text(canvas, "BEST LAP RECORDS", resetRow.left + ui.dp(13f),
                resetRow.centerY() + ui.dp(3f), 8.6f, 0xFFE8EEF6,
                ui.condensed, Paint.Align.LEFT);
        RectF clear = clearRecordsButton;
        ui.dangerButton(canvas, clear, "CLEAR");

        ui.text(canvas, "CAR RACE v2.4.1  •  Tilt phone or drag the wheel.",
                x, resetRow.bottom + ui.dp(22f), 7.2f,
                0xFF9AA8B8, ui.regular, Paint.Align.LEFT);
        ui.text(canvas, "Records are saved automatically.",
                x, resetRow.bottom + ui.dp(34f), 7.2f,
                0xFF9AA8B8, ui.regular, Paint.Align.LEFT);
    }

    private void drawSettingRow(Canvas canvas, RectF rect, String label,
                                String note, boolean on) {
        ui.panel(canvas, rect, 10f, 0x66101822, 0x22FFFFFF, 1f);
        ui.text(canvas, label, rect.left + ui.dp(13f), rect.centerY() - ui.dp(2f),
                8.6f, 0xFFE8EEF6, ui.condensed, Paint.Align.LEFT);
        ui.text(canvas, note, rect.left + ui.dp(13f), rect.centerY() + ui.dp(11f),
                6.6f, 0xFF8C98A6, ui.regular, Paint.Align.LEFT);
        RectF toggle = new RectF(rect.right - ui.dp(52f),
                rect.centerY() - ui.dp(11f), rect.right - ui.dp(12f),
                rect.centerY() + ui.dp(11f));
        ui.toggle(canvas, toggle, on, 1f);
    }

    // ------------------------------------------------------------ exit & common

    private void drawExitConfirm(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xC705080D);
        canvas.drawRect(0f, 0f, w, h, paint);
        ui.gradientPanel(canvas, exitCard, 20f, 0xF20D151F, 0xF2070C12, 0x66FFC107);
        ui.text(canvas, "EXIT CAR RACE?", exitCard.centerX(),
                exitCard.top + ui.dp(46f), 22f, 0xFFF5F7FA,
                ui.display, Paint.Align.CENTER);
        ui.text(canvas, "Your garage and lap records are saved.",
                exitCard.centerX(), exitCard.top + ui.dp(70f), 8f,
                0xFFAAB6C6, ui.medium, Paint.Align.CENTER);
        ui.dangerButton(canvas, exitYes, "EXIT");
        ui.ghostButton(canvas, exitNo, "CANCEL", 0xFFF5F7FA);
    }

    private void drawBack(Canvas canvas) {
        ui.ghostButton(canvas, backRect, "BACK", 0xFFF5F7FA);
    }

    private void drawToast(Canvas canvas) {
        if (toastText == null || SystemClock.uptimeMillis() > toastUntil) {
            return;
        }
        float w = getWidth();
        float h = getHeight();
        float tw = ui.measure(toastText, 8.8f, ui.medium);
        RectF pill = new RectF(w / 2f - tw / 2f - ui.dp(14f),
                h - safeBottom - ui.dp(38f),
                w / 2f + tw / 2f + ui.dp(14f),
                h - safeBottom - ui.dp(14f));
        ui.panel(canvas, pill, 12f, 0xE60A1119, 0x55FFC107, 1f);
        ui.text(canvas, toastText, w / 2f, pill.centerY() + ui.dp(3f),
                8.8f, 0xFFF5F7FA, ui.medium, Paint.Align.CENTER);
    }

    // ------------------------------------------------------------ touch

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = event.getX();
            downY = event.getY();
            return true;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            float x = event.getX();
            float y = event.getY();
            if (Math.abs(x - downX) < ui.dp(36f) && Math.abs(y - downY) < ui.dp(36f)) {
                handleTap(x, y);
            }
            return true;
        }
        return true;
    }

    private void handleTap(float x, float y) {
        if (state == STATE_EXIT) {
            if (exitYes.contains(x, y)) {
                click();
                if (listener != null) {
                    listener.onExitApp();
                }
            } else if (exitNo.contains(x, y)) {
                click();
                state = STATE_MAIN;
                notifyBias();
                invalidate();
            }
            return;
        }
        if (state != STATE_MAIN && backRect.contains(x, y)) {
            click();
            state = STATE_MAIN;
            notifyBias();
            invalidate();
            return;
        }
        if (state == STATE_MAIN) {
            if (raceButton.contains(x, y)) {
                click();
                state = STATE_MODES;
                notifyBias();
                invalidate();
            } else if (garageButton.contains(x, y)) {
                click();
                showGarage();
            } else if (settingsButton.contains(x, y)) {
                click();
                state = STATE_SETTINGS;
                notifyBias();
                invalidate();
            } else if (exitButton.contains(x, y)) {
                click();
                state = STATE_EXIT;
                invalidate();
            }
            return;
        }
        if (state == STATE_MODES) {
            for (int i = 0; i < 3; i++) {
                if (modeCards[i].contains(x, y)) {
                    click();
                    if (listener != null) {
                        listener.onStartRace(i == 0 ? GameSession.MODE_QUICK
                                : (i == 1 ? GameSession.MODE_TIME : GameSession.MODE_FREE));
                    }
                    return;
                }
            }
            return;
        }
        if (state == STATE_GARAGE) {
            for (int i = 0; i < 4; i++) {
                if (vehicleCards[i].contains(x, y)) {
                    if (i != selectedVehicle) {
                        selectedVehicle = i;
                        prefs.setVehicle(i);
                        if (listener != null) {
                            listener.onShowroomSelection(selectedVehicle, selectedDriver);
                        }
                        showToast(VehicleSpec.ALL[i].name + " SELECTED");
                    }
                    click();
                    invalidate();
                    return;
                }
            }
            for (int i = 0; i < 3; i++) {
                if (driverCards[i].contains(x, y)) {
                    if (i != selectedDriver) {
                        selectedDriver = i;
                        prefs.setDriver(i);
                        if (listener != null) {
                            listener.onShowroomSelection(selectedVehicle, selectedDriver);
                        }
                        showToast(DriverSpec.ALL[i].name + " SELECTED");
                    }
                    click();
                    invalidate();
                    return;
                }
            }
            return;
        }
        if (state == STATE_SETTINGS) {
            if (soundRow.contains(x, y)) {
                soundOn = !soundOn;
                prefs.setSound(soundOn);
                click();
                if (listener != null) {
                    listener.onSoundToggled(soundOn);
                }
                showToast(soundOn ? "SOUND ON" : "SOUND OFF");
                invalidate();
            } else if (tiltFlipChip.contains(x, y)) {
                tiltInvertOn = !tiltInvertOn;
                prefs.setTiltInvert(tiltInvertOn);
                click();
                showToast(tiltInvertOn ? "TILT DIRECTION FLIPPED"
                        : "TILT DIRECTION NORMAL");
                invalidate();
            } else if (tiltRow.contains(x, y)) {
                tiltOn = !tiltOn;
                prefs.setTilt(tiltOn);
                click();
                showToast(tiltOn ? "TILT STEERING ON" : "TILT STEERING OFF");
                invalidate();
            } else if (cameraRow.contains(x, y)) {
                for (int i = 0; i < 3; i++) {
                    if (cameraChips[i].contains(x, y)) {
                        cameraMode = i;
                        prefs.setCamera(i);
                        click();
                        showToast("CAMERA: " + (i == 0 ? "CHASE" : (i == 1 ? "HOOD" : "DRONE")));
                        invalidate();
                        return;
                    }
                }
            } else if (resetRow.contains(x, y)) {
                if (clearRecordsButton.contains(x, y)) {
                    prefs.clearBestLaps();
                    click();
                    showToast("BEST LAPS CLEARED");
                    invalidate();
                }
            }
        }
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
}
