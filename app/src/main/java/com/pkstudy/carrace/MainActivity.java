package com.pkstudy.carrace;

import android.app.Activity;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Surface;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

import java.util.Locale;

/**
 * Game shell: owns the GL surface, the showroom / menu overlay, the race HUD,
 * the audio engine and the tilt sensor. All menu transitions happen here, so
 * every screen and button has a real action behind it.
 */
public class MainActivity extends Activity
        implements MenuView.Listener, HudView.Listener, SensorEventListener {

    private FrameLayout root;
    private GameSurfaceView gameSurfaceView;
    private MenuView menuView;
    private HudView hudView;
    private SoundManager sound;
    private GamePrefs prefs;

    private GameSession session;
    private boolean lifecyclePaused;
    private boolean userPaused;
    private int lastCrash;
    private int lastNitro;
    private int lastCountdown = -1;
    private int lastState = -1;

    private SensorManager sensorManager;
    private Sensor accelerometer;
    private boolean sensorRegistered;
    private float tiltFilteredX;
    private float tiltFilteredY;
    private float tiltZeroX;
    private float tiltZeroY;
    private int tiltCalibrationSamples;
    private int lastDisplayRotation = -1;
    private boolean tiltInvert;
    private long lastSensorEventMs;
    private boolean tiltTimeoutShown;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            tickAudio();
            handler.postDelayed(this, 80L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams attributes = getWindow().getAttributes();
            attributes.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(attributes);
        }
        hideSystemUi();

        prefs = new GamePrefs(this);
        sound = new SoundManager(this);
        sound.setEnabled(prefs.sound());

        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensorManager != null) {
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }

        gameSurfaceView = new GameSurfaceView(this);
        menuView = new MenuView(this, prefs);
        hudView = new HudView(this, prefs);
        menuView.setListener(this);
        hudView.setListener(this);

        root = new FrameLayout(this);
        root.addView(gameSurfaceView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        root.addView(menuView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        root.addView(hudView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        hudView.setVisibility(View.GONE);
        setContentView(root);

        GameRenderer renderer = gameSurfaceView.getRenderer();
        renderer.setShowroomSelection(prefs.vehicle(), prefs.driver());
        renderer.setCameraHeight(prefs.cameraHeight());
        renderer.setShowroomBias(1f);
        showMenu(true);
        handler.post(ticker);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemUi();
        }
    }

    @SuppressWarnings("deprecation")
    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    // ------------------------------------------------------------ transitions

    private void showMenu(boolean mainScreen) {
        raceCleanup();
        menuView.setVisibility(View.VISIBLE);
        hudView.setVisibility(View.GONE);
        if (mainScreen) {
            menuView.showMain();
        }
        updateSensorRegistration();
    }

    private void raceCleanup() {
        GameSession old = session;
        if (old != null) {
            prefs.saveBestLap(old.mode, old.getBestLap());
        }
        session = null;
        userPaused = false;
        lifecyclePaused = false;
        if (gameSurfaceView != null) {
            gameSurfaceView.getRenderer().setSession(null);
        }
        if (sound != null) {
            sound.stopEngine();
        }
        if (hudView != null) {
            hudView.releaseControls();
            hudView.setSession(null);
        }
        updateSensorRegistration();
    }

    private void startRace(int mode) {
        GameRenderer renderer = gameSurfaceView.getRenderer();
        renderer.setCameraHeight(prefs.cameraHeight());
        int camera = prefs.camera();
        GameSession game = new GameSession(renderer.track, mode,
                prefs.vehicle(), prefs.driver(), prefs.bestLap(mode), camera);
        game.setFinishListener(new GameSession.FinishListener() {
            @Override
            public void onPlayerFinished(final GameSession finished) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        onRaceFinished(finished);
                    }
                });
            }
        });

        session = game;
        userPaused = false;
        lifecyclePaused = false;
        lastCrash = 0;
        lastNitro = 0;
        lastCountdown = -1;
        lastState = -1;
        tiltFilteredX = 0f;
        tiltFilteredY = 0f;
        tiltZeroX = 0f;
        tiltZeroY = 0f;
        tiltCalibrationSamples = 30;
        lastDisplayRotation = -1;
        tiltInvert = prefs.tiltInvert();

        renderer.setSession(game);
        menuView.setVisibility(View.GONE);
        hudView.setVisibility(View.VISIBLE);
        hudView.setSession(game);
        hudView.setTiltEnabled(prefs.tilt());

        sound.setEnabled(prefs.sound());
        sound.startEngine();
        updateSensorRegistration();
    }

    private void onRaceFinished(GameSession finished) {
        if (finished != session) {
            return;
        }
        prefs.saveBestLap(finished.mode, finished.getBestLap());
        sound.playFinish();
        sound.stopEngine();
        updateSensorRegistration();
    }

    private void exitToGarage() {
        showMenu(false);
        menuView.showGarage();
    }

    @Override
    public void onStartRace(int mode) {
        startRace(mode);
    }

    @Override
    public void onExitApp() {
        raceCleanup();
        sound.release();
        finish();
    }

    @Override
    public void onShowroomSelection(int vehicle, int driver) {
        if (gameSurfaceView != null) {
            gameSurfaceView.getRenderer().setShowroomSelection(vehicle, driver);
        }
    }

    void setShowroomBias(float target) {
        if (gameSurfaceView != null) {
            gameSurfaceView.getRenderer().setShowroomBias(target);
        }
    }

    @Override
    public void onSoundToggled(boolean enabled) {
        prefs.setSound(enabled);
        sound.setEnabled(enabled);
        if (!enabled || session == null || session.isPaused()
                || session.state == GameSession.STATE_FINISHED) {
            sound.pauseEngine();
        }
    }

    @Override
    public void onUiClick() {
        sound.playClick();
    }

    // ------------------------------------------------------------ HUD callbacks

    @Override
    public void onPauseRequested() {
        if (session == null || session.state == GameSession.STATE_FINISHED) {
            return;
        }
        session.setPaused(true);
        userPaused = true;
        sound.pauseEngine();
        hudView.releaseControls();
        updateSensorRegistration();
    }

    @Override
    public void onResumeRequested() {
        if (session == null) {
            return;
        }
        session.setPaused(false);
        userPaused = false;
        sound.resumeEngine();
        updateSensorRegistration();
    }

    @Override
    public void onRestartRequested() {
        if (session != null) {
            prefs.saveBestLap(session.mode, session.getBestLap());
            startRace(session.mode);
        }
    }

    @Override
    public void onResetCarRequested() {
        if (session != null) {
            session.resetPlayer();
        }
    }

    @Override
    public void onExitToMenuRequested() {
        showMenu(true);
    }

    @Override
    public void onGarageRequested() {
        exitToGarage();
    }

    @Override
    public void onCameraRequested() {
        if (session == null) {
            return;
        }
        int next = (session.getCameraMode() + 1) % GameSession.CAMERA_COUNT;
        session.setCameraMode(next);
        prefs.setCamera(next);
    }

    @Override
    public void onCameraUp() {
        changeCameraHeight(0.4f);
    }

    @Override
    public void onCameraDown() {
        changeCameraHeight(-0.4f);
    }

    private void changeCameraHeight(float delta) {
        float height = Math.max(-1.2f, Math.min(2.8f,
                prefs.cameraHeight() + delta));
        prefs.setCameraHeight(height);
        if (gameSurfaceView != null) {
            gameSurfaceView.getRenderer().setCameraHeight(height);
        }
        if (hudView != null) {
            hudView.showHint(String.format(Locale.US,
                    "CAMERA HEIGHT %.1f m", height));
        }
    }

    @Override
    public void onTiltToggled(boolean enabled) {
        if (enabled && accelerometer == null) {
            prefs.setTilt(false);
            if (hudView != null) {
                hudView.setTiltEnabled(false);
                hudView.showHint("TILT SENSOR NOT AVAILABLE");
            }
            return;
        }
        prefs.setTilt(enabled);
        if (hudView != null) {
            hudView.setTiltEnabled(enabled);
            hudView.showHint(enabled ? "HOLD PHONE LEVEL - CALIBRATING"
                    : "TILT STEERING OFF");
        }
        if (enabled) {
            tiltFilteredX = 0f;
            tiltFilteredY = 0f;
            tiltCalibrationSamples = 30;
            lastDisplayRotation = -1;
        }
        updateSensorRegistration();
    }

    @Override
    public void onHorn() {
        sound.playHorn();
    }

    // ------------------------------------------------------------ audio ticker

    private void tickAudio() {
        GameSession game = session;
        if (game == null) {
            lastState = -1;
            lastCountdown = -1;
            return;
        }
        if (sensorRegistered && prefs.tilt() && !game.isPaused()
                && game.state != GameSession.STATE_FINISHED
                && SystemClock.uptimeMillis() - lastSensorEventMs > 2500L
                && !tiltTimeoutShown) {
            tiltTimeoutShown = true;
            if (hudView != null) {
                hudView.showHint("NO TILT DATA - USE WHEEL");
            }
        }
        if (game.state == GameSession.STATE_COUNTDOWN && !game.isPaused()) {
            int number = (int) Math.ceil(game.getCountdown());
            if (number != lastCountdown && number >= 1 && number <= 3) {
                sound.playCountdown(false);
                lastCountdown = number;
            }
        }
        if (lastState == GameSession.STATE_COUNTDOWN
                && game.state == GameSession.STATE_RACING) {
            sound.playCountdown(true);
        }
        if (game.state == GameSession.STATE_RACING && !game.isPaused()) {
            sound.updateEngine(game.getSpeedKmh(), game.input.gas, game.isBoosting());
        }

        int crash = game.getCrashCounter();
        if (crash != lastCrash) {
            if (crash > lastCrash) {
                sound.playCrash();
                if (hudView != null) {
                    hudView.crashFeedback();
                }
            }
            lastCrash = crash;
        }
        int nitro = game.getNitroCounter();
        if (nitro != lastNitro) {
            if (nitro > lastNitro) {
                sound.playNitro();
            }
            lastNitro = nitro;
        }
        lastState = game.state;
        if (game.state == GameSession.STATE_FINISHED && sensorRegistered) {
            updateSensorRegistration();
        }
    }

    // ------------------------------------------------------------ tilt

    private void updateSensorRegistration() {
        boolean want = prefs != null && prefs.tilt() && session != null
                && !session.isPaused()
                && session.state != GameSession.STATE_FINISHED
                && accelerometer != null && sensorManager != null;
        if (want && !sensorRegistered) {
            sensorManager.registerListener(this, accelerometer,
                    SensorManager.SENSOR_DELAY_GAME);
            sensorRegistered = true;
            tiltFilteredX = 0f;
            tiltFilteredY = 0f;
            tiltCalibrationSamples = 30;
            lastDisplayRotation = -1;
            tiltInvert = prefs.tiltInvert();
            lastSensorEventMs = SystemClock.uptimeMillis();
            tiltTimeoutShown = false;
        } else if (!want && sensorRegistered) {
            sensorManager.unregisterListener(this);
            sensorRegistered = false;
            lastDisplayRotation = -1;
            if (session != null) {
                session.setTilt(0f);
            }
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        GameSession game = session;
        if (game == null || event.values.length < 2) {
            return;
        }
        lastSensorEventMs = SystemClock.uptimeMillis();
        tiltTimeoutShown = false;
        int rotation = Surface.ROTATION_0;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            rotation = getDisplay() != null ? getDisplay().getRotation() : Surface.ROTATION_0;
        } else {
            rotation = getWindowManager().getDefaultDisplay().getRotation();
        }
        if (rotation != lastDisplayRotation) {
            lastDisplayRotation = rotation;
            // The screen axes changed (rotation or first event): re-learn neutral.
            tiltFilteredX = 0f;
            tiltFilteredY = 0f;
            tiltCalibrationSamples = Math.max(tiltCalibrationSamples, 18);
        }

        // Accelerometer values use the device's natural orientation. Remap them
        // to screen axes so the game reacts the same way in both landscape
        // rotations and on natural-landscape tablets.
        float screenX;
        float screenY;
        if (rotation == Surface.ROTATION_90) {
            screenX = -event.values[1];
            screenY = event.values[0];
        } else if (rotation == Surface.ROTATION_270) {
            screenX = event.values[1];
            screenY = -event.values[0];
        } else if (rotation == Surface.ROTATION_180) {
            screenX = -event.values[0];
            screenY = -event.values[1];
        } else {
            screenX = event.values[0];
            screenY = event.values[1];
        }

        tiltFilteredX += (screenX - tiltFilteredX) * 0.34f;
        tiltFilteredY += (screenY - tiltFilteredY) * 0.34f;
        if (tiltCalibrationSamples > 0) {
            tiltCalibrationSamples--;
            tiltZeroX = tiltFilteredX;
            tiltZeroY = tiltFilteredY;
            game.setTilt(0f);
            return;
        }

        // Both side-to-side roll and up/down pitch steer the car. Separate dead
        // zones ignore natural hand movement but let deliberate tilts respond.
        float roll = deadZone(tiltFilteredX - tiltZeroX, 0.35f) / 4.4f;
        float pitch = deadZone(tiltFilteredY - tiltZeroY, 1.20f) / 4.4f;
        float value = Math.max(-1f, Math.min(1f, roll + pitch));
        // Match the direction the player expects: tilting toward a side turns
        // the car that way. The FLIP setting applies an extra reversal.
        value = -value;
        if (tiltInvert) {
            value = -value;
        }
        game.setTilt(value);
    }

    private static float deadZone(float value, float dead) {
        if (Math.abs(value) <= dead) {
            return 0f;
        }
        return value - Math.signum(value) * dead;
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    // ------------------------------------------------------------ lifecycle

    @Override
    protected void onResume() {
        super.onResume();
        if (gameSurfaceView != null) {
            gameSurfaceView.onResumeGame();
        }
        sound.resumeAll();
        if (lifecyclePaused && session != null && !userPaused
                && session.state != GameSession.STATE_FINISHED) {
            session.setPaused(false);
            sound.resumeEngine();
        } else if (session == null || session.isPaused()
                || session.state == GameSession.STATE_FINISHED) {
            sound.pauseEngine();
        }
        lifecyclePaused = false;
        updateSensorRegistration();
    }

    @Override
    protected void onPause() {
        lifecyclePaused = true;
        if (session != null && !session.isPaused()) {
            session.setPaused(true);
        }
        if (hudView != null) {
            hudView.releaseControls();
        }
        sound.pauseEngine();
        sound.pauseAll();
        if (sensorRegistered) {
            sensorManager.unregisterListener(this);
            sensorRegistered = false;
        }
        if (gameSurfaceView != null) {
            gameSurfaceView.onPauseGame();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(ticker);
        if (sensorManager != null && sensorRegistered) {
            sensorManager.unregisterListener(this);
            sensorRegistered = false;
        }
        if (sound != null) {
            sound.release();
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (session != null) {
            if (session.state == GameSession.STATE_FINISHED) {
                showMenu(true);
            } else if (session.isPaused()) {
                onResumeRequested();
            } else {
                onPauseRequested();
            }
            return;
        }
        menuView.handleBack();
    }
}
