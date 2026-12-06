package com.pkstudy.carrace;

import android.content.Context;
import android.content.SharedPreferences;

/** Persistent garage, settings and best-lap storage. */
final class GamePrefs {

    private static final String FILE = "car_race_prefs";

    private final SharedPreferences prefs;

    GamePrefs(Context context) {
        prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        // v2.4 flips the raw tilt sign so tilting the phone matches the car's
        // turn direction. Clear any old manual flip once, then let the FLIP
        // setting work relative to the corrected baseline.
        if (!prefs.getBoolean("tiltSignV2", false)) {
            prefs.edit()
                    .putBoolean("tiltInvert", false)
                    .putBoolean("tiltSignV2", true)
                    .apply();
        }
        // v2.5 lowers top speed and changes the handling model. Old best-lap
        // records were set with the faster physics, so clear them once.
        if (!prefs.getBoolean("physicsV25", false)) {
            prefs.edit()
                    .remove("bestLap0")
                    .remove("bestLap1")
                    .remove("bestLap2")
                    .putBoolean("physicsV25", true)
                    .apply();
        }
    }

    int vehicle() {
        return clamp(prefs.getInt("vehicle", 0), 0, VehicleSpec.ALL.length - 1);
    }

    void setVehicle(int index) {
        prefs.edit().putInt("vehicle", clamp(index, 0, VehicleSpec.ALL.length - 1)).apply();
    }

    int driver() {
        return clamp(prefs.getInt("driver", 0), 0, DriverSpec.ALL.length - 1);
    }

    void setDriver(int index) {
        prefs.edit().putInt("driver", clamp(index, 0, DriverSpec.ALL.length - 1)).apply();
    }

    int camera() {
        return clamp(prefs.getInt("camera", GameSession.CAMERA_CHASE),
                0, GameSession.CAMERA_COUNT - 1);
    }

    void setCamera(int mode) {
        prefs.edit().putInt("camera", clamp(mode, 0, GameSession.CAMERA_COUNT - 1)).apply();
    }

    boolean sound() {
        return prefs.getBoolean("sound", true);
    }

    void setSound(boolean value) {
        prefs.edit().putBoolean("sound", value).apply();
    }

    boolean tilt() {
        return prefs.getBoolean("tilt", true);
    }

    void setTilt(boolean value) {
        prefs.edit().putBoolean("tilt", value).apply();
    }

    boolean tiltInvert() {
        return prefs.getBoolean("tiltInvert", false);
    }

    void setTiltInvert(boolean value) {
        prefs.edit().putBoolean("tiltInvert", value).apply();
    }

    float cameraHeight() {
        return clamp(prefs.getFloat("cameraHeight", 0f), -1.2f, 2.8f);
    }

    void setCameraHeight(float value) {
        prefs.edit().putFloat("cameraHeight", clamp(value, -1.2f, 2.8f)).apply();
    }

    float bestLap(int mode) {
        return prefs.getFloat("bestLap" + mode, 0f);
    }

    void saveBestLap(int mode, float lap) {
        if (lap <= 0f) {
            return;
        }
        float previous = bestLap(mode);
        if (previous <= 0f || lap < previous) {
            prefs.edit().putFloat("bestLap" + mode, lap).apply();
        }
    }

    void clearBestLaps() {
        SharedPreferences.Editor editor = prefs.edit();
        for (int i = 0; i < 3; i++) {
            editor.remove("bestLap" + i);
        }
        editor.apply();
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }

    private static float clamp(float value, float min, float max) {
        return value < min ? min : (value > max ? max : value);
    }
}
